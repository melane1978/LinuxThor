package com.linuxthor.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.linuxthor.app.data.LinuxThemePreset
import com.linuxthor.app.data.SurfaceStyle

val LocalLinuxPalette = staticCompositionLocalOf {
    buildLinuxPalette(LinuxThemePreset.BAZZITE, SurfaceStyle.SOLID_OLED)
}

@Composable
fun LinuxThorTheme(
    preset: LinuxThemePreset,
    surfaceStyle: SurfaceStyle,
    content: @Composable () -> Unit
) {
    val palette = buildLinuxPalette(preset, surfaceStyle)
    val colorScheme = darkColorScheme(
        primary = palette.accent,
        secondary = palette.secondaryAccent,
        background = palette.background,
        surface = palette.surface,
        surfaceVariant = palette.surfaceElevated,
        onPrimary = Color.Black,
        onSecondary = Color.Black,
        onBackground = palette.textPrimary,
        onSurface = palette.textPrimary,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border
    )

    CompositionLocalProvider(LocalLinuxPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LinuxTypography,
            content = content
        )
    }
}
