package com.example.photostudio.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PhotoExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val supportsTransparency: Boolean,
    val supportsQuality: Boolean
) {
    PNG("PNG (Lossless)", "png", "image/png", true, false),
    JPG("JPEG (Photo)", "jpg", "image/jpeg", false, true),
    WEBP("WEBP (Modern)", "webp", "image/webp", true, true),
    BMP("BMP (Uncompressed)", "bmp", "image/bmp", true, false),
    TIFF("TIFF (Print Archive)", "tif", "image/tiff", true, false),
    PFS("PFS (Editable Project)", "pfs", "application/octet-stream", true, false)
}

/**
 * Offline Image Import Decoder & Multi-Format Export Encoder.
 * - Imports JPG, JPEG, PNG, WEBP, BMP, TIFF (via ImageDecoder/BitmapFactory), and basic SVG vector files.
 * - Exports real PNG, JPG, WEBP, 32-bit BMP, and Baseline Uncompressed RGBA TIFF files.
 */
object PhotoExportEngine {

    suspend fun decodeImportedImage(
        context: Context,
        uri: Uri,
        displayName: String,
        maxDimension: Int = 2400
    ): Bitmap = withContext(Dispatchers.IO) {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()

        if (ext == "svg" || mime.contains("svg")) {
            val svgText = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to read SVG file.")
            return@withContext renderBasicSvg(svgText, targetSize = min(1400, maxDimension))
        }

        // Try Android ImageDecoder on API 28+ (supports PNG, JPEG, WEBP, BMP, HEIF, TIFF where device codecs exist)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    val maxSide = max(info.size.width, info.size.height)
                    if (maxSide > maxDimension) {
                        val ratio = maxDimension.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            max(1, (info.size.width * ratio).roundToInt()),
                            max(1, (info.size.height * ratio).roundToInt())
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) {
                return@withContext decoded.copy(Bitmap.Config.ARGB_8888, true)
            }
        }

