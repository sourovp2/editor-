package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.data.EphemeralWorkspaceManager
import com.example.photostudio.export.PhotoExifEngine
import com.example.photostudio.export.PhotoExportEngine
import com.example.photostudio.export.PhotoExportFormat
import com.example.photostudio.layer.PhotoDocument
import com.example.photostudio.storage.PfsProjectSerializer
import com.example.processing.DocumentProcessor
import com.example.storage.CustomExportFolderManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.render.VideoFrameCompositor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullAppExportAuditTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun fileProvider_resolvesAllThreeStudioExportDirectories() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authority = "${context.packageName}.ephemeral.fileprovider"

        val pdfFile = File(context.cacheDir, "docugenius_ephemeral_workspace/exports/audit.pdf").apply {
            parentFile?.mkdirs()
            writeText("%PDF-1.4\n")
        }
        val photoFile = File(context.cacheDir, "pixelforge_exports/audit.png").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val videoFile = File(context.cacheDir, "videostudio/exports/audit.mp4").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(0, 0, 0, 24))
        }

        val pdfUri = FileProvider.getUriForFile(context, authority, pdfFile)
        val photoUri = FileProvider.getUriForFile(context, authority, photoFile)
        val videoUri = FileProvider.getUriForFile(context, authority, videoFile)

        assertTrue(pdfUri.toString().contains("ephemeral_exports"))
        assertTrue(photoUri.toString().contains("pixelforge_exports"))
        assertTrue(videoUri.toString().contains("videostudio_exports"))

        pdfFile.delete()
        photoFile.delete()
        videoFile.delete()
    }

    @Test
    fun photoExportEngine_exportsAllRasterFormatsAndPfsArchiveCleanly() = runBlocking {
        val src = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.argb(200, 40, 140, 220))
        }

        val pngFile = tempFolder.newFile("out.png")
        PhotoExportEngine.encodeBitmapToFile(src, PhotoExportFormat.PNG, 100, true, Color.WHITE, pngFile)
        assertTrue(pngFile.length() > 32)
        val pngBytes = pngFile.readBytes()
        assertEquals(0x89.toByte(), pngBytes[0])
        assertEquals('P'.code.toByte(), pngBytes[1])

        val jpgFile = tempFolder.newFile("out.jpg")
        PhotoExportEngine.encodeBitmapToFile(src, PhotoExportFormat.JPG, 90, false, Color.WHITE, jpgFile)
        assertTrue(jpgFile.length() > 32)
        val jpgBytes = jpgFile.readBytes()
        assertEquals(0xFF.toByte(), jpgBytes[0])
        assertEquals(0xD8.toByte(), jpgBytes[1])

        val webpFile = tempFolder.newFile("out.webp")
        PhotoExportEngine.encodeBitmapToFile(src, PhotoExportFormat.WEBP, 88, true, Color.WHITE, webpFile)
        assertTrue(webpFile.length() > 16)

        val bmpFile = tempFolder.newFile("out.bmp")
        PhotoExportEngine.encodeBitmapToFile(src, PhotoExportFormat.BMP, 100, true, Color.WHITE, bmpFile)
        assertEquals(54L + 64L * 48L * 4L, bmpFile.length())
        val bmpBytes = bmpFile.readBytes()
        assertEquals('B'.code.toByte(), bmpBytes[0])
        assertEquals('M'.code.toByte(), bmpBytes[1])

        val tifFile = tempFolder.newFile("out.tif")
        PhotoExportEngine.encodeBitmapToFile(src, PhotoExportFormat.TIFF, 100, true, Color.WHITE, tifFile)
        assertTrue(tifFile.length() > 64L * 48L * 4L)
        val tifBytes = tifFile.readBytes()
        assertEquals('I'.code.toByte(), tifBytes[0])
        assertEquals('I'.code.toByte(), tifBytes[1])
        assertEquals(42.toByte(), tifBytes[2])

        val pfsFile = tempFolder.newFile("project.pfs")
        val doc = PhotoDocument(name = "Audit Design", canvasWidth = 64, canvasHeight = 48, layers = emptyList())
        PfsProjectSerializer.saveToPfsFile(doc, pfsFile)
        assertTrue(pfsFile.length() > 20)
        val reloaded = PfsProjectSerializer.loadFromPfsFile(pfsFile)
        assertEquals("Audit Design", reloaded.name)

        src.recycle()
    }

    @Test
    fun photoExifScrubber_removesGpsAndCameraMetadataCompletely() {
        val rawJpg = tempFolder.newFile("camera_photo.jpg")
        val bmp = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        FileOutputStream(rawJpg).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()

        // Embed sensitive GPS and camera tags
        ExifInterface(rawJpg.absolutePath).apply {
            setAttribute(ExifInterface.TAG_MAKE, "PixelTestCam")
            setAttribute(ExifInterface.TAG_MODEL, "Pro-99")
            setLatLong(23.8103, 90.4125)
            saveAttributes()
        }

        val before = PhotoExifEngine.inspectFromFile(rawJpg)
        assertTrue(before.hasGpsLocation)
        assertTrue(before.hasSensitiveMetadata)

        val cleanJpg = tempFolder.newFile("camera_photo_clean.jpg")
        PhotoExifEngine.scrubExifFromFile(rawJpg, cleanJpg, PhotoExportFormat.JPG, quality = 95)
        assertTrue(cleanJpg.length() > 50)
        assertNotNull(BitmapFactory.decodeFile(cleanJpg.absolutePath))

        val after = PhotoExifEngine.inspectFromFile(cleanJpg)
        assertFalse(after.hasGpsLocation)
        assertFalse(after.hasSensitiveMetadata)
    }

    @Test
    fun pdfProcessor_scrubsMetadataSplitsLosslesslyAndEphemeralWorkspaceSharesIt() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            PDFBoxResourceLoader.init(context)
            val workspace = EphemeralWorkspaceManager(context)
            val processor = DocumentProcessor()

            // Create a real 2-page PDF with sensitive author metadata
            val sourcePdf = workspace.createTempExportFile("AuditSource", "pdf")
            PDDocument().use { doc ->
                doc.addPage(PDPage())
                doc.addPage(PDPage())
                doc.documentInformation.author = "Secret Author"
                doc.documentInformation.creator = "AuditSuite"
                doc.save(sourcePdf)
            }

            // 1. Verify metadata inspection & lossless scrubbing
            val beforeMeta = processor.parsePdfMetadata(context, sourcePdf, "AuditSource.pdf")
            assertEquals(2, beforeMeta.pageCount)
            assertEquals("Secret Author", beforeMeta.author)

            val scrubbedPdf = workspace.createTempExportFile("AuditScrubbed", "pdf")
            val scrubOut = processor.stripPdfMetadata(context, sourcePdf, "AuditSource.pdf", scrubbedPdf)
            assertTrue(scrubOut.file.exists())
            assertTrue(scrubOut.outputSizeBytes > 200L)
            val header = scrubOut.file.inputStream().use { ByteArray(5).also { b -> it.read(b) } }
            assertEquals("%PDF-", String(header, Charsets.US_ASCII))

            val afterMeta = processor.parsePdfMetadata(context, scrubbedPdf, "AuditScrubbed.pdf")
            assertEquals(null, afterMeta.author)

            // 2. Verify lossless split into individual PDFs + ZIP export
            val zipFile = workspace.createTempExportFile("AuditSplit", "zip")
            val splitResult = processor.splitPdfIntoIndividualFiles(
                context = context,
                inputFile = scrubbedPdf,
                baseDisplayName = "AuditScrubbed.pdf",
                selectedPagesOneIndexed = listOf(1, 2),
                outputDir = workspace.exportsDir,
                zipOutputFile = zipFile,
                onProgress = { _, _ -> }
            )
            assertEquals(2, splitResult.items.size)
            assertTrue(splitResult.items.all { it.file.exists() && it.sizeBytes > 200L })
            assertTrue(splitResult.zipArchiveOutput.file.exists() && splitResult.zipArchiveOutput.outputSizeBytes > 200L)

            // 3. Verify ZIP archive integrity and valid %PDF- entries inside
            val zipEntries = mutableListOf<String>()
            java.util.zip.ZipInputStream(splitResult.zipArchiveOutput.file.inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    zipEntries.add(entry.name)
                    val entryBytes = zis.readBytes()
                    assertTrue(entryBytes.size > 200)
                    assertEquals("%PDF-", String(entryBytes.copyOfRange(0, 5), Charsets.US_ASCII))
                    zis.closeEntry()
                }
            }
            assertEquals(2, zipEntries.size)
            assertTrue(scrubOut.file.canonicalPath.startsWith(workspace.exportsDir.canonicalPath))
            workspace.clearAllWorkspaceFiles()
        }
    }

    @Test
    fun videoCompositor_rendersBlurBackgroundTransformColorGradeAndUnicodeOverlay() {
        val srcFrame = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(50, 120, 210))
        }
        val destFrame = Bitmap.createBitmap(108, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(destFrame)

        val clip = VideoClip(
            displayName = "ReelsClip.mp4",
            originalPath = "/tmp/reels.mp4",
            durationMs = 4000L,
            width = 160,
            height = 90,
            extraRotationDegrees = 0,
            flipHorizontal = true,
            colorGrade = VideoColorGrade(preset = VideoFilterPreset.CINEMATIC, contrast = 1.12f)
        )

        VideoFrameCompositor.drawFrameToCanvas(
            canvas = canvas,
            sourceBitmap = srcFrame,
            destWidth = destFrame.width,
            destHeight = destFrame.height,
            clip = clip,
            fitMode = CanvasFitMode.BLUR_BACKGROUND
        )
        VideoFrameCompositor.drawTextOverlays(
            canvas = canvas,
            width = destFrame.width,
            height = destFrame.height,
            timelineMs = 1000L,
            overlays = listOf(
                VideoTextOverlay(
                    text = "স্বাগতম • Hello",
                    style = TextOverlayStyle.TITLE,
                    startMs = 0L,
                    durationMs = 3000L
                )
            )
        )

        // Verify background blur painted top edge (not pure black) and center frame painted non-black
        assertNotEquals(Color.BLACK, destFrame.getPixel(54, 8))
        assertNotEquals(Color.BLACK, destFrame.getPixel(54, 96))

        srcFrame.recycle()
        destFrame.recycle()
    }

    @Test
    fun customExportFolderManager_persistsAndClearsConfiguration() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CustomExportFolderManager.resetForTest()

        val initial = CustomExportFolderManager.getCurrentConfig(context)
        assertFalse(initial.isConfigured)

        val uri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FSmartStudio")
        val updated = CustomExportFolderManager.setCustomFolder(context, uri)
        assertTrue(updated.isConfigured)
        assertEquals("Internal Storage/Documents/SmartStudio", updated.displayPath)

        val withSubfolders = CustomExportFolderManager.setOrganizeSubfolders(context, true)
        assertTrue(withSubfolders.organizeSubfolders)

        val cleared = CustomExportFolderManager.clearCustomFolder(context)
        assertFalse(cleared.isConfigured)
    }
}
