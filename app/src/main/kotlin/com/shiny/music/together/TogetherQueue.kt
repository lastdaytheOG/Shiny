package com.shiny.music.together

object TogetherQueue {
    data class Placement(val add: List<String>, val removeSlots: List<Int>, val slot: Int)

    fun place(upcoming: List<String>, isPick: (String) -> Boolean, adding: List<String>, next: Boolean): Placement {
        val add = adding.distinct().filterNot { !next && it in upcoming && isPick(it) }
        val moving = add.toHashSet()
        val removeSlots = upcoming.indices.filter { upcoming[it] in moving }
        val left = upcoming.filterNot { it in moving }
        return Placement(add, removeSlots, if (next) 0 else left.indexOfLast(isPick) + 1)
    }

    fun slotOf(upcoming: List<String>, uid: String, trackId: String): Int {
        val wanted = uid.substringAfterLast('#', "1").toIntOrNull() ?: 1
        val slots = upcoming.indices.filter { upcoming[it] == trackId }
        return slots.getOrNull(wanted - 1) ?: slots.firstOrNull() ?: -1
    }

    fun shared(have: List<String>, want: List<String>): Int {
        var same = 0
        while (same < have.size && same < want.size && have[same] == want[same]) same++
        return same
    }

    fun voteMoves(upcoming: List<String>, votes: Map<String, List<String>>): List<Pair<Int, Int>> {
        val order = upcoming.indices.toMutableList()
        val voted = order.filter { votes[upcoming[it]].orEmpty().isNotEmpty() }
            .sortedWith(compareByDescending<Int> { votes[upcoming[it]].orEmpty().size }.thenBy { it })
        return buildList {
            voted.forEachIndexed { target, original ->
                val at = order.indexOf(original)
                if (at != target) {
                    add(at to target)
                    order.add(target, order.removeAt(at))
                }
            }
        }
    }

    fun arranged(queue: List<TogetherQueueItem>): List<TogetherQueueItem> {
        val settled = queue.filterNot { it.pending }
        val firstSettled = queue.indexOfFirst { !it.pending }
        if (firstSettled < 0) return queue
        val next = queue.take(firstSettled)
        val later = queue.drop(firstSettled).filter { it.pending }
        val slot = settled.indexOfLast { it.addedBy != null } + 1
        return next + settled.take(slot) + later + settled.drop(slot)
    }
}
