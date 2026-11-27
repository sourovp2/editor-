package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = SlateInkPrimary,
    onPrimary = OnSlateInkPrimary,
    primaryContainer = SlateContainer,
    onPrimaryContainer = OnSlateContainer,
    secondary = PrivacyEmerald,
    onSecondary = OnPrivacyEmerald,
    secondaryContainer = PrivacyEmeraldContainer,
    onSecondaryContainer = OnPrivacyEmeraldContainer,
    tertiary = AiIndigo,
    onTertiary = OnAiIndigo,
    tertiaryContainer = AiIndigoContainer,
    onTertiaryContainer = OnAiIndigoContainer,
    background = PaperBackground,
    onBackground = InkOnPaper,
    surface = PaperSurface,
    onSurface = InkOnPaper,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    surfaceContainer = PaperSurfaceContainer,
    surfaceContainerHigh = PaperSurfaceContainerHigh,
    outline = HairlineOutline,
    outlineVariant = HairlineOutlineVariant,
    error = ShredCrimson,
    onError = OnShredCrimson,
    errorContainer = ShredCrimsonContainer,
    onErrorContainer = OnShredCrimsonContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkIvoryPrimary,
    onPrimary = OnDarkIvoryPrimary,
    primaryContainer = DarkSlateContainer,
    onPrimaryContainer = OnDarkSlateContainer,
    secondary = DarkPrivacyEmerald,
    onSecondary = OnDarkPrivacyEmerald,
    secondaryContainer = DarkPrivacyEmeraldContainer,
    onSecondaryContainer = OnDarkPrivacyEmeraldContainer,
    tertiary = DarkAiIndigo,
    onTertiary = OnDarkAiIndigo,
    tertiaryContainer = DarkAiIndigoContainer,
    onTertiaryContainer = OnDarkAiIndigoContainer,
    background = ObsidianBackground,
    onBackground = IvoryOnObsidian,
    surface = ObsidianSurface,
    onSurface = IvoryOnObsidian,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = MutedOnObsidian,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = DarkShredCrimson,
    onError = OnDarkShredCrimson,
    errorContainer = DarkShredCrimsonContainer,
    onErrorContainer = OnDarkShredCrimsonContainer
)

val DocuGeniusShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DocuGeniusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = DocuGeniusShapes,
        content = content
    )
}
