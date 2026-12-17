package com.masar.organizer

import com.masar.organizer.core.ActionExecutor
import com.masar.organizer.core.AppLockManager
import com.masar.organizer.core.Classifier
import com.masar.organizer.core.Deduplicator
import com.masar.organizer.core.DeletionMode
import com.masar.organizer.core.FileCategory
import com.masar.organizer.core.FileRecord
import com.masar.organizer.core.FileScanner
import com.masar.organizer.core.FolderStructure
import com.masar.organizer.core.ImageQualityAnalyzer
import com.masar.organizer.core.KeepRule
import com.masar.organizer.core.VideoCompressionPreset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OrganizerCoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun classificationAndDestinationPathsWork() {
        assertEquals(FileCategory.VIDEOS, Classifier.classifyExtension(".MKV"))
        assertEquals(FileCategory.AUDIO, Classifier.classifyExtension(".flac"))
        assertEquals(FileCategory.IMAGES, Classifier.classifyExtension(".heic"))
        assertEquals(FileCategory.DOCUMENTS, Classifier.classifyExtension(".pdf"))
        assertEquals(FileCategory.ARCHIVES_EXECUTABLES, Classifier.classifyExtension(".apk"))
        assertEquals(FileCategory.OTHERS, Classifier.classifyExtension(".xyz"))

        val target = Classifier.buildDestinationPath(
            destinationRoot = "/storage/emulated/0/MasarOrganized",
            fileName = "clip.mp4",
            extension = ".mp4",
            modifiedMs = 1735689600000L,
            structure = FolderStructure.BY_CATEGORY_EXT
        )
        assertTrue(target.endsWith("Videos${File.separator}MP4${File.separator}clip.mp4"))
    }

    @Test
    fun twoStageSha256DuplicateDetectionAndKeepRules() {
        val dir1 = tempFolder.newFolder("DCIM")
        val dir2 = tempFolder.newFolder("Download")
        val f1 = File(dir1, "photo.jpg")
        val f2 = File(dir2, "IMG_COPY.jpg")
        val f3 = File(dir2, "other.jpg")

        val payload = "identical-android-binary-payload-0123456789".repeat(50).toByteArray()
        f1.writeBytes(payload)
        f2.writeBytes(payload)
        f3.writeBytes("different-content".repeat(50).toByteArray())

        val records = listOf(
            FileRecord("1", f1.path, f1.name, ".jpg", f1.length(), 1000L, FileCategory.IMAGES, dir1.path),
            FileRecord("2", f2.path, f2.name, ".jpg", f2.length(), 2000L, FileCategory.IMAGES, dir2.path),
            FileRecord("3", f3.path, f3.name, ".jpg", f3.length(), 1500L, FileCategory.IMAGES, dir2.path)
        )

        val oldest = Deduplicator.findDuplicates(records, KeepRule.OLDEST)
        assertEquals(1, oldest.size)
        assertEquals(f1.path, oldest[0].keptFile.path)
        assertEquals(listOf(f2.path), oldest[0].candidates.map { it.path })

        val newest = Deduplicator.findDuplicates(records, KeepRule.NEWEST)
        assertEquals(f2.path, newest[0].keptFile.path)
    }

    @Test
    fun laplacianVarianceDistinguishesSharpFromUniformPixels() {
        val w = 16
        val h = 16
        val sharp = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if ((x + y) % 2 == 0) 255 else 0
        }
        val flat = IntArray(w * h) { 128 }

        val sharpScore = ImageQualityAnalyzer.computeLaplacianVariance(sharp, w, h)
        val flatScore = ImageQualityAnalyzer.computeLaplacianVariance(flat, w, h)

        assertTrue(sharpScore > 1000.0)
        assertEquals(0.0, flatScore, 0.001)

        val dummy = FileRecord("q1", "/tmp/blur.jpg", "blur.jpg", ".jpg", 12_000L, 1000L, FileCategory.IMAGES, "/tmp")
        val report = ImageQualityAnalyzer.evaluateMetrics(dummy, 320, 240, flatScore)
        assertTrue(report.isFlagged)
        assertTrue(report.isLowResolution)
        assertTrue(report.isBlurry)
        assertTrue(report.isTinyFile)
    }

    @Test
    fun scannerExclusionsDryRunApprovalAndRollbackWork() = runBlocking {
        val root = tempFolder.newFolder("PhoneRoot")
        val androidData = File(root, "Android/data").apply { mkdirs() }
        File(androidData, "cache.bin").writeBytes("sys".toByteArray())

        val downloads = File(root, "Download").apply { mkdirs() }
        val doc = File(downloads, "invoice.pdf").apply { writeBytes("pdf-bytes".toByteArray()) }

        val scanner = FileScanner(exclusions = listOf("Android/data"))
        val scanned = scanner.scan(listOf(root)) {}
        assertEquals(1, scanned.size)
        assertEquals(doc.path, scanned[0].path)

        val destRoot = File(root, "MasarOrganized").path
        val trashRoot = File(root, ".MasarTrash")

        val plan = ActionExecutor.buildActionPlan(
            records = scanned,
            duplicates = emptyList(),
            qualityReports = emptyList(),
            destinationRoot = destRoot,
            structure = FolderStructure.BY_CATEGORY,
            deletionMode = DeletionMode.TRASH_BIN
        )
        assertEquals(1, plan.size)
        assertFalse(plan[0].approved)

        // Unapproved plan executes nothing
        assertTrue(ActionExecutor.execute(plan, trashRoot, dryRun = false).isEmpty())
        assertTrue(doc.exists())

        // Approved Dry-Run leaves disk untouched
        val approvedPlan = plan.map { it.copy(approved = true) }
        val dryLogs = ActionExecutor.execute(approvedPlan, trashRoot, dryRun = true)
        assertEquals(1, dryLogs.size)
        assertTrue(dryLogs[0].dryRun)
        assertTrue(doc.exists())

        // Approved Live Execution + Rollback
        val liveLogs = ActionExecutor.execute(approvedPlan, trashRoot, dryRun = false)
        assertEquals(1, liveLogs.size)
        assertFalse(doc.exists())
        assertTrue(File(liveLogs[0].targetPath).exists())

        assertTrue(ActionExecutor.rollback(liveLogs[0]))
        assertTrue(doc.exists())
        assertFalse(File(liveLogs[0].targetPath).exists())
    }

    @Test
    fun pinHashingAndVideoPresetsWork() {
        val h1 = AppLockManager.hashPin("1234")
        val h2 = AppLockManager.hashPin("1234")
        val h3 = AppLockManager.hashPin("9999")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertFalse(h1 == h3)

        assertEquals(720, VideoCompressionPreset.BALANCED_720P.targetHeight)
        assertEquals(480, VideoCompressionPreset.COMPACT_480P.targetHeight)
        assertEquals(360, VideoCompressionPreset.TINY_360P.targetHeight)
    }
}
