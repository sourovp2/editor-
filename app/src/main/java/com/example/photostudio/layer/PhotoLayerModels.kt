package com.example.photostudio.layer

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import com.example.photostudio.adjustment.ColorAdjustments
import com.example.photostudio.filter.FilterConfig
import java.io.File
import java.util.UUID

enum class PhotoBlendMode(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    SOFT_LIGHT("Soft Light"),
    HARD_LIGHT("Hard Light"),
    DIFFERENCE("Difference"),
    EXCLUSION("Exclusion"),
    COLOR_DODGE("Color Dodge"),
    COLOR_BURN("Color Burn"),
    HUE("Hue"),
    SATURATION("Saturation"),
    COLOR("Color"),
    LUMINOSITY("Luminosity");

    fun applyToPaint(paint: Paint) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = when (this) {
                NORMAL -> BlendMode.SRC_OVER
                MULTIPLY -> BlendMode.MULTIPLY
                SCREEN -> BlendMode.SCREEN
                OVERLAY -> BlendMode.OVERLAY
                DARKEN -> BlendMode.DARKEN
                LIGHTEN -> BlendMode.LIGHTEN
                SOFT_LIGHT -> BlendMode.SOFT_LIGHT
                HARD_LIGHT -> BlendMode.HARD_LIGHT
                DIFFERENCE -> BlendMode.DIFFERENCE
                EXCLUSION -> BlendMode.EXCLUSION
                COLOR_DODGE -> BlendMode.COLOR_DODGE
                COLOR_BURN -> BlendMode.COLOR_BURN
                HUE -> BlendMode.HUE
                SATURATION -> BlendMode.SATURATION
                COLOR -> BlendMode.COLOR
                LUMINOSITY -> BlendMode.LUMINOSITY
            }
        } else {
            val mode = when (this) {
                NORMAL -> PorterDuff.Mode.SRC_OVER
                MULTIPLY, COLOR_BURN -> PorterDuff.Mode.MULTIPLY
                SCREEN, COLOR_DODGE -> PorterDuff.Mode.SCREEN
                OVERLAY, SOFT_LIGHT, HARD_LIGHT -> PorterDuff.Mode.OVERLAY
                DARKEN -> PorterDuff.Mode.DARKEN
                LIGHTEN -> PorterDuff.Mode.LIGHTEN
                DIFFERENCE, EXCLUSION -> PorterDuff.Mode.XOR
                HUE, SATURATION, COLOR, LUMINOSITY -> PorterDuff.Mode.SRC_ATOP
            }
            paint.xfermode = PorterDuffXfermode(mode)
        }
    }
}

enum class LayerType(val label: String) {
    RASTER("Raster"),
    TEXT("Text"),
    SHAPE("Shape"),
    ADJUSTMENT("Adjustment"),
    GROUP("Group")
}

enum class ShapeKind(val label: String) {
    RECTANGLE("Rectangle"),
    ROUNDED_RECT("Rounded"),
    CIRCLE("Circle"),
    ELLIPSE("Ellipse"),
    TRIANGLE("Triangle"),
    STAR("Star"),
    LINE("Line"),
    ARROW("Arrow"),
    STICKER_BADGE("Sticker")
}

enum class TextFontOption(val label: String) {
    SANS("Clean Sans"),
    SERIF("Editorial Serif"),
    MONO("Tech Mono"),
    CONDENSED("Bold Condensed")
}

data class TextLayerSpec(
    val text: String = "Double-tap or edit in Properties",
    val fontOption: TextFontOption = TextFontOption.SANS,
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val fontSizePx: Float = 72f,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val outlineColor: Int = 0xFF000000.toInt(),
    val outlineWidthPx: Float = 0f,
    val shadowRadiusPx: Float = 6f,
    val shadowColor: Int = 0x99000000.toInt(),
    val letterSpacing: Float = 0f
)

data class ShapeLayerSpec(
    val shapeKind: ShapeKind = ShapeKind.ROUNDED_RECT,
    val widthPx: Float = 320f,
    val heightPx: Float = 220f,
    val fillColor: Int = 0xFF3E4CE0.toInt(),
    val useGradient: Boolean = false,
    val gradientEndColor: Int = 0xFF0F7A5A.toInt(),
    val strokeColor: Int = 0xFFFFFFFF.toInt(),
    val strokeWidthPx: Float = 4f,
    val shadowRadiusPx: Float = 0f,
    val stickerSymbol: String = "★"
)

data class LayerTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
    val skewX: Float = 0f,
    val skewY: Float = 0f,
    val perspectiveTopInset: Float = 0f, // -0.35..0.35 for keystone/perspective warp
    val perspectiveSideInset: Float = 0f
)

data class PhotoLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: LayerType,
    val parentGroupId: String? = null,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: PhotoBlendMode = PhotoBlendMode.NORMAL,
    val isClippingMask: Boolean = false,
    val hasMask: Boolean = false,
    val maskInverted: Boolean = false,
    val maskBitmap: Bitmap? = null,
    val rasterBitmap: Bitmap? = null,
    val transform: LayerTransform = LayerTransform(),
    val textSpec: TextLayerSpec? = null,
    val shapeSpec: ShapeLayerSpec? = null,
    val adjustmentSpec: ColorAdjustments? = null
) {
    fun deepCopyForHistory(): PhotoLayer = copy(
        rasterBitmap = rasterBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.copy(Bitmap.Config.ARGB_8888, true) else null
        },
        maskBitmap = maskBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.copy(Bitmap.Config.ARGB_8888, true) else null
        }
    )
}

/**
 * Tracks optional return context when a PDF page was exported from PDF Studio for editing (Workflow E).
 * Original PDF is strictly preserved and never silently overwritten.
 */
data class PdfPageReturnContext(
    val sourcePdfFile: File,
    val sourcePdfDisplayName: String,
    val pageNumberOneIndexed: Int,
    val isFlattenedPageImage: Boolean = true
)

data class PhotoDocument(
    val projectId: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Canvas",
    val canvasWidth: Int = 1080,
    val canvasHeight: Int = 1080,
    val layers: List<PhotoLayer> = emptyList(),
    val globalAdjustments: ColorAdjustments = ColorAdjustments(),
    val activeFilter: FilterConfig = FilterConfig(),
    val pdfReturnContext: PdfPageReturnContext? = null
) {
    fun deepCopyForHistory(): PhotoDocument = copy(
        layers = layers.map { it.deepCopyForHistory() }
    )
}
