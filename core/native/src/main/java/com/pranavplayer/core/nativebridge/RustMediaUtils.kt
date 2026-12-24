package com.pranavplayer.core.nativebridge

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

object RustMediaUtils {
    private const val HASH_CHUNK_SIZE = 65_536

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun parseSubtitle(
        rawBytes: ByteArray,
        formatHint: String = "",
        shiftMs: Long = 0L,
        srcFps: Double = 0.0,
        dstFps: Double = 0.0,
    ): ParsedSubtitle = withContext(Dispatchers.Default) {
        val raw = RustVideoCore.nativeParseSubtitle(rawBytes, formatHint, shiftMs, srcFps, dstFps)
        json.decodeFromString<ParsedSubtitle>(raw)
    }

    suspend fun convertSubtitleToSrt(
        rawBytes: ByteArray,
        formatHint: String = "",
        shiftMs: Long = 0L,
        srcFps: Double = 0.0,
        dstFps: Double = 0.0,
    ): String = withContext(Dispatchers.Default) {
        RustVideoCore.nativeConvertSubtitleToSrt(rawBytes, formatHint, shiftMs, srcFps, dstFps)
    }

    suspend fun matchLocalSubtitles(
        videoPath: String,
        candidatePaths: List<String>,
    ): List<SubtitleMatch> = withContext(Dispatchers.Default) {
        val raw = RustVideoCore.nativeMatchSubtitles(videoPath, json.encodeToString(candidatePaths))
        json.decodeFromString<List<SubtitleMatch>>(raw)
    }

    suspend fun parseLyrics(rawBytes: ByteArray): ParsedLyrics = withContext(Dispatchers.Default) {
        val raw = RustVideoCore.nativeParseLyrics(rawBytes)
        json.decodeFromString<ParsedLyrics>(raw)
    }

    suspend fun parseM3u(content: String): List<PlaylistEntry> = withContext(Dispatchers.Default) {
        val raw = RustVideoCore.nativeParseM3u(content)
        json.decodeFromString<List<PlaylistEntry>>(raw)
    }

    suspend fun exportM3u(entries: List<PlaylistEntry>): String = withContext(Dispatchers.Default) {
        RustVideoCore.nativeExportM3u(json.encodeToString(entries))
    }

    suspend fun parseFilename(filename: String): ParsedFilename = withContext(Dispatchers.Default) {
        val raw = RustVideoCore.nativeParseFilename(filename)
        json.decodeFromString<ParsedFilename>(raw)
    }

    suspend fun hashFile(file: File): String = withContext(Dispatchers.IO) {
        val size = file.length()
        require(size >= HASH_CHUNK_SIZE) { "File must be at least 64 KiB." }
        val head = ByteArray(HASH_CHUNK_SIZE)
        val tail = ByteArray(HASH_CHUNK_SIZE)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(0L)
            raf.readFully(head)
            raf.seek(size - HASH_CHUNK_SIZE)
            raf.readFully(tail)
        }
        RustVideoCore.nativeHashChunks(size, head, tail)
    }

    suspend fun hashFileChannel(channel: FileChannel): String = withContext(Dispatchers.IO) {
        val size = channel.size()
        require(size >= HASH_CHUNK_SIZE) { "Stream must be at least 64 KiB." }
        val head = ByteArray(HASH_CHUNK_SIZE)
        val tail = ByteArray(HASH_CHUNK_SIZE)
        readFullyAt(channel, 0L, head)
        readFullyAt(channel, size - HASH_CHUNK_SIZE, tail)
        RustVideoCore.nativeHashChunks(size, head, tail)
    }

    suspend fun hashFileInputStream(stream: FileInputStream): String = hashFileChannel(stream.channel)

    suspend fun hashChunks(fileSize: Long, head64k: ByteArray, tail64k: ByteArray): String =
        withContext(Dispatchers.Default) {
            RustVideoCore.nativeHashChunks(fileSize, head64k, tail64k)
        }

    suspend fun runSelfTest(): SelfTestReport = withContext(Dispatchers.Default) {
        val raw = RustVideoCore.nativeSelfTest()
        json.decodeFromString<SelfTestReport>(raw)
    }

    private fun readFullyAt(channel: FileChannel, startOffset: Long, dest: ByteArray) {
        val buf = ByteBuffer.wrap(dest)
        var pos = startOffset
        while (buf.hasRemaining()) {
            val n = channel.read(buf, pos)
            if (n < 0) break
            pos += n
        }
    }
}
