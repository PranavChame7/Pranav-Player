package com.pranavplayer.app.core.diagnostics

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class LocalCrashEntry(
    val timestampMs: Long,
    val threadName: String,
    val exceptionType: String,
    val message: String,
    val stackSummary: String,
)

/**
 * 100% local crash recorder (zero telemetry) storing only the last 3 crash summaries
 * in app-private storage so users can inspect or copy them in Diagnostics.
 */
object LocalCrashRecorder {
    private const val FILE_NAME = "last_crashes.json"
    private const val MAX_ENTRIES = 3
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun install(context: Context) {
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { recordCrash(appCtx, thread.name, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun recordCrash(context: Context, threadName: String, throwable: Throwable) {
        val existing = readCrashes(context).toMutableList()
        val entry = LocalCrashEntry(
            timestampMs = System.currentTimeMillis(),
            threadName = threadName,
            exceptionType = throwable.javaClass.name,
            message = throwable.message.orEmpty().take(240),
            stackSummary = throwable.stackTrace.take(8).joinToString("\n") { "  at $it" },
        )
        existing.add(0, entry)
        val trimmed = existing.take(MAX_ENTRIES)
        File(context.filesDir, FILE_NAME).writeText(json.encodeToString(trimmed))
    }

    fun readCrashes(context: Context): List<LocalCrashEntry> {
        val f = File(context.filesDir, FILE_NAME)
        if (!f.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<LocalCrashEntry>>(f.readText()) }.getOrDefault(emptyList())
    }

    fun clearCrashes(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}
