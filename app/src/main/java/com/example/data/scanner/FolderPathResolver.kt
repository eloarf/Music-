package com.example.data.scanner

import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

/**
 * Normalizes local audio folder paths across MediaStore `RELATIVE_PATH`, legacy `DATA` paths,
 * and Storage Access Framework (SAF) document tree URIs, and checks folder exclusion rules.
 */
object FolderPathResolver {

    const val ROOT_FOLDER_LABEL = "Internal Storage"

    fun normalizeFolderPath(raw: String?): String {
        val cleaned = raw.orEmpty()
            .replace('\\', '/')
            .trim()
            .trim('/')
        if (cleaned.isBlank()) return ""
        return cleaned
            .split('/')
            .filter { it.isNotBlank() && it != "." }
            .joinToString("/")
    }

    fun fromMediaStore(relativePath: String?, legacyDataPath: String?): String {
        val fromRel = normalizeFolderPath(relativePath)
        if (fromRel.isNotBlank()) return fromRel
        val data = legacyDataPath?.trim().orEmpty()
        if (data.isBlank()) return ""
        val parent = File(data).parentFile?.absolutePath.orEmpty()
        // Strip common /storage/emulated/0 or /sdcard prefixes for clean readable folder paths
        val stripped = parent
            .replace(Regex("^/storage/emulated/\\d+/?"), "")
            .replace(Regex("^/sdcard/?"), "")
        return normalizeFolderPath(stripped)
    }

    fun fromSafDocumentId(documentId: String?): String {
        val raw = documentId.orEmpty().trim()
        if (raw.isBlank()) return ""
        val afterColon = if (':' in raw) raw.substringAfter(':') else raw
        val trimmed = afterColon.trim('/')
        val folderPart = if ('/' in trimmed) trimmed.substringBeforeLast('/') else ""
        return normalizeFolderPath(folderPart)
    }

    fun fromSafUri(uri: Uri): String {
        val docId = runCatching {
            if (DocumentsContract.isDocumentUri(null, uri)) {
                DocumentsContract.getDocumentId(uri)
            } else {
                uri.lastPathSegment
            }
        }.getOrElse { uri.lastPathSegment }
        return fromSafDocumentId(docId)
    }

    fun folderDisplayName(folderPath: String): String {
        val normalized = normalizeFolderPath(folderPath)
        if (normalized.isBlank()) return ROOT_FOLDER_LABEL
        return normalized.substringAfterLast('/')
    }

    fun isFolderExcluded(
        folderPath: String,
        excludedPaths: Set<String>
    ): Boolean {
        if (excludedPaths.isEmpty()) return false
        val normalizedCandidate = normalizeFolderPath(folderPath)
        if (normalizedCandidate.isBlank()) {
            return excludedPaths.any { normalizeFolderPath(it).isBlank() && it.isNotBlank() }
        }
        return excludedPaths.any { rawExcluded ->
            val excluded = normalizeFolderPath(rawExcluded)
            excluded.isNotBlank() && (
                normalizedCandidate.equals(excluded, ignoreCase = true) ||
                    normalizedCandidate.startsWith("$excluded/", ignoreCase = true)
                )
        }
    }
}
