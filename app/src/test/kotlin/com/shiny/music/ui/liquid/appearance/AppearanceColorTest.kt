package com.shiny.music.ui.liquid.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AppearanceColorTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    private val samples = listOf(
        0xFFFFFF00.toInt(), // pure yellow — far too light
        0xFF00FF00.toInt(), // neon green
        0xFFFFFFFF.toInt(), // white
        0xFF000000.toInt(), // black
        0xFF101030.toInt(), // near-black navy
        0xFF3A0000.toInt(), // dried blood
        0xFFFF375F.toInt(), // Shiny Rose, already fine
        0xFF0A84FF.toInt(), // system blue
        0xFF7F7F7F.toInt(), // mid grey
        0xFFFFC0CB.toInt(), // pastel pink
    )

    @Test
    fun `sanitized accents land inside the readable band`() {
        for (argb in samples) {
            val out = AppearanceColor.sanitizeAccent(argb)
            val lum = AppearanceColor.luminance(out)
            assertTrue("${hex(argb)} -> ${hex(out)} lum=$lum", lum >= AppearanceColor.AccentMinLuminance - 1e-3)
            assertTrue("${hex(argb)} -> ${hex(out)} lum=$lum", lum <= AppearanceColor.AccentMaxLuminance + 1e-3)
            // Readable as text on black, and white glyphs readable on it.
            assertTrue(AppearanceColor.contrast(out, black) >= 3.0)
            // 3:1 exactly at the top of the band, so allow for rounding.
            assertTrue(AppearanceColor.contrast(out, white) >= 2.99)
            assertEquals(0xFF, (out ushr 24))
        }
    }

    @Test
    fun `an accent already in the band keeps its hue and lightness`() {
        val rose = 0xFFFF375F.toInt()
        val out = AppearanceColor.sanitizeAccent(rose)
        val (h0, _, l0) = AppearanceColor.toHsl(rose)
        val (h1, _, l1) = AppearanceColor.toHsl(out)
        assertTrue(abs(h0 - h1) < 2.0)
        assertTrue(abs(l0 - l1) < 0.02)
    }

    @Test
    fun `sanitizing keeps the hue of a colour it has to move`() {
        val yellow = 0xFFFFD60A.toInt()
        val (h0, _, _) = AppearanceColor.toHsl(yellow)
        val (h1, _, _) = AppearanceColor.toHsl(AppearanceColor.sanitizeAccent(yellow))
        assertTrue("hue drifted from $h0 to $h1", abs(h0 - h1) < 3.0)
    }

    @Test
    fun `monochrome resolves to graphite that works on both grounds`() {
        assertTrue(AppearanceColor.contrast(AppearanceColor.MonochromeDark, black) >= 4.5)
        assertTrue(AppearanceColor.contrast(AppearanceColor.MonochromeDark, white) >= 3.0)
        assertTrue(AppearanceColor.contrast(AppearanceColor.MonochromeLight, white) >= 4.5)
        // The sentinels never collide with each other or with the real colours.
        val distinct = setOf(
            AppearanceColor.ShinyTint,
            AppearanceColor.MonochromeTint,
            AppearanceColor.MonochromeDark,
            AppearanceColor.MonochromeLight,
        )
        assertEquals(4, distinct.size)
    }

    @Test
    fun `glow tone is mid-light, and grey covers get a soft neutral`() {
        val grey = AppearanceColor.glowTone(0xFF404040.toInt())
        val (_, gs, gl) = AppearanceColor.toHsl(grey)
        assertTrue(gs < 0.01)
        assertTrue(gl > 0.7)
        for (argb in listOf(0xFF003300.toInt(), 0xFFFF00FF.toInt(), 0xFFFFFFA0.toInt())) {
            val (_, s, l) = AppearanceColor.toHsl(AppearanceColor.glowTone(argb))
            assertTrue(l in 0.49..0.67)
            assertTrue(s <= 0.81)
        }
    }

    @Test
    fun `hsl round trips`() {
        for (argb in samples) {
            val (h, s, l) = AppearanceColor.toHsl(argb)
            val back = AppearanceColor.fromHsl(h, s, l)
            for (shift in listOf(0, 8, 16)) {
                val a = (argb shr shift) and 0xFF
                val b = (back shr shift) and 0xFF
                assertTrue("${hex(argb)} vs ${hex(back)}", abs(a - b) <= 1)
            }
        }
    }

    @Test
    fun stageTonesOfMonochromeCoverWithSmallRedBadgeStaysObsidianSlate() {
        val swatches = listOf(
            0xFF202020.toInt() to 450,
            0xFF565656.toInt() to 320,
            0xFFB8B8B8.toInt() to 170,
            0xFFD43822.toInt() to 60, // tiny red graphic badge
        )
        val tones = AppearanceColor.stageTonesOf(swatches, fallbackArgb = 0xFF202024.toInt())
        assertTrue("Expected monochrome cover to stay monochrome", tones.monochrome)

        val (_, baseS, baseL) = hslOf(tones.deepBase)
        assertTrue("deepBase should remain velvet dark, got l=$baseL", baseL <= 0.12f)
        assertTrue("deepBase should stay neutral obsidian/slate, got s=$baseS", baseS <= 0.20f)
    }

    @Test
    fun stageTonesOfColorfulAndWhiteCoverExtractsJewelTones() {
        val swatches = listOf(
            0xFFF7F7F7.toInt() to 520, // white clothing
            0xFF241E1C.toInt() to 280, // dark hair / cliff shadow
            0xFFE25D16.toInt() to 220, // sunset orange sky
            0xFFB82124.toInt() to 190, // deep crimson accent
        )
        val tones = AppearanceColor.stageTonesOf(swatches, fallbackArgb = 0xFF1F1616.toInt())
        assertTrue("Expected colorful cover not to be monochrome", !tones.monochrome)

        val (_, _, baseL) = hslOf(tones.deepBase)
        assertTrue("deepBase should be dark velvet, got l=$baseL", baseL <= 0.12f)

        val (_, primaryS, _) = hslOf(tones.primaryOrb)
        val (_, accentS, _) = hslOf(tones.accentOrb)
        assertTrue("primaryOrb should retain rich saturation, got s=$primaryS", primaryS >= 0.45f)
        assertTrue("accentOrb should retain rich saturation, got s=$accentS", accentS >= 0.45f)
    }

    @Test
    fun enrichFieldPixelTamesWashedHighlightsAndBoostsChroma() {
        val brightGrey = AppearanceColor.enrichFieldPixel(0xFFF5F0EE.toInt())
        val (_, _, brightL) = hslOf(brightGrey)
        assertTrue("Washed near-white should be compressed below 0.75, got $brightL", brightL < 0.75f)

        val crimsonInput = 0xFFC83A28.toInt()
        val enrichedCrimson = AppearanceColor.enrichFieldPixel(crimsonInput)
        val (_, inS, _) = hslOf(crimsonInput)
        val (_, outS, _) = hslOf(enrichedCrimson)
        assertTrue("Chromatic pixels should keep or boost saturation ($inS -> $outS)", outS >= inS)
    }

    private fun hslOf(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        val d = max - min
        if (d < 1e-6f) return Triple(0f, 0f, l)
        val s = d / (1f - kotlin.math.abs(2f * l - 1f))
        val rawH = when (max) {
            r -> ((g - b) / d + if (g < b) 6f else 0f) * 60f
            g -> ((b - r) / d + 2f) * 60f
            else -> ((r - g) / d + 4f) * 60f
        }
        return Triple(rawH, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    private fun hex(argb: Int) = "#%08X".format(argb)
}
