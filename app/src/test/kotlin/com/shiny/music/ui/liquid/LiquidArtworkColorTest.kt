package com.shiny.music.ui.liquid

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidArtworkColorTest {

    @Test
    fun tonesFromSwatchesKeepsMonochromeCoversInObsidianRange() {
        val swatches = listOf(
            0xFF1F1F1F.toInt() to 460,
            0xFF5A5A5A.toInt() to 300,
            0xFFBDBDBD.toInt() to 180,
            0xFFD43822.toInt() to 55,
        )
        val tones = tonesFromSwatches(swatches, fallbackArgb = 0xFF202024.toInt())
        assertTrue("Monochrome cover with small badge should stay monochrome", tones.isMonochrome)
        assertTrue("Monochrome deep ground must support high white-text contrast", tones.deep.luminance() < 0.04f)
    }

    @Test
    fun tonesFromSwatchesGivesVelvetGroundAndRichAccentOnColorfulArtwork() {
        val swatches = listOf(
            0xFFF2F2F2.toInt() to 480,
            0xFFE25D16.toInt() to 250,
            0xFFB82124.toInt() to 210,
            0xFF2B1C19.toInt() to 190,
        )
        val tones = tonesFromSwatches(swatches, fallbackArgb = 0xFF2B1C19.toInt())
        assertFalse("Colorful artwork should not be marked monochrome", tones.isMonochrome)
        assertTrue("Velvet deep background should stay dark (< 0.05 luminance), got ${tones.deep.luminance()}", tones.deep.luminance() < 0.05f)
        assertTrue("Vivid orb should be brighter than velvet ground", tones.vivid.luminance() > tones.deep.luminance())
        assertTrue("Accent orb should be brighter than velvet ground", tones.accent.luminance() > tones.deep.luminance())
    }
}
