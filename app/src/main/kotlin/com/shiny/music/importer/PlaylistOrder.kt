package com.shiny.music.importer

object PlaylistOrder {
    data class Slot(val mapId: Int?, val songId: String, val position: Int?)

    fun slots(current: List<Pair<Int, String>>, placed: List<Pair<String, Int>>): List<Slot> {
        val open = HashMap<String, ArrayDeque<Int>>()
        placed.sortedBy { it.second }.forEach { (songId, position) -> open.getOrPut(songId) { ArrayDeque() }.addLast(position) }
        return current.map { (mapId, songId) -> Slot(mapId, songId, open[songId]?.removeFirstOrNull()) }
    }

    fun insert(current: List<Slot>, added: List<Slot>): List<Slot> {
        val result = current.toMutableList()
        added.sortedBy { it.position }.forEach { slot ->
            val at = requireNotNull(slot.position)
            var before = -1
            var after = -1
            var beforeAt = -1
            var afterAt = Int.MAX_VALUE
            result.forEachIndexed { index, other ->
                val position = other.position ?: return@forEachIndexed
                if (position in (beforeAt + 1)..<at) {
                    beforeAt = position
                    before = index
                }
                if (position in at..<afterAt) {
                    afterAt = position
                    after = index
                }
            }
            val index = when {
                before >= 0 -> before + 1
                after >= 0 -> after
                else -> 0
            }
            result.add(index, slot)
        }
        return result
    }
}
