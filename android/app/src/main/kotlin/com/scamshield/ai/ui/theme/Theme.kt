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
/** Headings and buttons, the same as on the website. */
val Figtree = FontFamily(Font(R.font.figtree_semibold, FontWeight.Medium), Font(R.font.figtree_bold, FontWeight.Bold), Font(R.font.figtree_extrabold, FontWeight.ExtraBold))
val AtkinsonMono = FontFamily(Font(R.font.atkinson_mono, FontWeight.Medium))

/** Low risk is blue on purpose. Green would read as "safe", which the app can never promise. */
@Immutable
data class ShieldColors(
    val isDark: Boolean, val ink: Color, val panel: Color, val raised: Color, val line: Color, val text: Color, val soft: Color, val electric: Color, val onElectric: Color, val cyan: Color,
    val low: Color, val caution: Color, val high: Color, val critical: Color, val confirmed: Color, val heroTop: Color, val heroBottom: Color,
    /** The see-through panels: a lighter corner, a darker one, and a lit edge. glow is the light behind the top of every screen. */
    val glassTop: Color, val glassBottom: Color, val edge: Color, val glow: Color, val danger: Color = Color(0xFFC5283D),
) {
    fun level(l: String) = when (l) { "critical" -> critical; "high" -> high; "caution" -> caution; else -> low }
}

private val Dark = ShieldColors(true, Color(0xFF030A24), Color(0xFF0A1A4A), Color(0xFF13286A), Color(0xFF22418F), Color(0xFFF4F7FF), Color(0xFFAFBEEA), Color(0xFF0B5FFF), Color.White, Color(0xFF69BDFF),
    Color(0xFF7CC6FF), Color(0xFFFFCB5C), Color(0xFFFFA56B), Color(0xFFFF8290), Color(0xFFFF8290), Color(0xFF0D2F9C), Color(0xFF061339),
    Color(0xFF10277A), Color(0xFF081645), Color(0x4D6CA8FF), Color(0x6B1858FF))
private val Light = ShieldColors(false, Color(0xFFF3F7FF), Color(0xFFFFFFFF), Color(0xFFDCE7FF), Color(0xFFC3D2F5), Color(0xFF07153F), Color(0xFF44547F), Color(0xFF0B5FFF), Color.White, Color(0xFF0A50D8),
    Color(0xFF0A5AA8), Color(0xFF7D4F00), Color(0xFFAD400A), Color(0xFFB01E30), Color(0xFFB01E30), Color(0xFF0D2F9C), Color(0xFF061339),
    Color(0xFFFFFFFF), Color(0xFFF4F8FF), Color(0xFFC9D8F8), Color(0x333C82FF))

val LocalShield = staticCompositionLocalOf { Dark }
val shield: ShieldColors @Composable get() = LocalShield.current

private fun t(size: Int, line: Int, w: FontWeight, spacing: Double = 0.0) = TextStyle(fontFamily = if (w == FontWeight.Normal) Atkinson else Figtree, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = spacing.sp)
private val Type = Typography(
    displayLarge = t(68, 68, FontWeight.ExtraBold, -2.0), displayMedium = t(36, 41, FontWeight.ExtraBold, -.6), headlineLarge = t(32, 37, FontWeight.ExtraBold, -.4), headlineMedium = t(26, 31, FontWeight.Bold, -.2),
    titleLarge = t(21, 27, FontWeight.Bold), titleMedium = t(18, 24, FontWeight.Bold), titleSmall = t(16, 22, FontWeight.Bold),
    bodyLarge = t(17, 26, FontWeight.Normal), bodyMedium = t(16, 23, FontWeight.Normal), bodySmall = t(14, 20, FontWeight.Normal),
    labelLarge = t(17, 22, FontWeight.Bold), labelMedium = t(15, 20, FontWeight.Medium), labelSmall = t(13, 18, FontWeight.Medium),
)
private val Corners = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(28.dp))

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
