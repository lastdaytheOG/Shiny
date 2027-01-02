package com.shiny.music.ui.liquid.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.*
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.customize.*
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLightTest {
    private val palettes = buildList {
        add(liquidDarkColors())
        add(liquidLightColors())
        add(liquidAmoledColors())
        AppTheme.entries.mapNotNull { it.look() }.forEach { add(it.colors(ShinyRoseDark)) }
        for (ground in ThemeGround.entries) for (backdrop in ThemeBackdrop.entries) {
            val custom = CustomTheme(ground = ground, backdrop = backdrop)
            add(requireNotNull(AppTheme.Custom.look(custom)).colors(ShinyRoseDark))
        }
    }

    @Test fun primaryTextStaysLegibleOnArtworkLight() {
        val tones = listOf(NeutralHeroTone) + (0 until 360 step 15).map {
            heroTone(Color.hsv(it.toFloat(), .9f, .35f), Color.hsv(it.toFloat(), .85f, 1f))
        }
        for (palette in palettes) for (tone in tones) {
            val light = homeLight(tone, palette)
            val surface = light.compositeOver(palette.background)
            val ratio = AppearanceColor.contrast(palette.label.toArgb(), surface.toArgb())
            assertTrue("foreground contrast was $ratio on $surface", ratio >= 4.5)
        }
    }

    @Test fun scenicAndRestrainedPalettesKeepTheirGround() {
        for (colors in palettes) {
            val light = homeLight(NeutralHeroTone, colors)
            if (colors.scene != null) assertTrue(light.alpha < .26f)
            if (colors.airy || colors.themed && colors.cell == Color.Black) assertTrue(light.alpha < .20f)
        }
    }
}
