package com.pranavplayer.app.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaStyleNotificationHelper
import androidx.media3.ui.SubtitleView
import com.pranavplayer.app.MainActivity
import com.pranavplayer.app.R
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * MX Player-style floating pop-up video overlay using SYSTEM_ALERT_WINDOW (TYPE_APPLICATION_OVERLAY).
 * Features:
 * - Zero-reload handoff sharing SharedVideoSessionManager's active ExoPlayer & RustAudioProcessor
 * - Smooth drag with soft screen-edge snapping (respecting status/nav bar safe margins)
 * - Pinch-to-resize directly on the floating window + bottom-right resize corner handle
 * - Auto-fading 3s HUD: Play/Pause, -10s/+10s, Prev/Next, Mute, Expand to Fullscreen, Minimize to Side Pill, Close
 * - Scaled embedded & external subtitles inside the pop-up window
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PopupVideoService : Service() {

    @Inject
    lateinit var sessionManager: SharedVideoSessionManager

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    private lateinit var windowManager: WindowManager
    private var rootContainer: FrameLayout? = null
    private var surfaceView: SurfaceView? = null
    private var subtitleView: SubtitleView? = null
    private var extSubTextView: TextView? = null
    private var hudOverlay: FrameLayout? = null
    private var edgePillView: TextView? = null
    private var playPauseBtn: ImageButton? = null
    private var muteBtn: ImageButton? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var aspectRatio = 16f / 9f
    private var isHudVisible = true
    private var isMinimizedToEdge = false
    private var isMuted = false
    private var savedWidthPx = 0

    private val hideHudRunnable = Runnable { setHudVisible(false) }
    private val subTickerRunnable = object : Runnable {
        override fun run() {
            val player = sessionManager.currentPlayer ?: return
            val cues = sessionManager.externalSubCues.value
            val pos = player.currentPosition
            val active = if (cues.isEmpty()) null else com.pranavplayer.app.feature.player.SubtitleCueLookup.activeCueText(cues, pos)
            extSubTextView?.apply {
                text = active.orEmpty()
                visibility = if (isMinimizedToEdge || active.isNullOrBlank()) View.GONE else View.VISIBLE
            }
            if (player.isPlaying && cues.isNotEmpty()) {
                handler.postDelayed(this, 50L)
            }
        }
    }

    private fun kickSubtitleTicker() {
        handler.removeCallbacks(subTickerRunnable)
        val player = sessionManager.currentPlayer ?: return
        if (player.isPlaying && sessionManager.externalSubCues.value.isNotEmpty()) {
            handler.post(subTickerRunnable)
        }
    }

    private fun refreshForegroundNotification() {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildForegroundNotification())
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playPauseBtn?.setImageResource(
                if (isPlaying) R.drawable.ic_popup_pause else R.drawable.ic_popup_play
            )
            if (isPlaying) {
                kickSubtitleTicker()
            } else {
                handler.removeCallbacks(subTickerRunnable)
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                aspectRatio = (videoSize.width.toFloat() / videoSize.height.toFloat()).coerceIn(0.6f, 2.5f)
                layoutParams?.let { lp ->
                    if (!isMinimizedToEdge) {
                        lp.height = (lp.width / aspectRatio).roundToInt().coerceAtLeast(dp(110))
                        rootContainer?.let { runCatching { windowManager.updateViewLayout(it, lp) } }
                    }
                }
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            subtitleView?.setCues(if (isMinimizedToEdge) emptyList() else cueGroup.cues)
            subtitleView?.visibility = if (isMinimizedToEdge) View.GONE else View.VISIBLE
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android 12–16 rule: ALWAYS enter foreground immediately after startForegroundService() to avoid ForegroundServiceDidNotStartInTimeException
        runCatching {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildForegroundNotification(), fgType)
        }

        when (intent?.action) {
            ACTION_CLOSE -> {
                sessionManager.forceReleaseAll()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EXPAND_TO_FULLSCREEN -> {
                expandBackToFullscreen()
                return START_NOT_STICKY
            }
        }

        val player = sessionManager.currentPlayer
        if (player == null || !Settings.canDrawOverlays(this)) {
            sessionManager.setPopupActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        sessionManager.setPopupActive(true)
        if (rootContainer == null) {
            attachFloatingWindow(player)
        }
        return START_NOT_STICKY
    }

    private fun attachFloatingWindow(player: Player) {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val vs = player.videoSize
        if (vs.width > 0 && vs.height > 0) {
            aspectRatio = (vs.width.toFloat() / vs.height.toFloat()).coerceIn(0.45f, 2.5f)
        }
        val dm = resources.displayMetrics
        val cachedWidthDp = getSharedPreferences(POPUP_CACHE_PREFS, MODE_PRIVATE)
            .getInt(KEY_POPUP_WIDTH_DP, 260)
            .coerceIn(180, 380)
        val defaultW = if (aspectRatio < 0.9f) dp((cachedWidthDp * 0.72f).roundToInt().coerceAtLeast(160)) else dp(cachedWidthDp)
        val initWidth = defaultW.coerceAtMost((dm.widthPixels * 0.85f).roundToInt())
        savedWidthPx = initWidth
        val initHeight = (initWidth / aspectRatio).roundToInt().coerceIn(dp(110), (dm.heightPixels * 0.65f).roundToInt())

        val params = WindowManager.LayoutParams(
            initWidth,
            initHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - initWidth) / 2
            y = dp(96)
        }
        layoutParams = params

        val root = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.argb(120, 255, 181, 71))
            }
            clipToOutline = true
            elevation = dp(10).toFloat()
        }
        rootContainer = root

        // 1. Video SurfaceView bound directly to live ExoPlayer (zero reload!)
        val sv = SurfaceView(this)
        surfaceView = sv
        sv.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                player.setVideoSurfaceView(sv)
            }
            override fun surfaceChanged(holder: SurfaceHolder, f: Int, w: Int, h: Int) = Unit
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                player.clearVideoSurfaceView(sv)
            }
        })
        root.addView(sv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // 2. Embedded SubtitleView proportionally scaled for pop-up
        val subView = SubtitleView(this).apply {
            setFractionalTextSize(0.075f)
            setBottomPaddingFraction(0.06f)
        }
        subtitleView = subView
        root.addView(subView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // 3. External Rust Subtitle Overlay inside pop-up
        val extSub = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(3), dp(8), dp(3))
            setBackgroundColor(Color.argb(145, 0, 0, 0))
            visibility = View.GONE
        }
        extSubTextView = extSub
        root.addView(
            extSub,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(8)
            },
        )

        // 4. MX Player Translucent Controls HUD (auto-fades in 3s)
        val hud = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(120, 0, 0, 0))
        }
        hudOverlay = hud

        // Top row: Mute | Minimize to Edge Pill | Expand Fullscreen | Close
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        topBar.addView(makeIconButton(R.drawable.ic_popup_volume_on, "Mute") {
            isMuted = !isMuted
            player.volume = if (isMuted) 0f else 1f
            muteBtn?.setImageResource(if (isMuted) R.drawable.ic_popup_volume_off else R.drawable.ic_popup_volume_on)
            muteBtn?.setColorFilter(if (isMuted) Color.rgb(255, 181, 71) else Color.rgb(242, 244, 248))
            scheduleHudHide()
        }.also {
            muteBtn = it
        })
        topBar.addView(makeIconButton(R.drawable.ic_popup_minimize, "Minimize to Edge") {
            minimizeToSideEdge()
        })
        topBar.addView(makeIconButton(R.drawable.ic_popup_fullscreen, "Expand Fullscreen") {
            expandBackToFullscreen()
        })
        topBar.addView(makeIconButton(R.drawable.ic_popup_close, "Close Pop-Up") {
            sessionManager.forceReleaseAll()
            stopSelf()
        })
        hud.addView(topBar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        // Center row: Prev | -10s | Play/Pause | +10s | Next
        val centerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        centerRow.addView(makeIconButton(R.drawable.ic_popup_prev, "Previous") {
            if (sessionManager.switchSiblingInPopup(-1)) {
                refreshForegroundNotification()
                kickSubtitleTicker()
            }
            scheduleHudHide()
        })
        centerRow.addView(makeIconButton(R.drawable.ic_popup_rew10, "-10s") {
            player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
            scheduleHudHide()
        })
        val ppBtn = makeIconButton(
            if (player.isPlaying) R.drawable.ic_popup_pause else R.drawable.ic_popup_play,
            "Play/Pause",
            tint = Color.rgb(255, 181, 71),
        ) {
            if (player.isPlaying) player.pause() else player.play()
            scheduleHudHide()
        }
        playPauseBtn = ppBtn
        centerRow.addView(ppBtn)
        centerRow.addView(makeIconButton(R.drawable.ic_popup_ff10, "+10s") {
            val safeDur = com.pranavplayer.app.feature.player.PlayerSeekMath.resolveSafeDuration(
                player.duration,
                sessionManager.activeMeta.value?.fallbackDurationMs ?: 0L,
            )
            val rawTarget = player.currentPosition.coerceAtLeast(0L) + 10_000L
            player.seekTo(if (safeDur > 0L) rawTarget.coerceAtMost(safeDur) else rawTarget)
            scheduleHudHide()
        })
        centerRow.addView(makeIconButton(R.drawable.ic_popup_next, "Next") {
            if (sessionManager.switchSiblingInPopup(1)) {
                refreshForegroundNotification()
                kickSubtitleTicker()
            }
            scheduleHudHide()
        })
        hud.addView(centerRow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        // Bottom-right corner resize handle (Cinema Amber accent)
        val resizeHandle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.argb(215, 255, 181, 71))
                cornerRadius = dp(6).toFloat()
            }
        }
        var resizeStartX = 0f
        var resizeStartW = 0
        resizeHandle.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    resizeStartX = ev.rawX
                    resizeStartW = params.width
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = (ev.rawX - resizeStartX).roundToInt()
                    resizeWindow(resizeStartW + delta)
                    true
                }
                else -> false
            }
        }
        hud.addView(
            resizeHandle,
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = dp(4)
                bottomMargin = dp(4)
            },
        )
        root.addView(hud, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // 5. Minimized Side-Edge Pill (tucks video to screen edge while audio plays — quiet Cinema surface + Amber rim)
        val pill = TextView(this).apply {
            text = "▶"
            setTextColor(Color.rgb(255, 181, 71))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.argb(238, 20, 26, 36))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.rgb(255, 181, 71))
            }
            visibility = View.GONE
            setOnClickListener { restoreFromSideEdge() }
        }
        edgePillView = pill
        root.addView(pill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // 6. Drag + Edge Snap + Pinch-to-Resize Touch Handler
        val scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!isMinimizedToEdge) {
                    resizeWindow((params.width * detector.scaleFactor).roundToInt())
                }
                return true
            }
        })

        var startRawX = 0f
        var startRawY = 0f
        var initX = 0
        var initY = 0
        var isDragging = false

        root.setOnTouchListener { _, ev ->
            scaleDetector.onTouchEvent(ev)
            if (scaleDetector.isInProgress) return@setOnTouchListener true
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = ev.rawX
                    startRawY = ev.rawY
                    initX = params.x
                    initY = params.y
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - startRawX).roundToInt()
                    val dy = (ev.rawY - startRawY).roundToInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) isDragging = true
                    if (isDragging) {
                        val metrics = resources.displayMetrics
                        params.x = (initX + dx).coerceIn(dp(6), (metrics.widthPixels - params.width - dp(6)).coerceAtLeast(dp(6)))
                        params.y = (initY + dy).coerceIn(dp(32), (metrics.heightPixels - params.height - dp(48)).coerceAtLeast(dp(32)))
                        runCatching { windowManager.updateViewLayout(root, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        if (isMinimizedToEdge) restoreFromSideEdge()
                        else setHudVisible(!isHudVisible)
                    } else {
                        snapToNearestEdge()
                    }
                    true
                }
                else -> false
            }
        }

        player.addListener(playerListener)
        val added = runCatching { windowManager.addView(root, params) }.isSuccess
        if (!added) {
            player.removeListener(playerListener)
            rootContainer = null
            surfaceView = null
            sessionManager.setPopupActive(false)
            stopSelf()
            return
        }
        scheduleHudHide()
        kickSubtitleTicker()
        // Refresh popup width asynchronously off the main thread and update cached value
        serviceScope.launch {
            val latestDp = withContext(Dispatchers.IO) {
                runCatching { preferencesRepository.preferencesFlow.first().popupWidthDp }.getOrNull()
            }?.coerceIn(180, 380) ?: return@launch
            getSharedPreferences(POPUP_CACHE_PREFS, MODE_PRIVATE)
                .edit()
                .putInt(KEY_POPUP_WIDTH_DP, latestDp)
                .apply()
            if (latestDp != cachedWidthDp && !isMinimizedToEdge) {
                val targetW = if (aspectRatio < 0.9f) dp((latestDp * 0.72f).roundToInt().coerceAtLeast(160)) else dp(latestDp)
                resizeWindow(targetW.coerceAtMost((dm.widthPixels * 0.85f).roundToInt()))
            }
        }
    }

    private fun resizeWindow(targetWidthPx: Int) {
        val lp = layoutParams ?: return
        val root = rootContainer ?: return
        val dm = resources.displayMetrics
        val minW = dp(170)
        val maxW = (dm.widthPixels * 0.94f).roundToInt()
        val w = targetWidthPx.coerceIn(minW, maxW)
        val h = (w / aspectRatio).roundToInt().coerceAtLeast(dp(100))
        savedWidthPx = w
        lp.width = w
        lp.height = h
        lp.x = lp.x.coerceIn(dp(6), (dm.widthPixels - w - dp(6)).coerceAtLeast(dp(6)))
        lp.y = lp.y.coerceIn(dp(32), (dm.heightPixels - h - dp(48)).coerceAtLeast(dp(32)))
        runCatching { windowManager.updateViewLayout(root, lp) }
    }

    private fun snapToNearestEdge() {
        val lp = layoutParams ?: return
        val root = rootContainer ?: return
        val dm = resources.displayMetrics
        val margin = dp(10)
        val centerX = lp.x + lp.width / 2
        if (lp.x < dp(24)) lp.x = margin
        else if (dm.widthPixels - (lp.x + lp.width) < dp(24)) lp.x = (dm.widthPixels - lp.width - margin).coerceAtLeast(margin)
        else if (isMinimizedToEdge) {
            lp.x = if (centerX < dm.widthPixels / 2) margin else dm.widthPixels - lp.width - margin
        }
        runCatching { windowManager.updateViewLayout(root, lp) }
    }

    private fun minimizeToSideEdge() {
        val lp = layoutParams ?: return
        val root = rootContainer ?: return
        val dm = resources.displayMetrics
        isMinimizedToEdge = true
        savedWidthPx = lp.width
        surfaceView?.visibility = View.GONE
        hudOverlay?.visibility = View.GONE
        subtitleView?.visibility = View.GONE
        extSubTextView?.visibility = View.GONE
        edgePillView?.visibility = View.VISIBLE
        lp.width = dp(44)
        lp.height = dp(64)
        lp.x = if (lp.x + savedWidthPx / 2 < dm.widthPixels / 2) dp(4) else dm.widthPixels - dp(48)
        runCatching { windowManager.updateViewLayout(root, lp) }
    }

    private fun restoreFromSideEdge() {
        val lp = layoutParams ?: return
        val root = rootContainer ?: return
        isMinimizedToEdge = false
        edgePillView?.visibility = View.GONE
        surfaceView?.visibility = View.VISIBLE
        subtitleView?.visibility = View.VISIBLE
        lp.width = savedWidthPx.coerceAtLeast(dp(240))
        lp.height = (lp.width / aspectRatio).roundToInt()
        val dm = resources.displayMetrics
        lp.x = lp.x.coerceIn(dp(10), (dm.widthPixels - lp.width - dp(10)).coerceAtLeast(dp(10)))
        runCatching { windowManager.updateViewLayout(root, lp) }
        setHudVisible(true)
    }

    private fun expandBackToFullscreen() {
        if (isMuted) { sessionManager.currentPlayer?.volume = 1f; isMuted = false }
        val meta = sessionManager.activeMeta.value
        sessionManager.setPopupActive(false)
        // Detach popup surface cleanly BEFORE launching fullscreen so SurfaceView rebinds without BufferQueue error
        surfaceView?.let { sessionManager.currentPlayer?.clearVideoSurfaceView(it) }
        if (meta != null) {
            val intent = Intent(this, MainActivity::class.java).apply {
                action = ACTION_RESUME_FROM_POPUP
                putExtra(EXTRA_URI, meta.mediaUri)
                putExtra(EXTRA_TITLE, meta.mediaTitle)
                putExtra(EXTRA_RAW, meta.rawFileName)
                putExtra(EXTRA_KEY, meta.mediaKey)
                putExtra(EXTRA_PATH, meta.absolutePath.orEmpty())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
        }
        stopSelf()
    }

    private fun setHudVisible(visible: Boolean) {
        isHudVisible = visible
        hudOverlay?.visibility = if (visible && !isMinimizedToEdge) View.VISIBLE else View.GONE
        if (visible) scheduleHudHide() else handler.removeCallbacks(hideHudRunnable)
    }

    private fun scheduleHudHide() {
        handler.removeCallbacks(hideHudRunnable)
        handler.postDelayed(hideHudRunnable, 3_000L)
    }

    private fun makeIconButton(
        resId: Int,
        desc: String,
        tint: Int = Color.rgb(242, 244, 248),
        onClick: () -> Unit,
    ): ImageButton =
        ImageButton(this).apply {
            setImageResource(resId)
            contentDescription = desc
            setColorFilter(tint)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener { onClick() }
        }

    private fun buildForegroundNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(POPUP_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(POPUP_CHANNEL_ID, "Pop-Up Video Player", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        val expandPi = PendingIntent.getService(
            this,
            1,
            Intent(this, PopupVideoService::class.java).setAction(ACTION_EXPAND_TO_FULLSCREEN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val closePi = PendingIntent.getService(
            this,
            2,
            Intent(this, PopupVideoService::class.java).setAction(ACTION_CLOSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = sessionManager.activeMeta.value?.mediaTitle ?: "Pop-Up Video"
        val builder = NotificationCompat.Builder(this, POPUP_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_popup_play)
            .setContentTitle(title)
            .setContentText("Floating video player active")
            .setOngoing(true)
            .addAction(R.drawable.ic_popup_fullscreen, "Fullscreen", expandPi)
            .addAction(R.drawable.ic_popup_close, "Close", closePi)
        sessionManager.videoMediaSession?.let { session ->
            builder.setStyle(MediaStyleNotificationHelper.MediaStyle(session))
        }
        return builder.build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        handler.removeCallbacksAndMessages(null)
        sessionManager.currentPlayer?.removeListener(playerListener)
        surfaceView?.let { sessionManager.currentPlayer?.clearVideoSurfaceView(it) }
        rootContainer?.let { runCatching { windowManager.removeView(it) } }
        rootContainer = null
        surfaceView = null
        sessionManager.setPopupActive(false)
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    companion object {
        const val POPUP_CACHE_PREFS = "pranav_popup_cache_prefs"
        const val KEY_POPUP_WIDTH_DP = "popup_width_dp"
        private const val POPUP_CHANNEL_ID = "pranav_popup_video_channel"
        private const val NOTIFICATION_ID = 4205
        const val ACTION_START = "com.pranavplayer.action.POPUP_START"
        const val ACTION_CLOSE = "com.pranavplayer.action.POPUP_CLOSE"
        const val ACTION_EXPAND_TO_FULLSCREEN = "com.pranavplayer.action.POPUP_EXPAND"
        const val ACTION_RESUME_FROM_POPUP = "com.pranavplayer.action.RESUME_FROM_POPUP"
        const val EXTRA_URI = "extra_uri"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_RAW = "extra_raw"
        const val EXTRA_KEY = "extra_key"
        const val EXTRA_PATH = "extra_path"
    }
}
