package com.pranavplayer.app.feature.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Rational
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Rect
import com.pranavplayer.app.R
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import java.util.Locale

internal const val PIP_ACTION_REW10 = "com.pranavplayer.pip.REW10"
internal const val PIP_ACTION_TOGGLE_PLAY = "com.pranavplayer.pip.TOGGLE_PLAY"
internal const val PIP_ACTION_FF10 = "com.pranavplayer.pip.FF10"
internal const val PIP_ACTION_NEXT = "com.pranavplayer.pip.NEXT"

internal fun humanLanguageName(code: String?): String {
    if (code.isNullOrBlank() || code.equals("und", ignoreCase = true)) return "Original"
    val locale = Locale.forLanguageTag(code)
    return locale.getDisplayLanguage(Locale.ENGLISH).replaceFirstChar { it.uppercase() }.ifBlank { code.uppercase() }
}

@Composable
internal fun SubtitleTextPill(text: String, appearance: SubtitleAppearance, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = appearance.backgroundAlpha)) {
        Text(
            text = text,
            style = TextStyle(
                color = Color(appearance.textColorArgb),
                fontSize = appearance.fontSizeSp.sp,
                fontWeight = if (appearance.bold) FontWeight.Bold else FontWeight.Medium,
                fontStyle = if (appearance.italic) FontStyle.Italic else FontStyle.Normal,
                shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 3f),
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

internal fun formatPlaybackSpeed(speed: Float): String =
    "%.2f".format(Locale.US, speed).trimEnd('0').trimEnd('.')

internal fun computePipAspectRatio(width: Int, height: Int): Rational {
    val safeW = width.coerceAtLeast(1)
    val safeH = height.coerceAtLeast(1)
    val r = (safeW.toFloat() / safeH.toFloat()).coerceIn(0.42f, 2.38f)
    return Rational((r * 10_000f).toInt(), 10_000)
}

internal fun readSystemBrightnessFraction(context: Context): Float = runCatching {
    val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    val resId = context.resources.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
    val resMax = if (resId != 0) runCatching { context.resources.getInteger(resId) }.getOrDefault(255) else 255
    BrightnessNormalizer.normalize(raw, resMax)
}.getOrDefault(0.5f)

/**
 * Phase 5 (#1): Android 12+ auto PiP (`setAutoEnterEnabled`) with −10s / Play-Pause / +10s RemoteActions.
 */
internal fun buildPipParams(
    activity: Activity,
    width: Int,
    height: Int,
    isPlaying: Boolean,
    autoEnterEnabled: Boolean = false,
    sourceRectHint: Rect? = null,
): PictureInPictureParams {
    val ratio = computePipAspectRatio(width, height)
    val rewPi = PendingIntent.getBroadcast(
        activity,
        100,
        Intent(PIP_ACTION_REW10).setPackage(activity.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val togglePi = PendingIntent.getBroadcast(
        activity,
        101,
        Intent(PIP_ACTION_TOGGLE_PLAY).setPackage(activity.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val ffPi = PendingIntent.getBroadcast(
        activity,
        102,
        Intent(PIP_ACTION_FF10).setPackage(activity.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val actions = listOf(
        RemoteAction(
            Icon.createWithResource(activity, R.drawable.ic_popup_rew10),
            "-10s",
            "Rewind 10 seconds",
            rewPi,
        ),
        RemoteAction(
            Icon.createWithResource(activity, if (isPlaying) R.drawable.ic_popup_pause else R.drawable.ic_popup_play),
            if (isPlaying) "Pause" else "Play",
            if (isPlaying) "Pause playback" else "Resume playback",
            togglePi,
        ),
        RemoteAction(
            Icon.createWithResource(activity, R.drawable.ic_popup_ff10),
            "+10s",
            "Forward 10 seconds",
            ffPi,
        ),
    )
    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(ratio)
        .setActions(actions)
    if (sourceRectHint != null && !sourceRectHint.isEmpty) {
        builder.setSourceRectHint(sourceRectHint)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnterEnabled)
        builder.setSeamlessResizeEnabled(true)
    }
    return builder.build()
}

internal fun enterPipMode(
    activity: Activity?,
    width: Int,
    height: Int,
    isPlaying: Boolean,
    autoEnterEnabled: Boolean = false,
    sourceRectHint: Rect? = null,
) {
    if (activity == null) return
    runCatching {
        activity.enterPictureInPictureMode(
            buildPipParams(activity, width, height, isPlaying, autoEnterEnabled, sourceRectHint)
        )
    }
}

internal fun updatePipParams(
    activity: Activity?,
    width: Int,
    height: Int,
    isPlaying: Boolean,
    autoEnterEnabled: Boolean = false,
    sourceRectHint: Rect? = null,
) {
    if (activity == null) return
    runCatching {
        activity.setPictureInPictureParams(
            buildPipParams(activity, width, height, isPlaying, autoEnterEnabled, sourceRectHint)
        )
    }
}

internal fun disableAutoPip(activity: Activity?) {
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    runCatching {
        activity.setPictureInPictureParams(
            PictureInPictureParams.Builder()
                .setAutoEnterEnabled(false)
                .build()
        )
    }
}

internal fun saveScreenshotBitmap(context: Context, bitmap: Bitmap, title: String): Boolean = runCatching {
    val safeName = "Pranav_${title.replace(Regex("[^A-Za-z0-9]"), "_").take(24)}_${System.currentTimeMillis()}.png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PranavPlayer")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
}.getOrDefault(false)

internal fun guessVideoMimeType(rawFileName: String): String = when (VideoFormatPolicy.extensionOf(rawFileName)) {
    "mkv" -> "video/x-matroska"
    "mp4", "m4v" -> "video/mp4"
    "webm" -> "video/webm"
    "avi" -> "video/x-msvideo"
    "ts", "m2ts" -> "video/mp2t"
    "vob", "mpg", "mpeg" -> "video/mpeg"
    "flv" -> "video/x-flv"
    "wmv" -> "video/x-ms-wmv"
    "asf" -> "video/x-ms-asf"
    "rmvb", "rm" -> "application/vnd.rn-realmedia-vbr"
    "mov" -> "video/quicktime"
    "3gp" -> "video/3gpp"
    else -> "video/*"
}

internal fun openVideoInExternalApp(
    context: Context,
    mediaUri: String,
    absolutePath: String?,
    rawFileName: String,
): Boolean = runCatching {
    if (mediaUri.startsWith("pranavvault://")) return false
    val parsed = Uri.parse(mediaUri)
    val shareUri = when {
        parsed.scheme == "content" -> parsed
        !absolutePath.isNullOrBlank() && File(absolutePath).exists() ->
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(absolutePath))
        parsed.scheme == "file" && !parsed.path.isNullOrBlank() && File(parsed.path!!).exists() ->
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(parsed.path!!))
        else -> parsed
    }
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(shareUri, guessVideoMimeType(rawFileName))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(viewIntent, "Open in another app").apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    true
}.getOrDefault(false)
