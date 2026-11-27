package com.example.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Unified 24x24 vector icon set covering Bottom Navigation / Navigation Rail,
 * PDF Studio tools, Smart AI operations, and Photo Studio workspace cards.
 * Every icon uses identical 1.85dp stroke weight, rounded caps/joins, and 3..21 safe bounds.
 */
object StudioIcons {

    // =========================================================================
    // 1. TOP-LEVEL NAVIGATION ICONS (Outlined & Filled Active Pairs)
    // =========================================================================

    val NavHome: ImageVector by lazy {
        studioStrokeIcon("NavHome") {
            strokePath {
                roundedRectPath(3.5f, 3.5f, 10.5f, 10.5f, 2f)
                roundedRectPath(13.5f, 3.5f, 20.5f, 10.5f, 2f)
                roundedRectPath(3.5f, 13.5f, 10.5f, 20.5f, 2f)
                roundedRectPath(13.5f, 13.5f, 20.5f, 20.5f, 2f)
            }
        }
    }

    val NavHomeFilled: ImageVector by lazy {
        studioStrokeIcon("NavHomeFilled") {
            filledPath {
                roundedRectPath(3.2f, 3.2f, 10.8f, 10.8f, 2.2f)
                roundedRectPath(13.2f, 3.2f, 20.8f, 10.8f, 2.2f)
                roundedRectPath(3.2f, 13.2f, 10.8f, 20.8f, 2.2f)
                roundedRectPath(13.2f, 13.2f, 20.8f, 20.8f, 2.2f)
            }
        }
    }

    val NavPdf: ImageVector by lazy {
        studioStrokeIcon("NavPdf") {
            strokePath {
                moveTo(6f, 3.5f)
                lineTo(14f, 3.5f)
                lineTo(18.5f, 8f)
                lineTo(18.5f, 18.5f)
                quadTo(18.5f, 20.5f, 16.5f, 20.5f)
                lineTo(6f, 20.5f)
                quadTo(4.5f, 20.5f, 4.5f, 19f)
                lineTo(4.5f, 5f)
                quadTo(4.5f, 3.5f, 6f, 3.5f)
                close()
                moveTo(14f, 3.5f)
                lineTo(14f, 8f)
                lineTo(18.5f, 8f)
                moveTo(8f, 12.5f)
                lineTo(15f, 12.5f)
                moveTo(8f, 16f)
                lineTo(12.5f, 16f)
            }
        }
    }

    val NavPdfFilled: ImageVector by lazy {
        studioStrokeIcon("NavPdfFilled") {
            filledPath(fillAlpha = 0.22f) {
                moveTo(6f, 3.5f)
                lineTo(14f, 3.5f)
                lineTo(18.5f, 8f)
                lineTo(18.5f, 18.5f)
                quadTo(18.5f, 20.5f, 16.5f, 20.5f)
                lineTo(6f, 20.5f)
                quadTo(4.5f, 20.5f, 4.5f, 19f)
                lineTo(4.5f, 5f)
                quadTo(4.5f, 3.5f, 6f, 3.5f)
                close()
            }
            strokePath(strokeWidth = 2.0f) {
                moveTo(6f, 3.5f)
                lineTo(14f, 3.5f)
                lineTo(18.5f, 8f)
                lineTo(18.5f, 18.5f)
                quadTo(18.5f, 20.5f, 16.5f, 20.5f)
                lineTo(6f, 20.5f)
                quadTo(4.5f, 20.5f, 4.5f, 19f)
                lineTo(4.5f, 5f)
                quadTo(4.5f, 3.5f, 6f, 3.5f)
                close()
                moveTo(14f, 3.5f)
                lineTo(14f, 8f)
                lineTo(18.5f, 8f)
                moveTo(8f, 12.5f)
                lineTo(15f, 12.5f)
                moveTo(8f, 16f)
                lineTo(12.5f, 16f)
            }
        }
    }

    val NavPhoto: ImageVector by lazy {
        studioStrokeIcon("NavPhoto") {
            strokePath {
                roundedRectPath(3.5f, 4f, 20.5f, 20f, 3f)
                moveTo(3.5f, 16.2f)
                lineTo(8.5f, 11.5f)
                lineTo(12.8f, 15.6f)
                lineTo(16f, 12.6f)
                lineTo(20.5f, 16.8f)
                circlePath(8.5f, 8.2f, 1.4f)
            }
        }
    }

