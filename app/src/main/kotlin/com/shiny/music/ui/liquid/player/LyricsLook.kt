package com.shiny.music.ui.liquid.player

import java.io.File
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.rememberArtworkTones
import com.shiny.music.utils.rememberEnumPreference

enum class LyricsTextSize(val title: String, val scale: Float) {
    Small("Small", 0.85f),
    Medium("Medium", 1f),
    Large("Large", 1.2f),
}

@OptIn(ExperimentalTextApi::class)
private fun systemFont(vararg names: String): FontFamily? {
    val file = names.map { File("/system/fonts", it) }.firstOrNull { it.canRead() } ?: return null
    return FontFamily(Font(file, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))))
}

enum class LyricsTextFont(val title: String, val family: FontFamily?, val scale: Float = 1f) {
    Default("Default", null),
    Serif("Serif", systemFont("NotoSerif-Bold.ttf", "NotoSerif-Regular.ttf") ?: FontFamily.Serif),
    Monospace("Monospace", systemFont("DroidSansMono.ttf") ?: FontFamily.Monospace),
    Script("Script", systemFont("DancingScript-Regular.ttf") ?: FontFamily.Cursive, 1.16f),
}

enum class LyricsTextInk(val title: String, val color: Color) {
    White("White", Color.White),
    Warm("Warm", Color(0xFFFFE8C2)),
    Mint("Mint", Color(0xFFCDF5E0)),
    Rose("Rose", Color(0xFFFFD0DC)),
    Artwork("Artwork", Color.Unspecified),
}

@Immutable
data class LyricsLook(
    val size: LyricsTextSize,
    val font: LyricsTextFont,
    val ink: LyricsTextInk,
    val artwork: Color = Color.White,
) {
    fun inkColor(): Color = when (ink) {
        LyricsTextInk.Artwork -> lerp(artwork, Color.White, 0.45f)
        else -> ink.color
    }

    fun apply(base: TextStyle): TextStyle = base.copy(
        fontFamily = font.family ?: base.fontFamily,
        fontSize = if (base.fontSize != TextUnit.Unspecified) base.fontSize * size.scale * font.scale else base.fontSize,
        letterSpacing = if (font.family == null) base.letterSpacing else TextUnit.Unspecified,
        color = inkColor(),
    )
}

@Composable
internal fun rememberLyricsLook(artworkUrl: String?): LyricsLook {
    val size = rememberEnumPreference(LiquidPrefs.LyricsTextSize, LyricsTextSize.Medium).value
    val font = rememberEnumPreference(LiquidPrefs.LyricsTextFont, LyricsTextFont.Default).value
    val ink = rememberEnumPreference(LiquidPrefs.LyricsTextInk, LyricsTextInk.White).value
    val tones = rememberArtworkTones(artworkUrl, ArtworkTones(deep = Color.DarkGray, vivid = Color.White))
    val accent = if (com.shiny.music.ui.liquid.Liquid.colors.themed) com.shiny.music.ui.liquid.rememberArtworkPalette(tones).action else tones.accent
    return LyricsLook(size, font, ink, accent)
}
