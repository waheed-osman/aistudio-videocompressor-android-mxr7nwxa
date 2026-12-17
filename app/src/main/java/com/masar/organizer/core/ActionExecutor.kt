package com.masar.organizer.core

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object ActionExecutor {

    fun buildActionPlan(
        records: List<FileRecord>,
        duplicates: List<DuplicateGroup>,
        qualityReports: List<ImageQualityReport>,
        destinationRoot: String,
        structure: FolderStructure = FolderStructure.BY_CATEGORY,
        deletionMode: DeletionMode = DeletionMode.TRASH_BIN
    ): List<PlannedAction> {
        val actions = mutableListOf<PlannedAction>()
        val deleteIds = mutableSetOf<String>()

        for (group in duplicates) {
            for (cand in group.candidates) {
                deleteIds.add(cand.id)
                actions.add(
                    PlannedAction(
                        id = "dup-${cand.id}",
                        actionType = ActionType.DELETE_DUPLICATE,
                        sourcePath = cand.path,
                        targetPath = null,
                        sizeBytes = cand.sizeBytes,
                        reason = "SHA-256 match · Master: ${group.keptFile.name}",
                        deletionMode = deletionMode,
                        approved = false,
                        sha256 = group.sha256
                    )
                )
            }
        }

        for (report in qualityReports) {
            if (!report.isFlagged || report.file.id in deleteIds) continue
            deleteIds.add(report.file.id)
            actions.add(
                PlannedAction(
                    id = "qual-${report.file.id}",
                    actionType = ActionType.DELETE_LOW_QUALITY,
                    sourcePath = report.file.path,
                    targetPath = null,
                    sizeBytes = report.file.sizeBytes,
                    reason = report.reasons.joinToString(" · "),
                    deletionMode = deletionMode,
                    approved = false
                )
            )
        }

        for (rec in records) {
            if (rec.id in deleteIds) continue
            val target = Classifier.buildDestinationPath(
                destinationRoot = destinationRoot,
                fileName = rec.name,
                extension = rec.extension,
                modifiedMs = rec.modifiedMs,
                structure = structure
            )
            if (File(target).absolutePath == File(rec.path).absolutePath) continue

            val crossVolume = !destinationRoot.startsWith(rec.rootVolume)
            actions.add(
                PlannedAction(
                    id = "org-${rec.id}",
                    actionType = if (crossVolume) ActionType.COPY_AND_VERIFY else ActionType.MOVE,
                    sourcePath = rec.path,
                    targetPath = target,
                    sizeBytes = rec.sizeBytes,
                    reason = if (crossVolume) {
                        "Cross-volume ${rec.category.folderName} transfer"
                    } else {
                        "Organize into ${rec.category.folderName}"
                    },
                    deletionMode = deletionMode,
                    approved = false
                )
            )
        }

        return actions
    }

    private fun resolveCollision(target: File): File {
        if (!target.exists()) return target
        val parent = target.parentFile
        val stem = target.nameWithoutExtension
        val ext = target.extension
        var counter = 1
        while (true) {
            val name = if (ext.isNotEmpty()) "$stem ($counter).$ext" else "$stem ($counter)"
            val candidate = File(parent, name)
            if (!candidate.exists()) return candidate
            counter++
        }
    }

    private fun moveFileSafely(src: File, dst: File, verifySha256: Boolean): Boolean {
        dst.parentFile?.mkdirs()
        if (!verifySha256 && src.renameTo(dst)) {
            return true
        }
        val srcHash = if (verifySha256) Deduplicator.computeFullSha256(src) else null
        src.copyTo(dst, overwrite = false)
        if (verifySha256) {
            val dstHash = Deduplicator.computeFullSha256(dst)
            if (srcHash != dstHash) {
                dst.delete()
                return false
            }
        }
        return src.delete()
    }

    /** Moves one file into the safe trash folder (recoverable). Returns the new file or null on failure. */
    fun moveToTrash(src: File, trashRoot: File): File? {
        if (!src.exists()) return null
        return try {
            val dst = resolveCollision(File(trashRoot, src.name))
            if (moveFileSafely(src = src, dst = dst, verifySha256 = false)) dst else null
        } catch (e: Exception) {
            null
        }
    }

    fun execute(
        actions: List<PlannedAction>,
        trashRoot: File,
        dryRun: Boolean = true
    ): List<ExecutionLogEntry> {
        val approved = actions.filter { it.approved && !it.rejected }
        if (approved.isEmpty()) return emptyList()

        val batchId = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) +
            "-" + UUID.randomUUID().toString().take(4)
        val logs = mutableListOf<ExecutionLogEntry>()

        for (action in approved) {
            val now = System.currentTimeMillis()
            val targetDisplay = action.targetPath ?: if (action.deletionMode == DeletionMode.TRASH_BIN) {
                File(trashRoot, File(action.sourcePath).name).path
            } else {
                "Permanent Delete"
            }

            if (dryRun) {
                logs.add(
                    ExecutionLogEntry(
                        id = UUID.randomUUID().toString(),
                        batchId = batchId,
                        timestampMs = now,
                        actionType = action.actionType,
                        sourcePath = action.sourcePath,
                        targetPath = targetDisplay,
                        sizeBytes = action.sizeBytes,
                        dryRun = true,
                        deletionMode = action.deletionMode,
                        status = "Simulated (Dry-Run)",
                        reversible = false
                    )
                )
                continue
            }

            val srcFile = File(action.sourcePath)
            if (!srcFile.exists()) {
                logs.add(
                    ExecutionLogEntry(
                        id = UUID.randomUUID().toString(),
                        batchId = batchId,
                        timestampMs = now,
                        actionType = action.actionType,
                        sourcePath = action.sourcePath,
                        targetPath = targetDisplay,
                        sizeBytes = action.sizeBytes,
                        dryRun = false,
                        deletionMode = action.deletionMode,
                        status = "Failed: Source missing",
                        reversible = false
                    )
                )
                continue
            }

            try {
                if (action.actionType == ActionType.MOVE || action.actionType == ActionType.COPY_AND_VERIFY) {
                    val destFile = resolveCollision(File(action.targetPath!!))
                    val ok = moveFileSafely(
                        src = srcFile,
                        dst = destFile,
                        verifySha256 = action.actionType == ActionType.COPY_AND_VERIFY
                    )
                    logs.add(
                        ExecutionLogEntry(
                            id = UUID.randomUUID().toString(),
                            batchId = batchId,
                            timestampMs = now,
                            actionType = action.actionType,
                            sourcePath = action.sourcePath,
                            targetPath = destFile.path,
                            sizeBytes = action.sizeBytes,
                            dryRun = false,
                            deletionMode = action.deletionMode,
                            status = if (ok) "Completed" else "Failed",
                            reversible = ok
                        )
                    )
                } else {
                    if (action.deletionMode == DeletionMode.TRASH_BIN) {
                        val trashDest = resolveCollision(File(trashRoot, srcFile.name))
                        val ok = moveFileSafely(src = srcFile, dst = trashDest, verifySha256 = false)
                        logs.add(
                            ExecutionLogEntry(
                                id = UUID.randomUUID().toString(),
                                batchId = batchId,
                                timestampMs = now,
                                actionType = action.actionType,
                                sourcePath = action.sourcePath,
                                targetPath = trashDest.path,
                                sizeBytes = action.sizeBytes,
                                dryRun = false,
                                deletionMode = action.deletionMode,
                                status = if (ok) "Moved to Trash" else "Failed",
                                reversible = ok
                            )
                        )
                    } else {
                        val ok = srcFile.delete()
                        logs.add(
                            ExecutionLogEntry(
                                id = UUID.randomUUID().toString(),
                                batchId = batchId,
                                timestampMs = now,
                                actionType = action.actionType,
                                sourcePath = action.sourcePath,
                                targetPath = "Permanent Delete",
                                sizeBytes = action.sizeBytes,
                                dryRun = false,
                                deletionMode = action.deletionMode,
                                status = if (ok) "Deleted" else "Failed",
                                reversible = false
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                logs.add(
                    ExecutionLogEntry(
                        id = UUID.randomUUID().toString(),
                        batchId = batchId,
                        timestampMs = now,
                        actionType = action.actionType,
                        sourcePath = action.sourcePath,
                        targetPath = targetDisplay,
                        sizeBytes = action.sizeBytes,
                        dryRun = false,
                        deletionMode = action.deletionMode,
                        status = "Failed: ${e.message}",
                        reversible = false
                    )
                )
            }
        }

        return logs
    }

    fun rollback(entry: ExecutionLogEntry): Boolean {
        if (entry.dryRun || !entry.reversible || entry.rolledBack) return false
        val src = File(entry.sourcePath)
        val dst = File(entry.targetPath)
        if (!dst.exists()) return false
        return moveFileSafely(src = dst, dst = src, verifySha256 = false)
    }
}
