package com.example.photostudio.filter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class FilterPreset(val label: String) {
    NONE("Original"),
    GAUSSIAN_BLUR("Gaussian Blur"),
    MOTION_BLUR("Motion Blur"),
    RADIAL_BLUR("Radial Blur"),
    LENS_BLUR("Lens Blur"),
    SHARPEN("Sharpen"),
    UNSHARP_MASK("Unsharp Mask"),
    GLOW("Soft Glow"),
    DROP_SHADOW("Drop Shadow"),
    INNER_SHADOW("Inner Shadow"),
    EMBOSS("Emboss"),
    GRAYSCALE("Grayscale"),
    SEPIA("Sepia"),
    VINTAGE("Vintage"),
    CINEMATIC("Cinematic"),
    DUOTONE("Duotone"),
    PIXELATE("Pixelate"),
    POSTERIZE("Posterize")
}

data class FilterConfig(
    val preset: FilterPreset = FilterPreset.NONE,
    val intensity: Float = 0.7f, // 0..1
    val radius: Float = 8f,      // 1..30
    val duotoneDarkColor: Int = 0xFF18222F.toInt(),
    val duotoneLightColor: Int = 0xFF4EDBA9.toInt()
)

/**
 * Pure Kotlin/Android on-device Filter & Effects Engine implementing all 17 artistic,
 * optical blur, sharpening, shadow, and stylistic filters off the main thread.
 */
object FilterEngine {

    fun applyFilter(source: Bitmap, config: FilterConfig): Bitmap {
        if (config.preset == FilterPreset.NONE || config.intensity <= 0.01f) {
            return source.copy(Bitmap.Config.ARGB_8888, true)
        }
        val filtered = when (config.preset) {
            FilterPreset.NONE -> source.copy(Bitmap.Config.ARGB_8888, true)
            FilterPreset.GAUSSIAN_BLUR -> fastBoxBlur(source, max(1, (config.radius * config.intensity).roundToInt()), passes = 3)
            FilterPreset.MOTION_BLUR -> applyMotionBlur(source, max(2, (config.radius * 1.4f * config.intensity).roundToInt()))
            FilterPreset.RADIAL_BLUR -> applyRadialBlur(source, config.intensity * (config.radius / 25f).coerceIn(0.15f, 1f))
            FilterPreset.LENS_BLUR -> applyLensBlur(source, max(2, (config.radius * config.intensity).roundToInt()))
            FilterPreset.SHARPEN -> applyConvolution3x3(source, sharpenKernel(config.intensity * 1.2f))
            FilterPreset.UNSHARP_MASK -> applyUnsharpMask(source, max(1, (config.radius * 0.4f).roundToInt()), config.intensity * 1.8f)
            FilterPreset.GLOW -> applyGlow(source, max(2, (config.radius * 0.9f).roundToInt()), config.intensity)
            FilterPreset.DROP_SHADOW -> applyDropShadow(source, max(2, config.radius.roundToInt()), config.intensity)
            FilterPreset.INNER_SHADOW -> applyInnerShadow(source, max(3, config.radius.roundToInt()), config.intensity)
            FilterPreset.EMBOSS -> applyEmboss(source, config.intensity)
            FilterPreset.GRAYSCALE -> applyColorMatrix(source, ColorMatrix().apply { setSaturation(1f - config.intensity) })
            FilterPreset.SEPIA -> applySepia(source, config.intensity)
            FilterPreset.VINTAGE -> applyVintage(source, config.intensity)
            FilterPreset.CINEMATIC -> applyCinematic(source, config.intensity)
            FilterPreset.DUOTONE -> applyDuotone(source, config.duotoneDarkColor, config.duotoneLightColor, config.intensity)
            FilterPreset.PIXELATE -> applyPixelate(source, max(2, (config.radius * 1.6f * config.intensity).roundToInt()))
            FilterPreset.POSTERIZE -> applyPosterize(source, (10 - (config.intensity * 7f).roundToInt()).coerceIn(2, 10))
        }
        return filtered
    }

