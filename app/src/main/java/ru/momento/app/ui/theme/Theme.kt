package ru.momento.app.ui.theme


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
    primary = Color(0xFF6343AA), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DEFF), onPrimaryContainer = Color(0xFF2C1659),
    secondary = Color(0xFF704577), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFFFFF), onSecondaryContainer = Color(0xFFF6DDF7),
    background = Color(0xFF421C4A), onBackground = Color(0xFFF6F3FF),
    surface = Color(0xFF251C3E), onSurface = Color(0xFFFDFBFF),
    surfaceVariant = Color(0xFF251C3E), onSurfaceVariant = Color(0xFFECE6F9),
    surfaceContainerLowest = Color(0xFF554C6C), surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF0EBFF), surfaceContainerHigh = Color(0xFFEAE2FA),
    surfaceContainerHighest = Color(0xFFE2D8F7),
    outline = Color(0xFFDBD1F1), outlineVariant = Color(0xFF786D93)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFCCC1E1), onPrimary = Color(0xFFCFBBFF),
    primaryContainer = Color(0xFF27134D), onPrimaryContainer = Color(0xFF503783),
    secondary = Color(0xFFF5EDFF), onSecondary = Color(0xFFF2C0E4),
    secondaryContainer = Color(0xFF45213F), onSecondaryContainer = Color(0xFF493568),
    background = Color(0xFFF8EEFF), onBackground = Color(0xFF130E29),
    surface = Color(0xFFF9F5FF), onSurface = Color(0xFF17112F),
    surfaceVariant = Color(0xFFF9F5FF), onSurfaceVariant = Color(0xFF32284F),
    surfaceContainerLowest = Color(0xFFD0C6E6), surfaceContainerLow = Color(0xFF0D0921),
    surfaceContainer = Color(0xFF21193F), surfaceContainerHigh = Color(0xFF2B214A),
    surfaceContainerHighest = Color(0xFF362956),
    outline = Color(0xFF403362), outlineVariant = Color(0xFFB0A2CB)
)

private val baseTypography = Typography()
private val MomentoTypography = baseTypography.copy(
    headlineLarge = baseTypography.headlineLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.Normal, letterSpacing = (-0.8).sp),
    headlineMedium = baseTypography.headlineMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.Normal, letterSpacing = (-0.5).sp),
    headlineSmall = baseTypography.headlineSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif),
    titleLarge = baseTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = baseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
)

@Composable
fun MomentoTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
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
