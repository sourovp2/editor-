package com.example.videostudio.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.videostudio.model.CanvasBackgroundStyle
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.ColorCanvasConfig
import com.example.videostudio.model.OverlayCornerShape
import com.example.videostudio.model.OverlayLayerKind
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.TextAnimationType
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoOverlayLayer
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoVisualEffect
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared offline video frame compositor and color grading engine.
 * Supports 10 LUT/color presets, 8 KineMaster/Filmora visual effects, Pan & Zoom (Ken Burns),
 * Chroma Key green/blue screen removal, PIP Photo & Sticker layers, and animated Unicode text overlays.
 */
object VideoFrameCompositor {

    fun buildColorMatrix(grade: VideoColorGrade): ColorMatrix {
        val result = ColorMatrix()

        // 1. Preset base matrix (10 KineMaster/Filmora cinema presets)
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
            VideoFilterPreset.TEAL_ORANGE -> {
                val sat = ColorMatrix().apply { setSaturation(1.18f) }
                result.postConcat(sat)
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.16f, 0.04f, -0.06f, 0f, 6f,
                            -0.02f, 1.02f, 0.05f, 0f, 2f,
                            -0.06f, 0.08f, 1.12f, 0f, 8f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            VideoFilterPreset.GOLDEN_HOUR -> {
                val sat = ColorMatrix().apply { setSaturation(1.22f) }
                result.postConcat(sat)
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.18f, 0.08f, 0f, 0f, 12f,
                            0.02f, 1.06f, 0f, 0f, 5f,
                            0f, 0f, 0.78f, 0f, -10f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            VideoFilterPreset.CYBER_NEON -> {
                val sat = ColorMatrix().apply { setSaturation(1.42f) }
                result.postConcat(sat)
                result.postConcat(contrastMatrix(1.14f))
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.12f, 0f, 0.14f, 0f, -4f,
                            0f, 0.94f, 0.12f, 0f, 0f,
                            0.10f, 0.08f, 1.24f, 0f, 14f,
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
     * Procedurally renders a crisp Blank / Black / Solid / Multi-Color Gradient / Animated RGB
     * background frame at the requested output resolution. Zero external video file needed.
     */
    fun renderColorCanvasBitmap(
        config: ColorCanvasConfig,
        width: Int,
        height: Int,
        timelineMs: Long = 0L
    ): Bitmap {
        val safeW = width.coerceIn(64, 3840)
        val safeH = height.coerceIn(64, 3840)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawColorCanvasToCanvas(canvas, config, safeW.toFloat(), safeH.toFloat(), timelineMs)
        return bmp
    }

    fun drawColorCanvasToCanvas(
        canvas: Canvas,
        config: ColorCanvasConfig,
        width: Float,
        height: Float,
        timelineMs: Long = 0L
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (config.style) {
            CanvasBackgroundStyle.SOLID -> {
                canvas.drawColor(config.primaryColorArgb)
            }
            CanvasBackgroundStyle.LINEAR_GRADIENT -> {
                val rad = Math.toRadians(config.gradientAngleDeg.toDouble())
                val cx = width / 2f
                val cy = height / 2f
                val halfDiag = sqrt(width * width + height * height) * 0.52f
                val dx = (cos(rad) * halfDiag).toFloat()
                val dy = (sin(rad) * halfDiag).toFloat()
                paint.shader = LinearGradient(
                    cx - dx, cy - dy, cx + dx, cy + dy,
                    intArrayOf(config.primaryColorArgb, config.secondaryColorArgb, config.tertiaryColorArgb),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, paint)
            }
            CanvasBackgroundStyle.RADIAL_GLOW -> {
                val radius = max(width, height) * 0.72f
                paint.shader = RadialGradient(
                    width * 0.5f, height * 0.45f, radius.coerceAtLeast(1f),
                    intArrayOf(config.primaryColorArgb, config.secondaryColorArgb, config.tertiaryColorArgb),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, paint)
            }
            CanvasBackgroundStyle.ANIMATED_MULTICOLOR -> {
                val phase = (timelineMs / 1000.0) * 0.75
                val dynamicAngleDeg = config.gradientAngleDeg + (sin(phase) * 48.0).toFloat()
                val rad = Math.toRadians(dynamicAngleDeg.toDouble())
                val cx = width / 2f
                val cy = height / 2f
                val halfDiag = sqrt(width * width + height * height) * 0.56f
                val dx = (cos(rad) * halfDiag).toFloat()
                val dy = (sin(rad) * halfDiag).toFloat()
                paint.shader = LinearGradient(
                    cx - dx, cy - dy, cx + dx, cy + dy,
                    intArrayOf(config.primaryColorArgb, config.secondaryColorArgb, config.tertiaryColorArgb),
                    floatArrayOf(0f, (0.5f + 0.16f * sin(phase * 1.3)).toFloat().coerceIn(0.25f, 0.75f), 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, paint)

                // Soft drifting multi-color aurora orb overlay
                val orbX = width * (0.5f + 0.24f * cos(phase * 0.9).toFloat())
                val orbY = height * (0.5f + 0.22f * sin(phase * 1.1).toFloat())
                val orbRadius = max(width, height) * 0.55f
                val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        orbX, orbY, orbRadius.coerceAtLeast(1f),
                        intArrayOf(
                            Color.argb(135, Color.red(config.tertiaryColorArgb), Color.green(config.tertiaryColorArgb), Color.blue(config.tertiaryColorArgb)),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width, height, orbPaint)
            }
        }
    }

    /**
     * Draws a single video frame onto an output Canvas with Fit/Fill/Blur BG,
     * extra user rotation, horizontal/vertical flip, Pan & Zoom (Ken Burns),
     * Chroma Key green/blue screen removal, color grading, Visual FX, and Vignette.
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
        clearCanvasFirst: Boolean = true,
        clipProgressNorm: Float = 0f,
        timelineMs: Long = 0L,
        extraScale: Float = 1f,
        clipWipeWidthPx: Float? = null
    ) {
        if (clearCanvasFirst) {
            canvas.drawColor(Color.BLACK)
        }

        val workingBitmap = if (clip.chromaKeyEnabled) {
            applyChromaKey(sourceBitmap, clip.chromaKeyColorArgb, clip.chromaKeyTolerance)
        } else {
            sourceBitmap
        }
        val shouldRecycleWorking = workingBitmap !== sourceBitmap

        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
                if (!clip.colorGrade.isIdentity) {
                    colorFilter = ColorMatrixColorFilter(buildColorMatrix(clip.colorGrade))
                }
            }

            canvas.save()
            if (clipWipeWidthPx != null) {
                canvas.clipRect(0f, 0f, clipWipeWidthPx.coerceIn(0f, destWidth.toFloat()), destHeight.toFloat())
            }
            if (slideOffsetX != 0f) {
                canvas.translate(slideOffsetX, 0f)
            }

            // Compute Pan & Zoom (Ken Burns) scale & translation
            val pz = clip.panZoomPreset
            val t = clipProgressNorm.coerceIn(0f, 1f)
            val pzScale = (pz.startScale + (pz.endScale - pz.startScale) * t) * extraScale
            val pzPanX = (pz.startPanX + (pz.endPanX - pz.startPanX) * t) * destWidth

            // Optional blurred background for mismatched aspect ratios
            if (fitMode == CanvasFitMode.BLUR_BACKGROUND && !clip.chromaKeyEnabled) {
                val blurred = createFastBlurBitmap(workingBitmap)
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

            // Apply Visual Effects that transform or replace the bitmap before/during draw
            val fx = clip.visualEffect
            val intensity = clip.effectIntensity.coerceIn(0.1f, 1f)
            val fgMatrix = buildTransformMatrix(
                srcW = workingBitmap.width.toFloat(),
                srcH = workingBitmap.height.toFloat(),
                dstW = destWidth.toFloat(),
                dstH = destHeight.toFloat(),
                extraRotationDeg = clip.extraRotationDegrees,
                flipH = clip.flipHorizontal,
                flipV = clip.flipVertical,
                fillCrop = fitMode == CanvasFitMode.FILL_CROP,
                extraScale = pzScale,
                panOffsetX = pzPanX
            )

            when (fx) {
                VideoVisualEffect.PIXEL_MOSAIC -> {
                    val blocks = (38 - (intensity * 26f)).roundToInt().coerceIn(10, 48)
                    val tinyH = max(8, (blocks * workingBitmap.height / workingBitmap.width.coerceAtLeast(1)))
                    val mosaic = Bitmap.createScaledBitmap(workingBitmap, blocks, tinyH, false)
                    val mosaicMatrix = buildTransformMatrix(
                        srcW = mosaic.width.toFloat(),
                        srcH = mosaic.height.toFloat(),
                        dstW = destWidth.toFloat(),
                        dstH = destHeight.toFloat(),
                        extraRotationDeg = clip.extraRotationDegrees,
                        flipH = clip.flipHorizontal,
                        flipV = clip.flipVertical,
                        fillCrop = fitMode == CanvasFitMode.FILL_CROP,
                        extraScale = pzScale,
                        panOffsetX = pzPanX
                    )
                    val crispPaint = Paint(paint).apply { isFilterBitmap = false }
                    canvas.drawBitmap(mosaic, mosaicMatrix, crispPaint)
                    mosaic.recycle()
                }
                VideoVisualEffect.MIRROR_SPLIT -> {
                    // Left half normal
                    canvas.save()
                    canvas.clipRect(0f, 0f, destWidth / 2f, destHeight.toFloat())
                    canvas.drawBitmap(workingBitmap, fgMatrix, paint)
                    canvas.restore()
                    // Right half mirrored horizontally around center
                    canvas.save()
                    canvas.clipRect(destWidth / 2f, 0f, destWidth.toFloat(), destHeight.toFloat())
                    canvas.scale(-1f, 1f, destWidth / 2f, destHeight / 2f)
                    canvas.drawBitmap(workingBitmap, fgMatrix, paint)
                    canvas.restore()
                }
                VideoVisualEffect.GLITCH_RGB -> {
                    canvas.drawBitmap(workingBitmap, fgMatrix, paint)
                    val phase = sin(timelineMs / 55.0).toFloat()
                    val offsetPx = (6f + intensity * 18f) * (0.65f + 0.35f * phase)
                    val redPaint = Paint(paint).apply {
                        this.alpha = ((alpha * 0.42f * intensity) * 255f).roundToInt()
                        colorFilter = PorterDuffColorFilter(Color.rgb(255, 45, 95), PorterDuff.Mode.ADD)
                    }
                    val cyanPaint = Paint(paint).apply {
                        this.alpha = ((alpha * 0.42f * intensity) * 255f).roundToInt()
                        colorFilter = PorterDuffColorFilter(Color.rgb(0, 235, 255), PorterDuff.Mode.ADD)
                    }
                    canvas.save()
                    canvas.translate(-offsetPx, 0f)
                    canvas.drawBitmap(workingBitmap, fgMatrix, redPaint)
                    canvas.restore()
                    canvas.save()
                    canvas.translate(offsetPx, 0f)
                    canvas.drawBitmap(workingBitmap, fgMatrix, cyanPaint)
                    canvas.restore()
                    // Glitch horizontal slice bar
                    val barY = ((timelineMs / 19L) % destHeight.coerceAtLeast(1)).toFloat()
                    val barPaint = Paint().apply {
                        color = Color.argb((75 * intensity).roundToInt(), 0, 240, 255)
                    }
                    canvas.drawRect(0f, barY, destWidth.toFloat(), barY + 6f + 8f * intensity, barPaint)
                }
                VideoVisualEffect.DREAMY_BLOOM -> {
                    canvas.drawBitmap(workingBitmap, fgMatrix, paint)
                    val glow = createFastBlurBitmap(workingBitmap)
                    val glowMatrix = buildTransformMatrix(
                        srcW = glow.width.toFloat(),
                        srcH = glow.height.toFloat(),
                        dstW = destWidth.toFloat(),
                        dstH = destHeight.toFloat(),
                        extraRotationDeg = clip.extraRotationDegrees,
                        flipH = clip.flipHorizontal,
                        flipV = clip.flipVertical,
                        fillCrop = fitMode == CanvasFitMode.FILL_CROP,
                        extraScale = pzScale,
                        panOffsetX = pzPanX
                    )
                    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        this.alpha = ((alpha * 0.48f * intensity) * 255f).roundToInt()
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                    }
                    canvas.drawBitmap(glow, glowMatrix, glowPaint)
                    glow.recycle()
                }
                else -> {
                    canvas.drawBitmap(workingBitmap, fgMatrix, paint)
                }
            }

            // Post-draw screen-space effects (VHS scanlines, Beat Flash, Cinema Vignette)
            if (fx == VideoVisualEffect.RETRO_VHS) {
                val scanPaint = Paint().apply {
                    color = Color.argb((65 * intensity).roundToInt(), 0, 0, 0)
                    strokeWidth = max(1.5f, destHeight / 320f)
                }
                val step = max(4f, destHeight / 110f)
                var y = 0f
                while (y < destHeight) {
                    canvas.drawLine(0f, y, destWidth.toFloat(), y, scanPaint)
                    y += step
                }
                // Warm VHS tint strip
                val tintPaint = Paint().apply {
                    color = Color.argb((26 * intensity).roundToInt(), 255, 195, 120)
                }
                canvas.drawRect(0f, 0f, destWidth.toFloat(), destHeight.toFloat(), tintPaint)
            } else if (fx == VideoVisualEffect.FLASH_BEAT) {
                // Smooth rhythmic flash pulse every 500ms (120 BPM beat)
                val beatPhase = (timelineMs % 500L) / 500f
                val flashStrength = ((1f - beatPhase).pow(3.2f) * 0.65f * intensity * alpha).coerceIn(0f, 0.8f)
                if (flashStrength > 0.02f) {
                    val flashPaint = Paint().apply {
                        color = Color.argb((flashStrength * 255f).roundToInt(), 255, 255, 255)
                    }
                    canvas.drawRect(0f, 0f, destWidth.toFloat(), destHeight.toFloat(), flashPaint)
                }
            }

            val vignetteStrength = max(
                clip.colorGrade.vignette.coerceIn(0f, 1f),
                if (fx == VideoVisualEffect.VIGNETTE_DARK) 0.72f * intensity else 0f
            )
            if (vignetteStrength > 0.01f) {
                drawVignette(canvas, destWidth, destHeight, vignetteStrength * alpha)
            }

            canvas.restore()
        } finally {
            if (shouldRecycleWorking) {
                workingBitmap.recycle()
            }
        }
    }

    /**
     * Renders active PIP Image Overlays (with Rounded/Circle mask & optional Chroma Key)
     * and Sticker / Emoji Layers at timelineMs.
     */
    fun drawOverlayLayers(
        canvas: Canvas,
        width: Int,
        height: Int,
        timelineMs: Long,
        layers: List<VideoOverlayLayer>
    ) {
        val active = layers.filter { timelineMs in it.startMs..it.endMs }
        if (active.isEmpty()) return

        val baseDim = min(width, height).toFloat()
        for (layer in active) {
            val cx = layer.posXNorm.coerceIn(0.05f, 0.95f) * width
            val cy = layer.posYNorm.coerceIn(0.05f, 0.95f) * height
            val alphaInt = (layer.opacity.coerceIn(0.1f, 1f) * 255f).roundToInt()

            canvas.save()
            canvas.translate(cx, cy)
            if (layer.rotationDeg != 0f) {
                canvas.rotate(layer.rotationDeg)
            }

            when (layer.kind) {
                OverlayLayerKind.STICKER -> {
                    val textSize = (baseDim * 0.28f * layer.scale.coerceIn(0.15f, 1.4f)).coerceIn(28f, baseDim * 0.55f)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.textSize = textSize
                        this.textAlign = Paint.Align.CENTER
                        this.alpha = alphaInt
                        setShadowLayer(8f, 0f, 4f, Color.argb((alphaInt * 0.55f).roundToInt(), 0, 0, 0))
                    }
                    val fm = paint.fontMetrics
                    val baselineY = -(fm.ascent + fm.descent) / 2f
                    canvas.drawText(layer.stickerGlyph, 0f, baselineY, paint)
                }
                OverlayLayerKind.IMAGE -> {
                    val path = layer.imagePath
                    if (!path.isNullOrBlank() && File(path).exists()) {
                        val rawBmp = decodeOverlayBitmapBounded(path, (width * 0.7f).roundToInt().coerceAtLeast(320))
                        if (rawBmp != null) {
                            val bmp = if (layer.chromaKeyEnabled) {
                                applyChromaKey(rawBmp, layer.chromaKeyColorArgb, layer.chromaKeyTolerance)
                            } else rawBmp
                            try {
                                val targetMax = baseDim * layer.scale.coerceIn(0.15f, 1.4f)
                                val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                                val drawW: Float
                                val drawH: Float
                                if (aspect >= 1f) {
                                    drawW = targetMax
                                    drawH = targetMax / aspect
                                } else {
                                    drawH = targetMax
                                    drawW = targetMax * aspect
                                }
                                val dstRect = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)

                                val clipPath = Path()
                                when (layer.cornerShape) {
                                    OverlayCornerShape.RECT -> clipPath.addRect(dstRect, Path.Direction.CW)
                                    OverlayCornerShape.ROUNDED -> {
                                        val r = min(drawW, drawH) * 0.14f
                                        clipPath.addRoundRect(dstRect, r, r, Path.Direction.CW)
                                    }
                                    OverlayCornerShape.CIRCLE -> {
                                        val rad = min(drawW, drawH) / 2f
                                        clipPath.addCircle(0f, 0f, rad, Path.Direction.CW)
                                    }
                                }
                                canvas.clipPath(clipPath)
                                val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                    alpha = alphaInt
                                }
                                canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), dstRect, imgPaint)
                            } finally {
                                if (bmp !== rawBmp) bmp.recycle()
                                rawBmp.recycle()
                            }
                        }
                    }
                }
            }
            canvas.restore()
        }
    }

