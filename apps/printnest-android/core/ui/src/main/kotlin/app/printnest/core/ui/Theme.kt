package app.printnest.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.printnest.core.data.ThemeColor
import app.printnest.core.data.ThemeMode

/** The four printing inks. They stay the same in every theme, because they stand for real ink. */
object Inks {
    val Cyan = Color(0xFF00AEEF)
    val Magenta = Color(0xFFEC008C)
    val Yellow = Color(0xFFFFD400)
    val Key = Color(0xFF14213D)
    val Green = Color(0xFF2EB67D)
    val Orange = Color(0xFFFF7A2F)
}

/** Colours with a job that Material has no slot for. */
@Immutable
data class Extras(
    val hero: Color, val onHero: Color, val heroSoft: Color, val success: Color, val onSuccess: Color,
    val tiles: List<Pair<Color, Color>>, val dark: Boolean,
)

val LocalExtras = staticCompositionLocalOf {
    Extras(Inks.Key, Color.White, Color(0xFF24365E), Color(0xFF1B7F4F), Color.White, listOf(Color.White to Color.Black), false)
}

val Display = FontFamily(
    Font(R.font.bricolage_semibold, FontWeight.SemiBold),
    Font(R.font.bricolage_bold, FontWeight.Bold),
    Font(R.font.bricolage_extrabold, FontWeight.ExtraBold),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold),
        displayMedium = t.displayMedium.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold),
        displaySmall = t.displaySmall.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold),
        headlineLarge = t.headlineLarge.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold),
        headlineMedium = t.headlineMedium.copy(fontFamily = Display, fontWeight = FontWeight.Bold),
        headlineSmall = t.headlineSmall.copy(fontFamily = Display, fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontFamily = Display, fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontFamily = Display, fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp),
)

/** [glow] and [glow2] are the bright versions of the first two colours for the dark look. */
private class Seeds(val primary: Color, val secondary: Color, val tertiary: Color, val key: Color, val glow: Color, val glow2: Color)

private fun seeds(color: ThemeColor): Seeds = when (color) {
    ThemeColor.INK, ThemeColor.WALLPAPER -> Seeds(Color(0xFF00719E), Color(0xFFB9006A), Color(0xFF806000), Inks.Key, Color(0xFF5CCBFA), Color(0xFFFF8CC6))
    ThemeColor.OCEAN -> Seeds(Color(0xFF00696E), Color(0xFF2A5BB5), Color(0xFFA8442A), Color(0xFF062C3A), Color(0xFF55DADF), Color(0xFF9FBDFF))
    ThemeColor.GARDEN -> Seeds(Color(0xFF2B6A2F), Color(0xFFA83B52), Color(0xFF7A5B00), Color(0xFF14301A), Color(0xFF8CDD87), Color(0xFFFFA5B4))
    ThemeColor.SUNSET -> Seeds(Color(0xFFB03A12), Color(0xFF7B3A86), Color(0xFF7D5700), Color(0xFF3A1530), Color(0xFFFFA684), Color(0xFFE9AAF2))
}

private fun light(s: Seeds): ColorScheme {
    val paper = lerp(Color.White, s.primary, 0.055f)
    fun tint(c: Color, amount: Float) = lerp(Color.White, c, amount)
    fun deep(c: Color) = lerp(c, Color.Black, 0.62f)
    return lightColorScheme(
        primary = s.primary, onPrimary = Color.White, primaryContainer = tint(s.primary, 0.22f), onPrimaryContainer = deep(s.primary),
        secondary = s.secondary, onSecondary = Color.White, secondaryContainer = tint(s.secondary, 0.17f), onSecondaryContainer = deep(s.secondary),
        tertiary = s.tertiary, onTertiary = Color.White, tertiaryContainer = lerp(Color.White, Inks.Yellow, 0.5f), onTertiaryContainer = Color(0xFF2B1F00),
        background = paper, onBackground = Color(0xFF121A24), surface = paper, onSurface = Color(0xFF121A24),
        surfaceVariant = lerp(Color.White, s.primary, 0.12f), onSurfaceVariant = Color(0xFF465362),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
        surfaceContainerHigh = lerp(Color.White, s.primary, 0.09f), surfaceContainerHighest = lerp(Color.White, s.primary, 0.13f),
        outline = Color(0xFF75828F), outlineVariant = lerp(Color.White, s.key, 0.17f), surfaceTint = s.primary,
        inverseSurface = s.key, inverseOnSurface = Color.White, inversePrimary = lerp(s.primary, Color.White, 0.55f),
    )
}

