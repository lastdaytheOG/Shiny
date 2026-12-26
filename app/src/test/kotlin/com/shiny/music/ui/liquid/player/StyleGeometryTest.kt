package com.shiny.music.ui.liquid.player

import androidx.compose.ui.geometry.Offset
import com.shiny.music.ui.liquid.player.styles.DialTicks
import com.shiny.music.ui.liquid.player.styles.InnerGroove
import com.shiny.music.ui.liquid.player.styles.OuterGroove
import com.shiny.music.ui.liquid.player.styles.TurntableGeometry
import com.shiny.music.ui.liquid.player.styles.dialFractionAt
import com.shiny.music.ui.liquid.player.styles.dialFractionHeld
import com.shiny.music.ui.liquid.player.styles.dialSwell
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleGeometryTest {
    private val g = TurntableGeometry(1000f)

    private fun reach(point: Offset) = hypot(point.x - g.center.x, point.y - g.center.y)

    @Test
    fun `needle starts on the outer groove and ends on the inner one`() {
        assertEquals(g.radius * OuterGroove, reach(g.needleAt(g.angleFor(0f))), 1f)
        assertEquals(g.radius * InnerGroove, reach(g.needleAt(g.angleFor(1f))), 1f)
    }

    @Test
    fun `resting arm is clear of the record and inside the deck`() {
        val rest = g.needleAt(0f)
        assertTrue(reach(rest) > g.radius + 30f)
        assertTrue(rest.x < 1000f && rest.y < 1000f)
    }

    @Test
    fun `dragging the needle gives back the same place in the song`() {
        for (i in 0..20) {
            val f = i / 20f
            assertEquals(f, g.fractionOf(g.bearingOf(g.needleAt(g.angleFor(f)))), 0.001f)
        }
    }

    @Test
    fun `arm is grabbed at the head and nowhere else`() {
        val angle = g.angleFor(0f)
        assertEquals(0f, g.distanceToHead(g.needleAt(angle), angle), 0.5f)
        assertTrue(g.distanceToHead(g.center, angle) > 200f)
        val halfway = g.pivot + (g.needleAt(angle) - g.pivot) * 0.5f
        assertTrue(g.distanceToHead(halfway, angle) > 150f)
    }

    @Test
    fun `dial reads clockwise from the top`() {
        val c = Offset(100f, 100f)
        assertEquals(0f, dialFractionAt(Offset(100f, 0f), c), 0.001f)
        assertEquals(0.25f, dialFractionAt(Offset(200f, 100f), c), 0.001f)
        assertEquals(0.75f, dialFractionAt(Offset(0f, 100f), c), 0.001f)
    }

    @Test
    fun `dial stops at both ends instead of wrapping`() {
        assertEquals(1f, dialFractionHeld(0.98f, 0.02f), 0f)
        assertEquals(0f, dialFractionHeld(0.02f, 0.98f), 0f)
        assertEquals(1f, dialFractionHeld(1f, 0.1f), 0f)
        assertEquals(0.4f, dialFractionHeld(0.5f, 0.4f), 0f)
    }

    @Test
    fun `ticks swell around the finger across the top`() {
        assertEquals(1f, dialSwell(30, 30f / DialTicks), 0.001f)
        assertTrue(dialSwell(DialTicks - 1, 0f) > 0.8f)
        assertTrue(dialSwell(60, 0f) < 0.001f)
    }
}