    /**
     * Draws all active Text, Subtitle, Lower-Third, and Watermark overlays at timelineMs
     * with KineMaster/Filmora entrance animations (Fade, Pop, Slide Up, Typewriter).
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
            val elapsedMs = (timelineMs - overlay.startMs).coerceAtLeast(0L)
            val remainingMs = (overlay.endMs - timelineMs).coerceAtLeast(0L)
            val durMs = overlay.durationMs.coerceAtLeast(300L)

            var animAlpha = 1f
            var animScale = 1f
            var animOffsetY = 0f
            var displayText = overlay.text

            when (overlay.animation) {
                TextAnimationType.NONE -> Unit
                TextAnimationType.FADE_IN -> {
                    val inAlpha = (elapsedMs / 380f).coerceIn(0f, 1f)
                    val outAlpha = (remainingMs / 240f).coerceIn(0f, 1f)
                    animAlpha = min(inAlpha, outAlpha)
                }
                TextAnimationType.POP_SCALE -> {
                    val p = (elapsedMs / 340f).coerceIn(0f, 1f)
                    // Spring-like overshoot curve
                    animScale = if (p < 0.7f) {
                        0.5f + (p / 0.7f) * 0.62f
                    } else {
                        1.12f - ((p - 0.7f) / 0.3f) * 0.12f
                    }
                    animAlpha = (elapsedMs / 180f).coerceIn(0f, 1f)
                }
                TextAnimationType.SLIDE_UP -> {
                    val p = (elapsedMs / 380f).coerceIn(0f, 1f)
                    val ease = 1f - (1f - p).pow(3)
                    animOffsetY = (1f - ease) * (42f * scaleFactor)
                    animAlpha = ease
                }
                TextAnimationType.TYPEWRITER -> {
                    val revealWindow = (durMs * 0.65f).coerceAtLeast(300f)
                    val frac = (elapsedMs / revealWindow).coerceIn(0f, 1f)
                    val charCount = max(1, (overlay.text.length * frac).roundToInt())
                    displayText = overlay.text.take(charCount)
                }
            }

            val pxSize = (overlay.fontSizeSp * scaleFactor).coerceIn(18f, height * 0.14f)
            textPaint.textSize = pxSize
            textPaint.color = overlay.textColorArgb
            textPaint.alpha = (Color.alpha(overlay.textColorArgb) * animAlpha).roundToInt().coerceIn(0, 255)
            textPaint.typeface = when (overlay.style) {
                TextOverlayStyle.TITLE, TextOverlayStyle.LOWER_THIRD -> Typeface.DEFAULT_BOLD
                TextOverlayStyle.SUBTITLE, TextOverlayStyle.WATERMARK -> Typeface.DEFAULT
            }
            if (overlay.hasShadow) {
                textPaint.setShadowLayer(
                    4f * scaleFactor,
                    0f,
                    2f * scaleFactor,
                    Color.argb((190 * animAlpha).roundToInt(), 0, 0, 0)
                )
            } else {
                textPaint.clearShadowLayer()
            }

            val cx = overlay.posXNorm.coerceIn(0.08f, 0.92f) * width
            val cy = overlay.posYNorm.coerceIn(0.08f, 0.94f) * height + animOffsetY
            val lines = displayText.split("\n").take(3)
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

            canvas.save()
            if (animScale != 1f) {
                canvas.scale(animScale, animScale, cx, cy)
            }

            if (Color.alpha(overlay.bgColorArgb) > 0 && overlay.style != TextOverlayStyle.WATERMARK) {
                bgPaint.color = overlay.bgColorArgb
                bgPaint.alpha = (Color.alpha(overlay.bgColorArgb) * animAlpha).roundToInt().coerceIn(0, 255)
                val radius = if (overlay.style == TextOverlayStyle.LOWER_THIRD) 6f * scaleFactor else 12f * scaleFactor
                canvas.drawRoundRect(boxRect, radius, radius, bgPaint)
            }

            val startBaselineY = cy - totalTextHeight / 2f - fm.ascent
            lines.forEachIndexed { idx, line ->
                canvas.drawText(line, cx, startBaselineY + idx * lineHeight, textPaint)
            }
            canvas.restore()
        }
    }

    /**
     * Real Chroma Key (Green / Blue / Custom Screen Removal) with soft feathering edge
     * so subjects blend smoothly without harsh jagged halos.
     */
    fun applyChromaKey(source: Bitmap, keyColorArgb: Int, tolerance: Float): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val kr = Color.red(keyColorArgb)
        val kg = Color.green(keyColorArgb)
        val kb = Color.blue(keyColorArgb)
        val maxDist = (tolerance.coerceIn(0.08f, 0.85f) * 441.67f)
        val softEdge = maxDist * 1.28f

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF

