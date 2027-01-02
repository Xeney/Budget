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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.damir.budget.data.AccentColor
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

private data class AccentPalette(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSecondary: Color,
    val lightOnSecondary: Color,
    val lightSecondaryContainer: Color,
    val lightOnSecondaryContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkSecondary: Color,
    val darkOnSecondary: Color,
    val darkSecondaryContainer: Color,
    val darkOnSecondaryContainer: Color
) {
    val preview: Color get() = lightPrimary
}

private val GreenAccent = AccentPalette(
    lightPrimary = Color(0xFF1F5A47), lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFD3EADF), lightOnPrimaryContainer = Color(0xFF0B2D21),
    lightSecondary = Color(0xFF56645C), lightOnSecondary = Color(0xFFFFFFFF),
    lightSecondaryContainer = Color(0xFFDCE6DF), lightOnSecondaryContainer = Color(0xFF17221C),
    darkPrimary = Color(0xFF8FD3B8), darkOnPrimary = Color(0xFF0A2F21),
    darkPrimaryContainer = Color(0xFF1D4A3A), darkOnPrimaryContainer = Color(0xFFC4EDDB),
    darkSecondary = Color(0xFFB9C9BF), darkOnSecondary = Color(0xFF243029),
    darkSecondaryContainer = Color(0xFF323E37), darkOnSecondaryContainer = Color(0xFFDCE6DF)
)

private val BlueAccent = AccentPalette(
    lightPrimary = Color(0xFF1E5AA8), lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFD5E3FF), lightOnPrimaryContainer = Color(0xFF0A2F5E),
    lightSecondary = Color(0xFF55657A), lightOnSecondary = Color(0xFFFFFFFF),
    lightSecondaryContainer = Color(0xFFD8E3F2), lightOnSecondaryContainer = Color(0xFF162333),
    darkPrimary = Color(0xFFA9C7FF), darkOnPrimary = Color(0xFF0D3A6E),
    darkPrimaryContainer = Color(0xFF1D4A80), darkOnPrimaryContainer = Color(0xFFD5E3FF),
    darkSecondary = Color(0xFFB9C7DB), darkOnSecondary = Color(0xFF233244),
    darkSecondaryContainer = Color(0xFF344356), darkOnSecondaryContainer = Color(0xFFD8E3F2)
)

private val VioletAccent = AccentPalette(
    lightPrimary = Color(0xFF6146B5), lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFE8DDFF), lightOnPrimaryContainer = Color(0xFF250C5E),
    lightSecondary = Color(0xFF625B7A), lightOnSecondary = Color(0xFFFFFFFF),
    lightSecondaryContainer = Color(0xFFE7DFF5), lightOnSecondaryContainer = Color(0xFF1D1732),
    darkPrimary = Color(0xFFCFBCFF), darkOnPrimary = Color(0xFF351E7A),
    darkPrimaryContainer = Color(0xFF4A3490), darkOnPrimaryContainer = Color(0xFFE8DDFF),
    darkSecondary = Color(0xFFC9C0DB), darkOnSecondary = Color(0xFF322C48),
    darkSecondaryContainer = Color(0xFF48425E), darkOnSecondaryContainer = Color(0xFFE7DFF5)
)

private val OrangeAccent = AccentPalette(
    lightPrimary = Color(0xFF9A4A12), lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFFDCC4), lightOnPrimaryContainer = Color(0xFF341A00),
    lightSecondary = Color(0xFF75594A), lightOnSecondary = Color(0xFFFFFFFF),
    lightSecondaryContainer = Color(0xFFF6DED1), lightOnSecondaryContainer = Color(0xFF2B170C),
    darkPrimary = Color(0xFFFFB786), darkOnPrimary = Color(0xFF542800),
    darkPrimaryContainer = Color(0xFF753700), darkOnPrimaryContainer = Color(0xFFFFDCC4),
    darkSecondary = Color(0xFFE6BEA8), darkOnSecondary = Color(0xFF432B1E),
    darkSecondaryContainer = Color(0xFF5C4032), darkOnSecondaryContainer = Color(0xFFFFDCC4)
)

