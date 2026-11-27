package com.example.processing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.multipdf.Splitter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PageSizeMode(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4 (210×297 mm)", 595, 842),
    LETTER("US Letter (8.5×11 in)", 612, 792),
    FIT_IMAGE("Fit to Image", 0, 0)
}

enum class ImageExportFormat(val label: String, val ext: String, val mimeType: String) {
    PNG("PNG (Lossless)", "png", "image/png"),
    JPEG("JPEG (Compact)", "jpg", "image/jpeg")
}

data class PdfPageThumbnail(
    val pageNumberOneIndexed: Int,
    val widthPt: Int,
    val heightPt: Int,
    val bitmap: Bitmap
)

data class PdfInspectionResult(
    val pageCount: Int,
    val firstPageWidthPt: Int,
    val firstPageHeightPt: Int,
    val fileSizeBytes: Long,
    val thumbnails: List<PdfPageThumbnail>
)

data class ProcessedOutput(
    val suggestedFileName: String,
    val mimeType: String,
    val file: File,
    val outputSizeBytes: Long,
    val inputSizeBytes: Long,
    val pageCount: Int,
    val summaryNote: String
)

data class ExtractedPdfPage(
    val pageNumber: Int,
    val text: String
)

data class PdfTextExtractionResult(
    val fileName: String,
    val pageCount: Int,
    val fullText: String,
    val pages: List<ExtractedPdfPage>,
    val wordCount: Int,
    val charCount: Int,
    val hasSelectableText: Boolean
)

data class PdfMetadataReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val pdfVersion: String,
    val isEncrypted: Boolean,
    val title: String?,
    val author: String?,
    val subject: String?,
    val keywords: String?,
    val creatorSoftware: String?,
    val producerEngine: String?,
    val creationDateFormatted: String?,
    val modificationDateFormatted: String?,
    val trapped: String?,
    val hasXmpMetadata: Boolean,
    val xmpBytesLength: Int,
    val customFields: Map<String, String>,
    val detectedIdentifyingFieldsCount: Int
)

data class IndividualSplitPdfItem(
    val pageNumber: Int,
    val suggestedFileName: String,
    val file: File,
    val sizeBytes: Long
)

data class SplitIntoIndividualFilesResult(
    val sourceFileName: String,
    val items: List<IndividualSplitPdfItem>,
    val zipArchiveOutput: ProcessedOutput
)

data class ExtractedPdfImage(
    val index: Int,
    val pageNumber: Int,
    val file: File,
    val width: Int,
    val height: Int,
    val sizeBytes: Long
)

/**
 * 100% On-Device Document Processing Engine.
 * Performs real PDF merging, page extraction/splitting, Image-to-PDF, PDF-to-Images (ZIP/PNG/JPG),
 * PDF compression & watermarking, and Text/Markdown-to-PDF formatting locally using Android SDK APIs.
 */
class DocumentProcessor {

    @Volatile
    private var pdfBoxInitialized = false

    suspend fun extractPdfText(
        context: Context,
        file: File,
        displayName: String,
        onProgress: (Float, String) -> Unit
    ): PdfTextExtractionResult = withContext(Dispatchers.Default) {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }

        onProgress(0.05f, "Opening PDF locally...")
        PDDocument.load(file).use { document ->
            if (document.isEncrypted) {
                error("This PDF is password-protected and cannot be read without unlocking.")
            }
            val pageCount = document.numberOfPages
            require(pageCount > 0) { "PDF contains no readable pages." }

            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                lineSeparator = "\n"
            }

            val pages = mutableListOf<ExtractedPdfPage>()
            val combined = StringBuilder()

            for (pageNum in 1..pageCount) {
                coroutineContext.ensureActive()
                onProgress(
                    pageNum.toFloat() / pageCount.toFloat(),
                    "Extracting text locally • Page $pageNum of $pageCount"
                )
                stripper.startPage = pageNum
                stripper.endPage = pageNum
                val rawPageText = stripper.getText(document).trim()
                pages.add(ExtractedPdfPage(pageNumber = pageNum, text = rawPageText))
                if (rawPageText.isNotEmpty()) {
                    if (combined.isNotEmpty()) {
                        combined.append("\n\n--- Page $pageNum ---\n\n")
                    }
                    combined.append(rawPageText)
                }
            }

            val fullText = combined.toString().trim()
            val words = if (fullText.isBlank()) {
                0
            } else {
                fullText.split(Regex("\\s+")).count { it.isNotBlank() }
            }

