package com.example.bridge

import com.example.photostudio.layer.PdfPageReturnContext
import java.io.File

/**
 * Clean decoupled transfer payloads bridging PDF Studio <-> PixelForge Photo Studio
 * without mixing PDF rendering logic with Photo raster rendering logic.
 */
sealed interface StudioTransferAction {
    /** Workflows A & B: Send an extracted PDF image or flattened PDF page into Photo Studio Editor. */
    data class OpenImageInPhotoStudio(
        val imageFile: File,
        val displayName: String,
        val pdfReturnContext: PdfPageReturnContext? = null
    ) : StudioTransferAction

    /** Workflow C: Send an exported Photo Studio image into PDF Studio's Images-to-PDF queue. */
    data class InsertImageIntoPdfStudio(
        val imageFile: File,
        val displayName: String
    ) : StudioTransferAction

    /** Workflow D: Export PNG from Photo Studio and immediately build a new PDF in PDF Studio. */
    data class CreateNewPdfFromPhotoImage(
        val imageFile: File,
        val displayName: String
    ) : StudioTransferAction

    /** Workflow E: Return an edited page image back to PDF Studio to replace or insert into a NEW PDF copy. */
    data class ApplyEditedPageToNewPdfCopy(
        val editedImageFile: File,
        val returnContext: PdfPageReturnContext,
        val replaceTargetPage: Boolean // true = Replace page N, false = Insert after page N
    ) : StudioTransferAction
}