private fun dark(s: Seeds): ColorScheme {
    val night = lerp(Color(0xFF0B0F14), s.key, 0.22f)
    fun up(amount: Float) = lerp(night, Color.White, amount)
    fun deep(c: Color) = lerp(c, Color.Black, 0.38f)
    return darkColorScheme(
        primary = s.glow, onPrimary = lerp(s.primary, Color.Black, 0.7f), primaryContainer = deep(s.primary), onPrimaryContainer = lerp(s.primary, Color.White, 0.84f),
        secondary = s.glow2, onSecondary = lerp(s.secondary, Color.Black, 0.7f), secondaryContainer = deep(s.secondary), onSecondaryContainer = lerp(s.secondary, Color.White, 0.86f),
        tertiary = Color(0xFFFFDC5E), onTertiary = Color(0xFF2B1F00), tertiaryContainer = Color(0xFF5C4600), onTertiaryContainer = Color(0xFFFFE9A6),
        background = night, onBackground = Color(0xFFE5EBF1), surface = night, onSurface = Color(0xFFE5EBF1),
        surfaceVariant = up(0.12f), onSurfaceVariant = Color(0xFFB4C0CC),
        surfaceContainerLowest = lerp(night, Color.Black, 0.3f), surfaceContainerLow = up(0.05f), surfaceContainer = up(0.07f),
        surfaceContainerHigh = up(0.1f), surfaceContainerHighest = up(0.14f),
        outline = Color(0xFF8593A1), outlineVariant = up(0.2f), surfaceTint = s.glow,
        inverseSurface = Color(0xFFE5EBF1), inverseOnSurface = Color(0xFF121A24), inversePrimary = s.primary,
    )
}

private fun extras(s: Seeds, isDark: Boolean): Extras {
    val bases = listOf(Inks.Cyan, Inks.Magenta, Inks.Yellow, Inks.Green, Inks.Orange, Color(0xFF3F6BE0))
    val tiles = bases.map { c ->
        if (isDark) lerp(Color(0xFF10161D), c, 0.27f) to lerp(c, Color.White, 0.72f) else lerp(Color.White, c, 0.24f) to lerp(c, Color.Black, 0.72f)
    }
    return Extras(
        hero = if (isDark) lerp(s.key, Color.White, 0.06f) else s.key, onHero = Color.White, heroSoft = lerp(s.key, Color.White, 0.14f),
        success = if (isDark) Color(0xFF7FDDB0) else Color(0xFF1B7F4F), onSuccess = if (isDark) Color(0xFF00391F) else Color.White, tiles = tiles, dark = isDark,
    )
}

@Composable
fun PrintNestTheme(mode: ThemeMode = ThemeMode.SYSTEM, color: ThemeColor = ThemeColor.INK, content: @Composable () -> Unit) {
    val isDark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val seeds = seeds(color)
    val context = LocalContext.current
    val scheme = when {
        color == ThemeColor.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        isDark -> dark(seeds)
        else -> light(seeds)
    }
    CompositionLocalProvider(LocalExtras provides extras(seeds, isDark)) {
        MaterialTheme(colorScheme = scheme, shapes = AppShapes, typography = AppTypography, content = content)
    }
}
