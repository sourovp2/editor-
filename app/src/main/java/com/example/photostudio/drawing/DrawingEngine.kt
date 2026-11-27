package com.example.photostudio.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.photostudio.selection.SelectionMask
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class EditorTool(val label: String, val shortLabel: String) {
    MOVE("Move & Transform", "Move"),
    MARQUEE("Marquee Select", "Marquee"),
    LASSO("Lasso Select", "Lasso"),
    MAGIC_WAND("Magic Wand", "Wand"),
    CROP("Crop Canvas", "Crop"),
    BRUSH("Soft Brush", "Brush"),
    PENCIL("Hard Pencil", "Pencil"),
    ERASER("Eraser", "Eraser"),
    CLONE_STAMP("Clone Stamp", "Clone"),
    HEALING_BRUSH("Healing Brush", "Heal"),
    BLUR_BRUSH("Local Blur", "Blur"),
    SHARPEN_BRUSH("Local Sharpen", "Sharpen"),
    SMUDGE("Smudge", "Smudge"),
    GRADIENT("Gradient Fill", "Gradient"),
    PAINT_BUCKET("Paint Bucket", "Bucket"),
    TEXT("Text Tool", "Text"),
    SHAPE("Shape & Sticker", "Shape"),
    EYEDROPPER("Eyedropper", "Sample"),
    HAND("Hand Pan", "Hand"),
    ZOOM("Zoom", "Zoom")
}

data class BrushSettings(
    val sizePx: Float = 36f,
    val hardness: Float = 0.72f,     // 0.05..1.0
    val opacity: Float = 1.0f,       // 0.05..1.0
    val flow: Float = 0.85f,         // 0.1..1.0
    val primaryColor: Int = 0xFF3E4CE0.toInt(),
    val secondaryColor: Int = 0xFF0F7A5A.toInt(),
    val tolerance: Int = 34,
    val redEyeMode: Boolean = false
)

/**
 * Pure Kotlin/Android Raster Drawing, Retouching, Fill, Clone, Healing, Smudge, and Red-Eye Engine.
 */
object DrawingEngine {

    fun drawStrokeSegment(
        target: Bitmap,
        tool: EditorTool,
        from: PointF,
        to: PointF,
        settings: BrushSettings,
        cloneOffset: PointF? = null,
        selection: SelectionMask? = null,
        isEditingMask: Boolean = false
    ) {
        val dist = hypot((to.x - from.x).toDouble(), (to.y - from.y).toDouble()).toFloat()
        val radius = max(1f, settings.sizePx * 0.5f)
        val spacing = max(1.5f, radius * 0.25f)
        val steps = max(1, (dist / spacing).roundToInt())

        for (i in 0..steps) {
            val t = if (steps == 0) 1f else i.toFloat() / steps.toFloat()
            val x = from.x + (to.x - from.x) * t
            val y = from.y + (to.y - from.y) * t
            when (tool) {
                EditorTool.BRUSH, EditorTool.PENCIL, EditorTool.ERASER -> {
                    stampDab(
                        target = target,
                        cx = x,
                        cy = y,
                        radius = radius,
                        tool = tool,
                        settings = settings,
                        selection = selection,
                        isEditingMask = isEditingMask
                    )
                }
                EditorTool.CLONE_STAMP -> {
                    val off = cloneOffset ?: PointF(-radius * 2.2f, 0f)
                    stampCloneOrHeal(
                        target = target,
                        dstX = x,
                        dstY = y,
                        srcX = x + off.x,
                        srcY = y + off.y,
                        radius = radius,
                        opacity = settings.opacity * settings.flow,
                        healBlend = false,
                        selection = selection
                    )
                }
                EditorTool.HEALING_BRUSH -> {
                    if (settings.redEyeMode) {
                        applyRedEyeAtPoint(target, x, y, radius, selection)
                    } else {
                        val off = cloneOffset ?: PointF(radius * 1.8f, -radius * 1.4f)
                        stampCloneOrHeal(
                            target = target,
                            dstX = x,
                            dstY = y,
                            srcX = x + off.x,
                            srcY = y + off.y,
                            radius = radius,
                            opacity = settings.opacity * 0.78f,
                            healBlend = true,
                            selection = selection
                        )
                    }
                }
                EditorTool.BLUR_BRUSH -> {
                    applyLocalBlurOrSharpen(target, x, y, radius, sharpen = false, strength = settings.flow, selection = selection)
                }
                EditorTool.SHARPEN_BRUSH -> {
                    applyLocalBlurOrSharpen(target, x, y, radius, sharpen = true, strength = settings.flow, selection = selection)
                }
                EditorTool.SMUDGE -> {
                    val prevT = max(0f, (i - 1).toFloat() / max(1, steps))
                    val px = from.x + (to.x - from.x) * prevT
                    val py = from.y + (to.y - from.y) * prevT
                    stampCloneOrHeal(
                        target = target,
                        dstX = x,
                        dstY = y,
                        srcX = px,
                        srcY = py,
                        radius = radius,
                        opacity = (settings.flow * 0.65f).coerceIn(0.15f, 0.75f),
                        healBlend = false,
                        selection = selection
                    )
                }
                else -> Unit
            }
        }
    }

