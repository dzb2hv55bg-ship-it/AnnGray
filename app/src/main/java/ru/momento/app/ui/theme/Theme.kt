package ru.momento.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * MOMENTO design tokens — matched to the approved mockups (warm coffee palette).
 * Light: bg #FCF7F3, cards #FFFFFF, text #4E3C26, accent #B98257.
 * Dark:  bg #191311, cards #23201E, text #E7E1DB, accent #BE7B5F.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFFB98257), onPrimary = Color.White,
    primaryContainer = Color(0xFFF2ECE5), onPrimaryContainer = Color(0xFF362414),
    secondary = Color(0xFF6A5742), background = Color(0xFFFCF7F3),
    surface = Color.White, onSurface = Color(0xFF4E3C26),
    onSurfaceVariant = Color(0xFF8A7A66), outline = Color(0xFFE6DED5)
)
/** AMOLED-friendly warm dark theme per mockups. */
private val DarkColors = darkColorScheme(
    primary = Color(0xFFBE7B5F), onPrimary = Color(0xFF191311),
    primaryContainer = Color(0xFF2E2822), onPrimaryContainer = Color(0xFFE7E1DB),
    secondary = Color(0xFFC5AE98), background = Color(0xFF191311),
    surface = Color(0xFF23201E), onSurface = Color(0xFFE7E1DB),
    onSurfaceVariant = Color(0xFFC5AE98), outline = Color(0xFF3A332C)
)

@Composable
fun MomentoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
