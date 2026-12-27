package com.arafeh.crew.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.arafeh.crew.R

/** Every colour of the app, by what it is for. The values are Crew's own on the PC: Glance (dark) and Paper (light). */
data class Palette(
    val dark: Boolean, val strip: Color, val page: Color, val card: Color, val card2: Color, val line: Color,
    val text: Color, val quiet: Color, val faint: Color,
    val accent: Color, val accentText: Color, val onAccent: Color,
    val ok: Color, val warn: Color, val bad: Color, val info: Color, val review: Color, val softness: Float,
    val scrim: Color = Color.Black.copy(alpha = .55f),
    val faces: List<Color> = listOf(Color(0xFF5B7FA6), Color(0xFF8A6BB0), Color(0xFF3F8A72), Color(0xFFA8704A), Color(0xFF7C7C46)), val onFace: Color = Color.White,
) {
    /** The quiet fill behind a coloured word. */
    fun soft(c: Color) = c.copy(alpha = softness)
}

val Dark = Palette(true, Color(0xFF141414), Color(0xFF1A1A1A), Color(0xFF222222), Color(0xFF2B2B2B), Color(0xFF343434), Color(0xFFEDEDED), Color(0xFFA3A3A3), Color(0xFF8E8E8E),
    Color(0xFFC2410C), Color(0xFFFF9A66), Color.White, Color(0xFF4CC986), Color(0xFFE8B931), Color(0xFFF58989), Color(0xFF7BB3FF), Color(0xFFB9A2FB), .18f)
val Light = Palette(false, Color(0xFFE9EBEF), Color(0xFFF5F6F8), Color(0xFFFFFFFF), Color(0xFFEDF0F4), Color(0xFFDDE1E7), Color(0xFF1B2230), Color(0xFF4C5566), Color(0xFF667080),
    Color(0xFFC2410C), Color(0xFFB53C0B), Color.White, Color(0xFF197143), Color(0xFF8A5406), Color(0xFFB23030), Color(0xFF2157CF), Color(0xFF7537DF), .11f)

private val LocalPalette = staticCompositionLocalOf { Dark }
val look: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current

val Inter = FontFamily(Font(R.font.inter_regular), Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold))
val Mono = FontFamily.Monospace

@Composable fun isDark(theme: String) = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }

@Composable fun CrewTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(primary = p.accentText, onPrimary = p.page, surface = p.card, onSurface = p.text, background = p.page, onBackground = p.text)
        else lightColorScheme(primary = p.accentText, onPrimary = p.page, surface = p.card, onSurface = p.text, background = p.page, onBackground = p.text)
    MaterialTheme(scheme) { CompositionLocalProvider(LocalPalette provides p, LocalTextSelectionColors provides TextSelectionColors(p.accentText, p.accentText.copy(alpha = .35f)), content = content) }
}
