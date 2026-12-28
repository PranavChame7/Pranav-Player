package com.pranavplayer.app.core.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor

/**
 * Pure EBML / Matroska Cluster header detector (`0x1F 0x43 0xB6 0x75` + valid EBML VINT size + valid child tag).
 * Also validates whether a container SeekMap is broken (e.g., 1-entry Cues table mapping mid-movie seeks to 00:00).
 */
object MkvClusterScanner {
    fun findClusterHeaderIndex(buffer: ByteArray, validLen: Int): Int {
        val limit = (validLen - 14).coerceAtMost(buffer.size - 14)
        var i = 0
        while (i <= limit) {
            if (buffer[i] == 0x1F.toByte() &&
                buffer[i + 1] == 0x43.toByte() &&
                buffer[i + 2] == 0xB6.toByte() &&
                buffer[i + 3] == 0x75.toByte()
            ) {
                val sizeFirst = buffer[i + 4].toInt() and 0xFF
                if (sizeFirst != 0) {
                    val vintLen = Integer.numberOfLeadingZeros(sizeFirst) - 24 + 1
                    if (vintLen in 1..8 && i + 4 + vintLen < validLen) {
                        val childId = buffer[i + 4 + vintLen].toInt() and 0xFF
                        if (childId == 0xE7 || childId == 0xA7 || childId == 0xAB || childId == 0xA3 || childId == 0xA0) {
                            return i
                        }
                    }
                }
            }
            i++
        }
        return -1
    }

    /**
     * Detects broken container seek maps (such as MKV files with a single Cue entry at 00:00)
     * that claim `isSeekable == true` yet map both 50% and 75% timestamps straight back to `0L`.
     */
    fun isSeekMapDegenerate(isSeekable: Boolean, durationUs: Long, midPointTimeUs: Long, threeQuarterTimeUs: Long): Boolean {
        if (!isSeekable) return true
        if (durationUs > 60_000_000L && midPointTimeUs == 0L && threeQuarterTimeUs == 0L) return true
        return false
    }
}

/**
 * Wraps Media3's `DefaultExtractorsFactory` with a Matroska cluster-resync fallback seek engine:
 * - Supports MP4, MKV, WebM, AVI, TS/M2TS, VOB/MPG/MPEG (MPEG-PS), and FLV via Media3's built-in extractors.
 * - Properly indexed MKV/MP4/WebM files pass straight through with zero overhead.
 * - Unindexed OR broken-Cues MKV files (missing `Cues` or 1-entry Cues mapping everything to `00:00`) are
 *   automatically upgraded to a linear byte-interpolated `SeekMap` + Matroska Cluster resync (`0x1F 0x43 0xB6 0x75`),
 *   using either `input.length` or MediaStore's `fallbackFileSizeBytes`.
 */
@OptIn(UnstableApi::class)
class SeekableLocalExtractorsFactory(
    private val fallbackFileSizeBytes: Long = C.LENGTH_UNSET.toLong(),
) : ExtractorsFactory {

    private val delegate = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setTsExtractorTimestampSearchBytes(451_200)

    override fun createExtractors(): Array<Extractor> =
        delegate.createExtractors().map { wrapIfNeeded(it) }.toTypedArray()

    override fun createExtractors(
        uri: Uri,
        responseHeaders: MutableMap<String, MutableList<String>>,
    ): Array<Extractor> =
        delegate.createExtractors(uri, responseHeaders).map { wrapIfNeeded(it) }.toTypedArray()

    private fun wrapIfNeeded(extractor: Extractor): Extractor =
        if (extractor.underlyingImplementation is MatroskaExtractor) {
            SeekableMkvFallbackExtractor(extractor, fallbackFileSizeBytes)
        } else {
            extractor
        }
}

