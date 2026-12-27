package com.shiny.music.ui.liquid.importing

import com.shiny.music.db.entities.ImportBatchRow
import com.shiny.music.db.entities.ImportTrack
import com.shiny.music.importer.FoundHistory
import com.shiny.music.importer.ImportOption
import java.text.NumberFormat

internal fun count(value: Long): String = NumberFormat.getIntegerInstance().format(value)

internal fun songs(value: Int): String = if (value == 1) "1 song" else "${count(value.toLong())} songs"

internal fun plays(value: Int): String = if (value == 1) "1 play" else "${count(value.toLong())} plays"

internal fun listened(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes < 120) "${count(minutes)} min" else "${count(minutes / 60)} hours"
}

internal fun historyLine(history: FoundHistory): String =
    listOf(plays(history.plays), (if (history.estimated) "about " else "") + listened(history.minutes * 60_000), history.years).joinToString(" · ")

internal fun batchLine(batch: ImportBatchRow): String = when {
    batch.pending > 0 -> "Finding songs, ${count(batch.pending.toLong())} to go"
    batch.history -> listOf("Listening history", (if (batch.estimated) "about " else "") + listened(batch.listenedMs)).joinToString(" · ")
    else -> buildList {
        add("${count(batch.matched.toLong())} of ${songs(batch.tracks)}")
        if (batch.toCheck > 0) add("${count(batch.toCheck.toLong())} to check")
        if (batch.missing > 0) add("${count(batch.missing.toLong())} not found")
    }.joinToString(" · ")
}

internal fun length(seconds: Int): String? = if (seconds <= 0) null else "%d:%02d".format(seconds / 60, seconds % 60)

internal fun trackLine(track: ImportTrack): String =
    listOfNotNull(track.artist.ifBlank { null }, track.album, length(track.seconds), track.plays.takeIf { it > 0 }?.let(::plays)).joinToString(" · ")

internal fun optionLine(option: ImportOption): String =
    listOfNotNull(option.artist.ifBlank { null }, option.album, length(option.seconds)).joinToString(" · ")
