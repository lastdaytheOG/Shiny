package com.shiny.music.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaCallersTest {
    @Test
    fun `a caller without a name gets the placeholder`() {
        assertEquals(MediaCallers.Unnamed, MediaCallers.named(""))
        assertEquals(MediaCallers.Unnamed, MediaCallers.named(null))
    }

    @Test
    fun `a named caller keeps its name`() {
        assertEquals("com.android.bluetooth", MediaCallers.named("com.android.bluetooth"))
    }
}
