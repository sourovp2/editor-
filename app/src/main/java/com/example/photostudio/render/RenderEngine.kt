package com.example.photostudio.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.photostudio.adjustment.AdjustmentEngine
import com.example.photostudio.filter.FilterEngine
import com.example.photostudio.layer.LayerTransform
import com.example.photostudio.layer.LayerType
import com.example.photostudio.layer.PhotoDocument
import com.example.photostudio.layer.PhotoLayer
import com.example.photostudio.layer.ShapeKind
import com.example.photostudio.layer.ShapeLayerSpec
import com.example.photostudio.layer.TextFontOption
import com.example.photostudio.layer.TextLayerSpec
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class HistoryEntry(
    val id: Long,
    val label: String,
    val timestampMillis: Long,
    val snapshot: PhotoDocument
)

/**
 * Memory-bounded Undo/Redo History Manager tailored for 4GB–12GB Android devices.
 */
class HistoryManager(private val maxEntries: Int = 18) {
    private val entries = mutableListOf<HistoryEntry>()
    private var cursor = -1
    private var nextId = 1L

    val canUndo: Boolean get() = cursor > 0
    val canRedo: Boolean get() = cursor in 0 until (entries.size - 1)
    val currentIndex: Int get() = cursor

    fun listLabels(): List<Pair<Int, String>> = entries.mapIndexed { idx, e -> idx to e.label }

    fun reset(initialDoc: PhotoDocument, label: String = "Initial Canvas") {
        entries.clear()
        entries.add(HistoryEntry(nextId++, label, System.currentTimeMillis(), initialDoc.deepCopyForHistory()))
        cursor = 0
    }

    fun push(doc: PhotoDocument, label: String) {
        if (cursor < entries.lastIndex) {
            entries.subList(cursor + 1, entries.size).clear()
        }
        entries.add(HistoryEntry(nextId++, label, System.currentTimeMillis(), doc.deepCopyForHistory()))
        while (entries.size > maxEntries) {
            entries.removeAt(0)
        }
        cursor = entries.lastIndex
    }

    fun undo(): PhotoDocument? {
        if (!canUndo) return null
        cursor--
        return entries[cursor].snapshot.deepCopyForHistory()
    }

    fun redo(): PhotoDocument? {
        if (!canRedo) return null
        cursor++
        return entries[cursor].snapshot.deepCopyForHistory()
    }

    fun jumpTo(index: Int): PhotoDocument? {
        if (index !in entries.indices) return null
        cursor = index
        return entries[cursor].snapshot.deepCopyForHistory()
    }
}

/**
 * Multi-layer compositing engine for PixelForge Photo Studio.
 * Handles blend modes, layer opacity, groups, layer masks, clipping masks,
 * vector text/shapes, free transform + perspective warp, adjustment layers, and filters.
 */
object RenderEngine {

    /**
     * Composites the full document. Pass [maxDimension] > 0 for fast memory-safe interactive previews,
     * or null for exact full-resolution export.
     */
    fun renderComposite(
        document: PhotoDocument,
        maxDimension: Int? = null,
        applyGlobalAdjustmentsAndFilter: Boolean = true
    ): Bitmap {
        val docW = document.canvasWidth.coerceIn(16, 4096)
        val docH = document.canvasHeight.coerceIn(16, 4096)
        val scale = if (maxDimension != null && max(docW, docH) > maxDimension) {
            maxDimension.toFloat() / max(docW, docH).toFloat()
        } else {
            1f
        }
        val outW = max(1, (docW * scale).roundToInt())
        val outH = max(1, (docH * scale).roundToInt())

        var composite = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composite)
        val hiddenGroupIds = document.layers
            .filter { it.type == LayerType.GROUP && !it.visible }
            .map { it.id }
            .toSet()

        var lastBaseLayerAlpha: Bitmap? = null

