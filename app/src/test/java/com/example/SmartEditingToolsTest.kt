package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.example.photostudio.adjustment.AdjustmentEngine
import com.example.photostudio.adjustment.ColorAdjustments
import com.example.photostudio.drawing.BrushSettings
import com.example.photostudio.drawing.DrawingEngine
import com.example.photostudio.drawing.EditorTool
import androidx.exifinterface.media.ExifInterface
import com.example.photostudio.export.PhotoExifEngine
import com.example.photostudio.export.PhotoExportEngine
import com.example.photostudio.export.PhotoExportFormat
import com.example.photostudio.filter.FilterConfig
import com.example.photostudio.filter.FilterEngine
import com.example.photostudio.filter.FilterPreset
import com.example.photostudio.layer.LayerTransform
import com.example.photostudio.layer.LayerType
import com.example.photostudio.layer.PhotoBlendMode
import com.example.photostudio.layer.PhotoDocument
import com.example.photostudio.layer.PhotoLayer
import com.example.photostudio.layer.ShapeKind
import com.example.photostudio.layer.ShapeLayerSpec
import com.example.photostudio.layer.TextLayerSpec
import com.example.photostudio.render.HistoryManager
import com.example.photostudio.render.RenderEngine
import com.example.photostudio.selection.SelectionEngine
import com.example.photostudio.selection.SmartSubjectRemover
import com.example.photostudio.storage.PfsProjectSerializer
import com.example.photostudio.storage.PhotoStudioExtrasStore
import com.example.processing.DocumentProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmartEditingToolsTest {

    private fun solidBitmap(w: Int, h: Int, color: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    @Test
    fun `multi-layer compositing respects blend modes opacity masks clipping crop and resize`() {
        val base = solidBitmap(120, 120, Color.rgb(40, 80, 200))
        val overlayBmp = solidBitmap(120, 120, Color.rgb(240, 60, 40))
        val maskBmp = solidBitmap(120, 120, Color.BLACK).apply {
            // Left half visible (white), right half hidden (black)
            for (y in 0 until 120) {
                for (x in 0 until 60) setPixel(x, y, Color.WHITE)
            }
        }

        val doc = PhotoDocument(
            name = "Composite Test",
            canvasWidth = 120,
            canvasHeight = 120,
            layers = listOf(
                PhotoLayer(name = "Base", type = LayerType.RASTER, rasterBitmap = base),
                PhotoLayer(
                    name = "Masked Overlay",
                    type = LayerType.RASTER,
                    rasterBitmap = overlayBmp,
                    opacity = 0.85f,
                    blendMode = PhotoBlendMode.MULTIPLY,
                    hasMask = true,
                    maskBitmap = maskBmp
                ),
                PhotoLayer(
                    name = "Badge",
                    type = LayerType.SHAPE,
                    shapeSpec = ShapeLayerSpec(shapeKind = ShapeKind.CIRCLE, widthPx = 40f, heightPx = 40f, fillColor = Color.GREEN)
                ),
                PhotoLayer(
                    name = "Title",
                    type = LayerType.TEXT,
                    textSpec = TextLayerSpec(text = "PF", fontSizePx = 28f, textColor = Color.WHITE)
                )
            )
        )

        val rendered = RenderEngine.renderComposite(doc)
        assertEquals(120, rendered.width)
        assertEquals(120, rendered.height)
        // Left vs right edge differ because mask hides overlay on right half
        assertNotEquals(rendered.getPixel(10, 10), rendered.getPixel(110, 10))
        rendered.recycle()

        val cropped = RenderEngine.cropDocument(doc, RectF(0.25f, 0.25f, 0.75f, 0.75f))
        assertEquals(60, cropped.canvasWidth)
        assertEquals(60, cropped.canvasHeight)

        val resized = RenderEngine.resizeDocument(cropped, 200, 150)
        assertEquals(200, resized.canvasWidth)
        assertEquals(150, resized.canvasHeight)
    }

    @Test
    fun `history manager supports undo redo branch truncation and jumpTo`() {
        val hm = HistoryManager(maxEntries = 10)
        val d0 = PhotoDocument(name = "Step 0", canvasWidth = 64, canvasHeight = 64)
        hm.reset(d0, "Initial")
        assertFalse(hm.canUndo)
        assertFalse(hm.canRedo)

        hm.push(d0.copy(name = "Step 1"), "Brush")
        hm.push(d0.copy(name = "Step 2"), "Filter")
        assertTrue(hm.canUndo)
        assertFalse(hm.canRedo)

        val u1 = hm.undo()
        assertEquals("Step 1", u1?.name)
        assertTrue(hm.canRedo)

        val r1 = hm.redo()
        assertEquals("Step 2", r1?.name)

        val jumped = hm.jumpTo(0)
        assertEquals("Step 0", jumped?.name)
    }

    @Test
    fun `adjustment engine applies tonal controls and computes 64-bin RGB histogram`() {
        val src = solidBitmap(64, 64, Color.rgb(100, 110, 120))
        val bright = AdjustmentEngine.applyAdjustments(
            src,
            ColorAdjustments(brightness = 0.4f, contrast = 0.2f, saturation = 0.25f, vignette = 0.2f)
        )
        val origRed = Color.red(src.getPixel(32, 32))
        val newRed = Color.red(bright.getPixel(32, 32))
        assertTrue("Expected brighter center red pixel ($newRed > $origRed)", newRed > origRed)

        val hist = AdjustmentEngine.computeRgbHistogram(bright)
        assertEquals(64, hist.redBins.size)
        assertEquals(64, hist.lumaBins.size)
        assertTrue(hist.lumaBins.any { it > 0f })
        src.recycle()
        bright.recycle()
    }

    @Test
    fun `filter engine executes core optical and artistic presets cleanly`() {
        val src = solidBitmap(48, 48, Color.rgb(180, 90, 50))
        val presetsToCheck = listOf(
            FilterPreset.GAUSSIAN_BLUR,
            FilterPreset.MOTION_BLUR,
            FilterPreset.SHARPEN,
            FilterPreset.GRAYSCALE,
            FilterPreset.SEPIA,
            FilterPreset.VINTAGE,
            FilterPreset.CINEMATIC,
            FilterPreset.DUOTONE,
            FilterPreset.PIXELATE,
            FilterPreset.POSTERIZE
        )
        presetsToCheck.forEach { preset ->
            val intensity = if (preset == FilterPreset.GRAYSCALE) 1.0f else 0.8f
            val out = FilterEngine.applyFilter(src, FilterConfig(preset = preset, intensity = intensity, radius = 4f))
            assertEquals(48, out.width)
            assertEquals(48, out.height)
            if (preset == FilterPreset.GRAYSCALE) {
                val px = out.getPixel(24, 24)
                assertEquals(Color.red(px), Color.green(px))
                assertEquals(Color.green(px), Color.blue(px))
            }
            out.recycle()
        }
        src.recycle()
    }

    @Test
    fun `selection drawing and offline background removal work accurately`() {
        // White backdrop with centered blue subject square
        val bmp = solidBitmap(80, 80, Color.WHITE)
        for (y in 24..56) {
            for (x in 24..56) bmp.setPixel(x, y, Color.rgb(20, 60, 210))
        }

        val wand = SelectionEngine.magicWandSelect(bmp, 40, 40, tolerance = 20)
        assertTrue(wand.selectedPixelCount >= 32 * 32)

        val cutout = SelectionEngine.removeBackgroundOffline(bmp, sensitivity = 35)
        assertEquals(0, Color.alpha(cutout.getPixel(2, 2)))
        assertEquals(255, Color.alpha(cutout.getPixel(40, 40)))
        cutout.recycle()

        // Red-Eye Removal test
        val eyeBmp = solidBitmap(40, 40, Color.rgb(220, 30, 30))
        DrawingEngine.applyRedEyeAtPoint(eyeBmp, 20f, 20f, 12f)
        val fixed = eyeBmp.getPixel(20, 20)
        assertTrue("Red channel should be neutralized", Color.red(fixed) < 80)
        eyeBmp.recycle()

        // Paint bucket & brush stroke test
        val paintTarget = solidBitmap(40, 40, Color.WHITE)
        DrawingEngine.floodFillBucket(paintTarget, 10, 10, Color.BLUE, tolerance = 20)
        assertEquals(Color.BLUE, paintTarget.getPixel(25, 25))
        DrawingEngine.drawStrokeSegment(
            target = paintTarget,
            tool = EditorTool.PENCIL,
            from = PointF(5f, 5f),
            to = PointF(15f, 15f),
            settings = BrushSettings(sizePx = 8f, primaryColor = Color.RED)
        )
        assertEquals(Color.RED, paintTarget.getPixel(10, 10))
        paintTarget.recycle()
        bmp.recycle()
    }

    @Test
    fun `photo export engine encodes valid BMP TIFF PNG and renders SVG`() {
        val sample = solidBitmap(24, 16, Color.rgb(62, 76, 224))

        val bmpStream = ByteArrayOutputStream()
        PhotoExportEngine.writeBmp32(sample, bmpStream)
        val bmpBytes = bmpStream.toByteArray()
        assertEquals('B'.code.toByte(), bmpBytes[0])
        assertEquals('M'.code.toByte(), bmpBytes[1])
        assertEquals(54 + 24 * 16 * 4, bmpBytes.size)

        val tiffStream = ByteArrayOutputStream()
        PhotoExportEngine.writeBaselineTiffRgba(sample, tiffStream)
        val tiffBytes = tiffStream.toByteArray()
        assertEquals('I'.code.toByte(), tiffBytes[0])
        assertEquals('I'.code.toByte(), tiffBytes[1])
        assertEquals(42.toByte(), tiffBytes[2])
        assertTrue(tiffBytes.size > 24 * 16 * 4)

        val svg = """<svg viewBox="0 0 100 100"><rect x="10" y="10" width="80" height="80" fill="#4EDBA9"/><circle cx="50" cy="50" r="20" fill="#18222F"/></svg>"""
        val svgBmp = PhotoExportEngine.renderBasicSvg(svg, targetSize = 100)
        assertEquals(100, svgBmp.width)
        assertEquals(100, svgBmp.height)
        assertNotEquals(0, Color.alpha(svgBmp.getPixel(50, 50)))
        svgBmp.recycle()
        sample.recycle()
    }

    @Test
    fun `pfs project serializer round-trips editable layers masks and adjustments losslessly`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempPfs = File(context.cacheDir, "test_roundtrip_${System.currentTimeMillis()}.pfs")
        val tempThumb = File(context.cacheDir, "test_thumb_${System.currentTimeMillis()}.jpg")

        val doc = PhotoDocument(
            name = "Poster Draft",
            canvasWidth = 96,
            canvasHeight = 96,
            layers = listOf(
                PhotoLayer(name = "BG", type = LayerType.RASTER, rasterBitmap = solidBitmap(96, 96, Color.DKGRAY)),
                PhotoLayer(
                    name = "Headline",
                    type = LayerType.TEXT,
                    opacity = 0.9f,
                    blendMode = PhotoBlendMode.OVERLAY,
                    transform = LayerTransform(offsetX = 12f, rotationDegrees = 15f),
                    textSpec = TextLayerSpec(text = "PIXELFORGE", fontSizePx = 32f)
                )
            ),
            globalAdjustments = ColorAdjustments(contrast = 0.25f, vibrance = 0.3f),
            activeFilter = FilterConfig(preset = FilterPreset.CINEMATIC, intensity = 0.65f)
        )

        PfsProjectSerializer.saveToPfsFile(doc, tempPfs, tempThumb)
        assertTrue(tempPfs.exists() && tempPfs.length() > 100)
        assertTrue(tempThumb.exists() && tempThumb.length() > 50)

        val reloaded = PfsProjectSerializer.loadFromPfsFile(tempPfs)
        assertEquals("Poster Draft", reloaded.name)
        assertEquals(2, reloaded.layers.size)
        assertEquals(PhotoBlendMode.OVERLAY, reloaded.layers[1].blendMode)
        assertEquals("PIXELFORGE", reloaded.layers[1].textSpec?.text)
        assertEquals(FilterPreset.CINEMATIC, reloaded.activeFilter.preset)
        assertEquals(0.25f, reloaded.globalAdjustments.contrast, 0.01f)
        assertNotNull(reloaded.layers[0].rasterBitmap)

        tempPfs.delete()
        tempThumb.delete()
    }

    @Test
    fun `pdf studio metadata split and Workflow E replace page preserve original PDF`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)
        val processor = DocumentProcessor()

        // Create a real 2-page PDF with author metadata using PDFBox
        val origPdf = File(context.cacheDir, "orig_doc_${System.currentTimeMillis()}.pdf")
        PDDocument().use { doc ->
            val info = PDDocumentInformation().apply {
                author = "Privacy Author"
                creator = "Smart Editing Suite Test"
                title = "Quarterly Report"
            }
            doc.documentInformation = info
            repeat(2) { idx ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText("Hello Smart Editing Tools Page ${idx + 1}")
                    cs.endText()
                }
            }
            doc.save(origPdf)
        }
        val origBytesBefore = origPdf.readBytes()

        // 1. Metadata Parse
        val meta = processor.parsePdfMetadata(context, origPdf, "quarterly.pdf")
        assertEquals("Privacy Author", meta.author)
        assertEquals("Smart Editing Suite Test", meta.creatorSoftware)
        assertEquals(2, meta.pageCount)

        // 2. Local Text Extraction
        val extracted = processor.extractPdfText(context, origPdf, "quarterly.pdf") { _, _ -> }
        assertTrue(extracted.fullText.contains("Hello Smart Editing Tools Page 1"))
        assertTrue(extracted.fullText.contains("Page 2"))

        // 3. Individual Split into 2 PDFs + ZIP
        val zipOut = File(context.cacheDir, "split_out_${System.currentTimeMillis()}.zip")
        val splitRes = processor.splitPdfIntoIndividualFiles(
            context = context,
            inputFile = origPdf,
            baseDisplayName = "quarterly.pdf",
            selectedPagesOneIndexed = listOf(1, 2),
            outputDir = context.cacheDir,
            zipOutputFile = zipOut
        ) { _, _ -> }
        assertEquals(2, splitRes.items.size)
        assertTrue(zipOut.exists() && zipOut.length() > 100)

        // 4. Workflow E: Replace page 1 with edited Photo Studio PNG in a NEW PDF copy
        val editedPng = File(context.cacheDir, "edited_p1_${System.currentTimeMillis()}.png")
        val bmp = solidBitmap(160, 200, Color.rgb(78, 219, 169))
        PhotoExportEngine.encodeBitmapToFile(bmp, PhotoExportFormat.PNG, 100, false, outputFile = editedPng)
        bmp.recycle()

        val replacedPdf = File(context.cacheDir, "replaced_copy_${System.currentTimeMillis()}.pdf")
        val replacedOutput = processor.replaceOrInsertImagePageInPdf(
            context = context,
            originalPdfFile = origPdf,
            baseDisplayName = "quarterly.pdf",
            editedImageFile = editedPng,
            targetPageOneIndexed = 1,
            replacePage = true,
            outputFile = replacedPdf
        )
        assertEquals(2, replacedOutput.pageCount)
        assertTrue(replacedPdf.exists() && replacedPdf.length() > 100)
        // Verify original PDF bytes were NEVER overwritten
        assertTrue(origBytesBefore.contentEquals(origPdf.readBytes()))

        // 5. Workflow E (Insert mode): Insert after page 1 -> 3 pages
        val insertedPdf = File(context.cacheDir, "inserted_copy_${System.currentTimeMillis()}.pdf")
        val insertedOutput = processor.replaceOrInsertImagePageInPdf(
            context = context,
            originalPdfFile = origPdf,
            baseDisplayName = "quarterly.pdf",
            editedImageFile = editedPng,
            targetPageOneIndexed = 1,
            replacePage = false,
            outputFile = insertedPdf
        )
        assertEquals(3, insertedOutput.pageCount)

        // Cleanup temp test artifacts
        origPdf.delete(); zipOut.delete(); editedPng.delete(); replacedPdf.delete(); insertedPdf.delete()
    }

    @Test
    fun `photo exif engine detects GPS and camera tags and scrubs all sensitive metadata`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dirtyJpg = File(context.cacheDir, "exif_dirty_${System.currentTimeMillis()}.jpg")
        val cleanJpg = File(context.cacheDir, "exif_clean_${System.currentTimeMillis()}.jpg")

        val sample = solidBitmap(64, 48, Color.rgb(40, 120, 210))
        PhotoExportEngine.encodeBitmapToFile(sample, PhotoExportFormat.JPG, 92, false, outputFile = dirtyJpg)
        sample.recycle()

        // Embed camera + GPS EXIF metadata
        val exif = ExifInterface(dirtyJpg.absolutePath)
        exif.setAttribute(ExifInterface.TAG_MAKE, "PixelTestCam")
        exif.setAttribute(ExifInterface.TAG_MODEL, "Studio Pro 9")
        exif.setAttribute(ExifInterface.TAG_SOFTWARE, "TestCamera Firmware 2.1")
        exif.setLatLong(23.8103, 90.4125)
        exif.saveAttributes()

        val dirtyReport = PhotoExifEngine.inspectFromFile(dirtyJpg, "vacation.jpg")
        assertTrue("Expected GPS location to be detected", dirtyReport.hasGpsLocation)
        assertTrue("Expected sensitive metadata flag", dirtyReport.hasSensitiveMetadata)
        assertEquals("PixelTestCam", dirtyReport.cameraMake)
        assertEquals("Studio Pro 9", dirtyReport.cameraModel)
        assertTrue(dirtyReport.detectedIdentifyingTags >= 4)

        // Scrub EXIF to new clean JPEG
        PhotoExifEngine.scrubExifFromFile(dirtyJpg, cleanJpg, PhotoExportFormat.JPG, 95)
        val cleanReport = PhotoExifEngine.inspectFromFile(cleanJpg, "vacation_clean.jpg")
        assertFalse("GPS must be scrubbed completely", cleanReport.hasGpsLocation)
        assertFalse("No sensitive EXIF tags should remain", cleanReport.hasSensitiveMetadata)
        assertEquals(0, cleanReport.detectedIdentifyingTags)
        assertEquals(64, cleanReport.width)
        assertEquals(48, cleanReport.height)

        dirtyJpg.delete()
        cleanJpg.delete()
    }

    @Test
    fun `color grade presets store persists custom presets and pfs preserves custom font metadata`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PhotoStudioExtrasStore(context)

        val initial = store.loadAllColorPresets()
        assertTrue("Expected at least 6 built-in presets", initial.size >= 6)

        val saved = store.saveCustomPreset(
            name = "Dhaka Sunset",
            adjustments = ColorAdjustments(temperature = 0.42f, contrast = 0.2f),
            filter = FilterConfig(preset = FilterPreset.VINTAGE, intensity = 0.6f)
        )
        val afterSave = store.loadAllColorPresets()
        assertTrue(afterSave.any { it.id == saved.id && it.name == "Dhaka Sunset" })

        val afterDelete = store.deleteCustomPreset(saved.id)
        assertFalse(afterDelete.any { it.id == saved.id })

        // Verify customFontPath/customFontName round-trip in .pfs archive
        val tempPfs = File(context.cacheDir, "font_roundtrip_${System.currentTimeMillis()}.pfs")
        val textLayer = PhotoLayer(
            name = "Bangla Title",
            type = LayerType.TEXT,
            textSpec = TextLayerSpec(
                text = "স্মার্ট এডিটিং টুলস",
                customFontPath = "/data/local/tmp/solaimanlipi.ttf",
                customFontName = "SolaimanLipi",
                fontSizePx = 48f
            )
        )
        val doc = PhotoDocument(name = "FontTest", canvasWidth = 100, canvasHeight = 100, layers = listOf(textLayer))
        PfsProjectSerializer.saveToPfsFile(doc, tempPfs)
        val reloaded = PfsProjectSerializer.loadFromPfsFile(tempPfs)
        assertEquals("/data/local/tmp/solaimanlipi.ttf", reloaded.layers.first().textSpec?.customFontPath)
        assertEquals("SolaimanLipi", reloaded.layers.first().textSpec?.customFontName)
        assertEquals("স্মার্ট এডিটিং টুলস", reloaded.layers.first().textSpec?.text)
        tempPfs.delete()
    }

    @Test
    fun `smart subject remover applies confidence mask and falls back cleanly plus layer bounds estimation`(): Unit = runBlocking {
        val src = solidBitmap(40, 40, Color.WHITE)
        for (y in 10..30) {
            for (x in 10..30) src.setPixel(x, y, Color.rgb(18, 90, 220))
        }

        // Verify confidence mask application with centered foreground (1.0f) and transparent edges (0.0f)
        val buf = ByteBuffer.allocate(40 * 40 * 4).order(ByteOrder.nativeOrder())
        for (y in 0 until 40) {
            for (x in 0 until 40) {
                val inside = x in 10..30 && y in 10..30
                buf.putFloat(if (inside) 0.98f else 0.02f)
            }
        }
        val masked = SmartSubjectRemover.applyConfidenceMask(src, buf, 40, 40)
        assertNotNull(masked)
        assertEquals(0, Color.alpha(masked!!.getPixel(2, 2)))
        assertEquals(255, Color.alpha(masked.getPixel(20, 20)))
        masked.recycle()

        // Verify smart removal fallback works seamlessly even without ML Kit native binary in JVM test
        val result = SmartSubjectRemover.removeBackgroundSmart(src, fallbackSensitivity = 35)
        assertEquals(0, Color.alpha(result.bitmap.getPixel(1, 1)))
        assertEquals(255, Color.alpha(result.bitmap.getPixel(20, 20)))
        result.bitmap.recycle()

        // Verify layer base size estimation for transform handles
        val rasterLayer = PhotoLayer(name = "Photo", type = LayerType.RASTER, rasterBitmap = src)
        val (rw, rh) = RenderEngine.estimateLayerBaseSize(rasterLayer, 1080f, 1080f)
        assertEquals(40f, rw, 0.1f)
        assertEquals(40f, rh, 0.1f)
        src.recycle()
    }
}
