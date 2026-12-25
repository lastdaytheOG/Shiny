package com.shiny.music.ui.liquid.customize

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.ShinyRoseDark
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.liquidAmoledColors
import com.shiny.music.ui.liquid.liquidDarkColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesTest {
    private val looks = AppTheme.entries.mapNotNull { it.look() } +
        ThemeGround.entries.mapNotNull { AppTheme.Custom.look(CustomTheme(ground = it)) }

    @Test
    fun `Shiny lays nothing over the current look`() {
        assertEquals(AppTheme.Shiny, AppTheme.entries.first())
        assertNull(AppTheme.Shiny.look())
        listOf(liquidDarkColors(), liquidAmoledColors()).forEach {
            assertFalse(it.themed)
            assertEquals(Color(0xFF252527), it.raised(Color(0xFF252527)))
        }
    }

    @Test
    fun `text stays readable on every theme`() {
        looks.forEach { look ->
            val colors = look.colors(ShinyRoseDark)
            listOf(colors.background, colors.secondaryBackground, colors.tertiaryBackground).forEach { surface ->
                fun ratio(ink: Color) = AppearanceColor.contrast(ink.compositeOver(surface).toArgb(), surface.toArgb())
                assertTrue("$look label", ratio(colors.label) >= 7.0)
                assertTrue("$look secondary ${ratio(colors.secondaryLabel)}", ratio(colors.secondaryLabel) >= 4.5)
            }
            assertTrue(AppearanceColor.contrast(colors.onAccent.toArgb(), colors.accent.toArgb()) >= 4.5)
        }
    }

    @Test
    fun `themes without an accent keep the one already chosen`() {
        val green = Color(0xFF30D158)
        assertEquals(green, AppTheme.Amoled.look()!!.colors(green).accent)
        assertEquals(green, AppTheme.LiquidGlass.look()!!.colors(green).accent)
    }
}
