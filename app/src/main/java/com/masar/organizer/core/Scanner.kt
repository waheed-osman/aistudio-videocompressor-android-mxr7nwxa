package com.masar.organizer.core

import kotlinx.coroutines.delay
import java.io.File
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

object DefaultAndroidExclusions {
    val items: List<String> = listOf(
        "Android/data",
        "Android/obb",
        ".thumbnails",
        ".MasarTrash",
        ".trash",
        "lost+found"
    )
}

class FileScanner(exclusions: Collection<String> = DefaultAndroidExclusions.items) {

    private val exclusionRules: Set<String> = exclusions.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
    private val paused = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)

    fun pause() {
        paused.set(true)
    }

    fun resume() {
        paused.set(false)
    }

    fun cancel() {
        cancelled.set(true)
        paused.set(false)
    }

    suspend fun scan(
        roots: List<File>,
        onProgress: (ScanProgress) -> Unit
    ): List<FileRecord> {
        cancelled.set(false)
        paused.set(false)

        val results = mutableListOf<FileRecord>()
        var scanned = 0
        var skipped = 0
        var totalBytes = 0L
        val startMs = System.currentTimeMillis()
        var lastEmit = startMs

        val stack = ArrayDeque<File>()
        roots.filter { it.exists() && it.canRead() }.forEach { stack.addLast(it) }

        while (stack.isNotEmpty()) {
            if (cancelled.get()) break
            while (paused.get() && !cancelled.get()) {
                delay(80)
            }
            if (cancelled.get()) break

            val dir = stack.removeLast()
            if (Classifier.isPathExcluded(dir.path, exclusionRules)) {
                skipped++
                continue
            }

            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (cancelled.get()) break
                while (paused.get() && !cancelled.get()) {
                    delay(80)
                }

                if (Classifier.isPathExcluded(child.path, exclusionRules)) {
                    skipped++
                    continue
                }

                if (child.isDirectory) {
                    stack.addLast(child)
                } else if (child.isFile) {
                    val ext = child.extension.let { if (it.isNotEmpty()) ".${it.lowercase(Locale.US)}" else "" }
                    val size = child.length()
                    val mtime = child.lastModified()
                    val volume = roots.firstOrNull { child.path.startsWith(it.path) }?.path ?: "/"

                    results.add(
                        FileRecord(
                            id = UUID.randomUUID().toString(),
                            path = child.path,
                            name = child.name,
                            extension = ext,
                            sizeBytes = size,
                            modifiedMs = mtime,
                            category = Classifier.classifyExtension(ext),
                            rootVolume = volume
                        )
                    )
                    scanned++
                    totalBytes += size

                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 120L) {
                        onProgress(
                            ScanProgress(
                                scannedFiles = scanned,
                                excludedSkipped = skipped,
                                totalBytes = totalBytes,
                                elapsedMs = now - startMs,
                                estimatedRemainingMs = null,
                                currentPath = child.path
                            )
                        )
                        lastEmit = now
                    }
                }
            }
        }

        val finalElapsed = System.currentTimeMillis() - startMs
        onProgress(
            ScanProgress(
                scannedFiles = scanned,
                excludedSkipped = skipped,
                totalBytes = totalBytes,
                elapsedMs = finalElapsed,
                estimatedRemainingMs = 0L,
                currentPath = ""
            )
        )
        return results
    }
}
