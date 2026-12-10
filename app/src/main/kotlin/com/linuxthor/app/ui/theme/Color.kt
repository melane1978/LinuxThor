package com.linuxthor.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.linuxthor.app.data.LinuxThemePreset
import com.linuxthor.app.data.SurfaceStyle

/**
 * Resolved color tokens for the active Linux theme and surface material (Solid OLED vs Glass).
 */
data class LinuxThorPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val accent: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

fun buildLinuxPalette(preset: LinuxThemePreset, surfaceStyle: SurfaceStyle): LinuxThorPalette {
    val accent = Color(preset.accentHex)
    val secondary = Color(preset.secondaryAccentHex)
    return when (surfaceStyle) {
        SurfaceStyle.SOLID_OLED -> LinuxThorPalette(
            background = Color(0xFF000000),
            surface = Color(0xFF0D1017),
            surfaceElevated = Color(0xFF151B26),
            border = Color(0xFF232C3D),
            accent = accent,
            secondaryAccent = secondary,
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            success = Color(0xFF22C55E),
            warning = Color(0xFFFACC15),
            danger = Color(0xFFEF4444)
        )
        SurfaceStyle.GLASS -> LinuxThorPalette(
            background = Color(0xFF03060C),
            surface = Color(0xB3101827),
            surfaceElevated = Color(0xCC1B263B),
            border = accent.copy(alpha = 0.35f),
            accent = accent,
            secondaryAccent = secondary,
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFCBD5E1),
            success = Color(0xFF4ADE80),
            warning = Color(0xFFFDE047),
            danger = Color(0xFFF87171)
        )
    }
}