            val dr = r - kr
            val dg = g - kg
            val db = b - kb
            val dist = sqrt((dr * dr + dg * dg + db * db).toDouble()).toFloat()

            if (dist <= maxDist) {
                pixels[i] = 0x00000000
            } else if (dist < softEdge) {
                val edgeAlpha = (((dist - maxDist) / (softEdge - maxDist)) * a).roundToInt().coerceIn(0, 255)
                pixels[i] = (edgeAlpha shl 24) or (c and 0x00FFFFFF)
            }
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun drawVignette(canvas: Canvas, width: Int, height: Int, strength: Float) {
        val radius = max(width, height) * 0.72f
        val edgeAlpha = (strength.coerceIn(0f, 1f) * 215f).roundToInt()
        val gradient = RadialGradient(
            width / 2f,
            height / 2f,
            radius.coerceAtLeast(1f),
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gradient }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vPaint)
    }

    private fun decodeOverlayBitmapBounded(path: String, maxDim: Int): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    private fun buildTransformMatrix(
        srcW: Float,
        srcH: Float,
        dstW: Float,
        dstH: Float,
        extraRotationDeg: Int,
        flipH: Boolean,
        flipV: Boolean,
        fillCrop: Boolean,
        extraScale: Float = 1f,
        panOffsetX: Float = 0f
    ): Matrix {
        val normRot = ((extraRotationDeg % 360) + 360) % 360
        val effectiveW = if (normRot % 180 != 0) srcH else srcW
        val effectiveH = if (normRot % 180 != 0) srcW else srcH

        val scaleXRatio = dstW / effectiveW.coerceAtLeast(1f)
        val scaleYRatio = dstH / effectiveH.coerceAtLeast(1f)
        val uniformScale = (if (fillCrop) max(scaleXRatio, scaleYRatio) else min(scaleXRatio, scaleYRatio)) * extraScale

        return Matrix().apply {
            postTranslate(-srcW / 2f, -srcH / 2f)
            if (normRot != 0) postRotate(normRot.toFloat())
            postScale(
                if (flipH) -uniformScale else uniformScale,
                if (flipV) -uniformScale else uniformScale
            )
            postTranslate(dstW / 2f + panOffsetX, dstH / 2f)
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
