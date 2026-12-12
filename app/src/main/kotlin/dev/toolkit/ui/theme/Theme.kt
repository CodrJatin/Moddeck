package dev.toolkit.ui.theme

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

/*
 * Toolkit's own colours rather than the wallpaper's: graphite neutrals, one muted green
 * accent for what's on and what to press, and red only for what needs fixing.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF1F6B57),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7EDE5),
    onPrimaryContainer = Color(0xFF0A3B2F),
    secondary = Color(0xFF55605B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E9E6),
    onSecondaryContainer = Color(0xFF1E2421),
    tertiary = Color(0xFF8A5A1F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7E6CF),
    onTertiaryContainer = Color(0xFF3A2405),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBEAE8),
    onErrorContainer = Color(0xFF5C120D),
    background = Color(0xFFF6F6F4),
    onBackground = Color(0xFF1B1C1B),
    surface = Color(0xFFF6F6F4),
    onSurface = Color(0xFF1B1C1B),
    surfaceVariant = Color(0xFFE7E8E5),
    onSurfaceVariant = Color(0xFF5D615E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEFF0EE),
    surfaceContainerHighest = Color(0xFFE8E9E6),
    outline = Color(0xFFC9CBC7),
    outlineVariant = Color(0xFFE3E4E1),
    inverseSurface = Color(0xFF2E302E),
    inverseOnSurface = Color(0xFFF0F1EE),
    inversePrimary = Color(0xFF86CDB6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF86CDB6),
    onPrimary = Color(0xFF00382C),
    primaryContainer = Color(0xFF1E4A3F),
    onPrimaryContainer = Color(0xFFC4EBDD),
    secondary = Color(0xFFB9C2BD),
    onSecondary = Color(0xFF242B28),
    secondaryContainer = Color(0xFF2C312E),
    onSecondaryContainer = Color(0xFFD9E0DC),
    tertiary = Color(0xFFE6BF8A),
    onTertiary = Color(0xFF3F2A0B),
    tertiaryContainer = Color(0xFF4A3618),
    onTertiaryContainer = Color(0xFFF7E1C2),
    error = Color(0xFFF2B8B2),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF3D1F1C),
    onErrorContainer = Color(0xFFF9DAD6),
    background = Color(0xFF121413),
    onBackground = Color(0xFFE3E4E1),
    surface = Color(0xFF121413),
    onSurface = Color(0xFFE3E4E1),
    surfaceVariant = Color(0xFF2A2D2B),
    onSurfaceVariant = Color(0xFFA4A9A5),
    surfaceContainerLowest = Color(0xFF0E0F0E),
    surfaceContainerLow = Color(0xFF181A19),
    surfaceContainer = Color(0xFF1B1D1C),
    surfaceContainerHigh = Color(0xFF232624),
    surfaceContainerHighest = Color(0xFF2B2E2C),
    outline = Color(0xFF3F4441),
    outlineVariant = Color(0xFF2A2E2C),
    inverseSurface = Color(0xFFE3E4E1),
    inverseOnSurface = Color(0xFF2E302E),
    inversePrimary = Color(0xFF1F6B57),
)

private val Base = Typography()

private val Type = Typography(
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.Medium),
    labelMedium = Base.labelMedium.copy(fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
    bodyLarge = Base.bodyLarge,
    bodyMedium = Base.bodyMedium,
    bodySmall = Base.bodySmall,
)

private val Shape = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun ToolkitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        shapes = Shape,
        content = content,
    )
}
