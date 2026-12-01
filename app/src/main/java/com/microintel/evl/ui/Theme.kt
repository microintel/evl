package com.microintel.evl.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colour tokens, copied from the web app's CSS variables (light = "White" theme, dark = "Black" theme). */
class EvlColors(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val text: Color, val muted: Color, val line: Color,
    val accent: Color, val accentInk: Color, val accentSoft: Color,
    val good: Color, val goodSoft: Color, val warn: Color, val warnSoft: Color, val bad: Color, val badSoft: Color
)

val LightColors = EvlColors(
    false, Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFF0F1F4), Color(0xFF111318), Color(0xFF667085), Color(0xFFE3E6EC),
    Color(0xFF3B5BFD), Color(0xFFFFFFFF), Color(0xFFE8ECFF),
    Color(0xFF168A4F), Color(0xFFDCF4E6), Color(0xFFC47A00), Color(0xFFFFF0CF), Color(0xFFD03B3B), Color(0xFFFDE3E3)
)

val DarkColors = EvlColors(
    true, Color(0xFF000000), Color(0xFF000000), Color(0xFF151515), Color(0xFFF5F5F5), Color(0xFF9A9A9A), Color(0xFF2A2A2A),
    Color(0xFF7B92FF), Color(0xFF0E1014), Color(0xFF141A3D),
    Color(0xFF4CC98A), Color(0xFF0C2316), Color(0xFFF0B244), Color(0xFF2A210A), Color(0xFFFF7B7B), Color(0xFF2C1212)
)

val LocalEvl = staticCompositionLocalOf { LightColors }

/** Shorthand used everywhere: `C.accent`, `C.text` … */
val C: EvlColors
    @Composable @ReadOnlyComposable get() = LocalEvl.current

fun mix(a: Color, b: Color, t: Float): Color = Color(
    a.red * t + b.red * (1 - t), a.green * t + b.green * (1 - t), a.blue * t + b.blue * (1 - t), 1f
)

@Composable
fun EvlTheme(theme: String, content: @Composable () -> Unit) {
    val dark = if (theme == "dark") true else if (theme == "light") false else isSystemInDarkTheme()
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme(primary = c.accent, background = c.bg, surface = c.surface, onSurface = c.text, onBackground = c.text)
    else lightColorScheme(primary = c.accent, background = c.bg, surface = c.surface, onSurface = c.text, onBackground = c.text)
    CompositionLocalProvider(LocalEvl provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
