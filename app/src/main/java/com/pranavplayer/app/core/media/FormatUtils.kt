package com.pranavplayer.app.core.media

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "00:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDelta(deltaMs: Long): String {
        val sign = if (deltaMs >= 0L) "+" else "-"
        return "$sign${formatDuration(kotlin.math.abs(deltaMs))}"
    }

    fun formatRemaining(durationMs: Long, positionMs: Long): String {
        val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
        val totalMinutes = (remainingMs / 60_000L).toInt()
        return when {
            remainingMs < 60_000L -> "${(remainingMs / 1000L).coerceAtLeast(1L)}s left"
            totalMinutes < 60 -> "${totalMinutes}m left"
            else -> "${totalMinutes / 60}h ${totalMinutes % 60}m left"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceAtMost(4)
        val unit = listOf("B", "KB", "MB", "GB", "TB")[exp]
        val value = bytes / 1024.0.pow(exp.toDouble())
        return if (value >= 100.0) String.format(Locale.US, "%.0f %s", value, unit)
        else String.format(Locale.US, "%.1f %s", value, unit)
    }

    fun formatBitrate(bps: Long): String {
        if (bps <= 0L) return "Unknown"
        return when {
            bps >= 1_000_000L -> String.format(Locale.US, "%.2f Mbps", bps / 1_000_000.0)
            bps >= 1_000L -> String.format(Locale.US, "%.0f kbps", bps / 1_000.0)
            else -> "$bps bps"
        }
    }

    fun formatDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        return SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(epochMillis))
    }

    fun formatShortDate(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return ""
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochSeconds * 1000L))
    }

    fun historyDayGroup(epochMillis: Long): String {
        if (epochMillis <= 0L) return "Earlier"
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
        val dayDiff = now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> "Today"
            sameYear && dayDiff == 1 -> "Yesterday"
            else -> "Earlier"
        }
    }

    fun resolutionRank(width: Int, height: Int, badge: String?): Int {
        val longEdge = maxOf(width, height)
        val shortEdge = minOf(width, height)
        if (longEdge >= 3800 || shortEdge >= 2100 || badge == "4K") return 2160
        if (longEdge >= 2500 || shortEdge >= 1400 || badge == "1440p") return 1440
        if (longEdge >= 1900 || shortEdge >= 1050 || badge == "1080p") return 1080
        if (longEdge >= 1200 || shortEdge >= 700 || badge == "720p") return 720
        if (shortEdge >= 460 || badge == "480p") return 480
        return shortEdge.coerceAtLeast(0)
    }

    fun deriveResolutionBadge(width: Int, height: Int, parsedResolution: String?): String? {
        if (!parsedResolution.isNullOrBlank()) return parsedResolution
        val longEdge = maxOf(width, height)
        val shortEdge = minOf(width, height)
        return when {
            longEdge >= 3800 || shortEdge >= 2100 -> "4K"
            longEdge >= 2500 || shortEdge >= 1400 -> "1440p"
            longEdge >= 1900 || shortEdge >= 1050 -> "1080p"
            longEdge >= 1200 || shortEdge >= 700 -> "720p"
            longEdge > 0 -> "${shortEdge}p"
            else -> null
        }
    }
}
