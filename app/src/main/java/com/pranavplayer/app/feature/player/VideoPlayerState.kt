package com.pranavplayer.app.feature.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.pranavplayer.core.nativebridge.SubtitleCue
import java.io.File
import java.util.Locale

internal data class DoubleTapHudState(val isRight: Boolean, val seconds: Int)
internal data class LevelHudState(val isVolume: Boolean, val percent: Int)

/**
 * Phase 2 (#8): Binary-search external subtitle lookup supporting multiple overlapping cues.
 */
object SubtitleCueLookup {
    fun sortedForLookup(cues: List<SubtitleCue>): List<SubtitleCue> =
        if (cues.size <= 1) cues else cues.sortedWith(compareBy<SubtitleCue>({ it.startMs }, { it.endMs }))

    fun findActiveCues(sortedCues: List<SubtitleCue>, positionMs: Long): List<SubtitleCue> {
        if (sortedCues.isEmpty()) return emptyList()
        var lo = 0
        var hi = sortedCues.lastIndex
        var upper = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (sortedCues[mid].startMs <= positionMs) {
                upper = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (upper < 0) return emptyList()

        val active = mutableListOf<SubtitleCue>()
        var i = upper
        var missedRun = 0
        while (i >= 0) {
            val cue = sortedCues[i]
            if (positionMs in cue.startMs..cue.endMs) {
                active.add(cue)
                missedRun = 0
            } else if (cue.endMs < positionMs) {
                missedRun++
                if (missedRun > 16) break
            }
            i--
        }
        active.reverse()
        return active
    }

    fun activeCueText(sortedCues: List<SubtitleCue>, positionMs: Long): String? {
        val list = findActiveCues(sortedCues, positionMs)
        if (list.isEmpty()) return null
        return list.mapNotNull { it.text.trim().takeIf(String::isNotBlank) }
            .distinct()
            .joinToString("\n")
            .takeIf { it.isNotBlank() }
    }
}

/**
 * Phase 2 (#14): Normalizes Android system brightness across standard (0..255) and OEM/Xiaomi extended scales.
 */
object BrightnessNormalizer {
    fun resolveMaxBrightness(rawValue: Int, resourceMax: Int): Int {
        val baseMax = if (resourceMax in 100..65_535) resourceMax else 255
        if (rawValue <= baseMax) return baseMax
        return when {
            rawValue <= 1_023 -> 1_023
            rawValue <= 2_047 -> 2_047
            rawValue <= 4_095 -> 4_095
            rawValue <= 8_191 -> 8_191
            rawValue <= 16_383 -> 16_383
            rawValue <= 32_767 -> 32_767
            else -> rawValue.coerceAtLeast(255)
        }
    }

    fun normalize(rawValue: Int, resourceMax: Int): Float {
        if (rawValue <= 0) return 0.05f
        val maxVal = resolveMaxBrightness(rawValue, resourceMax).toFloat().coerceAtLeast(1f)
        return (rawValue.toFloat() / maxVal).coerceIn(0.05f, 1.0f)
    }
}

/**
 * Phase 2 (#3): Matches Movie.srt, Movie.en.srt, Subs/, Subtitles/, and Subs/<MovieStem>/.
 */
object SubtitleFileMatcher {
    val SUPPORTED_EXTS = listOf("srt", "ass", "ssa", "vtt", "sub")

    fun rankSidecarCandidates(videoFileName: String, candidateFileNames: List<String>): List<String> {
        val stem = videoFileName.substringBeforeLast('.').trim()
        if (stem.isBlank()) return emptyList()
        val stemLower = stem.lowercase(Locale.ROOT)

        return candidateFileNames.mapNotNull { fullOrName ->
            val fileName = fullOrName.substringAfterLast('/').substringAfterLast('\\')
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext !in SUPPORTED_EXTS) return@mapNotNull null
            val candStem = fileName.substringBeforeLast('.').trim().lowercase(Locale.ROOT)
            val extBonus = when (ext) {
                "srt" -> 4
                "ass", "ssa" -> 3
                "vtt" -> 2
                else -> 1
            }
            val score = when {
                candStem == stemLower -> 100 + extBonus
                candStem.startsWith("$stemLower.") -> 85 + extBonus
                candStem.startsWith("${stemLower}_") || candStem.startsWith("$stemLower-") || candStem.startsWith("$stemLower ") -> 75 + extBonus
                else -> 0
            }
            if (score > 0) fullOrName to score else null
        }.sortedByDescending { it.second }.map { it.first }
    }

    fun findSidecarInFilesystem(videoFile: File): File? {
        val parent = videoFile.parentFile ?: return null
        val stem = videoFile.nameWithoutExtension
        val candidateDirs = listOf(
            parent,
            File(parent, "Subs"),
            File(parent, "Subtitles"),
            File(File(parent, "Subs"), stem),
            File(File(parent, "Subtitles"), stem),
        ).filter { it.exists() && it.isDirectory && it.canRead() }

        val allFiles = mutableListOf<File>()
        for (dir in candidateDirs) {
            dir.listFiles()?.filter { it.isFile && it.canRead() }?.let { allFiles.addAll(it) }
        }
        if (allFiles.isEmpty()) return null

        val ranked = rankSidecarCandidates(videoFile.name, allFiles.map { it.absolutePath })
        if (ranked.isNotEmpty()) return File(ranked.first())

        val dedicatedDir = listOf(File(File(parent, "Subs"), stem), File(File(parent, "Subtitles"), stem))
            .firstOrNull { it.exists() && it.isDirectory && it.canRead() }
        if (dedicatedDir != null) {
            val subFiles = dedicatedDir.listFiles()?.filter { f ->
                f.isFile && f.canRead() && f.extension.lowercase(Locale.ROOT) in SUPPORTED_EXTS
            }.orEmpty()
            subFiles.firstOrNull { it.name.contains("eng", ignoreCase = true) || it.name.contains(".en.", ignoreCase = true) }?.let { return it }
            subFiles.firstOrNull()?.let { return it }
        }
        return null
    }
}

object AllFilesAccessHelper {
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun isGranted(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else true

    fun openAllFilesSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val appIntent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(appIntent); true }
            .recoverCatching { context.startActivity(fallback); true }
            .getOrDefault(false)
    }
}
