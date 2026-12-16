package app.daypath.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.daypath.R
import app.daypath.data.Area

/** The three colours an area uses: its own, a soft fill, and text on that fill. */
class Tone(val main: Color, val soft: Color, val onSoft: Color)

class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val surface3: Color, val paper: Color,
    val outline: Color, val outline2: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val onInk: Color,
    val read: Tone, val train: Tone, val jobs: Tone, val onArea: Color,
    val error: Color, val errorSoft: Color, val onErrorSoft: Color,
    val snack: Color, val onSnack: Color, val scrim: Color,
) {
    fun tone(area: Area): Tone = when (area) {
        Area.READ -> read
        Area.TRAIN -> train
        Area.JOBS -> jobs
        Area.MAIN -> Tone(ink, surface3, ink)
    }
}

val LightPalette = Palette(
    dark = false,
    bg = Color(0xFFF6F4EF), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFEFECE5), surface3 = Color(0xFFE5E1D8), paper = Color(0xFFFFFDF8),
    outline = Color(0xFFD6D1C6), outline2 = Color(0xFF8A857B),
    ink = Color(0xFF1A1916), ink2 = Color(0xFF4D4943), ink3 = Color(0xFF69645B), onInk = Color(0xFFF6F4EF),
    read = Tone(Color(0xFF1E6A5A), Color(0xFFD7EDE6), Color(0xFF0B3A30)),
    train = Tone(Color(0xFFB2421A), Color(0xFFFBE2D5), Color(0xFF5E1F07)),
    jobs = Tone(Color(0xFF2D58B3), Color(0xFFDCE6FA), Color(0xFF14306B)),
    onArea = Color(0xFFFFFFFF),
    error = Color(0xFFB3261E), errorSoft = Color(0xFFF9DEDC), onErrorSoft = Color(0xFF5C1410),
    snack = Color(0xFF2B2A26), onSnack = Color(0xFFF2EFE8), scrim = Color(0x701A1916),
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF121110), surface = Color(0xFF1B1A18), surface2 = Color(0xFF23221F), surface3 = Color(0xFF2D2B27), paper = Color(0xFF1F1E1B),
    outline = Color(0xFF3A3732), outline2 = Color(0xFF86817A),
    ink = Color(0xFFEDEAE3), ink2 = Color(0xFFBDB8AE), ink3 = Color(0xFFA39E94), onInk = Color(0xFF121110),
    read = Tone(Color(0xFF7ACFB9), Color(0xFF163B33), Color(0xFFBFEADC)),
    train = Tone(Color(0xFFFF9A70), Color(0xFF4A2213), Color(0xFFFFD9C8)),
    jobs = Tone(Color(0xFF9BB7F4), Color(0xFF1B2A4D), Color(0xFFD7E3FF)),
    onArea = Color(0xFF121110),
    error = Color(0xFFF2B8B5), errorSoft = Color(0xFF5A1A16), onErrorSoft = Color(0xFFFFDAD6),
    snack = Color(0xFFEDEAE3), onSnack = Color(0xFF1A1916), scrim = Color(0x99000000),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

val colors: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun family(resource: Int, vararg weights: Int) = FontFamily(
    weights.map { Font(resource, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) },
)

val Serif = family(R.font.newsreader, 400, 500)
val Sans = family(R.font.inter, 400, 500, 600)
val Mono = family(R.font.jetbrains_mono, 400, 500)

object Type {
    private fun serif(size: Int, line: Int, weight: Int = 500) =
        TextStyle(fontFamily = Serif, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = (-0.01).em)

    private fun sans(size: Int, line: Int, weight: Int = 400) =
        TextStyle(fontFamily = Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

    val display = serif(34, 40)
    val headline = serif(26, 32)
    val cardTitle = serif(30, 36)
    val cardBody = serif(19, 30, 400).copy(letterSpacing = 0.em)
    val listSerif = serif(20, 26)
    val titleL = sans(20, 26, 600)
    val title = sans(16, 22, 600)
    val bodyL = sans(16, 24)
    val body = sans(14, 20)
    val small = sans(13, 18)
    val label = sans(14, 20, 600)
    val eyebrow = sans(12, 16, 600).copy(letterSpacing = 0.06.em)
    val mono = TextStyle(fontFamily = Mono, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight(400))
}

@Composable
fun DaypathTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(primary = p.ink, onPrimary = p.onInk, background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.ink2, outline = p.outline2, outlineVariant = p.outline, error = p.error, surfaceContainerLow = p.surface, surfaceContainer = p.surface, surfaceContainerHigh = p.surface2)
    } else {
        lightColorScheme(primary = p.ink, onPrimary = p.onInk, background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.ink2, outline = p.outline2, outlineVariant = p.outline, error = p.error, surfaceContainerLow = p.surface, surfaceContainer = p.surface, surfaceContainerHigh = p.surface2)
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
