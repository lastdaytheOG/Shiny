package com.shiny.music.importer

object CsvReader {
    fun rows(text: String): List<List<String>> {
        val body = text.removePrefix("\uFEFF")
        val delimiter = delimiter(body)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() {
            row.add(cell.toString().trim())
            cell.setLength(0)
        }
        fun endRow() {
            endCell()
            if (row.any { it.isNotEmpty() }) rows.add(row)
            row = ArrayList()
        }
        while (i < body.length) {
            val c = body[i]
            when {
                quoted && c == '"' && body.getOrNull(i + 1) == '"' -> {
                    cell.append('"')
                    i++
                }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                c == '"' && cell.isBlank() -> {
                    cell.setLength(0)
                    quoted = true
                }
                c == delimiter -> endCell()
                c == '\n' -> endRow()
                c == '\r' -> if (body.getOrNull(i + 1) != '\n') endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private fun delimiter(text: String): Char {
        val lines = ArrayList<IntArray>()
        var counts = IntArray(3)
        var filled = false
        var quoted = false
        for (c in text) {
            if (c == '"') quoted = !quoted
            if (quoted) continue
            when (c) {
                ',' -> counts[0]++
                ';' -> counts[1]++
                '\t' -> counts[2]++
                '\n' -> {
                    if (filled) lines += counts
                    if (lines.size == SAMPLE) break
                    counts = IntArray(3)
                    filled = false
                    continue
                }
            }
            if (!c.isWhitespace()) filled = true
        }
        if (filled) lines += counts
        val best = (0..2).maxWithOrNull(compareBy<Int>({ at -> lines.minOfOrNull { it[at] } ?: 0 }, { at -> lines.sumOf { it[at] } })) ?: 0
        return charArrayOf(',', ';', '\t')[best]
    }

    private const val SAMPLE = 20
}
