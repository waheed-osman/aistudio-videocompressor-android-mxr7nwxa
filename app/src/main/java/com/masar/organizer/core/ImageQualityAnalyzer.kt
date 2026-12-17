package com.masar.organizer.core

import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

object ImageQualityAnalyzer {

    /**
     * Pure-JVM Laplacian variance calculation over an 8-bit grayscale pixel buffer.
     * Higher variance = sharper edges; lower variance = blurry/out-of-focus image.
     */
    fun computeLaplacianVariance(gray: IntArray, width: Int, height: Int): Double {
        if (width < 3 || height < 3 || gray.size < width * height) return 0.0
        var sum = 0.0
        var sumSq = 0.0
        var count = 0

        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val idx = row + x
                val lap = (
                    gray[idx - width] +
                        gray[idx + width] +
                        gray[idx - 1] +
                        gray[idx + 1] -
                        4 * gray[idx]
                    ).toDouble()
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return max(0.0, sumSq / count - mean * mean)
    }

    fun evaluateMetrics(
        file: FileRecord,
        width: Int,
        height: Int,
        sharpnessScore: Double,
        minWidth: Int = 640,
        minHeight: Int = 480,
        minSharpness: Double = 85.0,
        minSizeBytes: Long = 40_960L
    ): ImageQualityReport {
        val roundedSharpness = (sharpnessScore * 10.0).roundToInt() / 10.0
        val ratio = ((width.toDouble() / max(height, 1).toDouble()) * 100.0).roundToInt() / 100.0
        val isLowRes = width < minWidth || height < minHeight
        val isBlurry = roundedSharpness < minSharpness
        val isTiny = file.sizeBytes < minSizeBytes

        val reasons = mutableListOf<String>()
        if (isLowRes) reasons.add("Low resolution (${width}x${height} < ${minWidth}x${minHeight})")
        if (isBlurry) reasons.add("Blurry focus (Laplacian $roundedSharpness < $minSharpness)")
        if (isTiny) reasons.add("Tiny compressed file (${file.sizeBytes / 1024} KB)")

        return ImageQualityReport(
            file = file,
            width = width,
            height = height,
            sharpnessScore = roundedSharpness,
            aspectRatio = ratio,
            isLowResolution = isLowRes,
            isBlurry = isBlurry,
            isTinyFile = isTiny,
            reasons = reasons
        )
    }

    fun inspectAndroidImage(
        file: FileRecord,
        minWidth: Int = 640,
        minHeight: Int = 480,
        minSharpness: Double = 85.0,
        minSizeBytes: Long = 40_960L
    ): ImageQualityReport? {
        val target = File(file.path)
        if (!target.exists()) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(target.path, boundsOpts)
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (origW / sampleSize > 480 || origH / sampleSize > 480) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = BitmapFactory.decodeFile(target.path, decodeOpts) ?: return null
        return try {
            val w = bmp.width
            val h = bmp.height
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            val gray = IntArray(w * h) { i ->
                val c = pixels[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            }
            val sharpness = computeLaplacianVariance(gray, w, h)
            evaluateMetrics(
                file = file,
                width = origW,
                height = origH,
                sharpnessScore = sharpness,
                minWidth = minWidth,
                minHeight = minHeight,
                minSharpness = minSharpness,
                minSizeBytes = minSizeBytes
            )
        } finally {
            bmp.recycle()
        }
    }
}