    fun fastBoxBlur(source: Bitmap, radius: Int, passes: Int = 2): Bitmap {
        val w = source.width
        val h = source.height
        val r = radius.coerceIn(1, min(w, h) / 2)
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        repeat(passes) {
            // Horizontal pass
            val div = 2 * r + 1
            for (y in 0 until h) {
                val row = y * w
                var aSum = 0
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -r..r) {
                    val p = src[row + i.coerceIn(0, w - 1)]
                    aSum += (p ushr 24) and 0xFF
                    rSum += (p ushr 16) and 0xFF
                    gSum += (p ushr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (x in 0 until w) {
                    dst[row + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val pOut = src[row + (x - r).coerceIn(0, w - 1)]
                    val pIn = src[row + (x + r + 1).coerceIn(0, w - 1)]
                    aSum += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
                    rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                    gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                    bSum += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var aSum = 0
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -r..r) {
                    val p = dst[i.coerceIn(0, h - 1) * w + x]
                    aSum += (p ushr 24) and 0xFF
                    rSum += (p ushr 16) and 0xFF
                    gSum += (p ushr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (y in 0 until h) {
                    src[y * w + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val pOut = dst[(y - r).coerceIn(0, h - 1) * w + x]
                    val pIn = dst[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    aSum += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
                    rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                    gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                    bSum += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(src, 0, w, 0, 0, w, h)
        }
    }

    private fun applyMotionBlur(source: Bitmap, distance: Int): Bitmap {
        val w = source.width
        val h = source.height
        val d = distance.coerceIn(1, max(1, w / 4))
        val src = IntArray(w * h)
        val out = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val count = 2 * d + 1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (k in -d..d) {
                    val p = src[row + (x + k).coerceIn(0, w - 1)]
                    a += (p ushr 24) and 0xFF
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                }
                out[row + x] = ((a / count) shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(out, 0, w, 0, 0, w, h) }
    }

    private fun applyRadialBlur(source: Bitmap, strength: Float): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val out = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val samples = 7
        val scaleStep = strength * 0.032f
        for (y in 0 until h) {
            val dy = y - cy
            val row = y * w
            for (x in 0 until w) {
                val dx = x - cx
                var a = 0; var r = 0; var g = 0; var b = 0
                for (s in 0 until samples) {
                    val f = 1f - s * scaleStep
                    val sx = (cx + dx * f).roundToInt().coerceIn(0, w - 1)
                    val sy = (cy + dy * f).roundToInt().coerceIn(0, h - 1)
                    val p = src[sy * w + sx]
                    a += (p ushr 24) and 0xFF
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                }
                out[row + x] = ((a / samples) shl 24) or ((r / samples) shl 16) or ((g / samples) shl 8) or (b / samples)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(out, 0, w, 0, 0, w, h) }
    }

    private fun applyLensBlur(source: Bitmap, radius: Int): Bitmap {
        // Bokeh-accented blur: preserves crisp center focus with smooth outer depth-of-field
        val blurred = fastBoxBlur(source, radius, passes = 3)
        val w = source.width
        val h = source.height
        val sPx = IntArray(w * h)
        val bPx = IntArray(w * h)
        source.getPixels(sPx, 0, w, 0, 0, w, h)
        blurred.getPixels(bPx, 0, w, 0, 0, w, h)
        blurred.recycle()

        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxD = sqrt(cx * cx + cy * cy).coerceAtLeast(1f)
        for (y in 0 until h) {
            val dy = y - cy
            val row = y * w
            for (x in 0 until w) {
                val dx = x - cx
                val t = ((sqrt(dx * dx + dy * dy) / maxD - 0.25f) / 0.65f).coerceIn(0f, 1f)
                val idx = row + x
                sPx[idx] = lerpArgb(sPx[idx], bPx[idx], t)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(sPx, 0, w, 0, 0, w, h) }
    }

    private fun sharpenKernel(amount: Float): FloatArray = floatArrayOf(
        0f, -amount, 0f,
        -amount, 1f + 4f * amount, -amount,
        0f, -amount, 0f
    )

    private fun applyConvolution3x3(source: Bitmap, kernel: FloatArray): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val out = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val center = src[y * w + x]
                val a = (center ushr 24) and 0xFF
                var r = 0f; var g = 0f; var b = 0f
                var ki = 0
                for (ky in -1..1) {
                    val sy = (y + ky).coerceIn(0, h - 1) * w
                    for (kx in -1..1) {
                        val sx = (x + kx).coerceIn(0, w - 1)
                        val p = src[sy + sx]
                        val kw = kernel[ki++]
                        r += ((p ushr 16) and 0xFF) * kw
                        g += ((p ushr 8) and 0xFF) * kw
                        b += (p and 0xFF) * kw
                    }
                }
                out[y * w + x] = (a shl 24) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(out, 0, w, 0, 0, w, h) }
    }

    private fun applyUnsharpMask(source: Bitmap, radius: Int, amount: Float): Bitmap {
        val blurred = fastBoxBlur(source, radius, passes = 2)
        val w = source.width
        val h = source.height
        val sPx = IntArray(w * h)
        val bPx = IntArray(w * h)
        source.getPixels(sPx, 0, w, 0, 0, w, h)
        blurred.getPixels(bPx, 0, w, 0, 0, w, h)
        blurred.recycle()

        for (i in sPx.indices) {
            val sp = sPx[i]
            val bp = bPx[i]
            val a = (sp ushr 24) and 0xFF
            val sr = (sp ushr 16) and 0xFF; val br = (bp ushr 16) and 0xFF
            val sg = (sp ushr 8) and 0xFF; val bg = (bp ushr 8) and 0xFF
            val sb = sp and 0xFF; val bb = bp and 0xFF
            val nr = (sr + (sr - br) * amount).roundToInt().coerceIn(0, 255)
            val ng = (sg + (sg - bg) * amount).roundToInt().coerceIn(0, 255)
            val nb = (sb + (sb - bb) * amount).roundToInt().coerceIn(0, 255)
            sPx[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(sPx, 0, w, 0, 0, w, h) }
    }

    private fun applyGlow(source: Bitmap, radius: Int, intensity: Float): Bitmap {
        val blurred = fastBoxBlur(source, radius, passes = 2)
        val w = source.width
        val h = source.height
        val sPx = IntArray(w * h)
        val bPx = IntArray(w * h)
        source.getPixels(sPx, 0, w, 0, 0, w, h)
        blurred.getPixels(bPx, 0, w, 0, 0, w, h)
        blurred.recycle()

        for (i in sPx.indices) {
            val sp = sPx[i]
            val bp = bPx[i]
            val a = (sp ushr 24) and 0xFF
            val sr = (sp ushr 16) and 0xFF; val br = (bp ushr 16) and 0xFF
            val sg = (sp ushr 8) and 0xFF; val bg = (bp ushr 8) and 0xFF
            val sb = sp and 0xFF; val bb = bp and 0xFF
            // Screen blend between source and soft bloom
            val screenR = 255 - ((255 - sr) * (255 - br)) / 255
            val screenG = 255 - ((255 - sg) * (255 - bg)) / 255
            val screenB = 255 - ((255 - sb) * (255 - bb)) / 255
            val outR = (sr + (screenR - sr) * intensity * 0.85f).roundToInt().coerceIn(0, 255)
            val outG = (sg + (screenG - sg) * intensity * 0.85f).roundToInt().coerceIn(0, 255)
            val outB = (sb + (screenB - sb) * intensity * 0.85f).roundToInt().coerceIn(0, 255)
            sPx[i] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(sPx, 0, w, 0, 0, w, h) }
    }

    private fun applyDropShadow(source: Bitmap, radius: Int, intensity: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val shadowMask = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(shadowMask)
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
            alpha = (intensity * 190).roundToInt().coerceIn(20, 220)
        }
        maskCanvas.drawBitmap(source, 0f, 0f, tintPaint)
        val blurredShadow = fastBoxBlur(shadowMask, max(2, radius / 2), passes = 2)
        shadowMask.recycle()
        val offset = max(4f, radius * 0.65f)
        canvas.drawBitmap(blurredShadow, offset, offset, null)
        blurredShadow.recycle()
        canvas.drawBitmap(source, 0f, 0f, null)
        return out
    }

    private fun applyInnerShadow(source: Bitmap, radius: Int, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val border = (min(w, h) * 0.08f * (radius / 10f)).coerceIn(8f, min(w, h) * 0.25f)
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val distEdge = min(min(x, w - 1 - x), min(y, h - 1 - y)).toFloat()
                if (distEdge < border) {
                    val f = 1f - ((1f - distEdge / border) * (1f - distEdge / border) * intensity * 0.72f)
                    val idx = y * w + x
                    val p = px[idx]
                    val a = (p ushr 24) and 0xFF
                    val r = (((p ushr 16) and 0xFF) * f).roundToInt().coerceIn(0, 255)
                    val g = (((p ushr 8) and 0xFF) * f).roundToInt().coerceIn(0, 255)
                    val b = ((p and 0xFF) * f).roundToInt().coerceIn(0, 255)
                    px[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyEmboss(source: Bitmap, intensity: Float): Bitmap {
        val k = floatArrayOf(
            -2f, -1f, 0f,
            -1f, 1f, 1f,
            0f, 1f, 2f
        )
        val embossed = applyConvolution3x3(source, k)
        return blendBitmaps(source, embossed, intensity)
    }

    private fun applySepia(source: Bitmap, intensity: Float): Bitmap {
        val cm = ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return blendBitmaps(source, applyColorMatrix(source, cm), intensity)
    }

    private fun applyVintage(source: Bitmap, intensity: Float): Bitmap {
        val cm = ColorMatrix(
            floatArrayOf(
                0.95f, 0.15f, 0.05f, 0f, 14f,
                0.08f, 0.90f, 0.08f, 0f, 6f,
                0.04f, 0.12f, 0.75f, 0f, 18f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return blendBitmaps(source, applyColorMatrix(source, cm), intensity)
    }

    private fun applyCinematic(source: Bitmap, intensity: Float): Bitmap {
        // Teal shadows + warm amber highlights cinematic grade
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val p = px[i]
            val a = (p ushr 24) and 0xFF
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val warm = luma * luma
            val cool = (1f - luma) * (1f - luma)
            val nr = (r * 1.06f + warm * 24f - cool * 18f).roundToInt().coerceIn(0, 255)
            val ng = (g * 1.02f + warm * 6f + cool * 6f).roundToInt().coerceIn(0, 255)
            val nb = (b * 0.96f - warm * 16f + cool * 26f).roundToInt().coerceIn(0, 255)
            val graded = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            px[i] = lerpArgb(p, graded, intensity)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
    }

    private fun applyDuotone(source: Bitmap, darkColor: Int, lightColor: Int, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val dr = Color.red(darkColor); val dg = Color.green(darkColor); val db = Color.blue(darkColor)
        val lr = Color.red(lightColor); val lg = Color.green(lightColor); val lb = Color.blue(lightColor)

        for (i in px.indices) {
            val p = px[i]
            val a = (p ushr 24) and 0xFF
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val t = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val nr = (dr + (lr - dr) * t).roundToInt().coerceIn(0, 255)
            val ng = (dg + (lg - dg) * t).roundToInt().coerceIn(0, 255)
            val nb = (db + (lb - db) * t).roundToInt().coerceIn(0, 255)
            val mapped = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            px[i] = lerpArgb(p, mapped, intensity)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
    }

    private fun applyPixelate(source: Bitmap, blockSize: Int): Bitmap {
        val w = source.width
        val h = source.height
        val bs = blockSize.coerceIn(2, max(2, min(w, h) / 4))
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val sample = px[min(y + bs / 2, h - 1) * w + min(x + bs / 2, w - 1)]
                val yEnd = min(y + bs, h)
                val xEnd = min(x + bs, w)
                for (by in y until yEnd) {
                    val row = by * w
                    for (bx in x until xEnd) {
                        px[row + bx] = sample
                    }
                }
                x += bs
            }
            y += bs
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
    }

    private fun applyPosterize(source: Bitmap, levels: Int): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val step = 255f / max(1, levels - 1)
        for (i in px.indices) {
            val p = px[i]
            val a = (p ushr 24) and 0xFF
            val r = ((((p ushr 16) and 0xFF) / step).roundToInt() * step).roundToInt().coerceIn(0, 255)
            val g = ((((p ushr 8) and 0xFF) / step).roundToInt() * step).roundToInt().coerceIn(0, 255)
            val b = (((p and 0xFF) / step).roundToInt() * step).roundToInt().coerceIn(0, 255)
            px[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
    }

    private fun applyColorMatrix(source: Bitmap, cm: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun blendBitmaps(base: Bitmap, overlay: Bitmap, alpha: Float): Bitmap {
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        }
        canvas.drawBitmap(overlay, 0f, 0f, paint)
        if (overlay !== base) overlay.recycle()
        return out
    }

    private fun lerpArgb(c1: Int, c2: Int, t: Float): Int {
        val inv = 1f - t
        val a = (((c1 ushr 24) and 0xFF) * inv + ((c2 ushr 24) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val r = (((c1 ushr 16) and 0xFF) * inv + ((c2 ushr 16) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val g = (((c1 ushr 8) and 0xFF) * inv + ((c2 ushr 8) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val b = ((c1 and 0xFF) * inv + (c2 and 0xFF) * t).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