    val NavPhotoFilled: ImageVector by lazy {
        studioStrokeIcon("NavPhotoFilled") {
            filledPath(fillAlpha = 0.22f) {
                roundedRectPath(3.5f, 4f, 20.5f, 20f, 3f)
            }
            strokePath(strokeWidth = 2.0f) {
                roundedRectPath(3.5f, 4f, 20.5f, 20f, 3f)
                moveTo(3.5f, 16.2f)
                lineTo(8.5f, 11.5f)
                lineTo(12.8f, 15.6f)
                lineTo(16f, 12.6f)
                lineTo(20.5f, 16.8f)
            }
            filledPath {
                circlePath(8.5f, 8.2f, 1.6f)
            }
        }
    }

    val NavVideo: ImageVector by lazy {
        studioStrokeIcon("NavVideo") {
            strokePath {
                roundedRectPath(3.5f, 4.5f, 20.5f, 19.5f, 3f)
                moveTo(10f, 9f)
                lineTo(16f, 12f)
                lineTo(10f, 15f)
                close()
            }
        }
    }

    val NavVideoFilled: ImageVector by lazy {
        studioStrokeIcon("NavVideoFilled") {
            filledPath(fillAlpha = 0.22f) {
                roundedRectPath(3.5f, 4.5f, 20.5f, 19.5f, 3f)
            }
            strokePath(strokeWidth = 2.0f) {
                roundedRectPath(3.5f, 4.5f, 20.5f, 19.5f, 3f)
            }
            filledPath {
                moveTo(9.8f, 8.6f)
                lineTo(16.4f, 12f)
                lineTo(9.8f, 15.4f)
                close()
            }
        }
    }

    val NavSmartAi: ImageVector by lazy {
        studioStrokeIcon("NavSmartAi") {
            strokePath {
                sparkPath(10.5f, 12f, outerR = 7.2f, innerR = 2.1f)
            }
            filledPath {
                sparkPath(18.2f, 6.2f, outerR = 2.6f, innerR = 0.8f)
                sparkPath(18.5f, 17.5f, outerR = 1.8f, innerR = 0.6f)
            }
        }
    }

    val NavSmartAiFilled: ImageVector by lazy {
        studioStrokeIcon("NavSmartAiFilled") {
            filledPath {
                sparkPath(10.5f, 12f, outerR = 7.5f, innerR = 2.3f)
                sparkPath(18.2f, 6.2f, outerR = 2.8f, innerR = 0.9f)
                sparkPath(18.5f, 17.5f, outerR = 2.0f, innerR = 0.65f)
            }
        }
    }

    val NavVault: ImageVector by lazy {
        studioStrokeIcon("NavVault") {
            strokePath {
                moveTo(12f, 3.2f)
                lineTo(19f, 6.2f)
                lineTo(19f, 11.6f)
                quadTo(19f, 17.2f, 12f, 20.8f)
                quadTo(5f, 17.2f, 5f, 11.6f)
                lineTo(5f, 6.2f)
                close()
                moveTo(9.2f, 12f)
                lineTo(11.1f, 13.9f)
                lineTo(15f, 10f)
            }
        }
    }

    val NavVaultFilled: ImageVector by lazy {
        studioStrokeIcon("NavVaultFilled") {
            filledPath(fillAlpha = 0.22f) {
                moveTo(12f, 3.2f)
                lineTo(19f, 6.2f)
                lineTo(19f, 11.6f)
                quadTo(19f, 17.2f, 12f, 20.8f)
                quadTo(5f, 17.2f, 5f, 11.6f)
                lineTo(5f, 6.2f)
                close()
            }
            strokePath(strokeWidth = 2.0f) {
                moveTo(12f, 3.2f)
                lineTo(19f, 6.2f)
                lineTo(19f, 11.6f)
                quadTo(19f, 17.2f, 12f, 20.8f)
                quadTo(5f, 17.2f, 5f, 11.6f)
                lineTo(5f, 6.2f)
                close()
                moveTo(9.2f, 12f)
                lineTo(11.1f, 13.9f)
                lineTo(15f, 10f)
            }
        }
    }

    // =========================================================================
    // 2. PDF STUDIO TOOL ICONS (All 8 On-Device Tools)
    // =========================================================================

    val PdfExtractText: ImageVector by lazy {
        studioStrokeIcon("PdfExtractText") {
            strokePath {
                roundedRectPath(4.5f, 3.5f, 16.5f, 18.5f, 2f)
                moveTo(8f, 8f)
                lineTo(13f, 8f)
                moveTo(8f, 11.5f)
                lineTo(13f, 11.5f)
                moveTo(8f, 15f)
                lineTo(11.5f, 15f)
                // Copy/extract overlay sheet
                moveTo(19.5f, 7.5f)
                lineTo(19.5f, 19.5f)
                quadTo(19.5f, 21f, 18f, 21f)
                lineTo(8.5f, 21f)
            }
        }
    }

