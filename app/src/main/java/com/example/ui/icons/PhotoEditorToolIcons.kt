package com.example.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.example.photostudio.drawing.EditorTool

/**
 * Unified 24x24 vector icon set for all 20 PixelForge Photo Editor tools.
 * Built with the exact same 1.85dp stroke weight, rounded caps/joins, and 3..21 safe box
 * as StudioIcons so every tool on the left rail aligns with optical precision.
 */
object PhotoEditorToolIcons {

    fun forTool(tool: EditorTool): ImageVector = when (tool) {
        EditorTool.MOVE -> ToolMove
        EditorTool.MARQUEE -> ToolMarquee
        EditorTool.LASSO -> ToolLasso
        EditorTool.MAGIC_WAND -> ToolMagicWand
        EditorTool.CROP -> ToolCrop
        EditorTool.BRUSH -> ToolBrush
        EditorTool.PENCIL -> ToolPencil
        EditorTool.ERASER -> ToolEraser
        EditorTool.CLONE_STAMP -> ToolCloneStamp
        EditorTool.HEALING_BRUSH -> ToolHealing
        EditorTool.BLUR_BRUSH -> ToolBlur
        EditorTool.SHARPEN_BRUSH -> ToolSharpen
        EditorTool.SMUDGE -> ToolSmudge
        EditorTool.GRADIENT -> ToolGradient
        EditorTool.PAINT_BUCKET -> ToolPaintBucket
        EditorTool.TEXT -> ToolText
        EditorTool.SHAPE -> ToolShape
        EditorTool.EYEDROPPER -> ToolEyedropper
        EditorTool.HAND -> ToolHand
        EditorTool.ZOOM -> ToolZoom
    }

    val ToolMove: ImageVector by lazy {
        studioStrokeIcon("ToolMove") {
            strokePath {
                moveTo(12f, 3.8f); lineTo(12f, 20.2f)
                moveTo(3.8f, 12f); lineTo(20.2f, 12f)
                moveTo(9.5f, 6.2f); lineTo(12f, 3.8f); lineTo(14.5f, 6.2f)
                moveTo(9.5f, 17.8f); lineTo(12f, 20.2f); lineTo(14.5f, 17.8f)
                moveTo(6.2f, 9.5f); lineTo(3.8f, 12f); lineTo(6.2f, 14.5f)
                moveTo(17.8f, 9.5f); lineTo(20.2f, 12f); lineTo(17.8f, 14.5f)
            }
        }
    }

    val ToolMarquee: ImageVector by lazy {
        studioStrokeIcon("ToolMarquee") {
            strokePath {
                // 4 corner brackets + mid dashes
                moveTo(4.5f, 8f); lineTo(4.5f, 5.5f); quadTo(4.5f, 4.5f, 5.5f, 4.5f); lineTo(8f, 4.5f)
                moveTo(16f, 4.5f); lineTo(18.5f, 4.5f); quadTo(19.5f, 4.5f, 19.5f, 5.5f); lineTo(19.5f, 8f)
                moveTo(19.5f, 16f); lineTo(19.5f, 18.5f); quadTo(19.5f, 19.5f, 18.5f, 19.5f); lineTo(16f, 19.5f)
                moveTo(8f, 19.5f); lineTo(5.5f, 19.5f); quadTo(4.5f, 19.5f, 4.5f, 18.5f); lineTo(4.5f, 16f)
                moveTo(11f, 4.5f); lineTo(13f, 4.5f)
                moveTo(11f, 19.5f); lineTo(13f, 19.5f)
                moveTo(4.5f, 11f); lineTo(4.5f, 13f)
                moveTo(19.5f, 11f); lineTo(19.5f, 13f)
            }
        }
    }

    val ToolLasso: ImageVector by lazy {
        studioStrokeIcon("ToolLasso") {
            strokePath {
                // Freeform oval loop
                moveTo(4.2f, 11.2f)
                quadTo(4.2f, 5.2f, 12f, 5.2f)
                quadTo(19.8f, 5.2f, 19.8f, 11.2f)
                quadTo(19.8f, 16.5f, 12f, 16.5f)
                quadTo(4.2f, 16.5f, 4.2f, 11.2f)
                close()
                // Knot & tail
                circlePath(9.2f, 16.8f, 1.5f)
                moveTo(9.2f, 18.3f)
                quadTo(9.2f, 20.5f, 12.2f, 20.5f)
            }
        }
    }

    val ToolMagicWand: ImageVector by lazy {
        studioStrokeIcon("ToolMagicWand") {
            strokePath {
                moveTo(4.5f, 19.5f)
                lineTo(15f, 9f)
                moveTo(12.2f, 11.8f)
                lineTo(14.5f, 14.1f)
            }
            filledPath {
                sparkPath(16.8f, 7.2f, outerR = 3.8f, innerR = 1.15f)
                sparkPath(8.5f, 6.2f, outerR = 2.0f, innerR = 0.65f)
            }
        }
    }

