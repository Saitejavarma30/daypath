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

/** What an area brings: its own colour, a soft fill with text for it, and the colours of
 *  its background glow and of the assistant's orb when it stands in that area. */
class Tone(
    val main: Color, val soft: Color, val onSoft: Color,
    val glow: Color = Color.Transparent, val orb: Color = soft, val dot: Color = main, val sun: Color = main,
    val blobs: List<Color> = emptyList(),
)

class Palette(
    val dark: Boolean,
    val bg: Color,
    /** Glass: the fill of every panel. [paper] is the stronger glass of sheets, menus and the reading card. */
    val surface: Color, val paper: Color,
    /** The quiet fill of chips, tracks and picture slots. */
    val surface2: Color, val surface3: Color,
    /** The light edge of a glass panel, and the hairline between rows. */
    val outline: Color, val hair: Color,
    val field: Color, val outline2: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val onInk: Color,
    val read: Tone, val train: Tone, val jobs: Tone, val chat: Tone, val onArea: Color,
    val error: Color, val errorSoft: Color, val onErrorSoft: Color,
    val snack: Color, val onSnack: Color, val scrim: Color,
    val orbHi: Color, val orbRim: Color, val failOrb: Color, val failDot: Color,
) {
    fun tone(area: Area): Tone = when (area) {
        Area.READ -> read
        Area.TRAIN -> train
        Area.JOBS -> jobs
        Area.MAIN -> chat
    }
}

private val emberLight = Color(0xFFAE451B)
private val emberDark = Color(0xFFFF9F70)

val LightPalette = Palette(
    dark = false,
    bg = Color(0xFFF2F0EB),
    surface = Color(0x94FFFFFF), paper = Color(0xCCFFFFFF),
    surface2 = Color(0x1A1A1A1E), surface3 = Color(0x1A1A1A1E),
    outline = Color(0xC7FFFFFF), hair = Color(0x121A1A1E),
    field = Color(0xB8FFFFFF), outline2 = Color(0xFF827F78),
    ink = Color(0xFF1A1A1E), ink2 = Color(0xFF45454C), ink3 = Color(0xFF5B5B62), onInk = Color(0xFFF7F6F2),
    read = Tone(Color(0xFF1A1A1E), Color(0xFFECE6DA), Color(0xFF2B2620), Color(0x59AA9678), Color(0xFFE4DED2), Color(0xFF2B2620), Color(0xFF1A1A1E), listOf(Color(0xFFE8DFCF), Color(0xFFEDE7DA), Color(0xFFE0DBD2))),
    train = Tone(emberLight, Color(0xFFFADFD0), Color(0xFF5C2208), Color(0x6BEE8A58), Color(0xFFF6C7AB), Color(0xFF8E3514), emberLight, listOf(Color(0xFFF6D0B8), Color(0xFFF1E1C6), Color(0xFFEFD3CF))),
    jobs = Tone(Color(0xFF1D5E8C), Color(0xFFDCEAF3), Color(0xFF0F3A57), Color(0x665AA0D2), Color(0xFFC3DCEC), Color(0xFF174C72), Color(0xFF1D5E8C), listOf(Color(0xFFCBE0EC), Color(0xFFDEE5E9), Color(0xFFD3E0E9))),
    chat = Tone(Color(0xFF625D55), Color(0xFFE6E4DF), Color(0xFF1A1A1E), Color(0x59968C80), Color(0xFFDCD8D1), Color(0xFF3A3A40), emberLight, listOf(Color(0xFFE2DDD4), Color(0xFFDAD9E0), Color(0xFFE6E1D6))),
    onArea = Color(0xFFFFFFFF),
    error = Color(0xFFB3261E), errorSoft = Color(0xFFF8DCD9), onErrorSoft = Color(0xFF5C1410),
    snack = Color(0xFF2B2A26), onSnack = Color(0xFFF2EFE8), scrim = Color(0x8CF2F0EB),
    orbHi = Color(0xF2FFFFFF), orbRim = Color(0x1A1A1A1E), failOrb = Color(0xFFD3D1CC), failDot = Color(0xFF6A6A70),
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF0E0F12),
    surface = Color(0x802C2D33), paper = Color(0xDB24252B),
    surface2 = Color(0x1FFFFFFF), surface3 = Color(0x1FFFFFFF),
    outline = Color(0x21FFFFFF), hair = Color(0x12FFFFFF),
    field = Color(0x0FFFFFFF), outline2 = Color(0xFF7E7C76),
    ink = Color(0xFFF1F0EC), ink2 = Color(0xFFC4C2BC), ink3 = Color(0xFFA6A49E), onInk = Color(0xFF121214),
    read = Tone(Color(0xFFF1F0EC), Color(0xFF2E2A24), Color(0xFFEDE6DA), Color(0x38DCC8AA), Color(0xFF5A5248), Color(0xFFF4EFE6), Color(0xFFF1F0EC), listOf(Color(0xFF2A2620), Color(0xFF26231F), Color(0xFF22201D))),
    train = Tone(emberDark, Color(0xFF3E2416), Color(0xFFFFD6C2), Color(0x61F08250), Color(0xFF97502E), Color(0xFFFFE6D8), emberDark, listOf(Color(0xFF40231A), Color(0xFF3A2A17), Color(0xFF3A1D22))),
    jobs = Tone(Color(0xFF86C1E8), Color(0xFF16303F), Color(0xFFD2EAF7), Color(0x5C5AA0D2), Color(0xFF2F6283), Color(0xFFE0F1FB), Color(0xFF86C1E8), listOf(Color(0xFF173244), Color(0xFF1E2B38), Color(0xFF152C3A))),
    chat = Tone(Color(0xFFB8B2A8), Color(0xFF2C2C31), Color(0xFFF1F0EC), Color(0x38C8C3B9), Color(0xFF55555C), Color(0xFFF4F3EF), emberDark, listOf(Color(0xFF26262C), Color(0xFF2B2724), Color(0xFF22252B))),
    onArea = Color(0xFF121214),
    error = Color(0xFFF2B8B5), errorSoft = Color(0xFF4A1C19), onErrorSoft = Color(0xFFFFDAD6),
    snack = Color(0xFFF1F0EC), onSnack = Color(0xFF1A1A1E), scrim = Color(0x8C08080A),
    orbHi = Color(0x61FFFFFF), orbRim = Color(0x1AFFFFFF), failOrb = Color(0xFF3E3E44), failDot = Color(0xFFB9B7B1),
)

