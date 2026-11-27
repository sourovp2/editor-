package com.example.photostudio.selection

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SelectionMask(
    val width: Int,
    val height: Int,
    val selectedMask: BooleanArray,
    val bounds: RectF,
    val outlinePoints: List<PointF> = emptyList(),
    val isEllipse: Boolean = false
) {
    val selectedPixelCount: Int get() = selectedMask.count { it }
}

/**
 * Offline pixel-accurate Selection & Subject Isolation Engine.
 * Supports Rectangular/Elliptical Marquee, Freehand Lasso, Magic Wand BFS flood-fill,
 * Automatic Subject / Background Removal, Invert, Clear Selection, Erase, and Copy-to-Layer.
 */
object SelectionEngine {

    fun createMarqueeSelection(
        canvasWidth: Int,
        canvasHeight: Int,
        rect: RectF,
        isEllipse: Boolean = false
    ): SelectionMask {
        val left = rect.left.roundToInt().coerceIn(0, canvasWidth - 1)
        val top = rect.top.roundToInt().coerceIn(0, canvasHeight - 1)
        val right = rect.right.roundToInt().coerceIn(left + 1, canvasWidth)
        val bottom = rect.bottom.roundToInt().coerceIn(top + 1, canvasHeight)
        val mask = BooleanArray(canvasWidth * canvasHeight)

        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        val rx = max(1f, (right - left) * 0.5f)
        val ry = max(1f, (bottom - top) * 0.5f)

        for (y in top until bottom) {
            val row = y * canvasWidth
            for (x in left until right) {
                if (!isEllipse) {
                    mask[row + x] = true
                } else {
                    val nx = (x - cx) / rx
                    val ny = (y - cy) / ry
                    if (nx * nx + ny * ny <= 1f) mask[row + x] = true
                }
            }
        }
        return SelectionMask(
            width = canvasWidth,
            height = canvasHeight,
            selectedMask = mask,
            bounds = RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()),
            isEllipse = isEllipse
        )
    }

    fun createLassoSelection(
        canvasWidth: Int,
        canvasHeight: Int,
        points: List<PointF>
    ): SelectionMask? {
        if (points.size < 3) return null
        val maskBmp = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(maskBmp)
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, paint)

        val bounds = RectF()
        path.computeBounds(bounds, true)
        val pixels = IntArray(canvasWidth * canvasHeight)
        val argb = maskBmp.copy(Bitmap.Config.ARGB_8888, false)
        argb.getPixels(pixels, 0, canvasWidth, 0, 0, canvasWidth, canvasHeight)
        maskBmp.recycle()
        argb.recycle()

        val mask = BooleanArray(canvasWidth * canvasHeight) { i -> ((pixels[i] ushr 24) and 0xFF) > 100 }
        return SelectionMask(
            width = canvasWidth,
            height = canvasHeight,
            selectedMask = mask,
            bounds = bounds,
            outlinePoints = points
        )
    }

    fun magicWandSelect(
        source: Bitmap,
        seedX: Int,
        seedY: Int,
        tolerance: Int = 34
    ): SelectionMask {
        val w = source.width
        val h = source.height
        val sx = seedX.coerceIn(0, w - 1)
        val sy = seedY.coerceIn(0, h - 1)
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val target = pixels[sy * w + sx]
        val tr = (target ushr 16) and 0xFF
        val tg = (target ushr 8) and 0xFF
        val tb = target and 0xFF
        val ta = (target ushr 24) and 0xFF

        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>(4096)
        val startIdx = sy * w + sx
        visited[startIdx] = true
        queue.add(startIdx)

        var minX = sx; var maxX = sx; var minY = sy; var maxY = sy
        val tolSq = tolerance * tolerance * 3

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val x = idx % w
            val y = idx / w
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y

            val neighbors = intArrayOf(
                if (x > 0) idx - 1 else -1,
                if (x + 1 < w) idx + 1 else -1,
                if (y > 0) idx - w else -1,
                if (y + 1 < h) idx + w else -1
            )
            for (n in neighbors) {
                if (n < 0 || visited[n]) continue
                val p = pixels[n]
                val dr = ((p ushr 16) and 0xFF) - tr
                val dg = ((p ushr 8) and 0xFF) - tg
                val db = (p and 0xFF) - tb
                val da = ((p ushr 24) and 0xFF) - ta
                if (dr * dr + dg * dg + db * db <= tolSq && abs(da) <= tolerance + 20) {
                    visited[n] = true
                    queue.add(n)
                }
            }
        }

        return SelectionMask(
            width = w,
            height = h,
            selectedMask = visited,
            bounds = RectF(minX.toFloat(), minY.toFloat(), (maxX + 1).toFloat(), (maxY + 1).toFloat())
        )
    }

    /**
     * Offline automatic background removal: samples border backdrop colors, performs multi-seed
     * edge flood-fill with soft alpha feathering at edges, returning a clean transparent cutout.
     */
    fun removeBackgroundOffline(source: Bitmap, sensitivity: Int = 42): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val isBg = BooleanArray(w * h)
        val queue = ArrayDeque<Int>(8192)

        // Seed border pixels along all 4 edges
        val borderSeeds = mutableListOf<Int>()
        for (x in 0 until w step max(1, w / 48)) {
            borderSeeds.add(x)
            borderSeeds.add((h - 1) * w + x)
        }
        for (y in 0 until h step max(1, h / 48)) {
            borderSeeds.add(y * w)
            borderSeeds.add(y * w + (w - 1))
        }

        // Compute average border backdrop reference color
        var avgR = 0L; var avgG = 0L; var avgB = 0L
        borderSeeds.forEach { idx ->
            val p = pixels[idx]
            avgR += (p ushr 16) and 0xFF
            avgG += (p ushr 8) and 0xFF
            avgB += p and 0xFF
        }
        val cnt = max(1, borderSeeds.size)
        val bgR = (avgR / cnt).toInt()
        val bgG = (avgG / cnt).toInt()
        val bgB = (avgB / cnt).toInt()
        val tolSq = sensitivity * sensitivity * 3

        borderSeeds.forEach { idx ->
            if (!isBg[idx]) {
                val p = pixels[idx]
                val dr = ((p ushr 16) and 0xFF) - bgR
                val dg = ((p ushr 8) and 0xFF) - bgG
                val db = (p and 0xFF) - bgB
                if (dr * dr + dg * dg + db * db <= tolSq * 2) {
                    isBg[idx] = true
                    queue.add(idx)
                }
            }
        }

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val x = idx % w
            val y = idx / w
            val cur = pixels[idx]
            val cr = (cur ushr 16) and 0xFF
            val cg = (cur ushr 8) and 0xFF
            val cb = cur and 0xFF

            val neighbors = intArrayOf(
                if (x > 0) idx - 1 else -1,
                if (x + 1 < w) idx + 1 else -1,
                if (y > 0) idx - w else -1,
                if (y + 1 < h) idx + w else -1
            )
            for (n in neighbors) {
                if (n < 0 || isBg[n]) continue
                val p = pixels[n]
                val pr = (p ushr 16) and 0xFF
                val pg = (p ushr 8) and 0xFF
                val pb = p and 0xFF
                val dBg = (pr - bgR) * (pr - bgR) + (pg - bgG) * (pg - bgG) + (pb - bgB) * (pb - bgB)
                val dCur = (pr - cr) * (pr - cr) + (pg - cg) * (pg - cg) + (pb - cb) * (pb - cb)
                if (dBg <= tolSq || dCur <= (sensitivity * sensitivity) / 2) {
                    isBg[n] = true
                    queue.add(n)
                }
            }
        }

        // Clear background pixels and softly feather 1px boundary pixels
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                if (isBg[idx]) {
                    pixels[idx] = 0x00000000
                } else {
                    val touchesBg = (x > 0 && isBg[idx - 1]) ||
                        (x + 1 < w && isBg[idx + 1]) ||
                        (y > 0 && isBg[idx - w]) ||
                        (y + 1 < h && isBg[idx + w])
                    if (touchesBg) {
                        val p = pixels[idx]
                        val a = (((p ushr 24) and 0xFF) * 0.55f).roundToInt()
                        pixels[idx] = (a shl 24) or (p and 0x00FFFFFF)
                    }
                }
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    fun invertSelection(mask: SelectionMask): SelectionMask {
        val inverted = BooleanArray(mask.selectedMask.size) { !mask.selectedMask[it] }
        return mask.copy(
            selectedMask = inverted,
            bounds = RectF(0f, 0f, mask.width.toFloat(), mask.height.toFloat()),
            outlinePoints = emptyList()
        )
    }

    fun eraseSelectedPixels(target: Bitmap, mask: SelectionMask): Bitmap {
        val out = target.copy(Bitmap.Config.ARGB_8888, true)
        val w = min(out.width, mask.width)
        val h = min(out.height, mask.height)
        val px = IntArray(out.width * out.height)
        out.getPixels(px, 0, out.width, 0, 0, out.width, out.height)
        for (y in 0 until h) {
            val rowDst = y * out.width
            val rowMask = y * mask.width
            for (x in 0 until w) {
                if (mask.selectedMask[rowMask + x]) {
                    px[rowDst + x] = 0x00000000
                }
            }
        }
        out.setPixels(px, 0, out.width, 0, 0, out.width, out.height)
        return out
    }

    fun extractSelectedPixels(source: Bitmap, mask: SelectionMask): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val w = min(source.width, mask.width)
        val h = min(source.height, mask.height)
        val srcPx = IntArray(source.width * source.height)
        val outPx = IntArray(source.width * source.height)
        source.getPixels(srcPx, 0, source.width, 0, 0, source.width, source.height)
        for (y in 0 until h) {
            val rowSrc = y * source.width
            val rowMask = y * mask.width
            for (x in 0 until w) {
                if (mask.selectedMask[rowMask + x]) {
                    outPx[rowSrc + x] = srcPx[rowSrc + x]
                }
            }
        }
        out.setPixels(outPx, 0, source.width, 0, 0, source.width, source.height)
        return out
    }
}