    private fun stampDab(
        target: Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
        tool: EditorTool,
        settings: BrushSettings,
        selection: SelectionMask?,
        isEditingMask: Boolean
    ) {
        val effectiveAlpha = (settings.opacity * settings.flow * 255f).roundToInt().coerceIn(4, 255)
        val drawColor = when {
            isEditingMask && tool == EditorTool.ERASER -> Color.BLACK
            isEditingMask -> Color.WHITE
            else -> settings.primaryColor
        }

        if (selection == null) {
            val canvas = Canvas(target)
            val paint = Paint(if (tool == EditorTool.PENCIL) 0 else Paint.ANTI_ALIAS_FLAG)
            if (tool == EditorTool.ERASER && !isEditingMask) {
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                paint.alpha = effectiveAlpha
            } else if (tool == EditorTool.BRUSH && settings.hardness < 0.95f) {
                val centerCol = (effectiveAlpha shl 24) or (drawColor and 0x00FFFFFF)
                val edgeCol = drawColor and 0x00FFFFFF
                paint.shader = RadialGradient(
                    cx, cy, max(1f, radius),
                    intArrayOf(centerCol, centerCol, edgeCol),
                    floatArrayOf(0f, settings.hardness.coerceIn(0.05f, 0.92f), 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                paint.color = (effectiveAlpha shl 24) or (drawColor and 0x00FFFFFF)
            }
            canvas.drawCircle(cx, cy, radius, paint)
            return
        }

        // Selection-clipped pixel dab
        val w = target.width
        val h = target.height
        val x0 = (cx - radius).toInt().coerceIn(0, w - 1)
        val y0 = (cy - radius).toInt().coerceIn(0, h - 1)
        val x1 = (cx + radius).toInt().coerceIn(0, w - 1)
        val y1 = (cy + radius).toInt().coerceIn(0, h - 1)
        val sr = Color.red(drawColor)
        val sg = Color.green(drawColor)
        val sb = Color.blue(drawColor)
        val alphaNorm = effectiveAlpha / 255f

        for (y in y0..y1) {
            for (x in x0..x1) {
                if (x < selection.width && y < selection.height && !selection.selectedMask[y * selection.width + x]) {
                    continue
                }
                val d = hypot((x - cx).toDouble(), (y - cy).toDouble()).toFloat() / radius
                if (d > 1f) continue
                val falloff = if (tool == EditorTool.PENCIL) 1f else {
                    if (d <= settings.hardness) 1f else (1f - (d - settings.hardness) / max(0.05f, 1f - settings.hardness))
                }
                val a = (alphaNorm * falloff).coerceIn(0f, 1f)
                if (tool == EditorTool.ERASER && !isEditingMask) {
                    val dst = target.getPixel(x, y)
                    val newA = (((dst ushr 24) and 0xFF) * (1f - a)).roundToInt().coerceIn(0, 255)
                    target.setPixel(x, y, (newA shl 24) or (dst and 0x00FFFFFF))
                } else {
                    val dst = target.getPixel(x, y)
                    val dr = (dst ushr 16) and 0xFF
                    val dg = (dst ushr 8) and 0xFF
                    val db = dst and 0xFF
                    val da = (dst ushr 24) and 0xFF
                    val outA = max(da, (a * 255).roundToInt()).coerceIn(0, 255)
                    val outR = (dr * (1f - a) + sr * a).roundToInt().coerceIn(0, 255)
                    val outG = (dg * (1f - a) + sg * a).roundToInt().coerceIn(0, 255)
                    val outB = (db * (1f - a) + sb * a).roundToInt().coerceIn(0, 255)
                    target.setPixel(x, y, (outA shl 24) or (outR shl 16) or (outG shl 8) or outB)
                }
            }
        }
    }

    private fun stampCloneOrHeal(
        target: Bitmap,
        dstX: Float,
        dstY: Float,
        srcX: Float,
        srcY: Float,
        radius: Float,
        opacity: Float,
        healBlend: Boolean,
        selection: SelectionMask?
    ) {
        val w = target.width
        val h = target.height
        val r = radius.roundToInt().coerceIn(2, 160)
        val x0 = (dstX - r).toInt().coerceIn(0, w - 1)
        val y0 = (dstY - r).toInt().coerceIn(0, h - 1)
        val x1 = (dstX + r).toInt().coerceIn(0, w - 1)
        val y1 = (dstY + r).toInt().coerceIn(0, h - 1)
        val snapshot = target.copy(Bitmap.Config.ARGB_8888, false)
        try {
            for (y in y0..y1) {
                for (x in x0..x1) {
                    if (selection != null && x < selection.width && y < selection.height &&
                        !selection.selectedMask[y * selection.width + x]
                    ) continue
                    val dist = hypot((x - dstX).toDouble(), (y - dstY).toDouble()).toFloat() / r
                    if (dist > 1f) continue
                    val sx = (srcX + (x - dstX)).roundToInt().coerceIn(0, w - 1)
                    val sy = (srcY + (y - dstY)).roundToInt().coerceIn(0, h - 1)
                    val sp = snapshot.getPixel(sx, sy)
                    val dp = snapshot.getPixel(x, y)
                    val falloff = (1f - dist * dist) * opacity
                    val blend = if (healBlend) falloff * 0.72f else falloff
                    val sr = (sp ushr 16) and 0xFF; val sg = (sp ushr 8) and 0xFF; val sb = sp and 0xFF
                    val dr = (dp ushr 16) and 0xFF; val dg = (dp ushr 8) and 0xFF; val db = dp and 0xFF
                    val da = (dp ushr 24) and 0xFF
                    val outR = (dr * (1f - blend) + sr * blend).roundToInt().coerceIn(0, 255)
                    val outG = (dg * (1f - blend) + sg * blend).roundToInt().coerceIn(0, 255)
                    val outB = (db * (1f - blend) + sb * blend).roundToInt().coerceIn(0, 255)
                    target.setPixel(x, y, (max(da, (sp ushr 24) and 0xFF) shl 24) or (outR shl 16) or (outG shl 8) or outB)
                }
            }
        } finally {
            snapshot.recycle()
        }
    }

    private fun applyLocalBlurOrSharpen(
        target: Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
        sharpen: Boolean,
        strength: Float,
        selection: SelectionMask?
    ) {
        val w = target.width
        val h = target.height
        val r = radius.roundToInt().coerceIn(3, 120)
        val x0 = (cx - r).toInt().coerceIn(1, w - 2)
        val y0 = (cy - r).toInt().coerceIn(1, h - 2)
        val x1 = (cx + r).toInt().coerceIn(1, w - 2)
        val y1 = (cy + r).toInt().coerceIn(1, h - 2)
        val snap = target.copy(Bitmap.Config.ARGB_8888, false)
        try {
            for (y in y0..y1) {
                for (x in x0..x1) {
                    if (selection != null && x < selection.width && y < selection.height &&
                        !selection.selectedMask[y * selection.width + x]
                    ) continue
                    val d = hypot((x - cx).toDouble(), (y - cy).toDouble()).toFloat() / r
                    if (d > 1f) continue
                    val factor = (1f - d) * strength.coerceIn(0.15f, 0.9f)
                    val center = snap.getPixel(x, y)
                    val a = (center ushr 24) and 0xFF
                    var sumR = 0; var sumG = 0; var sumB = 0
                    for (ky in -1..1) {
                        for (kx in -1..1) {
                            val nb = snap.getPixel(x + kx, y + ky)
                            sumR += (nb ushr 16) and 0xFF
                            sumG += (nb ushr 8) and 0xFF
                            sumB += nb and 0xFF
                        }
                    }
                    val avgR = sumR / 9; val avgG = sumG / 9; val avgB = sumB / 9
                    val cr = (center ushr 16) and 0xFF; val cg = (center ushr 8) and 0xFF; val cb = center and 0xFF
                    val outR = if (sharpen) (cr + (cr - avgR) * factor * 1.4f) else (cr * (1f - factor) + avgR * factor)
                    val outG = if (sharpen) (cg + (cg - avgG) * factor * 1.4f) else (cg * (1f - factor) + avgG * factor)
                    val outB = if (sharpen) (cb + (cb - avgB) * factor * 1.4f) else (cb * (1f - factor) + avgB * factor)
                    target.setPixel(
                        x, y,
                        (a shl 24) or
                            (outR.roundToInt().coerceIn(0, 255) shl 16) or
                            (outG.roundToInt().coerceIn(0, 255) shl 8) or
                            outB.roundToInt().coerceIn(0, 255)
                    )
                }
            }
        } finally {
            snap.recycle()
        }
    }

    /**
     * Real Red-Eye Removal: detects red-dominant pixels inside tap/brush radius and restores neutral dark pupil tones.
     */
    fun applyRedEyeAtPoint(
        target: Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
        selection: SelectionMask? = null
    ) {
        val w = target.width
        val h = target.height
        val r = radius.roundToInt().coerceIn(4, 140)
        val x0 = (cx - r).toInt().coerceIn(0, w - 1)
        val y0 = (cy - r).toInt().coerceIn(0, h - 1)
        val x1 = (cx + r).toInt().coerceIn(0, w - 1)
        val y1 = (cy + r).toInt().coerceIn(0, h - 1)
        for (y in y0..y1) {
            for (x in x0..x1) {
                if (selection != null && x < selection.width && y < selection.height &&
                    !selection.selectedMask[y * selection.width + x]
                ) continue
                val d = hypot((x - cx).toDouble(), (y - cy).toDouble()).toFloat() / r
                if (d > 1f) continue
                val p = target.getPixel(x, y)
                val a = (p ushr 24) and 0xFF
                val red = (p ushr 16) and 0xFF
                val green = (p ushr 8) and 0xFF
                val blue = p and 0xFF
                val avgGb = (green + blue) * 0.5f
                if (red > 70 && red > avgGb * 1.45f) {
                    val neutral = (avgGb * 0.65f).roundToInt().coerceIn(0, 255)
                    target.setPixel(x, y, (a shl 24) or (neutral shl 16) or (neutral shl 8) or neutral)
                }
            }
        }
    }

    fun applyGradientFill(
        target: Bitmap,
        start: PointF,
        end: PointF,
        startColor: Int,
        endColor: Int,
        opacity: Float,
        selection: SelectionMask?
    ) {
        val overlay = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlay)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                start.x, start.y, end.x, end.y,
                startColor, endColor,
                Shader.TileMode.CLAMP
            )
            alpha = (opacity.coerceIn(0.05f, 1f) * 255).roundToInt()
        }
        canvas.drawRect(0f, 0f, target.width.toFloat(), target.height.toFloat(), paint)
        if (selection == null) {
            Canvas(target).drawBitmap(overlay, 0f, 0f, null)
        } else {
            val w = min(target.width, selection.width)
            val h = min(target.height, selection.height)
            for (y in 0 until h) {
                val rowMask = y * selection.width
                for (x in 0 until w) {
                    if (selection.selectedMask[rowMask + x]) {
                        target.setPixel(x, y, overlay.getPixel(x, y))
                    }
                }
            }
        }
        overlay.recycle()
    }

    fun floodFillBucket(
        target: Bitmap,
        seedX: Int,
        seedY: Int,
        fillColor: Int,
        tolerance: Int = 34,
        selection: SelectionMask? = null
    ) {
        val w = target.width
        val h = target.height
        val sx = seedX.coerceIn(0, w - 1)
        val sy = seedY.coerceIn(0, h - 1)
        val pixels = IntArray(w * h)
        target.getPixels(pixels, 0, w, 0, 0, w, h)

        val origin = pixels[sy * w + sx]
        if (origin == fillColor) return
        val orR = (origin ushr 16) and 0xFF
        val orG = (origin ushr 8) and 0xFF
        val orB = origin and 0xFF
        val orA = (origin ushr 24) and 0xFF
        val tolSq = tolerance * tolerance * 3

        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>(4096)
        val startIdx = sy * w + sx
        visited[startIdx] = true
        queue.add(startIdx)

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val x = idx % w
            val y = idx / w
            if (selection == null || (x < selection.width && y < selection.height && selection.selectedMask[y * selection.width + x])) {
                pixels[idx] = fillColor
            }
            val neighbors = intArrayOf(
                if (x > 0) idx - 1 else -1,
                if (x + 1 < w) idx + 1 else -1,
                if (y > 0) idx - w else -1,
                if (y + 1 < h) idx + w else -1
            )
            for (n in neighbors) {
                if (n < 0 || visited[n]) continue
                val p = pixels[n]
                val dr = ((p ushr 16) and 0xFF) - orR
                val dg = ((p ushr 8) and 0xFF) - orG
                val db = (p and 0xFF) - orB
                val da = ((p ushr 24) and 0xFF) - orA
                if (dr * dr + dg * dg + db * db <= tolSq && abs(da) <= tolerance + 25) {
                    visited[n] = true
                    queue.add(n)
                }
            }
        }
        target.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    fun sampleColorAt(composite: Bitmap, x: Int, y: Int): Int {
        val sx = x.coerceIn(0, composite.width - 1)
        val sy = y.coerceIn(0, composite.height - 1)
        val px = composite.getPixel(sx, sy)
        return (0xFF shl 24) or (px and 0x00FFFFFF)
    }
}
