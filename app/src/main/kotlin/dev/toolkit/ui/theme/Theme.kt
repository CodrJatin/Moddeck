package dev.toolkit.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.edit

/*
 * Moddeck's "Signal" theme. The rules live in DESIGN.md at the repo root: greyscale by
 * default, cobalt only for where you are and what you chose, each tool's hue only on its icon.
 */

/** Every colour a screen may use. Read them with `Moddeck.colors`. */
@Immutable
data class ModdeckColors(
    val dark: Boolean,
    val ground: Color,
    val surface: Color,
    val raised: Color,
    val line: Color,
    val divider: Color,
    val control: Color,
    val text: Color,
    val textBody: Color,
    val textMuted: Color,
    val textOff: Color,
    val accent: Color,
    val accentText: Color,
    val accentTint: Color,
    val warning: Color,
    val success: Color,
    val error: Color,
    val errorText: Color,
    val bar: Color,
)

private val DarkColors = ModdeckColors(
    dark = true,
    ground = Color(0xFF0B0D10),
    surface = Color(0xFF12151A),
    raised = Color(0xFF1A1E24),
    line = Color(0xFF1F242B),
    divider = Color(0xFF1C2026),
    control = Color(0xFF2A3038),
    text = Color(0xFFECEEF1),
    textBody = Color(0xFFB9C0C8),
    textMuted = Color(0xFF8A939E),
    textOff = Color(0xFF6F7883),
    accent = Color(0xFF3D6BF2),
    accentText = Color(0xFF8AA6FF),
    accentTint = Color(0xFF3D6BF2).copy(alpha = 0.16f),
    warning = Color(0xFFF2B84B),
    success = Color(0xFF5CD68A),
    error = Color(0xFFFF6B6B),
    errorText = Color(0xFFFF8A8A),
    bar = Color(0xFF0E1014),
)

private val LightColors = ModdeckColors(
    dark = false,
    ground = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFEEF0F3),
    line = Color(0xFFE1E4E8),
    divider = Color(0xFFECEEF1),
    control = Color(0xFFD5D9DF),
    text = Color(0xFF15181C),
    textBody = Color(0xFF3E444C),
    textMuted = Color(0xFF5D6570),
    textOff = Color(0xFF8A9099),
    accent = Color(0xFF2F5BDB),
    accentText = Color(0xFF2F5BDB),
    accentTint = Color(0xFF2F5BDB).copy(alpha = 0.12f),
    warning = Color(0xFFB7791F),
    success = Color(0xFF1E8A4C),
    error = Color(0xFFD23B3B),
    errorText = Color(0xFFD23B3B),
    bar = Color(0xFFFFFFFF),
)

/** A tool's identity colour. Shown only on its icon glyph while it's on, and on its page's hero. */
enum class ToolHue(private val darkArgb: Long, private val lightArgb: Long) {
    Lime(0xFFA8D86A, 0xFF4F7A1C),
    Cyan(0xFF4CC9E6, 0xFF14809A),
    Violet(0xFFA68CFF, 0xFF6A4FD6),
    Pink(0xFFFF7EB8, 0xFFC23A7A),
    Coral(0xFFFF9966, 0xFFC0582A),
    Teal(0xFF4FD1B0, 0xFF1C8C70),
    Sand(0xFFD9B88C, 0xFF8C6A3C),
    Orchid(0xFFD58CFF, 0xFF9A3FC9);

    fun color(dark: Boolean) = Color(if (dark) darkArgb else lightArgb)
}

/** The user's choices on the Settings tab. */
object AppSettings {
    enum class ThemeMode(val label: String) { System("System"), Dark("Dark"), Light("Light") }
    enum class Motion(val label: String) { Full("Full"), Calm("Calm"), Off("Off") }

    private fun prefs(context: Context) = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    // Held in state so changing one recomposes the whole app straight away.
    private var themeState by mutableStateOf<ThemeMode?>(null)
    private var motionState by mutableStateOf<Motion?>(null)
    private var hapticsState by mutableStateOf<Boolean?>(null)

    fun theme(context: Context): ThemeMode = themeState
        ?: ThemeMode.entries.getOrElse(prefs(context).getInt("theme", 0)) { ThemeMode.System }.also { themeState = it }

    fun setTheme(context: Context, mode: ThemeMode) {
        prefs(context).edit { putInt("theme", mode.ordinal) }
        themeState = mode
    }

    fun motion(context: Context): Motion = motionState
        ?: Motion.entries.getOrElse(prefs(context).getInt("motion", 0)) { Motion.Full }.also { motionState = it }

    fun setMotion(context: Context, motion: Motion) {
        prefs(context).edit { putInt("motion", motion.ordinal) }
        motionState = motion
    }