            PdfTextExtractionResult(
                fileName = displayName,
                pageCount = pageCount,
                fullText = fullText,
                pages = pages,
                wordCount = words,
                charCount = fullText.length,
                hasSelectableText = fullText.isNotBlank()
            )
        }
    }

    suspend fun parsePdfMetadata(
        context: Context,
        file: File,
        displayName: String
    ): PdfMetadataReport = withContext(Dispatchers.Default) {
        ensurePdfBoxInitialized(context)
        PDDocument.load(file).use { document ->
            val info = document.documentInformation
            val standardKeys = setOf(
                "Title", "Author", "Subject", "Keywords",
                "Creator", "Producer", "CreationDate", "ModDate", "Trapped"
            )
            val customFields = linkedMapOf<String, String>()
            info?.metadataKeys?.forEach { key ->
                if (key !in standardKeys) {
                    val value = info.getCustomMetadataValue(key)?.trim()
                    if (!value.isNullOrEmpty()) {
                        customFields[key] = value
                    }
                }
            }

            val xmpStream = document.documentCatalog?.metadata
            val xmpLength = runCatching { xmpStream?.length ?: 0 }.getOrDefault(0)
            val hasXmp = xmpStream != null && xmpLength > 0

            val title = info?.title?.trim()?.takeIf { it.isNotEmpty() }
            val author = info?.author?.trim()?.takeIf { it.isNotEmpty() }
            val subject = info?.subject?.trim()?.takeIf { it.isNotEmpty() }
            val keywords = info?.keywords?.trim()?.takeIf { it.isNotEmpty() }
            val creator = info?.creator?.trim()?.takeIf { it.isNotEmpty() }
            val producer = info?.producer?.trim()?.takeIf { it.isNotEmpty() }
            val createdStr = formatPdfCalendar(info?.creationDate)
            val modifiedStr = formatPdfCalendar(info?.modificationDate)
            val trapped = info?.trapped?.trim()?.takeIf { it.isNotEmpty() }

            val identifyingCount = listOfNotNull(
                title, author, subject, keywords, creator, producer, createdStr, modifiedStr
            ).size + customFields.size + if (hasXmp) 1 else 0

            PdfMetadataReport(
                fileName = displayName,
                fileSizeBytes = file.length(),
                pageCount = document.numberOfPages,
                pdfVersion = String.format(Locale.US, "%.1f", document.version),
                isEncrypted = document.isEncrypted,
                title = title,
                author = author,
                subject = subject,
                keywords = keywords,
                creatorSoftware = creator,
                producerEngine = producer,
                creationDateFormatted = createdStr,
                modificationDateFormatted = modifiedStr,
                trapped = trapped,
                hasXmpMetadata = hasXmp,
                xmpBytesLength = xmpLength,
                customFields = customFields,
                detectedIdentifyingFieldsCount = identifyingCount
            )
        }
    }

    suspend fun stripPdfMetadata(
        context: Context,
        inputFile: File,
        baseDisplayName: String,
        outputFile: File
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        ensurePdfBoxInitialized(context)
        var pageCount = 0
        PDDocument.load(inputFile).use { document ->
            if (document.isEncrypted) {
                error("Encrypted PDFs cannot have metadata modified locally.")
            }
            pageCount = document.numberOfPages
            document.documentInformation = PDDocumentInformation()
            document.documentCatalog.metadata = null
            document.save(outputFile)
        }
        val cleanBase = baseDisplayName.substringBeforeLast('.').ifBlank { "document" }
        ProcessedOutput(
            suggestedFileName = "${cleanBase}_scrubbed.pdf",
            mimeType = "application/pdf",
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = inputFile.length(),
            pageCount = pageCount,
            summaryNote = "Removed hidden author, dates, software tags, and XMP metadata losslessly."
        )
    }

    /**
     * Losslessly splits a multi-page PDF into individual single-page PDF files locally
     * using PDFBox Splitter, and also builds a convenient ZIP bundle of all generated PDFs.
     */
    suspend fun splitPdfIntoIndividualFiles(
        context: Context,
        inputFile: File,
        baseDisplayName: String,
        selectedPagesOneIndexed: List<Int>,
        outputDir: File,
        zipOutputFile: File,
        onProgress: (Float, String) -> Unit
    ): SplitIntoIndividualFilesResult = withContext(Dispatchers.Default) {
        ensurePdfBoxInitialized(context)
        val safeBase = baseDisplayName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .take(40)
            .ifBlank { "document" }

        val items = mutableListOf<IndividualSplitPdfItem>()
        PDDocument.load(inputFile).use { document ->
            if (document.isEncrypted) {
                error("Encrypted PDFs cannot be split without unlocking.")
            }
            val maxPage = document.numberOfPages
            require(maxPage > 0) { "PDF contains no readable pages." }

            val targetPages = if (selectedPagesOneIndexed.isEmpty()) {
                (1..maxPage).toList()
            } else {
                selectedPagesOneIndexed.distinct().sorted().filter { it in 1..maxPage }
            }
            require(targetPages.isNotEmpty()) { "Select at least one valid page (1..$maxPage)." }

            val splitDir = File(outputDir, "split_${System.currentTimeMillis()}").apply { mkdirs() }

            targetPages.forEachIndexed { idx, pageNum ->
                coroutineContext.ensureActive()
                onProgress(
                    (idx + 1).toFloat() / (targetPages.size + 1).toFloat(),
                    "Splitting page $pageNum into individual PDF (${idx + 1}/${targetPages.size})"
                )
                val splitter = Splitter().apply {
                    setStartPage(pageNum)
                    setEndPage(pageNum)
                    setSplitAtPage(1)
                }
                val singleDocs = splitter.split(document)
                try {
                    val singleDoc = singleDocs.firstOrNull()
                        ?: error("Failed to split page $pageNum.")
                    val suggestedName = String.format(Locale.US, "%s_page_%03d.pdf", safeBase, pageNum)
                    val outFile = File(splitDir, suggestedName)
                    singleDoc.save(outFile)
                    items.add(
                        IndividualSplitPdfItem(
                            pageNumber = pageNum,
                            suggestedFileName = suggestedName,
                            file = outFile,
                            sizeBytes = outFile.length()
                        )
                    )
                } finally {
                    singleDocs.forEach { it.close() }
                }
            }
        }

        onProgress(0.95f, "Packaging ${items.size} individual PDFs into ZIP archive...")
        FileOutputStream(zipOutputFile).use { fos ->
            ZipOutputStream(fos).use { zos ->
                val buffer = ByteArray(16 * 1024)
                items.forEach { item ->
                    coroutineContext.ensureActive()
                    zos.putNextEntry(ZipEntry(item.suggestedFileName))
                    FileInputStream(item.file).use { fis ->
                        while (true) {
                            val read = fis.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                        }
                    }
                    zos.closeEntry()
                }
                zos.finish()
            }
        }

        val zipOutput = ProcessedOutput(
            suggestedFileName = "${safeBase}_${items.size}_split_pdfs.zip",
            mimeType = "application/zip",
            file = zipOutputFile,
            outputSizeBytes = zipOutputFile.length(),
            inputSizeBytes = inputFile.length(),
            pageCount = items.size,
            summaryNote = "Losslessly split into ${items.size} individual PDF file(s) locally."
        )

        SplitIntoIndividualFilesResult(
            sourceFileName = baseDisplayName,
            items = items,
            zipArchiveOutput = zipOutput
        )
    }

    private fun ensurePdfBoxInitialized(context: Context) {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }
    }

    private fun formatPdfCalendar(cal: Calendar?): String? {
        if (cal == null) return null
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.getDefault())
            fmt.timeZone = cal.timeZone
            fmt.format(cal.time)
        }.getOrNull()
    }

    suspend fun inspectPdf(
        file: File,
        maxThumbnails: Int = 24
    ): PdfInspectionResult = withContext(Dispatchers.Default) {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                require(count > 0) { "PDF contains no readable pages." }
                var firstW = 595
                var firstH = 842
                val thumbs = mutableListOf<PdfPageThumbnail>()
                val limit = min(count, maxThumbnails)
                for (index in 0 until limit) {
                    coroutineContext.ensureActive()
                    renderer.openPage(index).use { page ->
                        if (index == 0) {
                            firstW = page.width
                            firstH = page.height
                        }
                        val thumbW = 220
                        val thumbH = max(120, (page.height.toFloat() / max(1, page.width) * thumbW).roundToInt())
                        val bmp = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        thumbs.add(
                            PdfPageThumbnail(
                                pageNumberOneIndexed = index + 1,
                                widthPt = page.width,
                                heightPt = page.height,
                                bitmap = bmp
                            )
                        )
                    }
                }
                PdfInspectionResult(
                    pageCount = count,
                    firstPageWidthPt = firstW,
                    firstPageHeightPt = firstH,
                    fileSizeBytes = file.length(),
                    thumbnails = thumbs
                )
            }
        }
    }

    suspend fun mergePdfs(
        inputFiles: List<File>,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        require(inputFiles.size >= 2) { "Select at least 2 PDF documents to merge." }

        val inputBytes = inputFiles.sumOf { it.length() }
        val totalPages = inputFiles.sumOf { countPdfPages(it) }
        require(totalPages > 0) { "Selected PDFs contain no pages." }

        val pdfDocument = PdfDocument()
        var currentGlobalPage = 0
        try {
            inputFiles.forEachIndexed { fileIdx, file ->
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (pageIdx in 0 until renderer.pageCount) {
                            coroutineContext.ensureActive()
                            currentGlobalPage++
                            onProgress(
                                currentGlobalPage.toFloat() / totalPages.toFloat(),
                                "Merging file ${fileIdx + 1}/${inputFiles.size} • Page $currentGlobalPage of $totalPages"
                            )
                            renderer.openPage(pageIdx).use { srcPage ->
                                val renderScale = 2.0f
                                val bmpW = max(1, (srcPage.width * renderScale).roundToInt())
                                val bmpH = max(1, (srcPage.height * renderScale).roundToInt())
                                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                try {
                                    bitmap.eraseColor(Color.WHITE)
                                    srcPage.render(
                                        bitmap,
                                        null,
                                        null,
                                        PdfRenderer.Page.RENDER_MODE_FOR_PRINT
                                    )
                                    val pageInfo = PdfDocument.PageInfo.Builder(
                                        srcPage.width,
                                        srcPage.height,
                                        currentGlobalPage
                                    ).create()
                                    val outPage = pdfDocument.startPage(pageInfo)
                                    val destRect = Rect(0, 0, srcPage.width, srcPage.height)
                                    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                                    outPage.canvas.drawBitmap(bitmap, null, destRect, paint)
                                    pdfDocument.finishPage(outPage)
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                }
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
        } finally {
            pdfDocument.close()
        }

        ProcessedOutput(
            suggestedFileName = "merged_${inputFiles.size}_docs.pdf",
            mimeType = "application/pdf",
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = inputBytes,
            pageCount = currentGlobalPage,
            summaryNote = "Merged ${inputFiles.size} PDFs into $currentGlobalPage pages locally."
        )
    }

    suspend fun splitPdf(
        inputFile: File,
        selectedPagesOneIndexed: List<Int>,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val sortedPages = selectedPagesOneIndexed.distinct().sorted()
        require(sortedPages.isNotEmpty()) { "Select at least one page to extract." }

        val pdfDocument = PdfDocument()
        try {
            ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val maxPage = renderer.pageCount
                    val validPages = sortedPages.filter { it in 1..maxPage }
                    require(validPages.isNotEmpty()) {
                        "Requested pages are outside the valid range (1..$maxPage)."
                    }

                    validPages.forEachIndexed { idx, pageNum ->
                        coroutineContext.ensureActive()
                        onProgress(
                            (idx + 1).toFloat() / validPages.size.toFloat(),
                            "Extracting page $pageNum (${idx + 1}/${validPages.size})"
                        )
                        renderer.openPage(pageNum - 1).use { srcPage ->
                            val scale = 2.0f
                            val bmpW = max(1, (srcPage.width * scale).roundToInt())
                            val bmpH = max(1, (srcPage.height * scale).roundToInt())
                            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                srcPage.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_PRINT
                                )
                                val pageInfo = PdfDocument.PageInfo.Builder(
                                    srcPage.width,
                                    srcPage.height,
                                    idx + 1
                                ).create()
                                val outPage = pdfDocument.startPage(pageInfo)
                                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                                outPage.canvas.drawBitmap(
                                    bitmap,
                                    null,
                                    Rect(0, 0, srcPage.width, srcPage.height),
                                    paint
                                )
                                pdfDocument.finishPage(outPage)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
        } finally {
            pdfDocument.close()
        }

        ProcessedOutput(
            suggestedFileName = "extracted_${sortedPages.size}_pages.pdf",
            mimeType = "application/pdf",
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = inputFile.length(),
            pageCount = sortedPages.size,
            summaryNote = "Extracted ${sortedPages.size} selected pages into a new PDF."
        )
    }

    suspend fun imagesToPdf(
        imageFiles: List<File>,
        pageSizeMode: PageSizeMode,
        marginPt: Int,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        require(imageFiles.isNotEmpty()) { "Select at least one image." }
        val inputBytes = imageFiles.sumOf { it.length() }

        val pdfDocument = PdfDocument()
        try {
            imageFiles.forEachIndexed { idx, imgFile ->
                coroutineContext.ensureActive()
                onProgress(
                    (idx + 1).toFloat() / imageFiles.size.toFloat(),
                    "Converting image ${idx + 1} of ${imageFiles.size}"
                )
                val bitmap = decodeSafeBitmap(imgFile, maxDimension = 2048)
                    ?: error("Could not decode image: ${imgFile.name}")
                try {
                    val pageW: Int
                    val pageH: Int
                    val drawRect: RectF

                    if (pageSizeMode == PageSizeMode.FIT_IMAGE) {
                        val scaleDown = min(1f, 1200f / max(bitmap.width, bitmap.height).toFloat())
                        pageW = max(100, (bitmap.width * scaleDown).roundToInt() + marginPt * 2)
                        pageH = max(100, (bitmap.height * scaleDown).roundToInt() + marginPt * 2)
                        drawRect = RectF(
                            marginPt.toFloat(),
                            marginPt.toFloat(),
                            (pageW - marginPt).toFloat(),
                            (pageH - marginPt).toFloat()
                        )
                    } else {
                        pageW = pageSizeMode.widthPt
                        pageH = pageSizeMode.heightPt
                        val availW = (pageW - marginPt * 2).toFloat().coerceAtLeast(100f)
                        val availH = (pageH - marginPt * 2).toFloat().coerceAtLeast(100f)
                        val scale = min(availW / bitmap.width, availH / bitmap.height)
                        val dstW = bitmap.width * scale
                        val dstH = bitmap.height * scale
                        val left = (pageW - dstW) / 2f
                        val top = (pageH - dstH) / 2f
                        drawRect = RectF(left, top, left + dstW, top + dstH)
                    }

                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                    val page = pdfDocument.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    page.canvas.drawBitmap(bitmap, null, drawRect, paint)
                    pdfDocument.finishPage(page)
                } finally {
                    bitmap.recycle()
                }
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
        } finally {
            pdfDocument.close()
        }

        ProcessedOutput(
            suggestedFileName = "images_${imageFiles.size}_pages.pdf",
            mimeType = "application/pdf",
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = inputBytes,
            pageCount = imageFiles.size,
            summaryNote = "Built ${imageFiles.size}-page PDF (${pageSizeMode.label}) locally."
        )
    }

    suspend fun pdfToImages(
        inputFile: File,
        format: ImageExportFormat,
        dpi: Int,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val scale = (dpi / 72f).coerceIn(1.0f, 3.2f)
        val compressFormat = if (format == ImageExportFormat.PNG) {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.JPEG
        }

        var pageCount = 0
        var finalMime = "application/zip"
        var suggestedName = "pdf_pages.zip"

        ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                pageCount = renderer.pageCount
                require(pageCount > 0) { "PDF has no pages to export." }

                if (pageCount == 1) {
                    // Export single page directly as crisp image file
                    onProgress(0.5f, "Rendering page 1 at $dpi DPI")
                    renderer.openPage(0).use { page ->
                        val bmpW = max(1, (page.width * scale).roundToInt())
                        val bmpH = max(1, (page.height * scale).roundToInt())
                        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                        try {
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            FileOutputStream(outputFile).use { fos ->
                                bmp.compress(compressFormat, 92, fos)
                                fos.flush()
                            }
                        } finally {
                            bmp.recycle()
                        }
                    }
                    finalMime = format.mimeType
                    suggestedName = "page_01.${format.ext}"
                } else {
                    // Multi-page PDF -> Package every rendered page into a real ZIP archive
                    FileOutputStream(outputFile).use { fos ->
                        ZipOutputStream(fos).use { zos ->
                            for (index in 0 until pageCount) {
                                coroutineContext.ensureActive()
                                onProgress(
                                    (index + 1).toFloat() / pageCount.toFloat(),
                                    "Rendering page ${index + 1} of $pageCount ($dpi DPI)"
                                )
                                renderer.openPage(index).use { page ->
                                    val bmpW = max(1, (page.width * scale).roundToInt())
                                    val bmpH = max(1, (page.height * scale).roundToInt())
                                    val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                    try {
                                        bmp.eraseColor(Color.WHITE)
                                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                        val entryName = String.format("page_%03d.%s", index + 1, format.ext)
                                        zos.putNextEntry(ZipEntry(entryName))
                                        val baos = ByteArrayOutputStream()
                                        bmp.compress(compressFormat, 90, baos)
                                        zos.write(baos.toByteArray())
                                        zos.closeEntry()
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                            }
                            zos.finish()
                        }
                    }
                    finalMime = "application/zip"
                    suggestedName = "pdf_${pageCount}_pages_${format.ext}.zip"
                }
            }
        }

        ProcessedOutput(
            suggestedFileName = suggestedName,
            mimeType = finalMime,
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = inputFile.length(),
            pageCount = pageCount,
            summaryNote = if (pageCount == 1) {
                "Rendered 1 page as ${format.label} at $dpi DPI."
            } else {
                "Rendered $pageCount pages as ${format.label} inside a ZIP archive ($dpi DPI)."
            }
        )
    }

    suspend fun compressAndWatermarkPdf(
        inputFile: File,
        jpegQuality: Int,
        scaleFactor: Float,
        watermarkText: String,
        watermarkOpacity: Float,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val clampedQuality = jpegQuality.coerceIn(30, 95)
        val clampedScale = scaleFactor.coerceIn(0.75f, 2.0f)
        val cleanWatermark = watermarkText.trim()

        val pdfDocument = PdfDocument()
        var totalPages = 0
        try {
            ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    totalPages = renderer.pageCount
                    require(totalPages > 0) { "PDF has no readable pages." }

                    for (idx in 0 until totalPages) {
                        coroutineContext.ensureActive()
                        onProgress(
                            (idx + 1).toFloat() / totalPages.toFloat(),
                            "Processing page ${idx + 1} of $totalPages"
                        )
                        renderer.openPage(idx).use { srcPage ->
                            val renderW = max(1, (srcPage.width * clampedScale).roundToInt())
                            val renderH = max(1, (srcPage.height * clampedScale).roundToInt())
                            val rawBmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                            var compressedBmp: Bitmap? = null
                            try {
                                rawBmp.eraseColor(Color.WHITE)
                                srcPage.render(rawBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                // Real JPEG re-compression cycle to genuinely shrink image-heavy PDFs
                                val baos = ByteArrayOutputStream()
                                rawBmp.compress(Bitmap.CompressFormat.JPEG, clampedQuality, baos)
                                val bytes = baos.toByteArray()
                                compressedBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

                                val pageInfo = PdfDocument.PageInfo.Builder(
                                    srcPage.width,
                                    srcPage.height,
                                    idx + 1
                                ).create()
                                val outPage = pdfDocument.startPage(pageInfo)
                                val canvas = outPage.canvas
                                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                                canvas.drawBitmap(
                                    compressedBmp ?: rawBmp,
                                    null,
                                    Rect(0, 0, srcPage.width, srcPage.height),
                                    paint
                                )

                                if (cleanWatermark.isNotEmpty()) {
                                    drawDiagonalWatermark(
                                        canvas = canvas,
                                        width = srcPage.width.toFloat(),
                                        height = srcPage.height.toFloat(),
                                        text = cleanWatermark,
                                        opacity = watermarkOpacity.coerceIn(0.06f, 0.55f)
                                    )
                                }

                                pdfDocument.finishPage(outPage)
                            } finally {
                                rawBmp.recycle()
                                compressedBmp?.recycle()
                            }
                        }
                    }
                }
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
        } finally {
            pdfDocument.close()
        }

        val tag = if (cleanWatermark.isNotEmpty()) "watermarked" else "optimized"
        ProcessedOutput(
            suggestedFileName = "${tag}_document.pdf",
            mimeType = "application/pdf",
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = inputFile.length(),
            pageCount = totalPages,
            summaryNote = buildString {
                append("Processed $totalPages pages (Quality $clampedQuality%")
                if (cleanWatermark.isNotEmpty()) append(", Watermark: \"$cleanWatermark\"")
                append(").")
            }
        )
    }

    suspend fun textToPdf(
        documentTitle: String,
        bodyText: String,
        fontSizeSp: Float,
        pageSizeMode: PageSizeMode,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        val cleanBody = bodyText.trim()
        require(cleanBody.isNotEmpty()) { "Enter or import text content before generating a PDF." }

        val effectiveMode = if (pageSizeMode == PageSizeMode.FIT_IMAGE) PageSizeMode.A4 else pageSizeMode
        val pageW = effectiveMode.widthPt
        val pageH = effectiveMode.heightPt
        val marginX = 48
        val marginTop = 64
        val marginBottom = 56
        val contentWidth = pageW - marginX * 2
        val contentHeight = pageH - marginTop - marginBottom

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 34, 47)
            textSize = fontSizeSp.coerceIn(9f, 18f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 34, 47)
            textSize = (fontSizeSp + 5f).coerceAtMost(24f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 120, 132)
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(212, 208, 198)
            strokeWidth = 0.8f
        }

        val fullLayout = StaticLayout.Builder
            .obtain(cleanBody, 0, cleanBody.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.18f)
            .setIncludePad(false)
            .build()

        // Paginate cleanly line-by-line so no line is ever clipped across page breaks
        val pageSlices = mutableListOf<IntRange>()
        var startLine = 0
        val totalLines = fullLayout.lineCount
        val headerAllowanceFirstPage = if (documentTitle.isNotBlank()) 38 else 0

        while (startLine < totalLines) {
            val availH = if (pageSlices.isEmpty()) contentHeight - headerAllowanceFirstPage else contentHeight
            val startTop = fullLayout.getLineTop(startLine)
            var endLine = startLine
            while (endLine < totalLines) {
                val bottom = fullLayout.getLineBottom(endLine)
                if (bottom - startTop > availH && endLine > startLine) {
                    break
                }
                endLine++
            }
            pageSlices.add(startLine until endLine)
            startLine = endLine
        }

        val pdfDocument = PdfDocument()
        try {
            pageSlices.forEachIndexed { pageIndex, lineRange ->
                coroutineContext.ensureActive()
                onProgress(
                    (pageIndex + 1).toFloat() / pageSlices.size.toFloat(),
                    "Typesetting page ${pageIndex + 1} of ${pageSlices.size}"
                )

                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var bodyStartY = marginTop.toFloat()
                if (pageIndex == 0 && documentTitle.isNotBlank()) {
                    canvas.drawText(
                        documentTitle.take(64),
                        marginX.toFloat(),
                        marginTop.toFloat(),
                        titlePaint
                    )
                    canvas.drawLine(
                        marginX.toFloat(),
                        marginTop + 12f,
                        (pageW - marginX).toFloat(),
                        marginTop + 12f,
                        dividerPaint
                    )
                    bodyStartY = marginTop + headerAllowanceFirstPage.toFloat()
                }

                val sliceStartChar = fullLayout.getLineStart(lineRange.first)
                val sliceEndChar = fullLayout.getLineEnd(lineRange.last)
                val sliceText = cleanBody.substring(sliceStartChar, sliceEndChar)
                val pageLayout = StaticLayout.Builder
                    .obtain(sliceText, 0, sliceText.length, bodyPaint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(4f, 1.18f)
                    .setIncludePad(false)
                    .build()

                canvas.save()
                canvas.translate(marginX.toFloat(), bodyStartY)
                pageLayout.draw(canvas)
                canvas.restore()

                // Minimalist Swiss footer
                val footerY = (pageH - 26).toFloat()
                canvas.drawLine(
                    marginX.toFloat(),
                    footerY - 12f,
                    (pageW - marginX).toFloat(),
                    footerY - 12f,
                    dividerPaint
                )
                val pageLabel = "Page ${pageIndex + 1} of ${pageSlices.size}"
                canvas.drawText(pageLabel, marginX.toFloat(), footerY, footerPaint)

                pdfDocument.finishPage(page)
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
        } finally {
            pdfDocument.close()
        }

        val slug = documentTitle
            .ifBlank { "document" }
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "document" }

        ProcessedOutput(
            suggestedFileName = "$slug.pdf",
            mimeType = "application/pdf",
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = cleanBody.toByteArray().size.toLong(),
            pageCount = pageSlices.size,
            summaryNote = "Formatted ${cleanBody.length} characters into ${pageSlices.size} print-ready PDF pages."
        )
    }

    /**
     * Workflow A: Extracts embedded raster images from PDF page XObject resources locally using PDFBox.
     */
    suspend fun extractEmbeddedImagesFromPdf(
        context: Context,
        pdfFile: File,
        outputDir: File
    ): List<ExtractedPdfImage> = withContext(Dispatchers.Default) {
        ensurePdfBoxInitialized(context)
        val outList = mutableListOf<ExtractedPdfImage>()
        val targetDir = File(outputDir, "pdf_embedded_imgs_${System.currentTimeMillis()}").apply { mkdirs() }
        var globalIdx = 0

        PDDocument.load(pdfFile).use { document ->
            if (document.isEncrypted) {
                error("Encrypted PDFs cannot have embedded images extracted locally.")
            }
            for (pageIndex in 0 until document.numberOfPages) {
                coroutineContext.ensureActive()
                val page = document.getPage(pageIndex)
                val resources = page.resources ?: continue
                for (name in resources.xObjectNames) {
                    val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                    if (xObj is PDImageXObject) {
                        val bmp = runCatching { xObj.image }.getOrNull() ?: continue
                        try {
                            globalIdx++
                            val outFile = File(targetDir, String.format(Locale.US, "pdf_p%02d_img_%02d.png", pageIndex + 1, globalIdx))
                            FileOutputStream(outFile).use { fos ->
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                fos.flush()
                            }
                            outList.add(
                                ExtractedPdfImage(
                                    index = globalIdx,
                                    pageNumber = pageIndex + 1,
                                    file = outFile,
                                    width = bmp.width,
                                    height = bmp.height,
                                    sizeBytes = outFile.length()
                                )
                            )
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                }
            }
        }
        outList
    }

    /**
     * Workflows B & E: Renders a single PDF page cleanly to a high-resolution flattened PNG for Photo Studio editing.
     */
    suspend fun renderSinglePdfPageToPng(
        pdfFile: File,
        pageNumberOneIndexed: Int,
        outputFile: File,
        dpi: Int = 220
    ): File = withContext(Dispatchers.Default) {
        val scale = (dpi / 72f).coerceIn(1.5f, 3.2f)
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val pageIdx = (pageNumberOneIndexed - 1).coerceIn(0, max(0, renderer.pageCount - 1))
                renderer.openPage(pageIdx).use { page ->
                    val maxSide = 2200f
                    val rawW = page.width * scale
                    val rawH = page.height * scale
                    val clampRatio = min(1f, maxSide / max(1f, max(rawW, rawH)))
                    val bmpW = max(1, (rawW * clampRatio).roundToInt())
                    val bmpH = max(1, (rawH * clampRatio).roundToInt())
                    val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    try {
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        outputFile.parentFile?.mkdirs()
                        FileOutputStream(outputFile).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                            fos.flush()
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }
        outputFile
    }

    /**
     * Workflow E: Safely replaces page N or inserts after page N with an edited image from Photo Studio
     * into a BRAND-NEW PDF copy. The original PDF file is strictly untouched.
     */
    suspend fun replaceOrInsertImagePageInPdf(
        context: Context,
        originalPdfFile: File,
        baseDisplayName: String,
        editedImageFile: File,
        targetPageOneIndexed: Int,
        replacePage: Boolean,
        outputFile: File
    ): ProcessedOutput = withContext(Dispatchers.Default) {
        ensurePdfBoxInitialized(context)
        require(originalPdfFile.exists()) { "Original PDF is no longer in workspace cache." }
        require(editedImageFile.exists()) { "Edited image file not found." }

        var finalPageCount = 0
        PDDocument.load(originalPdfFile).use { doc ->
            if (doc.isEncrypted) {
                error("Encrypted PDFs cannot be modified locally.")
            }
            val origCount = doc.numberOfPages
            require(origCount > 0) { "Original PDF has no pages." }
            val safeIdx = (targetPageOneIndexed - 1).coerceIn(0, origCount - 1)
            val referencePage = doc.getPage(safeIdx)
            val pageRect: PDRectangle = referencePage.mediaBox ?: PDRectangle.A4

            val newPage = PDPage(pageRect)
            val pdImage = PDImageXObject.createFromFileByContent(editedImageFile, doc)
            val pageW = pageRect.width
            val pageH = pageRect.height
            val imgRatio = pdImage.width.toFloat() / max(1, pdImage.height).toFloat()
            val pageRatio = pageW / max(1f, pageH)
            val drawW: Float
            val drawH: Float
            if (imgRatio >= pageRatio) {
                drawW = pageW
                drawH = pageW / max(0.01f, imgRatio)
            } else {
                drawH = pageH
                drawW = pageH * imgRatio
            }
            val drawX = (pageW - drawW) * 0.5f
            val drawY = (pageH - drawH) * 0.5f

            PDPageContentStream(doc, newPage).use { cs ->
                cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
            }

            if (replacePage) {
                doc.pages.insertBefore(newPage, referencePage)
                doc.pages.remove(referencePage)
            } else {
                doc.pages.insertAfter(newPage, referencePage)
            }
            finalPageCount = doc.numberOfPages
            outputFile.parentFile?.mkdirs()
            doc.save(outputFile)
        }

        val cleanBase = baseDisplayName.substringBeforeLast('.').ifBlank { "document" }
        val actionTag = if (replacePage) "p${targetPageOneIndexed}_replaced" else "after_p${targetPageOneIndexed}_inserted"
        val actionDesc = if (replacePage) {
            "Replaced page $targetPageOneIndexed with edited image in a new PDF copy (original PDF preserved; edited page is a flattened image)."
        } else {
            "Inserted edited image after page $targetPageOneIndexed in a new PDF copy (original PDF preserved; new page is a flattened image)."
        }
        ProcessedOutput(
            suggestedFileName = "${cleanBase}_${actionTag}.pdf",
            mimeType = "application/pdf",
            file = outputFile,
            outputSizeBytes = outputFile.length(),
            inputSizeBytes = originalPdfFile.length(),
            pageCount = finalPageCount,
            summaryNote = actionDesc
        )
    }

    /**
     * Renders up to [maxPages] of a PDF into legible compressed bitmaps suitable for
     * optional, explicitly consented multimodal Gemini AI calls (keeping total size well under 10 MB).
     */
    suspend fun renderPdfPagesForAi(
        file: File,
        maxPages: Int = 6
    ): Pair<Int, List<Bitmap>> = withContext(Dispatchers.Default) {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val total = renderer.pageCount
                val limit = min(total, maxPages)
                val pages = mutableListOf<Bitmap>()
                for (i in 0 until limit) {
                    coroutineContext.ensureActive()
                    renderer.openPage(i).use { page ->
                        val maxSide = 1280f
                        val scale = min(2.0f, maxSide / max(page.width, page.height).toFloat())
                        val w = max(1, (page.width * scale).roundToInt())
                        val h = max(1, (page.height * scale).roundToInt())
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        pages.add(bmp)
                    }
                }
                total to pages
            }
        }
    }

    suspend fun loadBitmapForAi(file: File): Bitmap = withContext(Dispatchers.Default) {
        decodeSafeBitmap(file, maxDimension = 1536)
            ?: error("Unable to decode image for AI processing.")
    }

    suspend fun readTextDocument(file: File, maxChars: Int = 60_000): String =
        withContext(Dispatchers.IO) {
            val content = file.readText(Charsets.UTF_8)
            if (content.length > maxChars) {
                content.take(maxChars) + "\n\n[Truncated at $maxChars characters for payload safety]"
            } else {
                content
            }
        }

    fun parsePageSelection(spec: String, maxPage: Int): List<Int> {
        val result = linkedSetOf<Int>()
        spec.split(',', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { token ->
                if (token.contains('-')) {
                    val parts = token.split('-')
                    val start = parts.getOrNull(0)?.trim()?.toIntOrNull()
                    val end = parts.getOrNull(1)?.trim()?.toIntOrNull()
                    if (start != null && end != null) {
                        val low = min(start, end).coerceIn(1, maxPage)
                        val high = max(start, end).coerceIn(1, maxPage)
                        for (p in low..high) result.add(p)
                    }
                } else {
                    val single = token.toIntOrNull()
                    if (single != null && single in 1..maxPage) {
                        result.add(single)
                    }
                }
            }
        return result.toList().sorted()
    }

    private fun countPdfPages(file: File): Int {
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }
    }

    private fun decodeSafeBitmap(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val largest = max(decoded.width, decoded.height)
        if (largest <= maxDimension) return decoded

        val ratio = maxDimension.toFloat() / largest.toFloat()
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        val scaled = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    private fun drawDiagonalWatermark(
        canvas: Canvas,
        width: Float,
        height: Float,
        text: String,
        opacity: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((opacity * 255).roundToInt(), 180, 45, 45)
            textSize = (min(width, height) * 0.095f).coerceIn(24f, 72f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(-35f)
        canvas.drawText(text.take(40), 0f, paint.textSize / 3f, paint)
        canvas.restore()
    }
}
