package com.example.ui.icons

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Standardized container & icon sizing tokens for the Smart Editing Tools unified vector icon set.
 * Enforces optical balance and identical corner-radius proportions across all navigation cards,
 * PDF Studio tools, Photo Studio quick actions, AI Lab launchers, and status banners.
 */
enum class StudioIconBadgeSize(
    val containerSize: Dp,
    val iconSize: Dp,
    val cornerRadius: Dp
) {
    Small(containerSize = 36.dp, iconSize = 18.dp, cornerRadius = 10.dp),
    Medium(containerSize = 44.dp, iconSize = 22.dp, cornerRadius = 12.dp),
    Large(containerSize = 48.dp, iconSize = 26.dp, cornerRadius = 14.dp)
}

@Composable
fun StudioIconBadge(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    size: StudioIconBadgeSize = StudioIconBadgeSize.Medium,
    contentDescription: String? = null
) {
    Box(
        modifier = modifier
            .size(size.containerSize)
            .clip(RoundedCornerShape(size.cornerRadius))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(size.iconSize)
        )
    }
}

/**
 * Shared vector stroke thickness and geometry constants for all custom icons in the app.
 * Every icon sits on a 24x24 viewport inside a 3..21 optical safe box with rounded joins/caps.
 */
internal const val STUDIO_ICON_VIEWPORT = 24f
internal const val STUDIO_STROKE_WIDTH = 1.85f
internal val StudioBlackBrush = SolidColor(Color.Black)

internal inline fun studioStrokeIcon(
    name: String,
    crossinline build: ImageVector.Builder.() -> Unit
): ImageVector = ImageVector.Builder(
    name = "StudioIcons.$name",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = STUDIO_ICON_VIEWPORT,
    viewportHeight = STUDIO_ICON_VIEWPORT
).apply(build).build()

internal fun ImageVector.Builder.strokePath(
    strokeWidth: Float = STUDIO_STROKE_WIDTH,
    block: PathBuilder.() -> Unit
) {
    path(
        fill = null,
        stroke = StudioBlackBrush,
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block
    )
}

internal fun ImageVector.Builder.filledPath(
    fillAlpha: Float = 1f,
    pathFillType: PathFillType = PathFillType.NonZero,
    block: PathBuilder.() -> Unit
) {
    path(
        fill = StudioBlackBrush,
        fillAlpha = fillAlpha,
        pathFillType = pathFillType,
        pathBuilder = block
    )
}

internal fun PathBuilder.roundedRectPath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radius: Float
) {
    val r = radius.coerceAtMost(minOf((right - left) / 2f, (bottom - top) / 2f))
    moveTo(left + r, top)
    lineTo(right - r, top)
    quadTo(right, top, right, top + r)
    lineTo(right, bottom - r)
    quadTo(right, bottom, right - r, bottom)
    lineTo(left + r, bottom)
    quadTo(left, bottom, left, bottom - r)
    lineTo(left, top + r)
    quadTo(left, top, left + r, top)
    close()
}

internal fun PathBuilder.circlePath(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcTo(
        horizontalEllipseRadius = r,
        verticalEllipseRadius = r,
        theta = 0f,
        isMoreThanHalf = true,
        isPositiveArc = true,
        x1 = cx - r,
        y1 = cy
    )
    arcTo(
        horizontalEllipseRadius = r,
        verticalEllipseRadius = r,
        theta = 0f,
        isMoreThanHalf = true,
        isPositiveArc = true,
        x1 = cx + r,
        y1 = cy
    )
    close()
}

internal fun PathBuilder.sparkPath(cx: Float, cy: Float, outerR: Float, innerR: Float) {
    moveTo(cx, cy - outerR)
    lineTo(cx + innerR, cy - innerR)
    lineTo(cx + outerR, cy)
    lineTo(cx + innerR, cy + innerR)
    lineTo(cx, cy + outerR)
    lineTo(cx - innerR, cy + innerR)
    lineTo(cx - outerR, cy)
    lineTo(cx - innerR, cy - innerR)
    close()
}