        for (layer in document.layers) {
            if (!layer.visible) continue
            if (layer.parentGroupId != null && layer.parentGroupId in hiddenGroupIds) continue

            if (layer.type == LayerType.GROUP) continue

            if (layer.type == LayerType.ADJUSTMENT) {
                val adj = layer.adjustmentSpec
                if (adj != null && !adj.isIdentity()) {
                    val adjusted = AdjustmentEngine.applyAdjustments(composite, adj)
                    val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt()
                    }
                    layer.blendMode.applyToPaint(blendPaint)
                    canvas.drawBitmap(adjusted, 0f, 0f, blendPaint)
                    adjusted.recycle()
                }
                continue
            }

            val layerBmp = renderSingleLayer(layer, docW, docH, outW, outH, scale) ?: continue
            try {
                // Apply Layer Mask if present
                val maskBmp = layer.maskBitmap
                if (layer.hasMask && maskBmp != null && !maskBmp.isRecycled) {
                    applyMaskInPlace(layerBmp, maskBmp, layer.maskInverted)
                }

                // Apply Clipping Mask to underlying non-clipping base layer
                if (layer.isClippingMask && lastBaseLayerAlpha != null && !lastBaseLayerAlpha.isRecycled) {
                    applyClippingMaskInPlace(layerBmp, lastBaseLayerAlpha)
                } else {
                    lastBaseLayerAlpha?.recycle()
                    lastBaseLayerAlpha = layerBmp.copy(Bitmap.Config.ARGB_8888, false)
                }

                val compositePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt()
                }
                layer.blendMode.applyToPaint(compositePaint)
                canvas.drawBitmap(layerBmp, 0f, 0f, compositePaint)
            } finally {
                layerBmp.recycle()
            }
        }
        lastBaseLayerAlpha?.recycle()

        if (applyGlobalAdjustmentsAndFilter) {
            if (!document.globalAdjustments.isIdentity()) {
                val adjusted = AdjustmentEngine.applyAdjustments(composite, document.globalAdjustments)
                composite.recycle()
                composite = adjusted
            }
            if (document.activeFilter.preset != com.example.photostudio.filter.FilterPreset.NONE) {
                val filtered = FilterEngine.applyFilter(composite, document.activeFilter)
                composite.recycle()
                composite = filtered
            }
        }
        return composite
    }

    private fun renderSingleLayer(
        layer: PhotoLayer,
        docW: Int,
        docH: Int,
        outW: Int,
        outH: Int,
        scale: Float
    ): Bitmap? {
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        when (layer.type) {
            LayerType.RASTER -> {
                val src = layer.rasterBitmap ?: return out
                if (src.isRecycled) return out
                val matrix = buildTransformMatrix(
                    srcW = src.width.toFloat(),
                    srcH = src.height.toFloat(),
                    docW = docW.toFloat(),
                    docH = docH.toFloat(),
                    transform = layer.transform,
                    previewScale = scale
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(src, matrix, paint)
            }

            LayerType.TEXT -> {
                val spec = layer.textSpec ?: return out
                canvas.save()
                canvas.scale(scale, scale)
                applyCanvasTransform(canvas, docW * 0.5f, docH * 0.5f, layer.transform)
                drawTextSpec(canvas, spec, docW * 0.5f, docH * 0.5f)
                canvas.restore()
            }

            LayerType.SHAPE -> {
                val spec = layer.shapeSpec ?: return out
                canvas.save()
                canvas.scale(scale, scale)
                applyCanvasTransform(canvas, docW * 0.5f, docH * 0.5f, layer.transform)
                drawShapeSpec(canvas, spec, docW * 0.5f, docH * 0.5f)
                canvas.restore()
            }

            else -> Unit
        }
        return out
    }

    private fun buildTransformMatrix(
        srcW: Float,
        srcH: Float,
        docW: Float,
        docH: Float,
        transform: LayerTransform,
        previewScale: Float
    ): Matrix {
        val matrix = Matrix()
        // Optional perspective keystone warp
        if (transform.perspectiveTopInset != 0f || transform.perspectiveSideInset != 0f) {
            val topInset = srcW * transform.perspectiveTopInset.coerceIn(-0.35f, 0.35f)
            val sideInset = srcH * transform.perspectiveSideInset.coerceIn(-0.35f, 0.35f)
            val srcPts = floatArrayOf(0f, 0f, srcW, 0f, srcW, srcH, 0f, srcH)
            val dstPts = floatArrayOf(
                topInset, sideInset,
                srcW - topInset, -sideInset,
                srcW, srcH,
                0f, srcH
            )
            matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        }
        val cx = srcW * 0.5f
        val cy = srcH * 0.5f
        matrix.postTranslate(-cx, -cy)
        matrix.postScale(transform.scaleX, transform.scaleY)
        if (transform.skewX != 0f || transform.skewY != 0f) {
            matrix.postSkew(transform.skewX, transform.skewY)
        }
        if (transform.rotationDegrees != 0f) {
            matrix.postRotate(transform.rotationDegrees)
        }
        matrix.postTranslate(docW * 0.5f + transform.offsetX, docH * 0.5f + transform.offsetY)
        matrix.postScale(previewScale, previewScale)
        return matrix
    }

    private fun applyCanvasTransform(canvas: Canvas, cx: Float, cy: Float, t: LayerTransform) {
        canvas.translate(cx + t.offsetX, cy + t.offsetY)
        canvas.rotate(t.rotationDegrees)
        canvas.scale(t.scaleX, t.scaleY)
        if (t.skewX != 0f || t.skewY != 0f) {
            canvas.skew(t.skewX, t.skewY)
        }
        canvas.translate(-cx, -cy)
    }

    private fun drawTextSpec(canvas: Canvas, spec: TextLayerSpec, cx: Float, cy: Float) {
        val style = when {
            spec.isBold && spec.isItalic -> Typeface.BOLD_ITALIC
            spec.isBold -> Typeface.BOLD
            spec.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val customBase = spec.customFontPath?.let { path ->
            val f = File(path)
            if (f.exists()) runCatching { Typeface.createFromFile(f) }.getOrNull() else null
        }
        val baseFamily = customBase ?: when (spec.fontOption) {
            TextFontOption.SANS -> Typeface.SANS_SERIF
            TextFontOption.SERIF -> Typeface.SERIF
            TextFontOption.MONO -> Typeface.MONOSPACE
            TextFontOption.CONDENSED -> Typeface.create("sans-serif-condensed", style)
        }
        val typeface = Typeface.create(baseFamily, style)
        val lines = spec.text.split("\n")
        val lineHeight = spec.fontSizePx * 1.22f
        val startY = cy - ((lines.size - 1) * lineHeight) * 0.5f + spec.fontSizePx * 0.35f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.textColor
            textSize = spec.fontSizePx
            textAlign = Paint.Align.CENTER
            this.typeface = typeface
            letterSpacing = spec.letterSpacing
            if (spec.shadowRadiusPx > 0.5f) {
                setShadowLayer(spec.shadowRadiusPx, 3f, 4f, spec.shadowColor)
            }
        }

        val strokePaint = if (spec.outlineWidthPx > 0.5f) {
            Paint(fillPaint).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = spec.outlineWidthPx * 2f
                strokeJoin = Paint.Join.ROUND
                color = spec.outlineColor
                clearShadowLayer()
            }
        } else null

        lines.forEachIndexed { idx, line ->
            val y = startY + idx * lineHeight
            if (strokePaint != null) {
                canvas.drawText(line, cx, y, strokePaint)
            }
            canvas.drawText(line, cx, y, fillPaint)
        }
    }

    private fun drawShapeSpec(canvas: Canvas, spec: ShapeLayerSpec, cx: Float, cy: Float) {
        val halfW = spec.widthPx * 0.5f
        val halfH = spec.heightPx * 0.5f
        val rect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            if (spec.useGradient) {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    spec.fillColor, spec.gradientEndColor,
                    Shader.TileMode.CLAMP
                )
            } else {
                color = spec.fillColor
            }
            if (spec.shadowRadiusPx > 0.5f) {
                setShadowLayer(spec.shadowRadiusPx, 4f, 6f, 0x88000000.toInt())
            }
        }

        val strokePaint = if (spec.strokeWidthPx > 0.5f) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = spec.strokeWidthPx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = spec.strokeColor
            }
        } else null

        when (spec.shapeKind) {
            ShapeKind.RECTANGLE -> {
                canvas.drawRect(rect, fillPaint)
                strokePaint?.let { canvas.drawRect(rect, it) }
            }
            ShapeKind.ROUNDED_RECT -> {
                val r = min(halfW, halfH) * 0.28f
                canvas.drawRoundRect(rect, r, r, fillPaint)
                strokePaint?.let { canvas.drawRoundRect(rect, r, r, it) }
            }
            ShapeKind.CIRCLE -> {
                val radius = min(halfW, halfH)
                canvas.drawCircle(cx, cy, radius, fillPaint)
                strokePaint?.let { canvas.drawCircle(cx, cy, radius, it) }
            }
            ShapeKind.ELLIPSE -> {
                canvas.drawOval(rect, fillPaint)
                strokePaint?.let { canvas.drawOval(rect, it) }
            }
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(cx, rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                canvas.drawPath(path, fillPaint)
                strokePaint?.let { canvas.drawPath(path, it) }
            }
            ShapeKind.STAR -> {
                val path = buildStarPath(cx, cy, min(halfW, halfH), min(halfW, halfH) * 0.45f, 5)
                canvas.drawPath(path, fillPaint)
                strokePaint?.let { canvas.drawPath(path, it) }
            }
            ShapeKind.LINE -> {
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(6f, spec.strokeWidthPx * 2f)
                    strokeCap = Paint.Cap.ROUND
                    color = spec.fillColor
                }
                canvas.drawLine(rect.left, cy, rect.right, cy, linePaint)
            }
            ShapeKind.ARROW -> {
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(8f, spec.strokeWidthPx * 2.2f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    color = spec.fillColor
                }
                canvas.drawLine(rect.left, cy, rect.right - 22f, cy, linePaint)
                val headSize = min(halfH * 0.65f, 44f)
                val headPath = Path().apply {
                    moveTo(rect.right, cy)
                    lineTo(rect.right - headSize, cy - headSize * 0.7f)
                    lineTo(rect.right - headSize, cy + headSize * 0.7f)
                    close()
                }
                canvas.drawPath(headPath, fillPaint)
            }
            ShapeKind.STICKER_BADGE -> {
                val radius = min(halfW, halfH)
                canvas.drawCircle(cx, cy, radius, fillPaint)
                strokePaint?.let { canvas.drawCircle(cx, cy, radius, it) }
                val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = radius * 1.15f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                }
                canvas.drawText(spec.stickerSymbol, cx, cy + radius * 0.4f, symbolPaint)
            }
        }
    }

    private fun buildStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int): Path {
        val path = Path()
        val step = PI / points
        var angle = -PI / 2.0
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outerR else innerR
            val x = (cx + cos(angle) * r).toFloat()
            val y = (cy + sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            angle += step
        }
        path.close()
        return path
    }

    private fun applyMaskInPlace(layerBmp: Bitmap, maskBmp: Bitmap, inverted: Boolean) {
        val w = layerBmp.width
        val h = layerBmp.height
        val scaledMask = if (maskBmp.width == w && maskBmp.height == h) {
            maskBmp
        } else {
            Bitmap.createScaledBitmap(maskBmp, w, h, true)
        }
        val layerPx = IntArray(w * h)
        val maskPx = IntArray(w * h)
        layerBmp.getPixels(layerPx, 0, w, 0, 0, w, h)
        scaledMask.getPixels(maskPx, 0, w, 0, 0, w, h)
        for (i in layerPx.indices) {
            val lp = layerPx[i]
            val mp = maskPx[i]
            val maskLuma = (((mp ushr 16) and 0xFF) + ((mp ushr 8) and 0xFF) + (mp and 0xFF)) / 3
            val factor = if (inverted) (255 - maskLuma) / 255f else maskLuma / 255f
            val newA = (((lp ushr 24) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
            layerPx[i] = (newA shl 24) or (lp and 0x00FFFFFF)
        }
        layerBmp.setPixels(layerPx, 0, w, 0, 0, w, h)
        if (scaledMask !== maskBmp) scaledMask.recycle()
    }

    private fun applyClippingMaskInPlace(layerBmp: Bitmap, baseAlphaBmp: Bitmap) {
        val canvas = Canvas(layerBmp)
        val clipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(baseAlphaBmp, 0f, 0f, clipPaint)
    }

    fun cropDocument(document: PhotoDocument, cropRectNorm: RectF): PhotoDocument {
        val left = (cropRectNorm.left.coerceIn(0f, 0.95f) * document.canvasWidth).roundToInt()
        val top = (cropRectNorm.top.coerceIn(0f, 0.95f) * document.canvasHeight).roundToInt()
        val right = (cropRectNorm.right.coerceIn(cropRectNorm.left + 0.05f, 1f) * document.canvasWidth).roundToInt()
        val bottom = (cropRectNorm.bottom.coerceIn(cropRectNorm.top + 0.05f, 1f) * document.canvasHeight).roundToInt()
        val newW = max(16, right - left)
        val newH = max(16, bottom - top)
        val shiftX = (document.canvasWidth * 0.5f) - (left + newW * 0.5f)
        val shiftY = (document.canvasHeight * 0.5f) - (top + newH * 0.5f)

        val shiftedLayers = document.layers.map { layer ->
            layer.copy(
                transform = layer.transform.copy(
                    offsetX = layer.transform.offsetX + shiftX,
                    offsetY = layer.transform.offsetY + shiftY
                )
            )
        }
        return document.copy(
            canvasWidth = newW,
            canvasHeight = newH,
            layers = shiftedLayers
        )
    }

    fun resizeDocument(document: PhotoDocument, newWidth: Int, newHeight: Int): PhotoDocument {
        val w = newWidth.coerceIn(32, 4096)
        val h = newHeight.coerceIn(32, 4096)
        val sx = w.toFloat() / max(1, document.canvasWidth).toFloat()
        val sy = h.toFloat() / max(1, document.canvasHeight).toFloat()
        val resizedLayers = document.layers.map { layer ->
            layer.copy(
                transform = layer.transform.copy(
                    offsetX = layer.transform.offsetX * sx,
                    offsetY = layer.transform.offsetY * sy,
                    scaleX = layer.transform.scaleX * sx,
                    scaleY = layer.transform.scaleY * sy
                )
            )
        }
        return document.copy(canvasWidth = w, canvasHeight = h, layers = resizedLayers)
    }

    /**
     * Estimates unscaled local width & height of a layer in document pixels so interactive
     * on-canvas Move/Scale/Rotate handles wrap raster, text, and shape layers accurately.
     */
    fun estimateLayerBaseSize(layer: PhotoLayer, docW: Float, docH: Float): Pair<Float, Float> {
        return when (layer.type) {
            LayerType.RASTER -> {
                val bmp = layer.rasterBitmap
                if (bmp != null && !bmp.isRecycled) {
                    bmp.width.toFloat().coerceAtLeast(32f) to bmp.height.toFloat().coerceAtLeast(32f)
                } else {
                    docW * 0.5f to docH * 0.5f
                }
            }
            LayerType.SHAPE -> {
                val spec = layer.shapeSpec
                if (spec != null) {
                    spec.widthPx.coerceAtLeast(48f) to spec.heightPx.coerceAtLeast(48f)
                } else {
                    240f to 180f
                }
            }
            LayerType.TEXT -> {
                val spec = layer.textSpec
                if (spec != null) {
                    val lines = spec.text.split("\n")
                    val longest = lines.maxOfOrNull { it.length }?.coerceAtLeast(3) ?: 6
                    val estW = (longest * spec.fontSizePx * 0.62f + 44f).coerceIn(120f, docW * 1.25f)
                    val estH = (lines.size * spec.fontSizePx * 1.32f + 28f).coerceIn(64f, docH * 1.1f)
                    estW to estH
                } else {
                    320f to 100f
                }
            }
            else -> docW * 0.5f to docH * 0.5f
        }
    }
}
