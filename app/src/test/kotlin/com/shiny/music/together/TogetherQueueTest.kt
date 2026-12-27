package com.shiny.music.together

import org.junit.Assert.assertEquals
import org.junit.Test

class TogetherQueueTest {
    private val playlist = List(200) { "p$it" }

    @Test
    fun `an added song goes behind other picks and ahead of the host's playlist`() {
        val upcoming = listOf("a", "b") + playlist
        val plan = TogetherQueue.place(upcoming, { it in setOf("a", "b") }, listOf("c"), next = false)
        assertEquals(TogetherQueue.Placement(listOf("c"), emptyList(), 2), plan)
        assertEquals(0, TogetherQueue.place(playlist, { false }, listOf("c"), next = false).slot)
    }

    @Test
    fun `a song already waiting moves up instead of playing twice`() {
        val plan = TogetherQueue.place(listOf("a") + playlist, { it == "a" }, listOf("p5"), next = false)
        assertEquals(TogetherQueue.Placement(listOf("p5"), listOf(6), 1), plan)
        val again = TogetherQueue.place(listOf("a", "b", "x"), { it in setOf("a", "b") }, listOf("b"), next = false)
        assertEquals(emptyList<String>(), again.add)
        assertEquals(emptyList<Int>(), again.removeSlots)
        assertEquals(TogetherQueue.Placement(listOf("b"), listOf(1), 0), TogetherQueue.place(listOf("a", "b", "x"), { it in setOf("a", "b") }, listOf("b"), next = true))
    }

    @Test
    fun `songs sent last-first to play next keep their order`() {
        var queue = listOf("x", "y")
        listOf("1", "2", "3").asReversed().forEach { id ->
            val plan = TogetherQueue.place(queue, { it in setOf("1", "2", "3") }, listOf(id), next = true)
            queue = queue.take(plan.slot) + plan.add + queue.drop(plan.slot)
        }
        assertEquals(listOf("1", "2", "3", "x", "y"), queue)
    }

    @Test
    fun `removing the second copy leaves the first`() {
        val upcoming = listOf("a", "b", "a")
        assertEquals(2, TogetherQueue.slotOf(upcoming, "a#2", "a"))
        assertEquals(0, TogetherQueue.slotOf(upcoming, "a#1", "a"))
        assertEquals(1, TogetherQueue.slotOf(upcoming, "a_9f3", "b"))
        assertEquals(-1, TogetherQueue.slotOf(upcoming, "z#1", "z"))
    }

    @Test
    fun `votes lift songs and leave the rest alone`() {
        val upcoming = listOf("a", "b", "c", "d", "e")
        val votes = mapOf("d" to listOf("1", "2"), "b" to listOf("1"), "gone" to listOf("3"))
        val order = upcoming.toMutableList()
        TogetherQueue.voteMoves(upcoming, votes).forEach { (from, to) -> order.add(to, order.removeAt(from)) }
        assertEquals(listOf("d", "b", "a", "c", "e"), order)
        assertEquals(emptyList<Pair<Int, Int>>(), TogetherQueue.voteMoves(order, votes))
    }

    @Test
    fun `a waiting add is shown where it will land`() {
        fun item(id: String, by: String? = null, pending: Boolean = false) =
            TogetherQueueItem(uid = id, track = TogetherTrack(id, id), addedBy = by?.let { TogetherPerson("m", it) }, pending = pending)
        val sent = listOf(item("next", "Ana", true), item("pick", "Ben"), item("p1"), item("p2"), item("last", "Ana", true))
        assertEquals(listOf("next", "pick", "last", "p1", "p2"), TogetherQueue.arranged(sent).map { it.uid })
    }

    @Test
    fun `the shared start of two queues is kept`() {
        assertEquals(2, TogetherQueue.shared(listOf("a", "b", "c"), listOf("a", "b", "x", "c")))
        assertEquals(0, TogetherQueue.shared(emptyList(), listOf("a")))
    }
}