    val ToolCrop: ImageVector by lazy {
        studioStrokeIcon("ToolCrop") {
            strokePath {
                moveTo(7.5f, 3.8f); lineTo(7.5f, 16.5f); lineTo(20.2f, 16.5f)
                moveTo(3.8f, 7.5f); lineTo(16.5f, 7.5f); lineTo(16.5f, 20.2f)
            }
        }
    }

    val ToolBrush: ImageVector by lazy {
        studioStrokeIcon("ToolBrush") {
            strokePath {
                moveTo(18.8f, 4.2f)
                lineTo(11f, 12f)
                moveTo(20f, 5.4f)
                lineTo(12.2f, 13.2f)
                moveTo(18.8f, 4.2f)
                quadTo(19.8f, 3.8f, 20f, 5.4f)
                // Bristle tip
                moveTo(11f, 12f)
                quadTo(7.2f, 12.2f, 6.5f, 15.8f)
                quadTo(6.1f, 18f, 4.2f, 19f)
                quadTo(7.8f, 20.4f, 10.6f, 18.2f)
                quadTo(12.6f, 16.6f, 12.2f, 13.2f)
                close()
            }
        }
    }

    val ToolPencil: ImageVector by lazy {
        studioStrokeIcon("ToolPencil") {
            strokePath {
                moveTo(15.2f, 4.8f)
                lineTo(19.2f, 8.8f)
                lineTo(8.8f, 19.2f)
                lineTo(4.2f, 19.8f)
                lineTo(4.8f, 15.2f)
                close()
                moveTo(13.2f, 6.8f)
                lineTo(17.2f, 10.8f)
            }
        }
    }

    val ToolEraser: ImageVector by lazy {
        studioStrokeIcon("ToolEraser") {
            strokePath {
                moveTo(14.4f, 4.8f)
                lineTo(19.5f, 9.9f)
                lineTo(11.4f, 18f)
                lineTo(6.8f, 18f)
                lineTo(4.5f, 15.7f)
                close()
                moveTo(9.8f, 9.4f)
                lineTo(14.9f, 14.5f)
                moveTo(6.8f, 18f)
                lineTo(19.5f, 18f)
            }
        }
    }

    val ToolCloneStamp: ImageVector by lazy {
        studioStrokeIcon("ToolCloneStamp") {
            strokePath {
                moveTo(12f, 12.5f)
                lineTo(12f, 9.5f)
                quadTo(9.8f, 8.6f, 9.8f, 6.4f)
                quadTo(9.8f, 4.2f, 12f, 4.2f)
                quadTo(14.2f, 4.2f, 14.2f, 6.4f)
                quadTo(14.2f, 8.6f, 12f, 9.5f)
                roundedRectPath(5f, 12.5f, 19f, 16.5f, 1.8f)
                moveTo(4.5f, 19.5f)
                lineTo(19.5f, 19.5f)
            }
        }
    }

    val ToolHealing: ImageVector by lazy {
        studioStrokeIcon("ToolHealing") {
            strokePath {
                // Tilted bandage pill
                moveTo(13.8f, 4.8f)
                lineTo(19.2f, 10.2f)
                quadTo(20.6f, 11.6f, 19.2f, 13f)
                lineTo(13f, 19.2f)
                quadTo(11.6f, 20.6f, 10.2f, 19.2f)
                lineTo(4.8f, 13.8f)
                quadTo(3.4f, 12.4f, 4.8f, 11f)
                lineTo(11f, 4.8f)
                quadTo(12.4f, 3.4f, 13.8f, 4.8f)
                close()
                moveTo(8.5f, 8.5f); lineTo(15.5f, 15.5f)
                moveTo(15.5f, 8.5f); lineTo(8.5f, 15.5f)
            }
        }
    }

    val ToolBlur: ImageVector by lazy {
        studioStrokeIcon("ToolBlur") {
            strokePath {
                moveTo(12f, 3.8f)
                quadTo(18f, 10.4f, 18f, 14.5f)
                quadTo(18f, 19.8f, 12f, 19.8f)
                quadTo(6f, 19.8f, 6f, 14.5f)
                quadTo(6f, 10.4f, 12f, 3.8f)
                close()
                moveTo(9.4f, 14.5f)
                quadTo(9.4f, 16.6f, 11.4f, 17f)
            }
        }
    }

    val ToolSharpen: ImageVector by lazy {
        studioStrokeIcon("ToolSharpen") {
            strokePath {
                moveTo(12f, 4.2f)
                lineTo(19.5f, 18.8f)
                lineTo(4.5f, 18.8f)
                close()
                moveTo(12f, 4.2f)
                lineTo(12f, 18.8f)
            }
        }
    }