@OptIn(UnstableApi::class)
private class SeekableMkvFallbackExtractor(
    private val delegate: Extractor,
    fallbackFileSizeBytes: Long,
) : Extractor {

    private var knownLength: Long = if (fallbackFileSizeBytes > 0L) fallbackFileSizeBytes else C.LENGTH_UNSET.toLong()
    private var lastInputPos: Long = 0L
    private var firstClusterPos: Long = 0L
    private var usingFallbackSeek: Boolean = false
    private var needsClusterResync: Boolean = false
    private var pendingSeekTimeUs: Long = 0L
    private val scanBuf = ByteArray(SCAN_CHUNK_BYTES + OVERLAP_BYTES)

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        val interceptingOutput = object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = output.track(id, type)
            override fun endTracks() = output.endTracks()

            override fun seekMap(seekMap: SeekMap) {
                val durUs = seekMap.durationUs
                val midTime = if (durUs > 0L && durUs != C.TIME_UNSET) seekMap.getSeekPoints(durUs / 2L).first.timeUs else 0L
                val q3Time = if (durUs > 0L && durUs != C.TIME_UNSET) seekMap.getSeekPoints((durUs * 3L) / 4L).first.timeUs else 0L
                val broken = MkvClusterScanner.isSeekMapDegenerate(seekMap.isSeekable, durUs, midTime, q3Time)

                if (broken && durUs > 0L && durUs != C.TIME_UNSET && knownLength > 64_000L) {
                    usingFallbackSeek = true
                    val startPos = lastInputPos.coerceIn(0L, (knownLength - 64L).coerceAtLeast(0L))
                    firstClusterPos = startPos
                    output.seekMap(LinearByteSeekMap(durUs, startPos, knownLength))
                } else {
                    usingFallbackSeek = false
                    output.seekMap(seekMap)
                }
            }
        }
        delegate.init(interceptingOutput)
    }

    override fun seek(position: Long, timeUs: Long) {
        if (usingFallbackSeek && position > firstClusterPos) {
            needsClusterResync = true
            pendingSeekTimeUs = timeUs
        } else {
            needsClusterResync = false
            delegate.seek(position, timeUs)
        }
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (input.length > 0L) knownLength = input.length
        lastInputPos = input.position

        if (needsClusterResync) {
            needsClusterResync = false
            val foundPos = scanForNextCluster(input)
            return if (foundPos >= 0L) {
                delegate.seek(foundPos, pendingSeekTimeUs)
                seekPosition.position = foundPos
                Extractor.RESULT_SEEK
            } else {
                Extractor.RESULT_END_OF_INPUT
            }
        }

        return delegate.read(input, seekPosition)
    }

    override fun release() = delegate.release()

    override fun getUnderlyingImplementation(): Extractor = delegate.underlyingImplementation

    private fun scanForNextCluster(input: ExtractorInput): Long {
        var totalScanned = 0
        var carry = 0
        while (totalScanned < MAX_SCAN_BYTES) {
            val readStartPos = input.position
            val bytesRead = input.read(scanBuf, carry, SCAN_CHUNK_BYTES)
            if (bytesRead == C.RESULT_END_OF_INPUT || bytesRead <= 0) return -1L
            val validLen = carry + bytesRead
            val hit = MkvClusterScanner.findClusterHeaderIndex(scanBuf, validLen)
            if (hit >= 0) {
                return (readStartPos - carry + hit).coerceAtLeast(firstClusterPos)
            }
            totalScanned += bytesRead
            carry = OVERLAP_BYTES.coerceAtMost(validLen)
            System.arraycopy(scanBuf, validLen - carry, scanBuf, 0, carry)
        }
        return -1L
    }

    private class LinearByteSeekMap(
        private val durationUs: Long,
        private val startPos: Long,
        private val totalLength: Long,
    ) : SeekMap {
        override fun isSeekable(): Boolean = true
        override fun getDurationUs(): Long = durationUs
        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val clampedTime = timeUs.coerceIn(0L, durationUs)
            val dataRange = (totalLength - startPos).coerceAtLeast(1L)
            val targetPos = startPos + ((clampedTime.toDouble() / durationUs.toDouble()) * dataRange.toDouble()).toLong()
            val safePos = targetPos.coerceIn(startPos, (totalLength - 32L).coerceAtLeast(startPos))
            return SeekMap.SeekPoints(SeekPoint(clampedTime, safePos))
        }
    }

    companion object {
        private const val SCAN_CHUNK_BYTES = 65_536
        private const val OVERLAP_BYTES = 16
        private const val MAX_SCAN_BYTES = 16 * 1024 * 1024
    }
}
