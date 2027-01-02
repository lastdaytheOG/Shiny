package com.shiny.music.ui.liquid.screens

import androidx.compose.runtime.staticCompositionLocalOf
import com.music.innertube.models.YTItem

internal fun relatedSearch(previous: String, query: String): Boolean {
    val old = previous.trim()
    val next = query.trim()
    return old.isNotEmpty() && next.isNotEmpty() &&
        (old.startsWith(next, ignoreCase = true) || next.startsWith(old, ignoreCase = true))
}

// A single handoff between the search field and results. No history or disk writes.
internal class SearchPreview {
    private var term = ""
    private var rows = emptyList<YTItem>()

    fun submit(query: String, items: List<YTItem>) {
        term = query
        rows = items.distinctBy { it.id }.take(4)
    }

    fun forQuery(query: String): List<YTItem> = if (query == term) rows else emptyList()

    fun clear(query: String) {
        if (term != query) return
        term = ""
        rows = emptyList()
    }
}

internal val LocalSearchPreview = staticCompositionLocalOf { SearchPreview() }
