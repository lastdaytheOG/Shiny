package com.shiny.music.ui.liquid.home

import org.junit.Assert.*
import org.junit.Test

class HeroFrameTest {
    @Test fun edgeSubjectsStayInsideCropBounds() {
        assertEquals(-1f, cropBias(.05f, .7f), .001f)
        assertEquals(1f, cropBias(.98f, .7f), .001f)
        assertEquals(.5f, cropBias(.625f, .5f), .001f)
        assertEquals(0f, cropBias(.9f, 1f), .001f)
        assertEquals(0f, cropBias(.5f, .3f), .001f)
    }

    @Test fun portraitAndLandscapeProtectArtwork() {
        assertFalse(HeroFrame().protect(.75f))
        assertFalse(HeroFrame(busy = true).protect(.9f))
        assertTrue(HeroFrame(closeUp = true).protect(.62f))
        assertTrue(HeroFrame(busy = true).protect(1.7f))
        assertTrue(HeroFrame(aspect = 2f).protect(.8f))
        assertTrue(HeroFrame().protect(2.4f))
    }
}