    val PdfMetadata: ImageVector by lazy {
        studioStrokeIcon("PdfMetadata") {
            strokePath {
                moveTo(15f, 20.5f)
                lineTo(6f, 20.5f)
                quadTo(4.5f, 20.5f, 4.5f, 19f)
                lineTo(4.5f, 5f)
                quadTo(4.5f, 3.5f, 6f, 3.5f)
                lineTo(13.5f, 3.5f)
                lineTo(17.5f, 7.5f)
                lineTo(17.5f, 9.5f)
                moveTo(8f, 8.5f)
                lineTo(12f, 8.5f)
                moveTo(8f, 12f)
                lineTo(10.5f, 12f)
                circlePath(15.2f, 14.8f, 3.3f)
                moveTo(17.6f, 17.2f)
                lineTo(20.2f, 19.8f)
            }
        }
    }

    val PdfSplit: ImageVector by lazy {
        studioStrokeIcon("PdfSplit") {
            strokePath {
                // Left page half
                roundedRectPath(3.5f, 4.5f, 10f, 19.5f, 1.8f)
                // Right page half
                roundedRectPath(14f, 4.5f, 20.5f, 19.5f, 1.8f)
                // Center dashed cut indicator
                moveTo(12f, 3.5f)
                lineTo(12f, 7f)
                moveTo(12f, 10.5f)
                lineTo(12f, 13.5f)
                moveTo(12f, 17f)
                lineTo(12f, 20.5f)
            }
        }
    }

    val PdfMerge: ImageVector by lazy {
        studioStrokeIcon("PdfMerge") {
            strokePath {
                moveTo(6.5f, 4.5f)
                lineTo(6.5f, 8.5f)
                quadTo(6.5f, 12f, 12f, 13f)
                moveTo(17.5f, 4.5f)
                lineTo(17.5f, 8.5f)
                quadTo(17.5f, 12f, 12f, 13f)
                moveTo(12f, 13f)
                lineTo(12f, 20f)
                // Arrowhead at bottom
                moveTo(9f, 17f)
                lineTo(12f, 20f)
                lineTo(15f, 17f)
                // Input dots/caps
                moveTo(4.5f, 6.5f)
                lineTo(6.5f, 4.5f)
                lineTo(8.5f, 6.5f)
                moveTo(15.5f, 6.5f)
                lineTo(17.5f, 4.5f)
                lineTo(19.5f, 6.5f)
            }
        }
    }

    val PdfImagesToPdf: ImageVector by lazy {
        studioStrokeIcon("PdfImagesToPdf") {
            strokePath {
                roundedRectPath(3.5f, 4f, 17f, 16.5f, 2.2f)
                moveTo(3.5f, 13.5f)
                lineTo(7.5f, 9.8f)
                lineTo(11f, 13f)
                lineTo(13.8f, 10.4f)
                lineTo(17f, 13.5f)
                circlePath(7.5f, 7.6f, 1.1f)
                // Stacked card behind
                moveTo(7.5f, 20f)
                lineTo(18.5f, 20f)
                quadTo(20.5f, 20f, 20.5f, 18f)
                lineTo(20.5f, 8f)
            }
        }
    }

    val PdfToImages: ImageVector by lazy {
        studioStrokeIcon("PdfToImages") {
            strokePath {
                roundedRectPath(4f, 4f, 20f, 20f, 2.5f)
                moveTo(4f, 16.5f)
                lineTo(9f, 11.5f)
                lineTo(13.5f, 15.8f)
                lineTo(16.5f, 12.8f)
                lineTo(20f, 16.2f)
                circlePath(9f, 8.5f, 1.4f)
            }
        }
    }

