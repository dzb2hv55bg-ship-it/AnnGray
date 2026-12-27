package ru.momento.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF9A432A), onPrimary = Color.White,
    primaryContainer = Color(0xFFF4D9CB), onPrimaryContainer = Color(0xFF452218),
    secondary = Color(0xFF71574B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1E2D6), onSecondaryContainer = Color(0xFF38271E),
    background = Color(0xFFF7F0E7), onBackground = Color(0xFF2E241B),
    surface = Color(0xFFFFF8F1), onSurface = Color(0xFF2E241B),
    surfaceVariant = Color(0xFFEEE1D5), onSurfaceVariant = Color(0xFF665447),
    surfaceContainerLowest = Color(0xFFFFFBF7), surfaceContainerLow = Color(0xFFFBF4EB),
    surfaceContainer = Color(0xFFF2E8DE), surfaceContainerHigh = Color(0xFFEDE0D4),
    surfaceContainerHighest = Color(0xFFE8D9CC),
    outline = Color(0xFF897465), outlineVariant = Color(0xFFDDCDBF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF3AC8D), onPrimary = Color(0xFF421E11),
    primaryContainer = Color(0xFF653624), onPrimaryContainer = Color(0xFFFFDFD2),
    secondary = Color(0xFFDABBA9), onSecondary = Color(0xFF3B2A21),
    secondaryContainer = Color(0xFF48372D), onSecondaryContainer = Color(0xFFF3DBCC),
    background = Color(0xFF27211B), onBackground = Color(0xFFF3E7DB),
    surface = Color(0xFF2C251E), onSurface = Color(0xFFF3E7DB),
    surfaceVariant = Color(0xFF3A3027), onSurfaceVariant = Color(0xFFCCB7A6),
    surfaceContainerLowest = Color(0xFF211B16), surfaceContainerLow = Color(0xFF30271F),
    surfaceContainer = Color(0xFF372D24), surfaceContainerHigh = Color(0xFF40342A),
    surfaceContainerHighest = Color(0xFF4A3C30),
    outline = Color(0xFFA68E7E), outlineVariant = Color(0xFF514236)
)

private val baseTypography = Typography()
private val MomentoTypography = baseTypography.copy(
    headlineLarge = baseTypography.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    headlineMedium = baseTypography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = baseTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = baseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
)

@Composable
fun MomentoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MomentoTypography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
