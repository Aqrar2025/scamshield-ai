package com.scamshield.ai.ui.theme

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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scamshield.ai.R
import com.scamshield.ai.data.ThemeMode

/** Atkinson Hyperlegible keeps 0/O and l/1/I distinct: what a reader needs to spot a look-alike address. */
val Atkinson = FontFamily(Font(R.font.atkinson_regular, FontWeight.Normal), Font(R.font.atkinson_medium, FontWeight.Medium), Font(R.font.atkinson_bold, FontWeight.Bold), Font(R.font.atkinson_extrabold, FontWeight.ExtraBold))
val AtkinsonMono = FontFamily(Font(R.font.atkinson_mono, FontWeight.Medium))

/** Low risk is blue on purpose. Green would read as "safe", which the app can never promise. */
@Immutable
data class ShieldColors(
    val isDark: Boolean, val ink: Color, val panel: Color, val raised: Color, val line: Color, val text: Color, val soft: Color, val electric: Color, val onElectric: Color, val cyan: Color,
    val low: Color, val caution: Color, val high: Color, val critical: Color, val confirmed: Color, val heroTop: Color, val heroBottom: Color,
) {
    fun level(l: String) = when (l) { "critical" -> critical; "high" -> high; "caution" -> caution; else -> low }
}

private val Dark = ShieldColors(true, Color(0xFF071330), Color(0xFF0E2049), Color(0xFF19305F), Color(0xFF2B4478), Color(0xFFF5F8FF), Color(0xFFABBCE0), Color(0xFF2962F0), Color.White, Color(0xFF4FDCF5),
    Color(0xFF86B4FF), Color(0xFFFFC94D), Color(0xFFFF9A5C), Color(0xFFFF7381), Color(0xFFFF7381), Color(0xFF2962F0), Color(0xFF163A9E))
private val Light = ShieldColors(false, Color(0xFFF2F5FD), Color(0xFFFFFFFF), Color(0xFFE3EBFC), Color(0xFFC4D1EC), Color(0xFF0A1838), Color(0xFF475779), Color(0xFF1F55E0), Color.White, Color(0xFF006A84),
    Color(0xFF2A5BC4), Color(0xFF835300), Color(0xFFAD400A), Color(0xFFB01E30), Color(0xFFB01E30), Color(0xFF1F55E0), Color(0xFF173FAE))

val LocalShield = staticCompositionLocalOf { Dark }
val shield: ShieldColors @Composable get() = LocalShield.current

private fun t(size: Int, line: Int, w: FontWeight, spacing: Double = 0.0) = TextStyle(fontFamily = Atkinson, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = spacing.sp)
private val Type = Typography(
    displayLarge = t(64, 64, FontWeight.ExtraBold, -1.5), displayMedium = t(40, 44, FontWeight.ExtraBold, -.6), headlineLarge = t(32, 37, FontWeight.ExtraBold, -.4), headlineMedium = t(26, 31, FontWeight.Bold, -.2),
    titleLarge = t(21, 27, FontWeight.Bold), titleMedium = t(18, 24, FontWeight.Bold), titleSmall = t(16, 22, FontWeight.Bold),
    bodyLarge = t(17, 26, FontWeight.Normal), bodyMedium = t(16, 23, FontWeight.Normal), bodySmall = t(14, 20, FontWeight.Normal),
    labelLarge = t(17, 22, FontWeight.Bold), labelMedium = t(15, 20, FontWeight.Medium), labelSmall = t(13, 18, FontWeight.Medium),
)
private val Corners = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(30.dp))

@Composable
fun ScamShieldTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
    val c = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(primary = c.electric, onPrimary = c.onElectric, primaryContainer = c.raised, onPrimaryContainer = c.text, secondary = c.cyan, onSecondary = c.ink, secondaryContainer = c.raised, onSecondaryContainer = c.text,
        tertiary = c.cyan, background = c.ink, onBackground = c.text, surface = c.ink, onSurface = c.text, surfaceVariant = c.panel, onSurfaceVariant = c.soft, surfaceContainer = c.panel, surfaceContainerLow = c.panel, surfaceContainerHigh = c.raised,
        surfaceContainerHighest = c.raised, surfaceContainerLowest = c.ink, outline = c.line, outlineVariant = c.line, error = c.critical, onError = c.ink)
    CompositionLocalProvider(LocalShield provides c) { MaterialTheme(scheme, Corners, Type, content) }
}
