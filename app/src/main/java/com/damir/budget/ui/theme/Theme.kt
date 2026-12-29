package com.damir.budget.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.damir.budget.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5A47),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3EADF),
    onPrimaryContainer = Color(0xFF0B2D21),
    inversePrimary = Color(0xFF8FD3B8),
    secondary = Color(0xFF56645C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE6DF),
    onSecondaryContainer = Color(0xFF17221C),
    tertiary = Color(0xFF8A5A1F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE0B5),
    onTertiaryContainer = Color(0xFF321D00),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF4F6F2),
    onBackground = Color(0xFF151D19),
    surface = Color(0xFFFBFCF9),
    onSurface = Color(0xFF151D19),
    surfaceVariant = Color(0xFFE2E8E2),
    onSurfaceVariant = Color(0xFF46524B),
    outline = Color(0xFF77857D),
    outlineVariant = Color(0xFFCDD7D0),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2B332E),
    inverseOnSurface = Color(0xFFEEF2ED),
    surfaceDim = Color(0xFFDCE2DC),
    surfaceBright = Color(0xFFFBFCF9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F8F4),
    surfaceContainer = Color(0xFFF0F3EF),
    surfaceContainerHigh = Color(0xFFE9EEE9),
    surfaceContainerHighest = Color(0xFFE3E9E3)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD3B8),
    onPrimary = Color(0xFF0A2F21),
    primaryContainer = Color(0xFF1D4A3A),
    onPrimaryContainer = Color(0xFFC4EDDB),
    inversePrimary = Color(0xFF1F5A47),
    secondary = Color(0xFFB9C9BF),
    onSecondary = Color(0xFF243029),
    secondaryContainer = Color(0xFF323E37),
    onSecondaryContainer = Color(0xFFDCE6DF),
    tertiary = Color(0xFFF2BE7E),
    onTertiary = Color(0xFF4A2A00),
    tertiaryContainer = Color(0xFF5E3F16),
    onTertiaryContainer = Color(0xFFFFDDB6),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF7A1915),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1411),
    onBackground = Color(0xFFE0E7E1),
    surface = Color(0xFF121814),
    onSurface = Color(0xFFE0E7E1),
    surfaceVariant = Color(0xFF28322C),
    onSurfaceVariant = Color(0xFFBAC7BF),
    outline = Color(0xFF849188),
    outlineVariant = Color(0xFF3A463F),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE0E7E1),
    inverseOnSurface = Color(0xFF28322C),
    surfaceDim = Color(0xFF0F1411),
    surfaceBright = Color(0xFF323B35),
    surfaceContainerLowest = Color(0xFF0A0F0C),
    surfaceContainerLow = Color(0xFF151B17),
    surfaceContainer = Color(0xFF1A201C),
    surfaceContainerHigh = Color(0xFF212823),
    surfaceContainerHighest = Color(0xFF29312C)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-1).sp, fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BudgetTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
