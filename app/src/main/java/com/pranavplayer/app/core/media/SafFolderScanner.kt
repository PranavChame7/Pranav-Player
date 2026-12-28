package com.pranavplayer.app.core.media

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.util.Locale

data class SafDocumentMatch(
    val name: String,
    val uri: Uri,
    val extension: String,
    val syntheticPath: String,
)

/**
 * Scoped-Storage-compliant SAF (`OpenDocumentTree`) folder scanner for external subtitles and `.lrc` lyrics.
 * Replaces `MANAGE_EXTERNAL_STORAGE` with explicit user-granted folder URIs.
 */
object SafFolderScanner {
    val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub")

    fun isSubtitleFilename(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in SUBTITLE_EXTENSIONS

    fun isLyricsFilename(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) == "lrc"

    fun matchesStemForLyrics(trackStem: String, candidateFileName: String): Boolean {
        if (!isLyricsFilename(candidateFileName)) return false
        val cleanTrack = trackStem.trim().lowercase(Locale.ROOT)
        if (cleanTrack.isBlank()) return false
        val candStem = candidateFileName.substringBeforeLast('.').trim().lowercase(Locale.ROOT)
        return candStem == cleanTrack || candStem.startsWith("$cleanTrack.")
    }

    fun collectSubtitleCandidates(context: Context, treeUriStrings: List<String>): List<SafDocumentMatch> {
        if (treeUriStrings.isEmpty()) return emptyList()
        val matches = mutableListOf<SafDocumentMatch>()
        for (raw in treeUriStrings) {
            val root = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(raw)) }.getOrNull() ?: continue
            if (!root.exists() || !root.canRead()) continue
            val rootLabel = root.name ?: "Folder"
            collectSubsInDir(root, "/saf/$rootLabel", depth = 0, out = matches)
        }
        return matches
    }

    private fun collectSubsInDir(dir: DocumentFile, prefix: String, depth: Int, out: MutableList<SafDocumentMatch>) {
        if (depth > 2) return
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        for (child in children) {
            val name = child.name ?: continue
            if (child.isDirectory) {
                if (depth < 2 && (name.equals("Subs", true) || name.equals("Subtitles", true) || depth == 0)) {
                    collectSubsInDir(child, "$prefix/$name", depth + 1, out)
                }
            } else if (child.isFile && isSubtitleFilename(name)) {
                out.add(
                    SafDocumentMatch(
                        name = name,
                        uri = child.uri,
                        extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT),
                        syntheticPath = "$prefix/$name",
                    )
                )
            }
        }
    }

    fun findLyricsInGrantedFolders(
        context: Context,
        treeUriStrings: List<String>,
        trackDisplayName: String,
        trackTitle: String,
    ): Uri? {
        if (treeUriStrings.isEmpty()) return null
        val stems = listOf(trackDisplayName.substringBeforeLast('.'), trackTitle)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (stems.isEmpty()) return null

        for (raw in treeUriStrings) {
            val root = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(raw)) }.getOrNull() ?: continue
            if (!root.exists() || !root.canRead()) continue
            findLyricsInDir(root, stems, depth = 0)?.let { return it }
        }
        return null
    }

    private fun findLyricsInDir(dir: DocumentFile, stems: List<String>, depth: Int): Uri? {
        if (depth > 2) return null
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        for (child in children) {
            val name = child.name ?: continue
            if (child.isFile && stems.any { matchesStemForLyrics(it, name) }) {
                return child.uri
            }
        }
        if (depth < 2) {
            for (child in children) {
                if (child.isDirectory) {
                    findLyricsInDir(child, stems, depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    fun friendlyFolderLabel(context: Context, uriString: String): String {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return uriString
        val docName = runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
        return docName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfter(':')?.ifBlank { uriString }
            ?: uriString
    }
}