        // Fallback BitmapFactory with memory-safe subsampling
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open image stream.")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("Unsupported or corrupted image file.")
        }
        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: error("Failed to decode image.")
        bmp.copy(Bitmap.Config.ARGB_8888, true)
    }

    suspend fun encodeBitmapToFile(
        bitmap: Bitmap,
        format: PhotoExportFormat,
        quality: Int,
        preserveTransparency: Boolean,
        opaqueBackgroundColor: Int = Color.WHITE,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        val prepared = if (!format.supportsTransparency || !preserveTransparency) {
            flattenTransparency(bitmap, opaqueBackgroundColor)
        } else {
            bitmap
        }
        try {
            FileOutputStream(outputFile).use { fos ->
                writeBitmapToStream(prepared, format, quality.coerceIn(25, 100), fos)
                fos.flush()
            }
            outputFile
        } finally {
            if (prepared !== bitmap) prepared.recycle()
        }
    }

    suspend fun writeBitmapToUri(
        context: Context,
        bitmap: Bitmap,
        format: PhotoExportFormat,
        quality: Int,
        preserveTransparency: Boolean,
        opaqueBackgroundColor: Int = Color.WHITE,
        targetUri: Uri
    ): Long = withContext(Dispatchers.IO) {
        val prepared = if (!format.supportsTransparency || !preserveTransparency) {
            flattenTransparency(bitmap, opaqueBackgroundColor)
        } else {
            bitmap
        }
        try {
            val baos = ByteArrayOutputStream()
            writeBitmapToStream(prepared, format, quality.coerceIn(25, 100), baos)
            val bytes = baos.toByteArray()
            context.contentResolver.openOutputStream(targetUri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Unable to open destination file.")
            bytes.size.toLong()
        } finally {
            if (prepared !== bitmap) prepared.recycle()
        }
    }

    private fun writeBitmapToStream(
        bitmap: Bitmap,
        format: PhotoExportFormat,
        quality: Int,
        out: OutputStream
    ) {
        when (format) {
            PhotoExportFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            PhotoExportFormat.JPG -> bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            PhotoExportFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out)
                } else {
                    @Suppress("DEPRECATION")
                    bitmap.compress(Bitmap.CompressFormat.WEBP, quality, out)
                }
            }
            PhotoExportFormat.BMP -> writeBmp32(bitmap, out)
            PhotoExportFormat.TIFF -> writeBaselineTiffRgba(bitmap, out)
            PhotoExportFormat.PFS -> error("Use PfsProjectSerializer for .pfs export.")
        }
    }

    private fun flattenTransparency(src: Bitmap, bgColor: Int): Bitmap {
        val flat = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(flat)
        c.drawColor(bgColor)
        c.drawBitmap(src, 0f, 0f, null)
        return flat
    }

    /**
     * Real uncompressed 32-bit BGRA BMP encoder (standard Windows BITMAPINFOHEADER).
     */
    fun writeBmp32(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val imageSize = w * h * 4
        val fileSize = 14 + 40 + imageSize
        val header = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN)
        // BITMAPFILEHEADER (14 bytes)
        header.put('B'.code.toByte())
        header.put('M'.code.toByte())
        header.putInt(fileSize)
        header.putShort(0)
        header.putShort(0)
        header.putInt(54)
        // BITMAPINFOHEADER (40 bytes)
        header.putInt(40)
        header.putInt(w)
        header.putInt(-h) // top-down bitmap
        header.putShort(1)
        header.putShort(32)
        header.putInt(0)
        header.putInt(imageSize)
        header.putInt(2835)
        header.putInt(2835)
        header.putInt(0)
        header.putInt(0)
        out.write(header.array())

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rowBuf = ByteArray(w * 4)
        for (y in 0 until h) {
            val rowOff = y * w
            var bi = 0
            for (x in 0 until w) {
                val p = pixels[rowOff + x]
                rowBuf[bi++] = (p and 0xFF).toByte()          // B
                rowBuf[bi++] = ((p ushr 8) and 0xFF).toByte() // G
                rowBuf[bi++] = ((p ushr 16) and 0xFF).toByte()// R
                rowBuf[bi++] = ((p ushr 24) and 0xFF).toByte()// A
            }
            out.write(rowBuf)
        }
    }

    /**
     * Real Baseline Uncompressed 32-bit RGBA Little-Endian TIFF encoder.
     */
    fun writeBaselineTiffRgba(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val stripByteCount = w * h * 4
        val numEntries = 11
        val ifdOffset = 8
        val bpsOffset = ifdOffset + 2 + numEntries * 12 + 4
        val pixelOffset = bpsOffset + 8

        val headerBuf = ByteBuffer.allocate(pixelOffset).order(ByteOrder.LITTLE_ENDIAN)
        // TIFF Header: II, magic 42, IFD offset
        headerBuf.put('I'.code.toByte())
        headerBuf.put('I'.code.toByte())
        headerBuf.putShort(42)
        headerBuf.putInt(ifdOffset)
        // IFD Entry Count
        headerBuf.putShort(numEntries.toShort())

        fun putTag(tag: Int, type: Int, count: Int, value: Int) {
            headerBuf.putShort(tag.toShort())
            headerBuf.putShort(type.toShort())
            headerBuf.putInt(count)
            headerBuf.putInt(value)
        }

        putTag(256, 4, 1, w)                  // ImageWidth
        putTag(257, 4, 1, h)                  // ImageLength
        putTag(258, 3, 4, bpsOffset)          // BitsPerSample (8,8,8,8)
        putTag(259, 3, 1, 1)                  // Compression = None
        putTag(262, 3, 1, 2)                  // PhotometricInterpretation = RGB
        putTag(273, 4, 1, pixelOffset)        // StripOffsets
        putTag(277, 3, 1, 4)                  // SamplesPerPixel = 4 (RGBA)
        putTag(278, 4, 1, h)                  // RowsPerStrip
        putTag(279, 4, 1, stripByteCount)     // StripByteCounts
        putTag(284, 3, 1, 1)                  // PlanarConfiguration = Chunky
        putTag(338, 3, 1, 2)                  // ExtraSamples = Unassociated Alpha
        headerBuf.putInt(0)                   // Next IFD = 0
        // BitsPerSample values (4 x uint16 = 8 bytes)
        headerBuf.putShort(8); headerBuf.putShort(8); headerBuf.putShort(8); headerBuf.putShort(8)
        out.write(headerBuf.array())

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rowBuf = ByteArray(w * 4)
        for (y in 0 until h) {
            val rowOff = y * w
            var bi = 0
            for (x in 0 until w) {
                val p = pixels[rowOff + x]
                rowBuf[bi++] = ((p ushr 16) and 0xFF).toByte() // R
                rowBuf[bi++] = ((p ushr 8) and 0xFF).toByte()  // G
                rowBuf[bi++] = (p and 0xFF).toByte()           // B
                rowBuf[bi++] = ((p ushr 24) and 0xFF).toByte() // A
            }
            out.write(rowBuf)
        }
    }

    /**
     * Pure-Kotlin offline SVG renderer supporting viewBox, rect, circle, ellipse, line, polygon, polyline.
     */
    fun renderBasicSvg(svgXml: String, targetSize: Int = 1024): Bitmap {
        var vbX = 0f; var vbY = 0f; var vbW = 512f; var vbH = 512f
        val elements = mutableListOf<Pair<String, Map<String, String>>>()

        val parser = Xml.newPullParser()
        parser.setInput(StringReader(svgXml))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val tag = parser.name.lowercase()
                val attrs = mutableMapOf<String, String>()
                for (i in 0 until parser.attributeCount) {
                    attrs[parser.getAttributeName(i).lowercase()] = parser.getAttributeValue(i)
                }
                if (tag == "svg") {
                    val vb = attrs["viewbox"]?.trim()?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }
                    if (vb != null && vb.size == 4) {
                        vbX = vb[0]; vbY = vb[1]; vbW = max(1f, vb[2]); vbH = max(1f, vb[3])
                    } else {
                        vbW = parseSvgFloat(attrs["width"], 512f)
                        vbH = parseSvgFloat(attrs["height"], 512f)
                    }
                } else {
                    elements.add(tag to attrs)
                }
            }
            event = parser.next()
        }

        val scale = targetSize.toFloat() / max(vbW, vbH)
        val outW = max(32, (vbW * scale).roundToInt())
        val outH = max(32, (vbH * scale).roundToInt())
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(scale, scale)
        canvas.translate(-vbX, -vbY)

        elements.forEach { (tag, attrs) ->
            val fillCol = parseSvgColor(attrs["fill"], defaultColor = if (tag == "line" || tag == "polyline") null else Color.BLACK)
            val strokeCol = parseSvgColor(attrs["stroke"], defaultColor = null)
            val strokeW = parseSvgFloat(attrs["stroke-width"], 2f)

            val fillPaint = fillCol?.let {
                Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = it }
            }
            val strokePaint = strokeCol?.let {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = it
                    strokeWidth = strokeW
                }
            }

            when (tag) {
                "rect" -> {
                    val x = parseSvgFloat(attrs["x"], 0f)
                    val y = parseSvgFloat(attrs["y"], 0f)
                    val w = parseSvgFloat(attrs["width"], 0f)
                    val h = parseSvgFloat(attrs["height"], 0f)
                    val rx = parseSvgFloat(attrs["rx"], 0f)
                    val r = RectF(x, y, x + w, y + h)
                    fillPaint?.let { canvas.drawRoundRect(r, rx, rx, it) }
                    strokePaint?.let { canvas.drawRoundRect(r, rx, rx, it) }
                }
                "circle" -> {
                    val cx = parseSvgFloat(attrs["cx"], 0f)
                    val cy = parseSvgFloat(attrs["cy"], 0f)
                    val rad = parseSvgFloat(attrs["r"], 0f)
                    fillPaint?.let { canvas.drawCircle(cx, cy, rad, it) }
                    strokePaint?.let { canvas.drawCircle(cx, cy, rad, it) }
                }
                "ellipse" -> {
                    val cx = parseSvgFloat(attrs["cx"], 0f)
                    val cy = parseSvgFloat(attrs["cy"], 0f)
                    val rx = parseSvgFloat(attrs["rx"], 0f)
                    val ry = parseSvgFloat(attrs["ry"], 0f)
                    val r = RectF(cx - rx, cy - ry, cx + rx, cy + ry)
                    fillPaint?.let { canvas.drawOval(r, it) }
                    strokePaint?.let { canvas.drawOval(r, it) }
                }
                "line" -> {
                    val p = strokePaint ?: Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; color = Color.BLACK; strokeWidth = strokeW
                    }
                    canvas.drawLine(
                        parseSvgFloat(attrs["x1"], 0f),
                        parseSvgFloat(attrs["y1"], 0f),
                        parseSvgFloat(attrs["x2"], 0f),
                        parseSvgFloat(attrs["y2"], 0f),
                        p
                    )
                }
                "polygon", "polyline" -> {
                    val nums = attrs["points"]?.trim()?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }
                    if (nums != null && nums.size >= 4) {
                        val path = Path().apply {
                            moveTo(nums[0], nums[1])
                            var i = 2
                            while (i + 1 < nums.size) {
                                lineTo(nums[i], nums[i + 1])
                                i += 2
                            }
                            if (tag == "polygon") close()
                        }
                        fillPaint?.let { canvas.drawPath(path, it) }
                        strokePaint?.let { canvas.drawPath(path, it) }
                    }
                }
            }
        }
        return bmp
    }

    private fun parseSvgFloat(raw: String?, fallback: Float): Float {
        if (raw.isNullOrBlank()) return fallback
        return raw.replace(Regex("[^0-9.\\-]"), "").toFloatOrNull() ?: fallback
    }

    private fun parseSvgColor(raw: String?, defaultColor: Int?): Int? {
        if (raw.isNullOrBlank()) return defaultColor
        val clean = raw.trim().lowercase()
        if (clean == "none" || clean == "transparent") return null
        return runCatching {
            val normalized = if (clean.startsWith("#") && clean.length == 4) {
                "#${clean[1]}${clean[1]}${clean[2]}${clean[2]}${clean[3]}${clean[3]}"
            } else clean
            Color.parseColor(normalized)
        }.getOrElse { defaultColor }
    }
}
