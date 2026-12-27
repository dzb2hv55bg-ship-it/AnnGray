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
    primary = Color(0xFF67449B), onPrimary = Color.White,
    primaryContainer = Color(0xFFEADCFB), onPrimaryContainer = Color(0xFF291640),
    secondary = Color(0xFF605675), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8DFF6), onSecondaryContainer = Color(0xFF312344),
    background = Color(0xFFFAF6FF), onBackground = Color(0xFF221C32),
    surface = Color(0xFFFFFBFF), onSurface = Color(0xFF221C32),
    surfaceVariant = Color(0xFFEDE6F7), onSurfaceVariant = Color(0xFF514762),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF6F0FE),
    surfaceContainer = Color(0xFFEFE8FB), surfaceContainerHigh = Color(0xFFEBE2F9),
    surfaceContainerHighest = Color(0xFFE3D9F4),
    outline = Color(0xFF756A86), outlineVariant = Color(0xFFD5C9E6)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFD5B9FF), onPrimary = Color(0xFF201D35),
    primaryContainer = Color(0xFF523A78), onPrimaryContainer = Color(0xFFF3E8FF),
    secondary = Color(0xFFC6BCF9), onSecondary = Color(0xFF292042),
    secondaryContainer = Color(0xFF473B66), onSecondaryContainer = Color(0xFFF4EBFF),
    background = Color(0xFF201D35), onBackground = Color(0xFFFFFAFF),
    surface = Color(0xFF201D35), onSurface = Color(0xFFFFFAFF),
    surfaceVariant = Color(0xFF34304E), onSurfaceVariant = Color(0xFFD1C9E4),
    surfaceContainerLowest = Color(0xFF151227), surfaceContainerLow = Color(0xFF292640),
    surfaceContainer = Color(0xFF34304E), surfaceContainerHigh = Color(0xFF40395B),
    surfaceContainerHighest = Color(0xFF4A4367),
    outline = Color(0xFFA69DBF), outlineVariant = Color(0xFF514A69)
)

private val baseTypography = Typography()
private val MomentoTypography = baseTypography.copy(
    headlineLarge = baseTypography.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    headlineMedium = baseTypography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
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
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