    val PdfCompress: ImageVector by lazy {
        studioStrokeIcon("PdfCompress") {
            strokePath {
                // Top downward arrow
                moveTo(12f, 3.5f)
                lineTo(12f, 9.5f)
                moveTo(9f, 6.8f)
                lineTo(12f, 9.5f)
                lineTo(15f, 6.8f)
                // Bottom upward arrow
                moveTo(12f, 20.5f)
                lineTo(12f, 14.5f)
                moveTo(9f, 17.2f)
                lineTo(12f, 14.5f)
                lineTo(15f, 17.2f)
                // Compressed sheet band
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }
    }

    val PdfTextToPdf: ImageVector by lazy {
        studioStrokeIcon("PdfTextToPdf") {
            strokePath {
                roundedRectPath(4.5f, 3.5f, 19.5f, 20.5f, 2.2f)
                // Bold T header
                moveTo(8.5f, 8f)
                lineTo(15.5f, 8f)
                moveTo(12f, 8f)
                lineTo(12f, 13.5f)
                // Text lines below
                moveTo(8f, 16.8f)
                lineTo(16f, 16.8f)
            }
        }
    }

    // =========================================================================
    // 3. SMART AI OPERATION ICONS (All 4 Operations)
    // =========================================================================

    val AiSummarize: ImageVector by lazy {
        studioStrokeIcon("AiSummarize") {
            strokePath {
                moveTo(4.5f, 6f)
                lineTo(14.5f, 6f)
                moveTo(4.5f, 10.5f)
                lineTo(13f, 10.5f)
                moveTo(4.5f, 15f)
                lineTo(11f, 15f)
                moveTo(4.5f, 19f)
                lineTo(9.5f, 19f)
            }
            filledPath {
                sparkPath(17.2f, 14.8f, outerR = 4.2f, innerR = 1.25f)
            }
        }
    }

    val AiQa: ImageVector by lazy {
        studioStrokeIcon("AiQa") {
            strokePath {
                moveTo(5.5f, 4.5f)
                lineTo(18.5f, 4.5f)
                quadTo(20.5f, 4.5f, 20.5f, 6.5f)
                lineTo(20.5f, 14.5f)
                quadTo(20.5f, 16.5f, 18.5f, 16.5f)
                lineTo(10f, 16.5f)
                lineTo(5.5f, 20f)
                lineTo(5.5f, 16.5f)
                quadTo(3.5f, 16.5f, 3.5f, 14.5f)
                lineTo(3.5f, 6.5f)
                quadTo(3.5f, 4.5f, 5.5f, 4.5f)
                close()
                moveTo(8f, 9f)
                lineTo(15.5f, 9f)
                moveTo(8f, 12.5f)
                lineTo(13f, 12.5f)
            }
        }
    }

    val AiTranslate: ImageVector by lazy {
        studioStrokeIcon("AiTranslate") {
            strokePath {
                // Left glyph
                moveTo(4f, 6.5f)
                lineTo(12.5f, 6.5f)
                moveTo(8.2f, 4f)
                lineTo(8.2f, 6.5f)
                moveTo(10.8f, 6.5f)
                quadTo(9.8f, 11.5f, 4.8f, 14.5f)
                moveTo(6.2f, 9.2f)
                quadTo(8.5f, 12.2f, 11.5f, 14.2f)
                // Right "A"
                moveTo(13.5f, 19.5f)
                lineTo(16.8f, 11f)
                lineTo(20.1f, 19.5f)
                moveTo(14.7f, 16.8f)
                lineTo(18.9f, 16.8f)
            }
        }
    }

    val AiExtractCsv: ImageVector by lazy {
        studioStrokeIcon("AiExtractCsv") {
            strokePath {
                roundedRectPath(3.5f, 4.5f, 20.5f, 19.5f, 2.2f)
                moveTo(3.5f, 9.5f)
                lineTo(20.5f, 9.5f)
                moveTo(3.5f, 14.5f)
                lineTo(20.5f, 14.5f)
                moveTo(9.5f, 9.5f)
                lineTo(9.5f, 19.5f)
                moveTo(15.2f, 9.5f)
                lineTo(15.2f, 19.5f)
            }
        }
    }

    // =========================================================================
    // 4. PIXELFORGE PHOTO STUDIO HOME & QUICK ACTION ICONS
    // =========================================================================

    val PhotoStudioBrand: ImageVector by lazy {
        studioStrokeIcon("PhotoStudioBrand") {
            strokePath {
                // Stacked multi-layer diamond emblem
                moveTo(12f, 3.5f)
                lineTo(20.2f, 8.2f)
                lineTo(12f, 12.9f)
                lineTo(3.8f, 8.2f)
                close()
                moveTo(4.2f, 12.5f)
                lineTo(12f, 16.9f)
                lineTo(19.8f, 12.5f)
                moveTo(4.2f, 16.5f)
                lineTo(12f, 20.8f)
                lineTo(19.8f, 16.5f)
            }
        }
    }

    val PhotoBlankCanvas: ImageVector by lazy {
        studioStrokeIcon("PhotoBlankCanvas") {
            strokePath {
                roundedRectPath(4f, 4f, 20f, 20f, 2.6f)
                moveTo(12f, 8.5f)
                lineTo(12f, 15.5f)
                moveTo(8.5f, 12f)
                lineTo(15.5f, 12f)
            }
        }
    }

    val PhotoGallery: ImageVector by lazy {
        studioStrokeIcon("PhotoGallery") {
            strokePath {
                roundedRectPath(3.5f, 4.5f, 20.5f, 19.5f, 2.6f)
                moveTo(3.5f, 16f)
                lineTo(8.8f, 11.2f)
                lineTo(13.2f, 15.2f)
                lineTo(16.2f, 12.4f)
                lineTo(20.5f, 16.4f)
                circlePath(8.5f, 8.8f, 1.3f)
            }
        }
    }

    val PhotoImportFile: ImageVector by lazy {
        studioStrokeIcon("PhotoImportFile") {
            strokePath {
                moveTo(3.5f, 6.5f)
                quadTo(3.5f, 4.8f, 5.2f, 4.8f)
                lineTo(9.5f, 4.8f)
                lineTo(11.5f, 7f)
                lineTo(18.8f, 7f)
                quadTo(20.5f, 7f, 20.5f, 8.7f)
                lineTo(20.5f, 17.8f)
                quadTo(20.5f, 19.5f, 18.8f, 19.5f)
                lineTo(5.2f, 19.5f)
                quadTo(3.5f, 19.5f, 3.5f, 17.8f)
                close()
                // Import arrow
                moveTo(12f, 10.5f)
                lineTo(12f, 16.2f)
                moveTo(9.5f, 13.7f)
                lineTo(12f, 16.2f)
                lineTo(14.5f, 13.7f)
            }
        }
    }

    val PhotoImportPfs: ImageVector by lazy {
        studioStrokeIcon("PhotoImportPfs") {
            strokePath {
                // Layered project stack
                moveTo(12f, 4f)
                lineTo(20f, 8.5f)
                lineTo(12f, 13f)
                lineTo(4f, 8.5f)
                close()
                moveTo(4f, 13f)
                lineTo(12f, 17.5f)
                lineTo(20f, 13f)
                moveTo(7.5f, 19.8f)
                lineTo(12f, 22f)
                lineTo(16.5f, 19.8f)
            }
        }
    }

    val PhotoExifShield: ImageVector by lazy {
        studioStrokeIcon("PhotoExifShield") {
            strokePath {
                moveTo(12f, 3.2f)
                lineTo(19f, 6.2f)
                lineTo(19f, 11.8f)
                quadTo(19f, 17.2f, 12f, 20.8f)
                quadTo(5f, 17.2f, 5f, 11.8f)
                lineTo(5f, 6.2f)
                close()
                circlePath(12f, 11.6f, 2.4f)
                moveTo(9.2f, 15.8f)
                lineTo(14.8f, 15.8f)
            }
        }
    }

    // =========================================================================
    // 5. PIXELFORGE VIDEO STUDIO ICON
    // =========================================================================

    val VideoStudioBrand: ImageVector by lazy {
        studioStrokeIcon("VideoStudioBrand") {
            strokePath {
                // Clapperboard body + angled top slate
                roundedRectPath(3.5f, 8.5f, 20.5f, 20f, 2.2f)
                moveTo(3.5f, 8.5f)
                lineTo(19.5f, 4.2f)
                lineTo(20.5f, 7.6f)
                // Clapper stripes
                moveTo(8f, 7.3f)
                lineTo(10f, 4.6f)
                moveTo(13.5f, 5.8f)
                lineTo(15.5f, 3.2f)
            }
            filledPath {
                // Centered play triangle
                moveTo(10.2f, 11.8f)
                lineTo(15.8f, 14.3f)
                lineTo(10.2f, 16.8f)
                close()
            }
        }
    }

    // =========================================================================
    // 6. STATUS / VAULT BANNER ICONS
    // =========================================================================

    val StatusTimer: ImageVector by lazy {
        studioStrokeIcon("StatusTimer") {
            strokePath {
                circlePath(12f, 13f, 7.2f)
                moveTo(9.5f, 3.5f)
                lineTo(14.5f, 3.5f)
                moveTo(12f, 13f)
                lineTo(12f, 9.2f)
                moveTo(12f, 13f)
                lineTo(15f, 14.8f)
            }
        }
    }
}
