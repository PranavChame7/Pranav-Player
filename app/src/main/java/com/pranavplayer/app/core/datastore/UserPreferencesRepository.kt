package com.pranavplayer.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pranavplayer.core.nativebridge.AutotuneKey
import com.pranavplayer.core.nativebridge.AutotuneScale
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.EqPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val dataStore: DataStore<Preferences>,
) {
    private val queueCheckpointFile: File
        get() = File(appContext.filesDir, "music_queue_checkpoint.json")
    private val queueLock = Any()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { ex -> if (ex is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw ex }
        .map { p ->
            val overrides = p[K.PER_FOLDER_SORT].orEmpty().takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<Map<String, SortSpec>>(it) }.getOrNull()
            }.orEmpty()
            val seriesLangs = p[K.SERIES_LANG_PREFS].orEmpty().takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<Map<String, SeriesLanguagePref>>(it) }.getOrNull()
            }.orEmpty()
            val subStyle = p[K.SUB_STYLE].orEmpty().takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<SubtitleAppearance>(it) }.getOrNull()
            } ?: SubtitleAppearance()
            val eqBands = p[K.EQ_BANDS].orEmpty().takeIf { it.isNotBlank() }?.let { raw ->
                raw.split(',').mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 10 }
            } ?: EqPreset.FLAT.bandsDb
            val subFolders = p[K.SUBTITLE_FOLDER_URIS].orEmpty().takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            }.orEmpty()
            val lyricFolders = p[K.LYRICS_FOLDER_URIS].orEmpty().takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            }.orEmpty()
            val externalFolders = p[K.EXTERNAL_STORAGE_URIS].orEmpty().takeIf { it.isNotBlank() }?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            }.orEmpty()

            UserPreferences(
                themeMode = enumOr(p[K.THEME], ThemeMode.DEEP_OBSIDIAN),
                dynamicColor = p[K.DYNAMIC_COLOR] ?: false,
                accentPreset = enumOr(p[K.ACCENT_PRESET], AccentPreset.AURORA_EMBER),
                visualEffectsMode = enumOr(p[K.VISUAL_EFFECTS], VisualEffectsMode.BALANCED),
                gyroParallaxEnabled = p[K.GYRO_PARALLAX] ?: false,
                fillAroundCutout = p[K.FILL_CUTOUT] ?: true,
                cleanTitleMode = p[K.CLEAN_TITLE] ?: true,
                onboardingCompleted = p[K.ONBOARDING_DONE] ?: false,
                thumbnailCacheMaxMb = p[K.THUMB_CACHE_MB] ?: 200,
                fftVisualizerMode = enumOr(p[K.FFT_VISUALIZER_MODE], FftVisualizerMode.OFF),
                lastBackupAt = p[K.LAST_BACKUP_AT] ?: 0L,
                monthlyBackupReminder = p[K.MONTHLY_BACKUP_REMINDER] ?: true,
                experimentalFeaturesEnabled = p[K.EXPERIMENTAL_FEATURES] ?: false,
                folderViewMode = enumOr(p[K.FOLDER_VIEW], FolderViewMode.FLAT),
                musicFolderViewMode = enumOr(p[K.MUSIC_FOLDER_VIEW], FolderViewMode.FLAT),
                videoLayoutMode = enumOr(p[K.VIDEO_LAYOUT], VideoLayoutMode.DETAILED_LIST),
                videoSort = SortSpec(enumOr(p[K.VIDEO_SORT_FIELD], VideoSortField.DATE_ADDED), enumOr(p[K.VIDEO_SORT_DIR], SortDirection.DESC)),
                folderSortField = enumOr(p[K.FOLDER_SORT_FIELD], FolderSortField.NAME),
                folderSortDirection = enumOr(p[K.FOLDER_SORT_DIR], SortDirection.ASC),
                activeFilter = enumOr(p[K.FILTER], VideoFilter.ALL),
                perFolderSortOverrides = overrides,
                seriesLanguagePrefs = seriesLangs,
                vaultPinHash = p[K.VAULT_PIN_HASH].orEmpty(),
                vaultPinSalt = p[K.VAULT_PIN_SALT].orEmpty(),
                vaultFailedAttempts = p[K.VAULT_FAILED_ATTEMPTS] ?: 0,
                vaultLockoutUntilMs = p[K.VAULT_LOCKOUT_UNTIL] ?: 0L,
                vaultBiometricEnabled = p[K.VAULT_BIO] ?: true,
                vaultStealthMode = p[K.VAULT_STEALTH] ?: false,
                vaultSecretGesture = enumOr(p[K.VAULT_GESTURE], VaultSecretGesture.LONG_PRESS_HEADER),
                launchOrientationMode = enumOr(p[K.LAUNCH_ORIENTATION], LaunchOrientationMode.SMART_AUTO),
                movieOrientationThresholdMin = p[K.MOVIE_THRESHOLD_MIN] ?: 20,
                resumeBehavior = enumOr(p[K.RESUME_BEHAVIOR], ResumeBehavior.ALWAYS_RESUME),
                smartRewindOnResume = p[K.SMART_REWIND] ?: true,
                exactFrameSeek = p[K.EXACT_FRAME_SEEK] ?: false,
                skipIntroSeconds = p[K.SKIP_INTRO_SEC] ?: 85,
                defaultDecoderMode = enumOr(p[K.DECODER], DecoderMode.AUTO),
                defaultAspectRatio = enumOr(p[K.ASPECT], AspectRatioMode.FIT),
                gestureSensitivity = p[K.GESTURE_SENS] ?: 1.0f,
                gestureBrightnessEnabled = p[K.GESTURE_BRIGHTNESS] ?: true,
                gestureVolumeEnabled = p[K.GESTURE_VOLUME] ?: true,
                gestureSeekEnabled = p[K.GESTURE_SEEK] ?: true,
                gestureDoubleTapEnabled = p[K.GESTURE_DOUBLE_TAP] ?: true,
                gestureHold2xEnabled = p[K.GESTURE_HOLD_2X] ?: true,
                gesturePinchZoomEnabled = p[K.GESTURE_PINCH_ZOOM] ?: true,
                gestureSwipeDownPipEnabled = p[K.GESTURE_SWIPE_DOWN_PIP] ?: true,
                gestureTwoFingerTapPlayPauseEnabled = p[K.GESTURE_TWO_FINGER_TAP_PLAY_PAUSE] ?: true,
                playerGestureGuideShown = p[K.PLAYER_GESTURE_GUIDE_SHOWN] ?: false,
                doubleTapSeekSeconds = p[K.DOUBLE_TAP_SEC] ?: 10,
                longPressSpeed = p[K.LONG_PRESS_SPEED] ?: 2.0f,
                autoEnterPip = p[K.AUTO_PIP] ?: true,
                autoPlayNext = p[K.AUTO_NEXT] ?: true,
                lockHardwareVolumeWhenLocked = p[K.LOCK_HW_VOL] ?: false,
                bluetoothAudioDelayMs = p[K.BT_DELAY_MS] ?: -180L,
                autoApplyBluetoothDelay = p[K.BT_AUTO_DELAY] ?: true,
                subtitleAppearance = subStyle,
                popupWidthDp = p[K.POPUP_WIDTH_DP] ?: 260,
                eqPreset = enumOr(p[K.EQ_PRESET], EqPreset.FLAT),
                eqBandsDb = eqBands,
                bassBoostDb = p[K.BASS_BOOST] ?: 0f,
                nightMode = p[K.NIGHT_MODE] ?: false,
                downmixMode = enumOr(p[K.DOWNMIX], DownmixMode.PASSTHROUGH),
                autotuneStrengthPercent = p[K.AUTOTUNE_STRENGTH] ?: 0,
                autotuneKey = enumOr(p[K.AUTOTUNE_KEY], AutotuneKey.C),
                autotuneScale = enumOr(p[K.AUTOTUNE_SCALE], AutotuneScale.CHROMATIC),
                autotuneRetuneSpeedPercent = p[K.AUTOTUNE_SPEED] ?: 65,
                junkAudioMinDurationSec = p[K.JUNK_AUDIO_SEC] ?: 30,
                musicCrossfadeSeconds = p[K.CROSSFADE_SEC] ?: 0,
                musicAutoplaySimilar = p[K.MUSIC_AUTOPLAY] ?: false,
                replayGainMode = enumOr(p[K.REPLAY_GAIN_MODE], ReplayGainMode.TRACK),
                replayGainPreAmpDb = p[K.REPLAY_GAIN_PREAMP] ?: 0f,
                subtitleFolderUris = subFolders,
                lyricsFolderUris = lyricFolders,
                externalStorageFolderUris = externalFolders,
            )
        }

    /** Stored in a dedicated file outside Settings DataStore so 3-second playback saves NEVER trigger preferencesFlow recomposition. */
    suspend fun saveMusicQueueCheckpoint(checkpoint: MusicQueueCheckpoint) {
        val encoded = json.encodeToString(checkpoint)
        synchronized(queueLock) {
            runCatching {
                val tmp = File(appContext.filesDir, "music_queue_checkpoint.json.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(queueCheckpointFile)) {
                    queueCheckpointFile.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    suspend fun loadMusicQueueCheckpoint(): MusicQueueCheckpoint? {
        val fileRaw = synchronized(queueLock) {
            runCatching { queueCheckpointFile.takeIf { it.exists() }?.readText(Charsets.UTF_8) }.getOrNull()
        }
        if (!fileRaw.isNullOrBlank()) {
            return runCatching { json.decodeFromString<MusicQueueCheckpoint>(fileRaw) }.getOrNull()
        }
        // One-time migration fallback from legacy DataStore key
        val legacyRaw = dataStore.data.catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }.first()[K.MUSIC_QUEUE_CHECKPOINT].orEmpty()
        return if (legacyRaw.isBlank()) null else runCatching { json.decodeFromString<MusicQueueCheckpoint>(legacyRaw) }.getOrNull()
    }

    /** Restores all UI, playback engine, gesture, and DSP preferences to clean v5.3 defaults (preserves Vault PIN & queue). */
    suspend fun resetPlaybackAndUiToDefaults() {
        dataStore.edit { prefs ->
            val pinHash = prefs[K.VAULT_PIN_HASH]
            val pinSalt = prefs[K.VAULT_PIN_SALT]
            val failedAttempts = prefs[K.VAULT_FAILED_ATTEMPTS]
            val lockoutUntil = prefs[K.VAULT_LOCKOUT_UNTIL]
            val onboarded = prefs[K.ONBOARDING_DONE]
            prefs.clear()
            if (!pinHash.isNullOrBlank()) prefs[K.VAULT_PIN_HASH] = pinHash
            if (!pinSalt.isNullOrBlank()) prefs[K.VAULT_PIN_SALT] = pinSalt
            if (failedAttempts != null && failedAttempts > 0) prefs[K.VAULT_FAILED_ATTEMPTS] = failedAttempts
            if (lockoutUntil != null && lockoutUntil > 0L) prefs[K.VAULT_LOCKOUT_UNTIL] = lockoutUntil
            if (onboarded != null) prefs[K.ONBOARDING_DONE] = onboarded
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) { dataStore.edit { it[K.THEME] = mode.name } }
    suspend fun setDynamicColor(enabled: Boolean) { dataStore.edit { it[K.DYNAMIC_COLOR] = enabled } }
    suspend fun setAccentPreset(preset: AccentPreset) { dataStore.edit { it[K.ACCENT_PRESET] = preset.name; it[K.DYNAMIC_COLOR] = preset == AccentPreset.DYNAMIC } }
    suspend fun setVisualEffectsMode(mode: VisualEffectsMode) { dataStore.edit { it[K.VISUAL_EFFECTS] = mode.name } }
    suspend fun setGyroParallaxEnabled(enabled: Boolean) { dataStore.edit { it[K.GYRO_PARALLAX] = enabled } }
    suspend fun setFillAroundCutout(enabled: Boolean) { dataStore.edit { it[K.FILL_CUTOUT] = enabled } }
    suspend fun setCleanTitleMode(enabled: Boolean) { dataStore.edit { it[K.CLEAN_TITLE] = enabled } }
    suspend fun setOnboardingCompleted(done: Boolean) { dataStore.edit { it[K.ONBOARDING_DONE] = done } }
    suspend fun setThumbnailCacheMaxMb(mb: Int) { dataStore.edit { it[K.THUMB_CACHE_MB] = if (mb <= 0) 0 else mb.coerceIn(100, 1024) } }
    suspend fun setFftVisualizerMode(mode: FftVisualizerMode) { dataStore.edit { it[K.FFT_VISUALIZER_MODE] = mode.name } }
    suspend fun setLastBackupAt(epochMs: Long) { dataStore.edit { it[K.LAST_BACKUP_AT] = epochMs } }
    suspend fun setMonthlyBackupReminder(enabled: Boolean) { dataStore.edit { it[K.MONTHLY_BACKUP_REMINDER] = enabled } }
    suspend fun setExperimentalFeaturesEnabled(enabled: Boolean) { dataStore.edit { it[K.EXPERIMENTAL_FEATURES] = enabled } }
    suspend fun setLaunchOrientationMode(mode: LaunchOrientationMode) { dataStore.edit { it[K.LAUNCH_ORIENTATION] = mode.name } }
    suspend fun setMovieOrientationThresholdMin(minutes: Int) { dataStore.edit { it[K.MOVIE_THRESHOLD_MIN] = minutes.coerceIn(10, 60) } }
    suspend fun setResumeBehavior(behavior: ResumeBehavior) { dataStore.edit { it[K.RESUME_BEHAVIOR] = behavior.name } }
    suspend fun setSmartRewindOnResume(enabled: Boolean) { dataStore.edit { it[K.SMART_REWIND] = enabled } }
    suspend fun setExactFrameSeek(enabled: Boolean) { dataStore.edit { it[K.EXACT_FRAME_SEEK] = enabled } }
    suspend fun setSkipIntroSeconds(sec: Int) { dataStore.edit { it[K.SKIP_INTRO_SEC] = sec.coerceIn(15, 180) } }
    suspend fun setPopupWidthDp(widthDp: Int) {
        val clamped = widthDp.coerceIn(180, 380)
        appContext.getSharedPreferences(com.pranavplayer.app.core.media.PopupVideoService.POPUP_CACHE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(com.pranavplayer.app.core.media.PopupVideoService.KEY_POPUP_WIDTH_DP, clamped)
            .apply()
        dataStore.edit { it[K.POPUP_WIDTH_DP] = clamped }
    }
    suspend fun setFolderViewMode(mode: FolderViewMode) { dataStore.edit { it[K.FOLDER_VIEW] = mode.name } }
    suspend fun setMusicFolderViewMode(mode: FolderViewMode) { dataStore.edit { it[K.MUSIC_FOLDER_VIEW] = mode.name } }
    suspend fun setVideoLayoutMode(mode: VideoLayoutMode) { dataStore.edit { it[K.VIDEO_LAYOUT] = mode.name } }
    suspend fun setActiveFilter(filter: VideoFilter) { dataStore.edit { it[K.FILTER] = filter.name } }
    suspend fun setFolderSort(field: FolderSortField, dir: SortDirection) { dataStore.edit { it[K.FOLDER_SORT_FIELD] = field.name; it[K.FOLDER_SORT_DIR] = dir.name } }
    suspend fun setGlobalVideoSort(spec: SortSpec) { dataStore.edit { it[K.VIDEO_SORT_FIELD] = spec.field.name; it[K.VIDEO_SORT_DIR] = spec.direction.name } }

    suspend fun setFolderSortOverride(path: String, spec: SortSpec?) {
        dataStore.edit { prefs ->
            val cur = prefs[K.PER_FOLDER_SORT].orEmpty().takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<Map<String, SortSpec>>(it) }.getOrNull() }?.toMutableMap() ?: mutableMapOf()
            if (spec == null) cur.remove(path) else cur[path] = spec
            prefs[K.PER_FOLDER_SORT] = json.encodeToString(cur)
        }
    }

    suspend fun setSeriesLanguagePref(
        showName: String,
        audioLang: String? = null,
        subtitleLang: String? = null,
        playbackSpeed: Float? = null,
        aspectRatioMode: String? = null,
        introEndMs: Long? = null,
        clearIntroEnd: Boolean = false,
    ) {
        val key = showName.trim().lowercase()
        if (key.isBlank()) return
        dataStore.edit { prefs ->
            val cur = prefs[K.SERIES_LANG_PREFS].orEmpty().takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<Map<String, SeriesLanguagePref>>(it) }.getOrNull() }?.toMutableMap() ?: mutableMapOf()
            val prev = cur[key]
            cur[key] = SeriesLanguagePref(
                audioLang = audioLang ?: prev?.audioLang,
                subtitleLang = subtitleLang ?: prev?.subtitleLang,
                playbackSpeed = playbackSpeed ?: prev?.playbackSpeed,
                aspectRatioMode = aspectRatioMode ?: prev?.aspectRatioMode,
                introEndMs = if (clearIntroEnd) null else (introEndMs ?: prev?.introEndMs),
            )
            prefs[K.SERIES_LANG_PREFS] = json.encodeToString(cur)
        }
    }

    suspend fun setVaultPin(pin: String) {
        val (salt, hash) = withContext(Dispatchers.Default) {
            val s = ByteArray(16).apply { SecureRandom().nextBytes(this) }.joinToString("") { "%02x".format(it) }
            s to pbkdf2Hash(pin, s)
        }
        dataStore.edit {
            it[K.VAULT_PIN_SALT] = salt
            it[K.VAULT_PIN_HASH] = hash
            it[K.VAULT_FAILED_ATTEMPTS] = 0
            it[K.VAULT_LOCKOUT_UNTIL] = 0L
        }
    }

    fun verifyVaultPin(pin: String, prefs: UserPreferences): Boolean {
        if (!prefs.hasVaultPin) return false
        if (System.currentTimeMillis() < prefs.vaultLockoutUntilMs) return false
        return verifyPinHash(pin, prefs.vaultPinSalt, prefs.vaultPinHash)
    }

    suspend fun verifyAndUpgradeVaultPin(pin: String, prefs: UserPreferences): Boolean {
        if (!prefs.hasVaultPin) return false
        val now = System.currentTimeMillis()
        if (now < prefs.vaultLockoutUntilMs) return false
        val matched = withContext(Dispatchers.Default) {
            verifyPinHash(pin, prefs.vaultPinSalt, prefs.vaultPinHash)
        }
        if (matched) {
            if (!prefs.vaultPinHash.startsWith(PBKDF2_PREFIX)) {
                // Transparently upgrade legacy SHA-256 PIN hash to PBKDF2-HMAC-SHA256
                setVaultPin(pin)
            } else if (prefs.vaultFailedAttempts > 0 || prefs.vaultLockoutUntilMs > 0L) {
                dataStore.edit {
                    it[K.VAULT_FAILED_ATTEMPTS] = 0
                    it[K.VAULT_LOCKOUT_UNTIL] = 0L
                }
            }
        } else {
            val nextFails = prefs.vaultFailedAttempts + 1
            val cooldownMs = when {
                nextFails >= 6 -> 60_000L
                nextFails == 5 -> 30_000L
                nextFails == 4 -> 15_000L
                nextFails == 3 -> 5_000L
                else -> 0L
            }
            dataStore.edit {
                it[K.VAULT_FAILED_ATTEMPTS] = nextFails
                it[K.VAULT_LOCKOUT_UNTIL] = if (cooldownMs > 0L) now + cooldownMs else 0L
            }
        }
        return matched
    }

    suspend fun setVaultBiometric(enabled: Boolean) { dataStore.edit { it[K.VAULT_BIO] = enabled } }
    suspend fun setVaultStealthMode(enabled: Boolean) { dataStore.edit { it[K.VAULT_STEALTH] = enabled } }
    suspend fun setVaultSecretGesture(g: VaultSecretGesture) { dataStore.edit { it[K.VAULT_GESTURE] = g.name } }
    suspend fun setDefaultDecoder(mode: DecoderMode) { dataStore.edit { it[K.DECODER] = mode.name } }
    suspend fun setDefaultAspectRatio(mode: AspectRatioMode) { dataStore.edit { it[K.ASPECT] = mode.name } }
    suspend fun setGestureSensitivity(v: Float) { dataStore.edit { it[K.GESTURE_SENS] = v.coerceIn(0.5f, 2.0f) } }
    suspend fun setGestureBrightnessEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_BRIGHTNESS] = enabled } }
    suspend fun setGestureVolumeEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_VOLUME] = enabled } }
    suspend fun setGestureSeekEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_SEEK] = enabled } }
    suspend fun setGestureDoubleTapEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_DOUBLE_TAP] = enabled } }
    suspend fun setGestureHold2xEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_HOLD_2X] = enabled } }
    suspend fun setGesturePinchZoomEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_PINCH_ZOOM] = enabled } }
    suspend fun setGestureSwipeDownPipEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_SWIPE_DOWN_PIP] = enabled } }
    suspend fun setGestureTwoFingerTapPlayPauseEnabled(enabled: Boolean) { dataStore.edit { it[K.GESTURE_TWO_FINGER_TAP_PLAY_PAUSE] = enabled } }
    suspend fun setPlayerGestureGuideShown(shown: Boolean) { dataStore.edit { it[K.PLAYER_GESTURE_GUIDE_SHOWN] = shown } }
    suspend fun setDoubleTapSeekSeconds(sec: Int) { dataStore.edit { it[K.DOUBLE_TAP_SEC] = sec } }
    suspend fun setLongPressSpeed(speed: Float) { dataStore.edit { it[K.LONG_PRESS_SPEED] = speed } }
    suspend fun setAutoEnterPip(enabled: Boolean) { dataStore.edit { it[K.AUTO_PIP] = enabled } }
    suspend fun setAutoPlayNext(enabled: Boolean) { dataStore.edit { it[K.AUTO_NEXT] = enabled } }
    suspend fun setBluetoothDelayMs(ms: Long) { dataStore.edit { it[K.BT_DELAY_MS] = ms.coerceIn(-5_000L, 5_000L) } }
    suspend fun setAutoApplyBluetoothDelay(enabled: Boolean) { dataStore.edit { it[K.BT_AUTO_DELAY] = enabled } }
    suspend fun setSubtitleAppearance(style: SubtitleAppearance) { dataStore.edit { it[K.SUB_STYLE] = json.encodeToString(style) } }

    suspend fun setDsp(preset: EqPreset, bands: List<Float>, bassDb: Float, night: Boolean, downmix: DownmixMode) {
        dataStore.edit {
            it[K.EQ_PRESET] = preset.name; it[K.EQ_BANDS] = bands.joinToString(",")
            it[K.BASS_BOOST] = bassDb.coerceIn(0f, 12f); it[K.NIGHT_MODE] = night; it[K.DOWNMIX] = downmix.name
        }
    }

    suspend fun setAutotune(strengthPercent: Int, key: AutotuneKey, scale: AutotuneScale, retuneSpeedPercent: Int) {
        dataStore.edit {
            it[K.AUTOTUNE_STRENGTH] = strengthPercent.coerceIn(0, 100)
            it[K.AUTOTUNE_KEY] = key.name
            it[K.AUTOTUNE_SCALE] = scale.name
            it[K.AUTOTUNE_SPEED] = retuneSpeedPercent.coerceIn(0, 100)
        }
    }

    suspend fun setJunkAudioMinDurationSec(sec: Int) { dataStore.edit { it[K.JUNK_AUDIO_SEC] = sec.coerceIn(0, 180) } }
    suspend fun setMusicCrossfadeSeconds(sec: Int) { dataStore.edit { it[K.CROSSFADE_SEC] = sec.coerceIn(0, 12) } }
    suspend fun setMusicAutoplaySimilar(enabled: Boolean) { dataStore.edit { it[K.MUSIC_AUTOPLAY] = enabled } }
    suspend fun setReplayGainMode(mode: ReplayGainMode) { dataStore.edit { it[K.REPLAY_GAIN_MODE] = mode.name } }
    suspend fun setReplayGainPreAmpDb(db: Float) { dataStore.edit { it[K.REPLAY_GAIN_PREAMP] = db.coerceIn(-12f, 12f) } }

    suspend fun addExternalStorageFolderUri(uri: String) {
        dataStore.edit { prefs ->
            val cur = prefs[K.EXTERNAL_STORAGE_URIS].orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
                .orEmpty()
            if (uri !in cur) prefs[K.EXTERNAL_STORAGE_URIS] = json.encodeToString(cur + uri)
        }
    }

    suspend fun removeExternalStorageFolderUri(uri: String) {
        dataStore.edit { prefs ->
            val cur = prefs[K.EXTERNAL_STORAGE_URIS].orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
                .orEmpty()
            prefs[K.EXTERNAL_STORAGE_URIS] = json.encodeToString(cur.filterNot { it == uri })
        }
    }

    suspend fun addSubtitleFolderUri(uri: String) {
        dataStore.edit { prefs ->
            val cur = prefs[K.SUBTITLE_FOLDER_URIS].orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
                .orEmpty()
            if (uri !in cur) prefs[K.SUBTITLE_FOLDER_URIS] = json.encodeToString(cur + uri)
        }
    }

    suspend fun removeSubtitleFolderUri(uri: String) {
        dataStore.edit { prefs ->
            val cur = prefs[K.SUBTITLE_FOLDER_URIS].orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
                .orEmpty()
            prefs[K.SUBTITLE_FOLDER_URIS] = json.encodeToString(cur.filterNot { it == uri })
        }
    }

    suspend fun addLyricsFolderUri(uri: String) {
        dataStore.edit { prefs ->
            val cur = prefs[K.LYRICS_FOLDER_URIS].orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
                .orEmpty()
            if (uri !in cur) prefs[K.LYRICS_FOLDER_URIS] = json.encodeToString(cur + uri)
        }
    }

    suspend fun removeLyricsFolderUri(uri: String) {
        dataStore.edit { prefs ->
            val cur = prefs[K.LYRICS_FOLDER_URIS].orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
                .orEmpty()
            prefs[K.LYRICS_FOLDER_URIS] = json.encodeToString(cur.filterNot { it == uri })
        }
    }

    companion object {
        const val PBKDF2_ITERATIONS = 120_000
        const val PBKDF2_PREFIX = "pbkdf2\$$PBKDF2_ITERATIONS\$"

        fun pbkdf2Hash(pin: String, salt: String, iterations: Int = PBKDF2_ITERATIONS): String {
            val spec = PBEKeySpec(pin.toCharArray(), salt.toByteArray(Charsets.UTF_8), iterations, 256)
            val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            spec.clearPassword()
            return "pbkdf2\$$iterations\$" + derived.joinToString("") { "%02x".format(it) }
        }

        fun legacySha256(input: String): String =
            MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

        fun verifyPinHash(pin: String, salt: String, storedHash: String): Boolean {
            if (storedHash.startsWith("pbkdf2\$")) {
                val parts = storedHash.split('$')
                val iters = parts.getOrNull(1)?.toIntOrNull() ?: PBKDF2_ITERATIONS
                val candidate = pbkdf2Hash(pin, salt, iters)
                return MessageDigest.isEqual(candidate.toByteArray(Charsets.UTF_8), storedHash.toByteArray(Charsets.UTF_8))
            }
            val legacy = legacySha256("$salt:$pin")
            return MessageDigest.isEqual(legacy.toByteArray(Charsets.UTF_8), storedHash.toByteArray(Charsets.UTF_8))
        }
    }

    private fun sha256(input: String): String = MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
    private inline fun <reified T : Enum<T>> enumOr(raw: String?, fallback: T): T = raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback

    private object K {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val VISUAL_EFFECTS = stringPreferencesKey("visual_effects_mode")
        val GYRO_PARALLAX = booleanPreferencesKey("gyro_parallax")
        val FILL_CUTOUT = booleanPreferencesKey("fill_cutout")
        val CLEAN_TITLE = booleanPreferencesKey("clean_title_mode")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val THUMB_CACHE_MB = intPreferencesKey("thumb_cache_mb")
        val FFT_VISUALIZER_MODE = stringPreferencesKey("fft_visualizer_mode")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val MONTHLY_BACKUP_REMINDER = booleanPreferencesKey("monthly_backup_reminder")
        val EXPERIMENTAL_FEATURES = booleanPreferencesKey("experimental_features_enabled")
        val FOLDER_VIEW = stringPreferencesKey("folder_view_mode")
        val MUSIC_FOLDER_VIEW = stringPreferencesKey("music_folder_view_mode")
        val VIDEO_LAYOUT = stringPreferencesKey("video_layout_mode")
        val VIDEO_SORT_FIELD = stringPreferencesKey("video_sort_field")
        val VIDEO_SORT_DIR = stringPreferencesKey("video_sort_dir")
        val FOLDER_SORT_FIELD = stringPreferencesKey("folder_sort_field")
        val FOLDER_SORT_DIR = stringPreferencesKey("folder_sort_dir")
        val FILTER = stringPreferencesKey("active_filter")
        val PER_FOLDER_SORT = stringPreferencesKey("per_folder_sort_json")
        val SERIES_LANG_PREFS = stringPreferencesKey("series_lang_prefs_json")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val VAULT_FAILED_ATTEMPTS = intPreferencesKey("vault_failed_attempts")
        val VAULT_LOCKOUT_UNTIL = longPreferencesKey("vault_lockout_until_ms")
        val VAULT_BIO = booleanPreferencesKey("vault_bio")
        val VAULT_STEALTH = booleanPreferencesKey("vault_stealth")
        val VAULT_GESTURE = stringPreferencesKey("vault_gesture")
        val LAUNCH_ORIENTATION = stringPreferencesKey("launch_orientation_mode")
        val MOVIE_THRESHOLD_MIN = intPreferencesKey("movie_orientation_threshold_min")
        val RESUME_BEHAVIOR = stringPreferencesKey("resume_behavior")
        val SMART_REWIND = booleanPreferencesKey("smart_rewind_2s")
        val EXACT_FRAME_SEEK = booleanPreferencesKey("exact_frame_seek")
        val SKIP_INTRO_SEC = intPreferencesKey("skip_intro_sec")
        val DECODER = stringPreferencesKey("decoder_mode")
        val ASPECT = stringPreferencesKey("aspect_ratio")
        val GESTURE_SENS = floatPreferencesKey("gesture_sens")
        val GESTURE_BRIGHTNESS = booleanPreferencesKey("gesture_brightness_enabled")
        val GESTURE_VOLUME = booleanPreferencesKey("gesture_volume_enabled")
        val GESTURE_SEEK = booleanPreferencesKey("gesture_seek_enabled")
        val GESTURE_DOUBLE_TAP = booleanPreferencesKey("gesture_double_tap_enabled")
        val GESTURE_HOLD_2X = booleanPreferencesKey("gesture_hold_2x_enabled")
        val GESTURE_PINCH_ZOOM = booleanPreferencesKey("gesture_pinch_zoom_enabled")
        val GESTURE_SWIPE_DOWN_PIP = booleanPreferencesKey("gesture_swipe_down_pip_enabled")
        val GESTURE_TWO_FINGER_TAP_PLAY_PAUSE = booleanPreferencesKey("gesture_two_finger_tap_play_pause_enabled")
        val PLAYER_GESTURE_GUIDE_SHOWN = booleanPreferencesKey("player_gesture_guide_shown")
        val DOUBLE_TAP_SEC = intPreferencesKey("double_tap_sec")
        val LONG_PRESS_SPEED = floatPreferencesKey("long_press_speed")
        val AUTO_PIP = booleanPreferencesKey("auto_pip")
        val AUTO_NEXT = booleanPreferencesKey("auto_next")
        val LOCK_HW_VOL = booleanPreferencesKey("lock_hw_vol")
        val BT_DELAY_MS = longPreferencesKey("bt_delay_ms")
        val BT_AUTO_DELAY = booleanPreferencesKey("bt_auto_delay")
        val SUB_STYLE = stringPreferencesKey("subtitle_style")
        val POPUP_WIDTH_DP = intPreferencesKey("popup_width_dp")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BASS_BOOST = floatPreferencesKey("bass_boost")
        val NIGHT_MODE = booleanPreferencesKey("night_mode")
        val DOWNMIX = stringPreferencesKey("downmix_mode")
        val AUTOTUNE_STRENGTH = intPreferencesKey("autotune_strength_pct")
        val AUTOTUNE_KEY = stringPreferencesKey("autotune_key")
        val AUTOTUNE_SCALE = stringPreferencesKey("autotune_scale")
        val AUTOTUNE_SPEED = intPreferencesKey("autotune_retune_speed_pct")
        val JUNK_AUDIO_SEC = intPreferencesKey("junk_audio_sec")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val MUSIC_AUTOPLAY = booleanPreferencesKey("music_autoplay")
        val MUSIC_QUEUE_CHECKPOINT = stringPreferencesKey("music_queue_checkpoint_json")
        val REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
        val REPLAY_GAIN_PREAMP = floatPreferencesKey("replay_gain_preamp_db")
        val SUBTITLE_FOLDER_URIS = stringPreferencesKey("subtitle_folder_uris_json")
        val LYRICS_FOLDER_URIS = stringPreferencesKey("lyrics_folder_uris_json")
        val EXTERNAL_STORAGE_URIS = stringPreferencesKey("external_storage_uris_json")
    }
}
