package com.shiny.music.ui.liquid

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.customize.*
import org.junit.Assert.*
import org.junit.Test

class ArtworkPaletteTest {
    private val palettes = buildList {
        AppTheme.entries.mapNotNullTo(this) { it.look()?.colors(ShinyRoseDark) }
        for (ground in ThemeGround.entries) for (scene in ThemeBackdrop.entries) {
            add(AppTheme.Custom.look(CustomTheme(ground = ground, backdrop = scene))!!.colors(ShinyRoseDark))
        }
    }
    private val covers = buildList {
        add(ArtworkTones(Color.Black, Color.White, isMonochrome = true))
        add(ArtworkTones(Color.White, Color.White))
        for (hue in 0 until 360 step 15) {
            add(ArtworkTones(Color.hsv(hue.toFloat(), .96f, .4f), Color.hsv(hue.toFloat(), 1f, 1f),
                Color.hsv((hue + 180f) % 360f, 1f, 1f)))
        }
    }

    @Test fun artworkTextAndActionsRemainReadable() {
        for (colors in palettes) for (cover in covers) {
            val art = colors.artworkPalette(cover)
            fun contrast(ink: Color, surface: Color) =
                AppearanceColor.contrast(ink.compositeOver(surface).toArgb(), surface.toArgb())
            for (surface in listOf(art.tones.deep, art.fill.compositeOver(art.tones.deep))) {
                assertTrue("metadata on $surface", contrast(art.metadata, surface) >= 4.5)
                assertTrue("title on $surface", contrast(art.title, surface) >= 7.0)
            }
            assertTrue(contrast(Color.Black, art.action) >= 4.5)
        }
    }

    @Test fun restrainedThemesKeepTheirIdentity() {
        val minimal = AppTheme.Minimal.look()!!.colors(ShinyRoseDark)
        val oled = AppTheme.Amoled.look()!!.colors(ShinyRoseDark)
        for (cover in covers) {
            assertEquals(Color.Black, oled.artworkPalette(cover).tones.deep)
            val key = minimal.artworkPalette(cover).tones.vivid
            assertTrue(maxOf(key.red, key.green, key.blue) - minOf(key.red, key.green, key.blue) < .14f)
        }
    }

    @Test fun saturatedCoversRemainDistinctAndMonochromeIgnoresStrayAccents() {
        for (colors in palettes) {
            val raw = ArtworkTones(Color.Black, Color.Red, Color.Blue)
            assertNotEquals(colors.artworkPalette(raw).action, colors.artworkPalette(raw.copy(vivid = Color.Green)).action)
            val mono = colors.artworkPalette(raw.copy(isMonochrome = true))
            assertEquals(mono.tones.vivid, mono.tones.accent)
        }
    }

    @Test fun edgeSamplerDiscountsBordersAndSkipsTransparentPixels() {
        val colour = 0xffcc4210.toInt()
        val withBorder = edgeColour(intArrayOf(0, colour, colour, Color.Black.toArgb(), Color.White.toArgb()), Color.Blue)
        assertTrue(withBorder.red > withBorder.green * 2f)
        assertTrue(withBorder.green > withBorder.blue)
        assertEquals(Color.Blue, edgeColour(intArrayOf(0, 0x42ffffff), Color.Blue))
        assertEquals(Color(colour), edgeColour(intArrayOf(colour, colour), Color.Blue))
    }

    @Test fun brightColoursKeepTheirRatios() {
        val result = Color(1f, .6f, .3f).limitPeak(.22f)
        assertEquals(.22f, result.red, .004f)
        assertEquals(.6f, result.green / result.red, .02f)
        assertEquals(.3f, result.blue / result.red, .02f)
        assertEquals(Color.Black, Color.Black.limitPeak(.22f))
    }

    @Test fun artworkEdgeRemainsReadableAcrossLightAndDarkCovers() {
        for (colors in palettes) for (cover in covers) {
            for (edge in listOf(Color.Black, Color.White, Color.Yellow, Color.Cyan)) {
                val art = colors.artworkPalette(cover.copy(edge = edge))
                val surface = art.tones.edge
                val ink = art.metadata.compositeOver(surface)
                val ratio = AppearanceColor.contrast(ink.toArgb(), surface.toArgb())
                assertTrue("metadata contrast $ratio on $surface", ratio >= 4.5)
                assertTrue(AppearanceColor.contrast(art.title.toArgb(), surface.toArgb()) >= 7.0)
            }
        }
    }
}
