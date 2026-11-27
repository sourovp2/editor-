package com.example.photostudio.adjustment

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ColorAdjustments(
    val brightness: Float = 0f,          // -1..1
    val contrast: Float = 0f,            // -1..1
    val exposure: Float = 0f,            // -2..2 EV
    val saturation: Float = 0f,          // -1..1
    val vibrance: Float = 0f,            // -1..1
    val temperature: Float = 0f,         // -1..1 (cool..warm)
    val tint: Float = 0f,                // -1..1 (green..magenta)
    val highlights: Float = 0f,          // -1..1
    val shadows: Float = 0f,             // -1..1
    val whites: Float = 0f,              // -1..1
    val blacks: Float = 0f,              // -1..1
    val gamma: Float = 1f,               // 0.3..2.5
    val levelsBlack: Float = 0f,         // 0..0.45
    val levelsMid: Float = 1f,           // 0.3..2.5
    val levelsWhite: Float = 1f,         // 0.55..1.0
    val curveShadow: Float = 0f,         // -0.5..0.5
    val curveMidtone: Float = 0f,        // -0.5..0.5
    val curveHighlight: Float = 0f,      // -0.5..0.5
    val hslHueShift: Float = 0f,         // -180..180 deg
    val hslSaturation: Float = 0f,       // -1..1
    val hslLightness: Float = 0f,        // -0.5..0.5
    val colorBalanceRed: Float = 0f,     // -0.5..0.5
    val colorBalanceGreen: Float = 0f,   // -0.5..0.5
    val colorBalanceBlue: Float = 0f,    // -0.5..0.5
    val vignette: Float = 0f,            // 0..1
    val grain: Float = 0f,               // 0..1
    val noiseReduction: Float = 0f       // 0..1
) {
    fun isIdentity(): Boolean =
        brightness == 0f && contrast == 0f && exposure == 0f && saturation == 0f &&
            vibrance == 0f && temperature == 0f && tint == 0f && highlights == 0f &&
            shadows == 0f && whites == 0f && blacks == 0f && abs(gamma - 1f) < 0.005f &&
            levelsBlack == 0f && abs(levelsMid - 1f) < 0.005f && abs(levelsWhite - 1f) < 0.005f &&
            curveShadow == 0f && curveMidtone == 0f && curveHighlight == 0f &&
            hslHueShift == 0f && hslSaturation == 0f && hslLightness == 0f &&
            colorBalanceRed == 0f && colorBalanceGreen == 0f && colorBalanceBlue == 0f &&
            vignette == 0f && grain == 0f && noiseReduction == 0f
}

data class RgbHistogram(
    val redBins: FloatArray,
    val greenBins: FloatArray,
    val blueBins: FloatArray,
    val lumaBins: FloatArray
) {
    companion object {
        val EMPTY = RgbHistogram(FloatArray(64), FloatArray(64), FloatArray(64), FloatArray(64))
    }
}

/**
 * Fast, non-destructive pixel-level Color Adjustment Engine.
 * Precomputes per-channel 256-entry LUTs for tonal/curve/level/white-balance transforms,
 * then applies vibrance, HSL, noise reduction, vignette, and film grain off the main thread.
 */
object AdjustmentEngine {

