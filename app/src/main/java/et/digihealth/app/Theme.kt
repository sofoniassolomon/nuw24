package et.digihealth.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Text colour that stays readable on a given background (the teal and gold palettes are too light for white text). */
fun onColor(background: Color, ink: Color = Color(0xFF10151C)): Color = if (background.luminance() > 0.35f) ink else Color.White

@Composable
fun DigiTheme(palette: PaletteSpec, content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = onColor(palette.primary),
            primaryContainer = palette.dark,
            onPrimaryContainer = Color.White,
            secondary = palette.primary,
            background = Color(0xFF111418),
            onBackground = Color(0xFFE8EAED),
            surface = Color(0xFF171B20),
            onSurface = Color(0xFFE8EAED),
            surfaceVariant = Color(0xFF232830),
            onSurfaceVariant = Color(0xFFC4C8CE),
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = onColor(palette.primary),
            primaryContainer = palette.soft,
            onPrimaryContainer = palette.ink,
            secondary = palette.dark,
            background = Color.White,
            onBackground = palette.ink,
            surface = Color.White,
            onSurface = palette.ink,
            surfaceVariant = palette.soft,
            onSurfaceVariant = palette.ink,
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