private val PinkAccent = AccentPalette(
    lightPrimary = Color(0xFF9C3F59), lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFFD9E2), lightOnPrimaryContainer = Color(0xFF3F0018),
    lightSecondary = Color(0xFF75565F), lightOnSecondary = Color(0xFFFFFFFF),
    lightSecondaryContainer = Color(0xFFFFD9E2), lightOnSecondaryContainer = Color(0xFF2C121A),
    darkPrimary = Color(0xFFFFB1C8), darkOnPrimary = Color(0xFF5E112B),
    darkPrimaryContainer = Color(0xFF7A2947), darkOnPrimaryContainer = Color(0xFFFFD9E2),
    darkSecondary = Color(0xFFE4BDC6), darkOnSecondary = Color(0xFF432733),
    darkSecondaryContainer = Color(0xFF5C3F4A), darkOnSecondaryContainer = Color(0xFFFFD9E2)
)

private fun accentPalette(color: AccentColor): AccentPalette = when (color) {
    AccentColor.GREEN -> GreenAccent
    AccentColor.BLUE -> BlueAccent
    AccentColor.VIOLET -> VioletAccent
    AccentColor.ORANGE -> OrangeAccent
    AccentColor.PINK -> PinkAccent
}

fun accentPreviewColor(color: AccentColor): Color = accentPalette(color).preview

@Composable
fun isDarkThemeColors(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Fixed semantic green for positive daily sums, independent of the chosen accent color. */
@Composable
fun plusAmountColor(): Color = if (isDarkThemeColors()) Color(0xFF7ED8A7) else Color(0xFF157A4B)

/** Fixed semantic red for negative daily sums, independent of the chosen accent color. */
@Composable
fun minusAmountColor(): Color = if (isDarkThemeColors()) Color(0xFFFFA39D) else Color(0xFFB3261E)

private val LightChartPalette = listOf(
    Color(0xFF1F6E4E), // green
    Color(0xFF2E5FA3), // blue
    Color(0xFFB05A1B), // orange
    Color(0xFF7A4B9E), // violet
    Color(0xFFB23A62), // pink
    Color(0xFF1F7C7C), // teal
    Color(0xFF8A7A14), // olive gold
    Color(0xFF9B3F3F), // brick
    Color(0xFF5B6B8C), // slate blue
    Color(0xFF7C5A3A), // brown
    Color(0xFF3F7A52), // forest
    Color(0xFF8C4C7A)  // plum
)

private val DarkChartPalette = listOf(
    Color(0xFF7BCFA8), // green
    Color(0xFF8AB8F5), // blue
    Color(0xFFF2B27A), // orange
    Color(0xFFC9A7EE), // violet
    Color(0xFFF39AB8), // pink
    Color(0xFF7BD0D0), // teal
    Color(0xFFE3CD7A), // olive gold
    Color(0xFFEE9A9A), // brick
    Color(0xFFA8B6D9), // slate blue
    Color(0xFFD6B18F), // brown
    Color(0xFF8CC9A2), // forest
    Color(0xFFDFA3CB)  // plum
)

/**
 * Stable, theme-aware color for a category in the donut chart. Derived from the category id so the
 * same category keeps its color in every period without storing extra data.
 */
@Composable
fun categoryChartColor(categoryId: Long?): Color {
    if (categoryId == null) return MaterialTheme.colorScheme.outline
    val palette = if (isDarkThemeColors()) DarkChartPalette else LightChartPalette
    val index = ((categoryId - 1L).coerceAtLeast(0L) % palette.size).toInt()
    return palette[index]
}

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
fun BudgetTheme(
    themeMode: ThemeMode,
    accentColor: AccentColor = AccentColor.GREEN,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = accentPalette(accentColor)
    val scheme = if (dark) {
        DarkColors.copy(
            primary = accent.darkPrimary,
            onPrimary = accent.darkOnPrimary,
            primaryContainer = accent.darkPrimaryContainer,
            onPrimaryContainer = accent.darkOnPrimaryContainer,
            inversePrimary = accent.lightPrimary,
            secondary = accent.darkSecondary,
            onSecondary = accent.darkOnSecondary,
            secondaryContainer = accent.darkSecondaryContainer,
            onSecondaryContainer = accent.darkOnSecondaryContainer
        )
    } else {
        LightColors.copy(
            primary = accent.lightPrimary,
            onPrimary = accent.lightOnPrimary,
            primaryContainer = accent.lightPrimaryContainer,
            onPrimaryContainer = accent.lightOnPrimaryContainer,
            inversePrimary = accent.darkPrimary,
            secondary = accent.lightSecondary,
            onSecondary = accent.lightOnSecondary,
            secondaryContainer = accent.lightSecondaryContainer,
            onSecondaryContainer = accent.lightOnSecondaryContainer
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
