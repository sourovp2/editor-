package com.example.photostudio.selection

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

data class SubjectCutoutResult(
    val bitmap: Bitmap,
    val usedMlSegmentation: Boolean,
    val methodLabel: String
)

/**
 * 100% On-Device Smart Subject Background Remover.
 * Uses bundled offline ML Kit Selfie Segmentation (portrait/human subjects) with smooth
 * alpha feathering, and gracefully falls back to pure-Kotlin edge flood-fill segmentation
 * for product photos, graphics, or headless test environments.
 */
object SmartSubjectRemover {

    suspend fun removeBackgroundSmart(
        source: Bitmap,
        fallbackSensitivity: Int = 42
    ): SubjectCutoutResult = withContext(Dispatchers.Default) {
        val mlResult = runCatching { segmentWithMlKit(source) }.getOrNull()
        if (mlResult != null) {
            SubjectCutoutResult(
                bitmap = mlResult,
                usedMlSegmentation = true,
                methodLabel = "On-Device ML Subject Cutout"
            )
        } else {
            val fallback = SelectionEngine.removeBackgroundOffline(source, sensitivity = fallbackSensitivity)
            SubjectCutoutResult(
                bitmap = fallback,
                usedMlSegmentation = false,
                methodLabel = "Offline Backdrop Cutout"
            )
        }
    }

    private suspend fun segmentWithMlKit(source: Bitmap): Bitmap? {
        val safeSource = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)
        try {
            val inputImage = InputImage.fromBitmap(safeSource, 0)
            val mask = suspendCancellableCoroutine { cont ->
                segmenter.process(inputImage)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result)
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }
            return applyConfidenceMask(safeSource, mask.buffer, mask.width, mask.height)
        } finally {
            runCatching { segmenter.close() }
            if (safeSource !== source) safeSource.recycle()
        }
    }

    /**
     * Applies a float confidence mask [0f..1f] to [source], returning null if no meaningful
     * foreground subject was detected (<2% or >98.5% coverage) so caller can fall back cleanly.
     */
    internal fun applyConfidenceMask(
        source: Bitmap,
        maskBuffer: ByteBuffer,
        maskWidth: Int,
        maskHeight: Int
    ): Bitmap? {
        if (maskWidth <= 0 || maskHeight <= 0) return null
        val srcW = source.width
        val srcH = source.height
        val maskFloats = FloatArray(maskWidth * maskHeight)
        maskBuffer.rewind()
        var foregroundCount = 0
        for (i in maskFloats.indices) {
            val conf = if (maskBuffer.remaining() >= 4) maskBuffer.float else 0f
            maskFloats[i] = conf
            if (conf >= 0.5f) foregroundCount++
        }
        val ratio = foregroundCount.toFloat() / maskFloats.size.toFloat()
        if (ratio < 0.02f || ratio > 0.985f) {
            return null
        }

        val pixels = IntArray(srcW * srcH)
        source.getPixels(pixels, 0, srcW, 0, 0, srcW, srcH)

        val scaleX = maskWidth.toFloat() / srcW.toFloat()
        val scaleY = maskHeight.toFloat() / srcH.toFloat()

        for (y in 0 until srcH) {
            val my = (y * scaleY).toInt().coerceIn(0, maskHeight - 1)
            val maskRow = my * maskWidth
            val dstRow = y * srcW
            for (x in 0 until srcW) {
                val mx = (x * scaleX).toInt().coerceIn(0, maskWidth - 1)
                val conf = maskFloats[maskRow + mx]
                // Smooth feathered ramp between 0.30 and 0.72 confidence for natural hair/edges
                val alphaFactor = ((conf - 0.30f) / 0.42f).coerceIn(0f, 1f)
                val px = pixels[dstRow + x]
                val origA = (px ushr 24) and 0xFF
                val newA = (origA * alphaFactor).roundToInt().coerceIn(0, 255)
                pixels[dstRow + x] = if (newA == 0) 0 else (newA shl 24) or (px and 0x00FFFFFF)
            }
        }

        return Bitmap.createBitmap(srcW, srcH, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, srcW, 0, 0, srcW, srcH)
        }
    }
}
