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
        ThemeGround.entries.mapNotNull { AppTheme.Custom.look(CustomTheme(ground = it)) } +
        (0..345 step 15).mapNotNull {
            AppTheme.Custom.look(
                CustomTheme(
                    accent = accentOfHue(it.toFloat()).toArgb(), groundColor = groundOfHue(it.toFloat()).toArgb(), backdrop = ThemeBackdrop.Glow,
                ),
            )
        }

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
    fun `text stays readable where the background glows brightest`() {
        looks.mapNotNull { look -> look.scene?.let { look to it } }.forEach { (look, scene) ->
            val colors = look.colors(ShinyRoseDark)
            listOf(scene.first, scene.second, scene.third).forEach { glow ->
                val page = glow.copy(alpha = glowPeak(glow) * 0.62f).compositeOver(colors.background)
                val cell = colors.cell.compositeOver(page)
                listOf(page, cell).forEach { surface ->
                    val ratio = AppearanceColor.contrast(colors.secondaryLabel.compositeOver(surface).toArgb(), surface.toArgb())
                    assertTrue("$look $glow $ratio", ratio >= 4.5)
                }
            }
        }
    }

    @Test
    fun `saved themes come back as they were`() {
        val mine = CustomTheme(
            accent = accentOfHue(200f).toArgb(), ground = ThemeGround.Plum, groundColor = groundOfHue(120f).toArgb(),
            backdrop = ThemeBackdrop.Horizon, corners = ThemeCorners.Round,
        )
        val text = listOf(mine, CustomTheme()).joinToString("\n") { it.encode() }
        assertEquals(listOf(mine, CustomTheme()), CustomTheme.decodeAll(text))
        assertEquals(listOf(mine), CustomTheme.decodeAll("broken\n" + mine.encode()))
        assertEquals(emptyList<CustomTheme>(), CustomTheme.decodeAll(null))
    }

    @Test
    fun `themes without an accent keep the one already chosen`() {
        val green = Color(0xFF30D158)
        assertEquals(green, AppTheme.Amoled.look()!!.colors(green).accent)
        assertEquals(green, AppTheme.LiquidGlass.look()!!.colors(green).accent)
    }
}
