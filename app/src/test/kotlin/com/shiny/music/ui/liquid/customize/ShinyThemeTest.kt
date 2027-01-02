package com.shiny.music.ui.liquid.customize

import androidx.compose.ui.graphics.Color
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.ShinyRoseDark
import com.shiny.music.ui.liquid.artworkHue
import com.shiny.music.ui.liquid.artworkPalette
import com.shiny.music.ui.liquid.home.HeroTone
import com.shiny.music.ui.liquid.home.homeLight
import com.shiny.music.ui.liquid.library.libraryLight
import com.shiny.music.ui.liquid.liquidAmoledColors
import com.shiny.music.ui.liquid.liquidDarkColors
import com.shiny.music.ui.liquid.liquidLightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShinyThemeTest {
    private val shiny = listOf(liquidDarkColors(), liquidLightColors(), liquidAmoledColors())
    private val cover = ArtworkTones(Color(0xFF5A1020), Color(0xFFE04060), Color(0xFF4080E0), edge = Color.Green)

    @Test fun darkSurfacesKeepTheirOwnSteps() {
        val colors = liquidDarkColors()
        assertEquals(Color(0xFF000000), colors.background)
        assertEquals(Color(0xFF1C1C1E), colors.secondaryBackground)
        assertEquals(Color(0xFF2C2C2E), colors.tertiaryBackground)
        assertEquals(Color(0xFF131315), colors.sheetBackground)
        assertEquals(Color(0xFFFFFFFF), colors.label)
        shiny.forEach { assertNull(it.selection) }
    }

    @Test fun coversReachThePageUnchanged() {
        for (colors in shiny) {
            val art = colors.artworkPalette(cover)
            assertEquals(cover.deep, art.tones.deep)
            assertEquals(cover.vivid, art.tones.vivid)
            assertEquals(cover.accent, art.tones.accent)
            assertEquals(Color.White, art.title)
            assertEquals(cover.vivid, colors.artworkHue(cover.vivid))
        }
    }

    @Test fun shinyIsNotTreatedAsOled() {
        val oled = AppTheme.Amoled.look()!!.colors(ShinyRoseDark)
        val dark = liquidDarkColors()
        val tone = HeroTone(cover.deep, cover.vivid, cover.vivid)
        assertEquals(.50f, homeLight(tone, dark).alpha, .01f)
        assertTrue(homeLight(tone, dark).alpha > homeLight(tone, oled).alpha * 2f)
        assertTrue(dark.libraryLight(cover).intensity > oled.libraryLight(cover).intensity * 2f)
        assertEquals(Color.Black, oled.artworkPalette(cover).tones.deep)
    }
}
