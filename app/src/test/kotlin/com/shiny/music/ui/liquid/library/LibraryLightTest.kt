package com.shiny.music.ui.liquid.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.*
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.customize.*
import com.shiny.music.viewmodels.LibraryCovers
import org.junit.Assert.*
import org.junit.Test

class LibraryLightTest {
    private val palettes = buildList {
        add(liquidDarkColors())
        add(liquidLightColors())
        AppTheme.entries.mapNotNullTo(this) { it.look()?.colors(ShinyRoseDark) }
        ThemeGround.entries.forEach { ground ->
            for (accent in listOf(Color.White, Color.Black, Color.Yellow)) {
                add(AppTheme.Custom.look(CustomTheme(ground = ground, accent = accent.toArgb()))!!.colors(ShinyRoseDark))
            }
        }
    }

    @Test fun headerAndLikedShareTheFrontCover() {
        val library = LibraryCovers(songs = listOf("track"), liked = listOf("front", "back"))
        assertEquals("front", library.libraryCover())
        assertEquals("track", library.copy(liked = emptyList()).libraryCover())
        assertNull(LibraryCovers().libraryCover())
    }

    @Test fun headerAndCategoryTextKeepContrast() {
        for (palette in palettes.filter { it.themed }) with(palette) {
            for (cover in listOf(null, Color.Yellow, Color.Blue, Color.White, Color.Black, Color.Cyan)) {
                val light = libraryLight(cover?.let { ArtworkTones(Color.Black, it) })
                val header = light.tint.copy(alpha = light.intensity).compositeOver(background)
                val category = light.tint.copy(alpha = light.intensity * .46f).compositeOver(background)
                val card = tertiaryFill.compositeOver(background)
                for (area in listOf(header, category, card)) {
                    val ratio = AppearanceColor.contrast(secondaryLabel.compositeOver(area).toArgb(), area.toArgb())
                    assertTrue("metadata contrast $ratio on $area", ratio >= 4.5)
                }
                assertTrue(AppearanceColor.contrast(light.heart.toArgb(), card.toArgb()) >= 3.0)
            }
        }
    }

    @Test fun neutralCoversUseThemeAndRestrainedThemesLimitLight() {
        for (colors in palettes) {
            assertEquals(colors.accent, colors.libraryLight(NeutralTones).tint)
            val light = colors.libraryLight(ArtworkTones(Color.Black, Color.Red))
            if (colors.airy || (colors.themed && colors.background == Color.Black)) assertTrue(light.intensity <= .06f)
        }
    }
}
