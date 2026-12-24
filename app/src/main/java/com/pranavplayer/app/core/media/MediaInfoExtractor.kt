package com.pranavplayer.app.core.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.pranavplayer.core.nativebridge.RustMediaUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.anilbeesetti.nextlib.mediainfo.MediaInfoBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaInfoExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun extract(video: VideoItem): DetailedMediaInfo = withContext(Dispatchers.IO) {
        val hash = computeOpenSubtitlesHash(video.uri)
        val nextLibResult = runCatching {
            val info = MediaInfoBuilder().from(context, video.uri).build() ?: return@runCatching null
            try {
                val vs = info.videoStream
                val audioTracks = info.audioStreams.map { audio ->
                    val ch = when (audio.channels) {
                        1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "${audio.channels}ch"
                    }
                    val details = buildList {
                        add(ch)
                        if (audio.sampleRate > 0) add("${audio.sampleRate / 1000} kHz")
                        if (audio.bitRate > 0) add(FormatUtils.formatBitrate(audio.bitRate))
                    }.joinToString(" · ")
                    TrackInfo(audio.title, audio.codecName?.uppercase() ?: "AUDIO", audio.language?.uppercase(), details)
                }
                val subtitleTracks = info.subtitleStreams.map { sub ->
                    TrackInfo(sub.title, sub.codecName?.uppercase() ?: "SUB", sub.language?.uppercase(), sub.title ?: "Embedded")
                }
                val hdrLabel = buildList {
                    video.hdrBadge?.let { add(it) }
                    video.bitDepth?.let { add("$it-bit") }
                }.joinToString(" · ").ifBlank { "SDR (8-bit)" }

                DetailedMediaInfo(
                    fileName = video.displayName,
                    filePath = video.absolutePath ?: video.folderPath,
                    fileSizeBytes = video.sizeBytes,
                    containerFormat = info.format?.uppercase() ?: video.mimeType.substringAfter('/').uppercase(),
                    durationMs = if (info.duration > 0L) info.duration else video.durationMs,
                    videoCodec = vs?.codecName?.uppercase() ?: video.videoCodecBadge ?: "Unknown",
                    width = vs?.frameWidth?.takeIf { it > 0 } ?: video.width,
                    height = vs?.frameHeight?.takeIf { it > 0 } ?: video.height,
                    frameRate = vs?.frameRate?.takeIf { it > 0.0 },
                    videoBitrate = vs?.bitRate ?: 0L,
                    colorHdr = hdrLabel,
                    audioTracks = audioTracks,
                    subtitleTracks = subtitleTracks,
                    openSubtitlesHash = hash,
                )
            } finally {
                info.release()
            }
        }.getOrNull()

        nextLibResult ?: extractFallback(video, hash)
    }

    suspend fun extractChapters(uri: Uri): List<ChapterMarker> = withContext(Dispatchers.IO) {
        runCatching {
            val info = MediaInfoBuilder().from(context, uri).build() ?: return@runCatching emptyList()
            try {
                info.chapters.mapIndexed { idx, ch ->
                    ChapterMarker(
                        index = idx,
                        title = ch.title?.takeIf { it.isNotBlank() } ?: "Chapter ${idx + 1}",
                        startMs = ch.start.coerceAtLeast(0L),
                    )
                }
            } finally {
                info.release()
            }
        }.getOrDefault(emptyList())
    }

    private fun extractFallback(video: VideoItem, hash: String?): DetailedMediaInfo {
        var videoCodec = video.videoCodecBadge ?: "Unknown"
        var width = video.width
        var height = video.height
        var frameRate: Double? = null
        var bitrate = 0L
        var colorHdr = video.hdrBadge ?: "SDR"
        val audioTracks = mutableListOf<TrackInfo>()
        val subtitleTracks = mutableListOf<TrackInfo>()

        val extractor = MediaExtractor()
        runCatching {
            extractor.setDataSource(context, video.uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                when {
                    mime.startsWith("video/") -> {
                        videoCodec = mime.substringAfter('/').uppercase()
                        if (fmt.containsKey(MediaFormat.KEY_WIDTH)) width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                        if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                        if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) frameRate = fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toDouble()
                        if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) bitrate = fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && fmt.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                            when (fmt.getInteger(MediaFormat.KEY_COLOR_TRANSFER)) {
                                MediaFormat.COLOR_TRANSFER_ST2084 -> colorHdr = "HDR10 (PQ)"
                                MediaFormat.COLOR_TRANSFER_HLG -> colorHdr = "HLG"
                            }
                        }
                    }
                    mime.startsWith("audio/") -> {
                        val ch = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
                        val sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0
                        val lang = if (fmt.containsKey(MediaFormat.KEY_LANGUAGE)) fmt.getString(MediaFormat.KEY_LANGUAGE)?.uppercase() else null
                        audioTracks.add(TrackInfo(null, mime.substringAfter('/').uppercase(), lang, "${ch}ch${if (sr > 0) " · ${sr / 1000} kHz" else ""}"))
                    }
                    mime.startsWith("text/") || mime.contains("subtitle") -> {
                        val lang = if (fmt.containsKey(MediaFormat.KEY_LANGUAGE)) fmt.getString(MediaFormat.KEY_LANGUAGE)?.uppercase() else null
                        subtitleTracks.add(TrackInfo(null, mime.substringAfter('/').uppercase(), lang, "Embedded"))
                    }
                }
            }
        }
        extractor.release()

        return DetailedMediaInfo(
            fileName = video.displayName,
            filePath = video.absolutePath ?: video.folderPath,
            fileSizeBytes = video.sizeBytes,
            containerFormat = video.displayName.substringAfterLast('.', "VIDEO").uppercase(),
            durationMs = video.durationMs,
            videoCodec = videoCodec,
            width = width,
            height = height,
            frameRate = frameRate,
            videoBitrate = bitrate,
            colorHdr = colorHdr,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            openSubtitlesHash = hash,
        )
    }

    private suspend fun computeOpenSubtitlesHash(uri: Uri): String? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).use { fis -> RustMediaUtils.hashFileInputStream(fis) }
        }
    }.getOrNull()
}
