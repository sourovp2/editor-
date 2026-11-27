package com.example.videostudio.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoTextOverlay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shared offline video frame compositor and color grading engine.
 * Used identically for live Compose preview color matrices and for the Universal MP4 Exporter.
 */
object VideoFrameCompositor {

    fun buildColorMatrix(grade: VideoColorGrade): ColorMatrix {
        val result = ColorMatrix()

        // 1. Preset base matrix
        when (grade.preset) {
            VideoFilterPreset.NONE -> Unit
            VideoFilterPreset.CINEMATIC -> {
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.08f, 0f, 0f, 0f, -6f,
                            0f, 1.02f, 0f, 0f, -4f,
                            0f, 0f, 1.10f, 0f, 8f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            VideoFilterPreset.VIVID -> {
                val sat = ColorMatrix().apply { setSaturation(1.38f) }
                result.postConcat(sat)
                result.postConcat(contrastMatrix(1.10f))
            }
            VideoFilterPreset.WARM_SUNSET -> {
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.14f, 0.03f, 0f, 0f, 8f,
                            0f, 1.03f, 0f, 0f, 2f,
                            0f, 0f, 0.86f, 0f, -8f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            VideoFilterPreset.COOL_BLUE -> {
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.90f, 0f, 0f, 0f, -6f,
                            0f, 1.01f, 0f, 0f, 2f,
                            0f, 0.04f, 1.16f, 0f, 10f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            VideoFilterPreset.NOIR_BW -> {
                val bw = ColorMatrix().apply { setSaturation(0f) }
                result.postConcat(bw)
                result.postConcat(contrastMatrix(1.24f))
            }
            VideoFilterPreset.VINTAGE_FILM -> {
                val sat = ColorMatrix().apply { setSaturation(0.76f) }
                result.postConcat(sat)
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.06f, 0.05f, 0f, 0f, 10f,
                            0.02f, 1.00f, 0f, 0f, 6f,
                            0f, 0f, 0.84f, 0f, 12f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }

        // 2. Saturation
        if (grade.saturation != 1f) {
            val sat = ColorMatrix().apply { setSaturation(grade.saturation.coerceIn(0f, 2f)) }
            result.postConcat(sat)
        }

        // 3. Contrast
        if (grade.contrast != 1f) {
            result.postConcat(contrastMatrix(grade.contrast.coerceIn(0.4f, 2f)))
        }

        // 4. Brightness
        if (grade.brightness != 0f) {
            val shift = grade.brightness.coerceIn(-0.5f, 0.5f) * 255f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, shift,
                        0f, 1f, 0f, 0f, shift,
                        0f, 0f, 1f, 0f, shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // 5. Temperature (-1 cool .. +1 warm)
        if (grade.temperature != 0f) {
            val t = grade.temperature.coerceIn(-1f, 1f)
            val rScale = 1f + t * 0.16f
            val bScale = 1f - t * 0.16f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        rScale, 0f, 0f, 0f, t * 14f,
                        0f, 1f, 0f, 0f, 0f,
                        0f, 0f, bScale, 0f, -t * 14f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        return result
    }

    fun buildComposeColorMatrixValues(grade: VideoColorGrade): FloatArray =
        buildColorMatrix(grade).array.copyOf()

    private fun contrastMatrix(c: Float): ColorMatrix {
        val translate = (-0.5f * c + 0.5f) * 255f
        return ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    /**
     * Draws a single video frame onto an output Canvas with Fit/Fill/Blur BG,
     * extra user rotation, horizontal/vertical flip, color grading, and transition alpha/slide.
     */
    fun drawFrameToCanvas(
        canvas: Canvas,
        sourceBitmap: Bitmap,
        destWidth: Int,
        destHeight: Int,
        clip: VideoClip,
        fitMode: CanvasFitMode,
        alpha: Float = 1f,
        slideOffsetX: Float = 0f,
        clearCanvasFirst: Boolean = true
    ) {
        if (clearCanvasFirst) {
            canvas.drawColor(Color.BLACK)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
            if (!clip.colorGrade.isIdentity) {
                colorFilter = ColorMatrixColorFilter(buildColorMatrix(clip.colorGrade))
            }
        }

        canvas.save()
        if (slideOffsetX != 0f) {
            canvas.translate(slideOffsetX, 0f)
        }

        // Optional blurred background for mismatched aspect ratios (e.g. horizontal clip in 9:16 Reels)
        if (fitMode == CanvasFitMode.BLUR_BACKGROUND) {
            val blurred = createFastBlurBitmap(sourceBitmap)
            val bgMatrix = buildTransformMatrix(
                srcW = blurred.width.toFloat(),
                srcH = blurred.height.toFloat(),
                dstW = destWidth.toFloat(),
                dstH = destHeight.toFloat(),
                extraRotationDeg = clip.extraRotationDegrees,
                flipH = clip.flipHorizontal,
                flipV = clip.flipVertical,
                fillCrop = true
            )
            val bgPaint = Paint(paint).apply {
                this.alpha = ((alpha.coerceIn(0f, 1f) * 0.65f) * 255f).roundToInt()
            }
            canvas.drawBitmap(blurred, bgMatrix, bgPaint)
            blurred.recycle()
        }

        val fgMatrix = buildTransformMatrix(
            srcW = sourceBitmap.width.toFloat(),
            srcH = sourceBitmap.height.toFloat(),
            dstW = destWidth.toFloat(),
            dstH = destHeight.toFloat(),
            extraRotationDeg = clip.extraRotationDegrees,
            flipH = clip.flipHorizontal,
            flipV = clip.flipVertical,
            fillCrop = fitMode == CanvasFitMode.FILL_CROP
        )
        canvas.drawBitmap(sourceBitmap, fgMatrix, paint)
        canvas.restore()
    }

    /**
     * Draws all active Text, Subtitle, Lower-Third, and Watermark overlays at timelineMs.
     * Supports full Unicode (Bengali, English, Hindi, etc.) via Android system Typeface.
     */
    fun drawTextOverlays(
        canvas: Canvas,
        width: Int,
        height: Int,
        timelineMs: Long,
        overlays: List<VideoTextOverlay>
    ) {
        val active = overlays.filter { it.text.isNotBlank() && timelineMs in it.startMs..it.endMs }
        if (active.isEmpty()) return

        val scaleFactor = min(width, height) / 360f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        for (overlay in active) {
            val pxSize = (overlay.fontSizeSp * scaleFactor).coerceIn(18f, height * 0.14f)
            textPaint.textSize = pxSize
            textPaint.color = overlay.textColorArgb
            textPaint.typeface = when (overlay.style) {
                TextOverlayStyle.TITLE, TextOverlayStyle.LOWER_THIRD -> Typeface.DEFAULT_BOLD
                TextOverlayStyle.SUBTITLE, TextOverlayStyle.WATERMARK -> Typeface.DEFAULT
            }
            if (overlay.hasShadow) {
                textPaint.setShadowLayer(4f * scaleFactor, 0f, 2f * scaleFactor, Color.argb(190, 0, 0, 0))
            } else {
                textPaint.clearShadowLayer()
            }

            val cx = overlay.posXNorm.coerceIn(0.08f, 0.92f) * width
            val cy = overlay.posYNorm.coerceIn(0.08f, 0.94f) * height
            val lines = overlay.text.split("\n").take(3)
            val fm = textPaint.fontMetrics
            val lineHeight = (fm.descent - fm.ascent) * 1.15f
            val maxLineWidth = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f
            val totalTextHeight = lineHeight * lines.size

            val padX = 14f * scaleFactor
            val padY = 8f * scaleFactor
            val boxRect = RectF(
                cx - maxLineWidth / 2f - padX,
                cy - totalTextHeight / 2f - padY,
                cx + maxLineWidth / 2f + padX,
                cy + totalTextHeight / 2f + padY
            )

            if (Color.alpha(overlay.bgColorArgb) > 0 && overlay.style != TextOverlayStyle.WATERMARK) {
                bgPaint.color = overlay.bgColorArgb
                val radius = if (overlay.style == TextOverlayStyle.LOWER_THIRD) 6f * scaleFactor else 12f * scaleFactor
                canvas.drawRoundRect(boxRect, radius, radius, bgPaint)
            }

            val startBaselineY = cy - totalTextHeight / 2f - fm.ascent
            lines.forEachIndexed { idx, line ->
                canvas.drawText(line, cx, startBaselineY + idx * lineHeight, textPaint)
            }
        }
    }

    private fun buildTransformMatrix(
        srcW: Float,
        srcH: Float,
        dstW: Float,
        dstH: Float,
        extraRotationDeg: Int,
        flipH: Boolean,
        flipV: Boolean,
        fillCrop: Boolean
    ): Matrix {
        val normRot = ((extraRotationDeg % 360) + 360) % 360
        val effectiveW = if (normRot % 180 != 0) srcH else srcW
        val effectiveH = if (normRot % 180 != 0) srcW else srcH

        val scaleXRatio = dstW / effectiveW.coerceAtLeast(1f)
        val scaleYRatio = dstH / effectiveH.coerceAtLeast(1f)
        val uniformScale = if (fillCrop) max(scaleXRatio, scaleYRatio) else min(scaleXRatio, scaleYRatio)

        return Matrix().apply {
            postTranslate(-srcW / 2f, -srcH / 2f)
            if (normRot != 0) postRotate(normRot.toFloat())
            postScale(
                if (flipH) -uniformScale else uniformScale,
                if (flipV) -uniformScale else uniformScale
            )
            postTranslate(dstW / 2f, dstH / 2f)
        }
    }

    /**
     * Ultra-lightweight downscale + multi-pass box blur that runs in <2ms even on 4GB RAM devices.
     */
    private fun createFastBlurBitmap(source: Bitmap): Bitmap {
        val tinyW = 48
        val tinyH = max(24, (48f * source.height / source.width.coerceAtLeast(1)).roundToInt().coerceAtMost(96))
        val small = Bitmap.createScaledBitmap(source, tinyW, tinyH, true)
        val pixels = IntArray(tinyW * tinyH)
        small.getPixels(pixels, 0, tinyW, 0, 0, tinyW, tinyH)
        val temp = IntArray(pixels.size)

        // 2 passes of 3x3 box blur on the tiny 48px buffer -> smooth creamy bokeh when upscaled
        repeat(2) {
            for (y in 0 until tinyH) {
                for (x in 0 until tinyW) {
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    for (dy in -1..1) {
                        val ny = (y + dy).coerceIn(0, tinyH - 1)
                        for (dx in -1..1) {
                            val nx = (x + dx).coerceIn(0, tinyW - 1)
                            val c = pixels[ny * tinyW + nx]
                            r += (c shr 16) and 0xFF
                            g += (c shr 8) and 0xFF
                            b += c and 0xFF
                            count++
                        }
                    }
                    temp[y * tinyW + x] = Color.rgb(r / count, g / count, b / count)
                }
            }
            System.arraycopy(temp, 0, pixels, 0, pixels.size)
        }
        small.setPixels(pixels, 0, tinyW, 0, 0, tinyW, tinyH)
        return small
    }
}