/** Colours of the company marks in the model picker. They are ours, chosen to tell the three apart. */
object ProviderColors {
    val claude = Color(0xFFC8623F)
    val gemini = Color(0xFF3B6FD8)
    val onMark = Color(0xFFFFFFFF)
}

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

    /** The one headline of a screen. */
    val display = serif(26, 32)
    val headline = serif(22, 28)
    val cardTitle = serif(22, 28)
    val cardBody = serif(15, 23, 400).copy(letterSpacing = 0.em)
    val listSerif = serif(17, 23)
    val titleL = sans(17, 22, 600)
    val title = sans(15, 22, 600)
    val bodyL = sans(14, 20)
    val body = sans(13, 18)
    val small = sans(12, 16)
    val label = sans(14, 18, 600)
    val chip = sans(12, 16, 500)
    val tab = sans(11, 14, 500)
    val eyebrow = sans(12, 16, 600)
    val mono = TextStyle(fontFamily = Mono, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight(400))
    val monoSmall = TextStyle(fontFamily = Mono, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight(400))
}

@Composable
fun DaypathTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(primary = p.ink, onPrimary = p.onInk, background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.ink2, outline = p.outline2, outlineVariant = p.outline, error = p.error, surfaceContainerLow = p.paper, surfaceContainer = p.paper, surfaceContainerHigh = p.paper)
    } else {
        lightColorScheme(primary = p.ink, onPrimary = p.onInk, background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.ink2, outline = p.outline2, outlineVariant = p.outline, error = p.error, surfaceContainerLow = p.paper, surfaceContainer = p.paper, surfaceContainerHigh = p.paper)
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
