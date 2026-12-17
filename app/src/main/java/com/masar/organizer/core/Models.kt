package com.masar.organizer.core

enum class FileCategory(val folderName: String) {
    VIDEOS("Videos"),
    AUDIO("Audio"),
    IMAGES("Images"),
    DOCUMENTS("Documents"),
    ARCHIVES_EXECUTABLES("Archives & Executables"),
    OTHERS("Others")
}

enum class FolderStructure {
    BY_CATEGORY,
    BY_CATEGORY_EXT,
    BY_CATEGORY_DATE
}

enum class KeepRule {
    OLDEST,
    NEWEST,
    PREFERRED_PATH,
    SHORTEST_PATH
}

enum class ActionType {
    MOVE,
    COPY_AND_VERIFY,
    DELETE_DUPLICATE,
    DELETE_LOW_QUALITY
}

enum class DeletionMode {
    TRASH_BIN,
    PERMANENT
}

data class FileRecord(
    val id: String,
    val path: String,
    val name: String,
    val extension: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val category: FileCategory,
    val rootVolume: String,
    var partialHash: String? = null,
    var sha256: String? = null
)

data class ScanProgress(
    val scannedFiles: Int = 0,
    val excludedSkipped: Int = 0,
    val totalBytes: Long = 0L,
    val elapsedMs: Long = 0L,
    val estimatedRemainingMs: Long? = null,
    val currentPath: String = ""
)

data class DuplicateGroup(
    val sha256: String,
    val sizeBytes: Long,
    val keptFile: FileRecord,
    val candidates: List<FileRecord>
)

data class ImageQualityReport(
    val file: FileRecord,
    val width: Int,
    val height: Int,
    val sharpnessScore: Double,
    val aspectRatio: Double,
    val isLowResolution: Boolean,
    val isBlurry: Boolean,
    val isTinyFile: Boolean,
    val reasons: List<String>
) {
    val isFlagged: Boolean
        get() = isLowResolution || isBlurry || isTinyFile
}

data class PlannedAction(
    val id: String,
    val actionType: ActionType,
    val sourcePath: String,
    val targetPath: String?,
    val sizeBytes: Long,
    val reason: String,
    val deletionMode: DeletionMode = DeletionMode.TRASH_BIN,
    val approved: Boolean = false,
    val rejected: Boolean = false,
    val sha256: String? = null
)

data class ExecutionLogEntry(
    val id: String,
    val batchId: String,
    val timestampMs: Long,
    val actionType: ActionType,
    val sourcePath: String,
    val targetPath: String,
    val sizeBytes: Long,
    val dryRun: Boolean,
    val deletionMode: DeletionMode,
    val status: String,
    val reversible: Boolean,
    val rolledBack: Boolean = false
)