    fun haptics(context: Context): Boolean = hapticsState
        ?: prefs(context).getBoolean("haptics", true).also { hapticsState = it }

    fun setHaptics(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean("haptics", on) }
        hapticsState = on
    }

    /** The Motion setting, lowered to Off when Android's "Remove animations" is on. */
    fun effectiveMotion(context: Context): Motion {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        return if (scale == 0f) Motion.Off else motion(context)
    }
}

/*
 * Type. DESIGN.md calls for Geist and Geist Mono; until their font files are bundled in
 * res/font, these fall back to the system sans and mono. Swap them in here only.
 */
val BodyFont: FontFamily = FontFamily.Default
val MonoFont: FontFamily = FontFamily.Monospace

@Immutable
data class ModdeckType(
    val display: TextStyle,
    val title: TextStyle,
    val heading: TextStyle,
    val body: TextStyle,
    val caption: TextStyle,
    val label: TextStyle,
    val mono: TextStyle,
    val button: TextStyle,
)

private val Type = ModdeckType(
    display = TextStyle(fontFamily = BodyFont, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.03).em),
    title = TextStyle(fontFamily = BodyFont, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.03).em),
    heading = TextStyle(fontFamily = BodyFont, fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em),
    body = TextStyle(fontFamily = BodyFont, fontSize = 14.5.sp, lineHeight = 22.sp),
    caption = TextStyle(fontFamily = BodyFont, fontSize = 12.5.sp, lineHeight = 18.sp),
    label = TextStyle(fontFamily = BodyFont, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.09.em),
    mono = TextStyle(fontFamily = MonoFont, fontSize = 12.5.sp, lineHeight = 18.sp),
    button = TextStyle(fontFamily = BodyFont, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
)

private val LocalColors = staticCompositionLocalOf { DarkColors }
private val LocalMotion = staticCompositionLocalOf { AppSettings.Motion.Full }
private val LocalHaptics = staticCompositionLocalOf { true }

/** The theme's tokens, for composables. */
object Moddeck {
    val colors: ModdeckColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: ModdeckType get() = Type
    val motion: AppSettings.Motion @Composable @ReadOnlyComposable get() = LocalMotion.current
    val haptics: Boolean @Composable @ReadOnlyComposable get() = LocalHaptics.current
}

private fun materialScheme(c: ModdeckColors) = (if (c.dark) darkColorScheme() else lightColorScheme()).copy(
    // Material components that are left in use (fields, menus, radios, progress) pick up
    // the accent; switches and primary buttons use Moddeck's own monochrome versions.
    primary = c.accent,
    onPrimary = Color.White,
    primaryContainer = c.accentTint,
    onPrimaryContainer = c.accentText,
    secondary = c.textMuted,
    onSecondary = c.ground,
    secondaryContainer = c.raised,
    onSecondaryContainer = c.text,
    error = c.error,
    onError = Color.White,
    errorContainer = c.error.copy(alpha = 0.14f),
    onErrorContainer = c.errorText,
    background = c.ground,
    onBackground = c.text,
    surface = c.ground,
    onSurface = c.text,
    surfaceVariant = c.raised,
    onSurfaceVariant = c.textMuted,
    surfaceContainerLowest = c.ground,
    surfaceContainerLow = c.surface,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.raised,
    surfaceContainerHighest = c.raised,
    outline = c.control,
    outlineVariant = c.line,
    inverseSurface = c.text,
    inverseOnSurface = c.ground,
)

private fun materialType(): Typography {
    val base = Typography()
    fun TextStyle.f() = copy(fontFamily = BodyFont)
    return Typography(
        headlineMedium = Type.title,
        headlineSmall = base.headlineSmall.f().copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.f().copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        titleMedium = Type.heading,
        titleSmall = base.titleSmall.f().copy(fontWeight = FontWeight.SemiBold),
        labelLarge = Type.button,
        labelMedium = base.labelMedium.f().copy(fontWeight = FontWeight.Medium),
        labelSmall = Type.label,
        bodyLarge = Type.body,
        bodyMedium = Type.body.copy(fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = Type.caption,
    )
}

private val Shape = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(13.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ModdeckTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = when (AppSettings.theme(context)) {
        AppSettings.ThemeMode.System -> isSystemInDarkTheme()
        AppSettings.ThemeMode.Dark -> true
        AppSettings.ThemeMode.Light -> false
    }
    val colors = if (dark) DarkColors else LightColors
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalMotion provides AppSettings.effectiveMotion(context),
        LocalHaptics provides AppSettings.haptics(context),
    ) {
        MaterialTheme(
            colorScheme = materialScheme(colors),
            typography = materialType(),
            shapes = Shape,
            content = content,
        )
    }
}
