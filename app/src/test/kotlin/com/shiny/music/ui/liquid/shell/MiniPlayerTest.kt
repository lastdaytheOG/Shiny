package com.shiny.music.ui.liquid.shell

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.*
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.customize.*
import org.junit.Assert.*
import org.junit.Test

class MiniPlayerTest {
    @Test fun timelineClampsUnknownAndDiscontinuousPlayback() {
        assertEquals(0f, miniProgress(50, Long.MIN_VALUE), 0f)
        assertEquals(0f, miniProgress(-1, 400), 0f)
        assertEquals(.25f, miniProgress(100, 400), 0f)
        assertEquals(1f, miniProgress(500, 400), 0f)
    }

    @Test fun queueDirectionRecognizesShuffleAndDoesNotReplayOnMetadataRefresh() {
        val queue = MiniQueuePosition()
        assertEquals(0f, queue.direction("a", 6), 0f)
        queue.record("a", 6, "b")
        assertEquals(1f, queue.direction("b", 0), 0f)
        assertEquals(-1f, queue.direction("c", 5), 0f)
        assertEquals(0f, queue.direction("a", 3), 0f)
        assertEquals(0f, queue.direction(null, -1), 0f)
    }

    @Test fun onlySmallForwardPlaybackStepsGlide() {
        assertTrue(glideMiniTick(.21f, .22f))
        assertFalse(glideMiniTick(0f, .01f))
        assertFalse(glideMiniTick(.9f, .1f))
        assertFalse(glideMiniTick(.7f, .85f))
        assertFalse(glideMiniTick(.999f, 1f))
    }

    @Test fun miniGeometryStaysFixed() {
        assertEquals(54f, AccessoryHeight.value, 0f)
        assertEquals(124f, chromeReservedHeight(true, true).value, 0f)
    }

    @Test fun artistInkSurvivesLightDarkAndSaturatedArtwork() {
        val themes = buildList {
            add(liquidDarkColors())
            add(liquidLightColors())
            add(liquidAmoledColors())
            AppTheme.entries.mapNotNullTo(this) { it.look()?.colors(ShinyRoseDark) }
            ThemeGround.entries.forEach { add(AppTheme.Custom.look(CustomTheme(ground = it))!!.colors(ShinyRoseDark)) }
        }
        for (theme in themes) for (color in listOf(Color.Red, Color.Blue, Color.Yellow, Color.Black, Color.White, Color.Cyan)) {
            val hue = theme.miniReflection(ArtworkTones(Color.Black, color))
            val surface = hue.copy(alpha = .12f).compositeOver(theme.background)
            val ink = theme.miniInk(hue).compositeOver(surface)
            assertTrue("Artist contrast on $surface", AppearanceColor.contrast(ink.toArgb(), surface.toArgb()) >= 4.5)
        }
    }
}
