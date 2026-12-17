package com.masar.organizer.core

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

object Classifier {

    private val videoExts = setOf(".mp4", ".mkv", ".avi", ".mov", ".wmv", ".flv", ".webm", ".m4v", ".3gp")
    private val audioExts = setOf(".mp3", ".wav", ".aac", ".flac", ".ogg", ".m4a", ".wma")
    private val imageExts = setOf(".jpg", ".jpeg", ".png", ".webp", ".bmp", ".gif", ".heic", ".tiff")
    private val docExts = setOf(".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt", ".csv")
    private val archiveExts = setOf(".zip", ".rar", ".7z", ".exe", ".msi", ".apk", ".iso")

    fun classifyExtension(extension: String): FileCategory {
        val norm = extension.trim().lowercase(Locale.US).let {
            if (it.isNotEmpty() && !it.startsWith(".")) ".$it" else it
        }
        return when (norm) {
            in videoExts -> FileCategory.VIDEOS
            in audioExts -> FileCategory.AUDIO
            in imageExts -> FileCategory.IMAGES
            in docExts -> FileCategory.DOCUMENTS
            in archiveExts -> FileCategory.ARCHIVES_EXECUTABLES
            else -> FileCategory.OTHERS
        }
    }

    fun buildDestinationPath(
        destinationRoot: String,
        fileName: String,
        extension: String,
        modifiedMs: Long,
        structure: FolderStructure
    ): String {
        val category = classifyExtension(extension)
        val extFolder = extension.removePrefix(".").uppercase(Locale.US).ifEmpty { "NO_EXT" }

        val targetDir = when (structure) {
            FolderStructure.BY_CATEGORY -> File(destinationRoot, category.folderName)
            FolderStructure.BY_CATEGORY_EXT -> File(File(destinationRoot, category.folderName), extFolder)
            FolderStructure.BY_CATEGORY_DATE -> {
                val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
                File(File(destinationRoot, category.folderName), fmt.format(Date(modifiedMs)))
            }
        }
        return File(targetDir, fileName).path
    }

    fun isPathExcluded(path: String, exclusions: Set<String>): Boolean {
        val normalized = path.replace('\\', '/').lowercase(Locale.US)
        val segments = normalized.split('/').filter { it.isNotEmpty() }
        for (raw in exclusions) {
            val rule = raw.trim().replace('\\', '/').lowercase(Locale.US)
            if (rule.isEmpty()) continue
            if (rule.contains('/')) {
                if (normalized.contains(rule)) return true
            } else if (segments.contains(rule)) {
                return true
            }
        }
        return false
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val idx = floor(log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(idx.toDouble())
        return if (idx == 0 || value >= 100.0) {
            String.format(Locale.US, "%.0f %s", value, units[idx])
        } else {
            String.format(Locale.US, "%.1f %s", value, units[idx])
        }
    }
}
