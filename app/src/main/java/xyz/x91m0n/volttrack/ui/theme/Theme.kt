package xyz.x91m0n.volttrack.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalVoltPalette = staticCompositionLocalOf { AppThemePreset.SLATE.palette }
val LocalAccentColor = staticCompositionLocalOf { AppThemePreset.SLATE.palette.accent }

@Composable
fun VoltTrackTheme(
    themePreset: AppThemePreset = AppThemePreset.SLATE,
    content: @Composable () -> Unit
) {
    val palette = themePreset.palette
    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.surfaceElevated,
        onPrimaryContainer = palette.accent,
        secondary = palette.elevation,
        onSecondary = Color.Black,
        secondaryContainer = palette.surfaceElevated,
        onSecondaryContainer = palette.textPrimary,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border,
        outlineVariant = palette.border,
        error = palette.danger,
        onError = Color.White
    )

    CompositionLocalProvider(
        LocalVoltPalette provides palette,
        LocalAccentColor provides palette.accent
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VoltMaterialTypography,
            content = content
        )
    }
}