    fun applyAdjustments(source: Bitmap, adj: ColorAdjustments): Bitmap {
        if (adj.isIdentity()) {
            return source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // Optional fast 3x3 edge-preserving noise reduction pass first
        if (adj.noiseReduction > 0.02f) {
            applyFastDenoise(pixels, w, h, adj.noiseReduction.coerceIn(0f, 1f))
        }

        // Build per-channel 256 LUT combining exposure, levels, gamma, curves, highlights/shadows/whites/blacks, contrast, brightness, WB & color balance
        val lutR = buildChannelLut(adj, channelDelta = adj.temperature * 0.18f + adj.tint * 0.08f + adj.colorBalanceRed * 0.35f)
        val lutG = buildChannelLut(adj, channelDelta = -adj.tint * 0.14f + adj.colorBalanceGreen * 0.35f)
        val lutB = buildChannelLut(adj, channelDelta = -adj.temperature * 0.18f + adj.tint * 0.08f + adj.colorBalanceBlue * 0.35f)

        val needSatOrVib = abs(adj.saturation) > 0.005f || abs(adj.vibrance) > 0.005f
        val needHsl = abs(adj.hslHueShift) > 0.5f || abs(adj.hslSaturation) > 0.005f || abs(adj.hslLightness) > 0.005f
        val needVignette = adj.vignette > 0.01f
        val needGrain = adj.grain > 0.01f

        val cx = w * 0.5f
        val cy = h * 0.5f
        val invMaxDistSq = 1f / max(1f, cx * cx + cy * cy)
        val hsv = FloatArray(3)
        var rngState = 0x9E3779B9.toInt()

        for (y in 0 until h) {
            val dy = y - cy
            val dySq = dy * dy
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                val px = pixels[idx]
                val a = (px ushr 24) and 0xFF
                if (a == 0) continue

                var r = lutR[(px ushr 16) and 0xFF]
                var g = lutG[(px ushr 8) and 0xFF]
                var b = lutB[px and 0xFF]

                if (needSatOrVib) {
                    val luma = 0.299f * r + 0.587f * g + 0.114f * b
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val currentSat = if (maxC > 0) (maxC - minC) / 255f else 0f
                    val vibBoost = adj.vibrance * (1f - currentSat) * 0.85f
                    val factor = (1f + adj.saturation + vibBoost).coerceIn(0f, 2.6f)
                    r = (luma + (r - luma) * factor).roundToInt().coerceIn(0, 255)
                    g = (luma + (g - luma) * factor).roundToInt().coerceIn(0, 255)
                    b = (luma + (b - luma) * factor).roundToInt().coerceIn(0, 255)
                }

                if (needHsl) {
                    Color.RGBToHSV(r, g, b, hsv)
                    hsv[0] = (hsv[0] + adj.hslHueShift + 360f) % 360f
                    hsv[1] = (hsv[1] * (1f + adj.hslSaturation)).coerceIn(0f, 1f)
                    hsv[2] = (hsv[2] + adj.hslLightness).coerceIn(0f, 1f)
                    val rgb = Color.HSVToColor(hsv)
                    r = (rgb ushr 16) and 0xFF
                    g = (rgb ushr 8) and 0xFF
                    b = rgb and 0xFF
                }

                if (needVignette) {
                    val dx = x - cx
                    val distNorm = (dx * dx + dySq) * invMaxDistSq
                    val falloff = (1f - adj.vignette * 0.85f * distNorm * distNorm).coerceIn(0.15f, 1f)
                    r = (r * falloff).roundToInt().coerceIn(0, 255)
                    g = (g * falloff).roundToInt().coerceIn(0, 255)
                    b = (b * falloff).roundToInt().coerceIn(0, 255)
                }

                if (needGrain) {
                    rngState = rngState * 1664525 + 1013904223
                    val noise = (((rngState ushr 16) and 0xFF) - 128) * adj.grain * 0.42f
                    r = (r + noise).roundToInt().coerceIn(0, 255)
                    g = (g + noise).roundToInt().coerceIn(0, 255)
                    b = (b + noise).roundToInt().coerceIn(0, 255)
                }

                pixels[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    private fun buildChannelLut(adj: ColorAdjustments, channelDelta: Float): IntArray {
        val lut = IntArray(256)
        val exposureMul = 2.0.pow(adj.exposure.toDouble()).toFloat()
        val contrastSlope = if (adj.contrast >= 0f) {
            1f + adj.contrast * 1.45f
        } else {
            (1f + adj.contrast * 0.75f).coerceAtLeast(0.15f)
        }
        val blackPt = adj.levelsBlack.coerceIn(0f, 0.49f)
        val whitePt = adj.levelsWhite.coerceIn(blackPt + 0.05f, 1f)
        val levelRange = whitePt - blackPt
        val invGamma = (1f / (adj.gamma.coerceIn(0.25f, 3f) * adj.levelsMid.coerceIn(0.25f, 3f)))

        for (i in 0..255) {
            var v = i / 255f
            // 1. Exposure
            v *= exposureMul
            // 2. Levels input black/white remap
            v = ((v - blackPt) / levelRange).coerceIn(0f, 1f)
            // 3. Gamma + Levels midtone
            v = v.pow(invGamma)
            // 4. Tonal zones: blacks, shadows, highlights, whites
            val shadowWeight = (1f - v) * (1f - v)
            val highlightWeight = v * v
            val blacksWeight = (1f - v).pow(4)
            val whitesWeight = v.pow(4)
            v += adj.shadows * 0.35f * shadowWeight
            v += adj.highlights * 0.35f * highlightWeight
            v += adj.blacks * 0.25f * blacksWeight
            v += adj.whites * 0.25f * whitesWeight
            // 5. 3-point smooth RGB tone curve (Shadow @ 0.25, Midtone @ 0.5, Highlight @ 0.75)
            val wShadow = gaussianBell(v, 0.22f, 0.20f)
            val wMid = gaussianBell(v, 0.50f, 0.24f)
            val wHigh = gaussianBell(v, 0.78f, 0.20f)
            v += adj.curveShadow * 0.55f * wShadow + adj.curveMidtone * 0.55f * wMid + adj.curveHighlight * 0.55f * wHigh
            // 6. Contrast & Brightness
            v = (v - 0.5f) * contrastSlope + 0.5f + adj.brightness * 0.45f
            // 7. White balance / Color balance per-channel shift
            v += channelDelta
            lut[i] = (v.coerceIn(0f, 1f) * 255f).roundToInt()
        }
        return lut
    }

    private fun gaussianBell(x: Float, center: Float, width: Float): Float {
        val d = (x - center) / width
        return kotlin.math.exp(-0.5f * d * d)
    }

    private fun applyFastDenoise(pixels: IntArray, w: Int, h: Int, strength: Float) {
        val copy = pixels.copyOf()
        val threshold = (18f + strength * 42f).roundToInt()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val center = copy[row + x]
                val a = (center ushr 24) and 0xFF
                if (a == 0) continue
                val cr = (center ushr 16) and 0xFF
                val cg = (center ushr 8) and 0xFF
                val cb = center and 0xFF

                var sumR = cr
                var sumG = cg
                var sumB = cb
                var count = 1

                for (ny in -1..1) {
                    val nRow = (y + ny) * w
                    for (nx in -1..1) {
                        if (nx == 0 && ny == 0) continue
                        val nb = copy[nRow + x + nx]
                        val nr = (nb ushr 16) and 0xFF
                        val ng = (nb ushr 8) and 0xFF
                        val nbl = nb and 0xFF
                        val diff = abs(nr - cr) + abs(ng - cg) + abs(nbl - cb)
                        if (diff < threshold * 3) {
                            sumR += nr
                            sumG += ng
                            sumB += nbl
                            count++
                        }
                    }
                }
                val mix = strength * 0.75f
                val outR = (cr * (1f - mix) + (sumR / count) * mix).roundToInt().coerceIn(0, 255)
                val outG = (cg * (1f - mix) + (sumG / count) * mix).roundToInt().coerceIn(0, 255)
                val outB = (cb * (1f - mix) + (sumB / count) * mix).roundToInt().coerceIn(0, 255)
                pixels[row + x] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
    }

    fun computeRgbHistogram(bitmap: Bitmap): RgbHistogram {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return RgbHistogram.EMPTY

        val step = max(1, sqrt((w * h) / 24_000.0).toInt())
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val rCounts = IntArray(64)
        val gCounts = IntArray(64)
        val bCounts = IntArray(64)
        val lCounts = IntArray(64)

        var y = 0
        while (y < h) {
            val row = y * w
            var x = 0
            while (x < w) {
                val px = pixels[row + x]
                if (((px ushr 24) and 0xFF) > 10) {
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    val l = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
                    rCounts[r ushr 2]++
                    gCounts[g ushr 2]++
                    bCounts[b ushr 2]++
                    lCounts[l ushr 2]++
                }
                x += step
            }
            y += step
        }

        val maxVal = max(
            1,
            max(
                max(rCounts.maxOrNull() ?: 1, gCounts.maxOrNull() ?: 1),
                max(bCounts.maxOrNull() ?: 1, lCounts.maxOrNull() ?: 1)
            )
        ).toFloat()

        return RgbHistogram(
            redBins = FloatArray(64) { rCounts[it] / maxVal },
            greenBins = FloatArray(64) { gCounts[it] / maxVal },
            blueBins = FloatArray(64) { bCounts[it] / maxVal },
            lumaBins = FloatArray(64) { lCounts[it] / maxVal }
        )
    }
}