    val ToolSmudge: ImageVector by lazy {
        studioStrokeIcon("ToolSmudge") {
            strokePath {
                // Soft wave + smear strokes
                moveTo(4.5f, 9.5f)
                quadTo(8.2f, 5.5f, 12f, 9.5f)
                quadTo(15.8f, 13.5f, 19.5f, 9.5f)
                moveTo(4.5f, 14.8f)
                quadTo(8.2f, 10.8f, 12f, 14.8f)
                quadTo(15.8f, 18.8f, 19.5f, 14.8f)
            }
        }
    }

    val ToolGradient: ImageVector by lazy {
        studioStrokeIcon("ToolGradient") {
            strokePath {
                roundedRectPath(4f, 4f, 20f, 20f, 2.4f)
                moveTo(9f, 4f); lineTo(4f, 9f)
                moveTo(14.5f, 4f); lineTo(4f, 14.5f)
                moveTo(20f, 4.5f); lineTo(4.5f, 20f)
                moveTo(20f, 10f); lineTo(10f, 20f)
                moveTo(20f, 15.5f); lineTo(15.5f, 20f)
            }
        }
    }

    val ToolPaintBucket: ImageVector by lazy {
        studioStrokeIcon("ToolPaintBucket") {
            strokePath {
                moveTo(10.8f, 5.2f)
                lineTo(17.4f, 11.8f)
                lineTo(11.4f, 17.8f)
                quadTo(10.2f, 19f, 9f, 17.8f)
                lineTo(4.8f, 13.6f)
                quadTo(3.6f, 12.4f, 4.8f, 11.2f)
                close()
                moveTo(8.5f, 4f)
                lineTo(11.2f, 6.7f)
                // Paint droplet
                moveTo(18.5f, 14.2f)
                quadTo(20.5f, 16.8f, 20.5f, 18f)
                quadTo(20.5f, 19.8f, 18.5f, 19.8f)
                quadTo(16.5f, 19.8f, 16.5f, 18f)
                quadTo(16.5f, 16.8f, 18.5f, 14.2f)
                close()
            }
        }
    }

    val ToolText: ImageVector by lazy {
        studioStrokeIcon("ToolText") {
            strokePath {
                moveTo(5f, 5.5f); lineTo(19f, 5.5f)
                moveTo(5f, 5.5f); lineTo(5f, 7.8f)
                moveTo(19f, 5.5f); lineTo(19f, 7.8f)
                moveTo(12f, 5.5f); lineTo(12f, 19f)
                moveTo(9f, 19f); lineTo(15f, 19f)
            }
        }
    }

    val ToolShape: ImageVector by lazy {
        studioStrokeIcon("ToolShape") {
            strokePath {
                // Back square
                roundedRectPath(4f, 9.5f, 14.2f, 19.7f, 2f)
                // Overlapping front circle
                circlePath(15.2f, 8.8f, 4.6f)
            }
        }
    }

    val ToolEyedropper: ImageVector by lazy {
        studioStrokeIcon("ToolEyedropper") {
            strokePath {
                moveTo(14.5f, 6.2f)
                lineTo(17.8f, 9.5f)
                moveTo(16.5f, 4.5f)
                quadTo(18.5f, 3.2f, 19.8f, 4.5f)
                quadTo(21f, 5.8f, 19.6f, 7.8f)
                lineTo(18.4f, 9f)
                moveTo(15.2f, 7f)
                lineTo(6.2f, 16f)
                lineTo(4.5f, 19.5f)
                lineTo(8f, 17.8f)
                lineTo(17f, 8.8f)
            }
        }
    }

    val ToolHand: ImageVector by lazy {
        studioStrokeIcon("ToolHand") {
            strokePath {
                moveTo(8f, 11.5f); lineTo(8f, 6.5f)
                moveTo(11f, 11f); lineTo(11f, 4.8f)
                moveTo(14f, 11f); lineTo(14f, 5.6f)
                moveTo(17f, 12.2f); lineTo(17f, 8f)
                moveTo(8f, 11.5f)
                lineTo(6.2f, 10.8f)
                quadTo(5f, 11.2f, 5.4f, 12.8f)
                lineTo(7.4f, 17.8f)
                quadTo(8.5f, 20f, 11.5f, 20f)
                lineTo(13.8f, 20f)
                quadTo(17f, 20f, 17f, 16.5f)
                lineTo(17f, 12.2f)
            }
        }
    }

    val ToolZoom: ImageVector by lazy {
        studioStrokeIcon("ToolZoom") {
            strokePath {
                circlePath(10.8f, 10.8f, 6.4f)
                moveTo(15.6f, 15.6f); lineTo(20f, 20f)
                moveTo(10.8f, 8.2f); lineTo(10.8f, 13.4f)
                moveTo(8.2f, 10.8f); lineTo(13.4f, 10.8f)
            }
        }
    }
}
