package com.shiny.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransitionPlannerTest {
    private fun timing(bpm: Float? = 120f, confidence: Float = 0.9f, outro: Long? = null) =
        TransitionTiming(bpm, confidence, outro)

    @Test fun withoutAnalysisItIsThePlainCrossfade() {
        val plan = TransitionPlanner.plan(null, null, 8_000, 200_000)
        assertEquals(TransitionPlan(8_000, null, 1f), plan)
    }

    @Test fun overlapIsWholeBarsAtTheOutgoingTempo() {
        assertEquals(8_000L, TransitionPlanner.plan(timing(120f), timing(120f), 8_000, 200_000).overlapMs)
        assertEquals(7_200L, TransitionPlanner.plan(timing(100f), timing(100f), 8_000, 200_000).overlapMs)
        assertEquals(8_000L, TransitionPlanner.plan(timing(60f), timing(60f), 8_000, 200_000).overlapMs)
    }

    @Test fun neverLongerThanTheUserCap() {
        val plan = TransitionPlanner.plan(timing(60f), timing(60f), 3_000, 200_000)
        assertEquals(3_000L, plan.overlapMs)
    }

    @Test fun tempoIsMatchedOnlyWithinSixPercent() {
        assertEquals(120f / 124f, TransitionPlanner.plan(timing(120f), timing(124f), 8_000, 200_000).tempoRatio, 0.0001f)
        assertEquals(1f, TransitionPlanner.plan(timing(120f), timing(140f), 8_000, 200_000).tempoRatio)
    }

    @Test fun weakAnalysisIsIgnored() {
        val plan = TransitionPlanner.plan(timing(120f, confidence = 0.2f), timing(124f), 8_000, 200_000)
        assertEquals(1f, plan.tempoRatio)
        assertEquals(8_000L, plan.overlapMs)
    }

    @Test fun blendStartsAtTheOutroWhenItFitsTheTail() {
        val plan = TransitionPlanner.plan(timing(120f, outro = 190_000), timing(120f), 8_000, 200_000)
        assertEquals(190_000L, plan.blendStartMs)
        assertEquals(10_000L, plan.overlapMs)
    }

    @Test fun shortOrLongTailsKeepThePlainStart() {
        assertNull(TransitionPlanner.plan(timing(120f, outro = 197_000), timing(120f), 8_000, 200_000).blendStartMs)
        assertNull(TransitionPlanner.plan(timing(120f, outro = 120_000), timing(120f), 8_000, 200_000).blendStartMs)
    }
}
