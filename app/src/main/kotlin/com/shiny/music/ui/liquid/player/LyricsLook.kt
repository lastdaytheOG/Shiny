package com.shiny.music.ui.liquid.player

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

enum class LyricsTextFont(val title: String, val family: FontFamily?) {
    Default("Default", null),
    Serif("Serif", FontFamily.Serif),
    Monospace("Monospace", FontFamily.Monospace),
    Script("Script", FontFamily.Cursive),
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
        fontSize = if (base.fontSize != TextUnit.Unspecified) base.fontSize * size.scale else base.fontSize,
        color = inkColor(),
    )
}

@Composable
internal fun rememberLyricsLook(artworkUrl: String?): LyricsLook {
    val size = rememberEnumPreference(LiquidPrefs.LyricsTextSize, LyricsTextSize.Medium).value
    val font = rememberEnumPreference(LiquidPrefs.LyricsTextFont, LyricsTextFont.Default).value
    val ink = rememberEnumPreference(LiquidPrefs.LyricsTextInk, LyricsTextInk.White).value
    val tones = rememberArtworkTones(artworkUrl, ArtworkTones(deep = Color.DarkGray, vivid = Color.White))
    return LyricsLook(size, font, ink, tones.accent)
}
