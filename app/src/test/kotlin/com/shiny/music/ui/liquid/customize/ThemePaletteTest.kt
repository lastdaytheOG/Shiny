package com.shiny.music.ui.liquid.customize

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.ShinyRoseDark
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.liquidDarkColors
import org.junit.Assert.*
import org.junit.Test

class ThemePaletteTest {
    @Test fun surfaceContrastAcrossAccents() {
        for (hue in 0 until 360 step 30) {
            val tint = accentOfHue(hue.toFloat())
            val palettes = AppTheme.entries.mapNotNull { it.look()?.colors(tint) }
            for (palette in palettes) with(palette) {
                for (surface in listOf(background, secondaryBackground, tertiaryBackground,
                    sheetBackground, cell.compositeOver(background))) {
                    val ratio = AppearanceColor.contrast(secondaryLabel.compositeOver(surface).toArgb(), surface.toArgb())
                    assertTrue("secondary contrast $ratio on $surface", ratio >= 4.5)
                    val selected = selection?.compositeOver(surface) ?: continue
                    assertTrue(AppearanceColor.contrast(label.toArgb(), selected.toArgb()) >= 4.5)
                }
            }
        }
    }

    @Test fun oledStaysBlackAndRaisedSurfacesStayDistinct() {
        val oled = AppTheme.Amoled.look()!!.colors(ShinyRoseDark)
        assertEquals(Color.Black, oled.background)
        assertEquals(Color.Black, oled.cell)
        assertTrue(oled.sheetBackground.luminance() > 0f)
        assertTrue(oled.sheetBackground.luminance() < oled.secondaryBackground.luminance())
        assertTrue(oled.secondaryBackground.luminance() < oled.tertiaryBackground.luminance())
    }

    @Test fun liquidGlassKeepsOriginalSelectionAndFills() {
        val glass = AppTheme.LiquidGlass.look()!!.colors(ShinyRoseDark)
        assertNull(glass.selection)
        assertEquals(Color(0xFF0A1020), glass.background)
        assertEquals(liquidDarkColors().tertiaryFill, glass.tertiaryFill)
    }

    @Test fun customGroundAndAccentStayExact() {
        for (ground in ThemeGround.entries) for (backdrop in ThemeBackdrop.entries) {
            val custom = CustomTheme(ground = ground, backdrop = backdrop, accent = 0xFF81C9FF.toInt())
            val colors = AppTheme.Custom.look(custom)!!.colors(ShinyRoseDark)
            assertEquals(custom.page, colors.background)
            assertEquals(custom.tint, colors.accent)
            assertNotNull(colors.selection)
        }
    }
}
