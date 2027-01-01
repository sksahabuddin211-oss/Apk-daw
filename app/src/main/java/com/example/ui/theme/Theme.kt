package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

val StudioShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun KobirStudioTheme(
    themeMode: DawThemeMode = DawThemeMode.BRUSHED_SILVER,
    content: @Composable () -> Unit
) {
    val palette = paletteForTheme(themeMode)
    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.bgVoid,
        primaryContainer = palette.accentDim,
        onPrimaryContainer = palette.accentSoft,
        secondary = palette.textMid,
        onSecondary = palette.bgVoid,
        secondaryContainer = palette.panelLight,
        onSecondaryContainer = palette.textBright,
        tertiary = palette.meterClip,
        onTertiary = palette.textBright,
        background = palette.bgCharcoal,
        onBackground = palette.textBright,
        surface = palette.panelDark,
        onSurface = palette.textBright,
        surfaceVariant = palette.panelMid,
        onSurfaceVariant = palette.textDim,
        surfaceContainerLowest = palette.bgVoid,
        surfaceContainerLow = palette.rackWell,
        surfaceContainer = palette.panelDark,
        surfaceContainerHigh = palette.panelMid,
        surfaceContainerHighest = palette.panelLight,
        outline = palette.border,
        outlineVariant = palette.borderSoft,
        error = palette.meterClip,
        onError = palette.textBright
    )
    CompositionLocalProvider(LocalDawTheme provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}
