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
    primary = Color(0xFFB16B42), onPrimary = Color(0xFF120A02),
    primaryContainer = Color(0xFFF4DCCB), onPrimaryContainer = Color(0xFF361B0F),
    secondary = Color(0xFF695344), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1E1D2), onSecondaryContainer = Color(0xFF39291E),
    background = Color(0xFFF7F0E7), onBackground = Color(0xFF30251D),
    surface = Color(0xFFFFFBF6), onSurface = Color(0xFF30251D),
    surfaceVariant = Color(0xFFF2E5D9), onSurfaceVariant = Color(0xFF59493D),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFBF3EA),
    surfaceContainer = Color(0xFFF5EADF), surfaceContainerHigh = Color(0xFFEFDFD0),
    surfaceContainerHighest = Color(0xFFEAD8C7),
    outline = Color(0xFF826E60), outlineVariant = Color(0xFFDDCABA)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC87C4C), onPrimary = Color(0xFF180C03),
    primaryContainer = Color(0xFF633C26), onPrimaryContainer = Color(0xFFFFE8D6),
    secondary = Color(0xFFE0BEA6), onSecondary = Color(0xFF39271C),
    secondaryContainer = Color(0xFF594336), onSecondaryContainer = Color(0xFFFFECE0),
    background = Color(0xFF27211B), onBackground = Color(0xFFFFF4EA),
    surface = Color(0xFF27211B), onSurface = Color(0xFFFFF4EA),
    surfaceVariant = Color(0xFF42362C), onSurfaceVariant = Color(0xFFE1CEBD),
    surfaceContainerLowest = Color(0xFF1C1713), surfaceContainerLow = Color(0xFF302922),
    surfaceContainer = Color(0xFF392F27), surfaceContainerHigh = Color(0xFF493A30),
    surfaceContainerHighest = Color(0xFF514237),
    outline = Color(0xFFBBA898), outlineVariant = Color(0xFF685547)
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
