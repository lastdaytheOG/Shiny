package com.shiny.music.importer

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ImportLiveProbe {
    @Test
    fun realPlaylists() = runBlocking {
        val out = System.getenv("SHINY_IMPORT_PROBE")
        assumeTrue(out != null)
        val report = StringBuilder()
        val finder = SongFinder(YouTubeSongSearch())
        val gate = Semaphore(4)
        for (link in System.getenv("SHINY_IMPORT_LINKS").orEmpty().split(' ').filter { it.isNotBlank() }) {
            val read = runCatching { LinkReader().read(link) }.getOrElse { report.appendLine("## $link FAILED $it"); null } ?: continue
            val list = read.playlists.single()
            report.appendLine("## ${read.source} ${list.name} ${list.tracks.size} note=${read.note}")
            val step = maxOf(1, list.tracks.size / 45)
            coroutineScope {
                list.tracks.filterIndexed { index, _ -> index % step == 0 }.take(45).map { track ->
                    async {
                        gate.withPermit {
                            val match = runCatching { finder.find(track.wanted()) }
                            fun describe(o: ImportOption) = "${o.title} / ${o.artist} / ${o.seconds}"
                            val (kind, best) = when (val m = match.getOrNull()) {
                                is SongMatch.Sure -> "SURE" to describe(m.song.toOption())
                                is SongMatch.Unsure -> "CHECK" to m.options.joinToString(" | ") { describe(it.toOption()) }
                                SongMatch.None -> "NONE" to ""
                                null -> "ERROR" to match.exceptionOrNull().toString()
                            }
                            "$kind\t${track.title} / ${track.artist} / ${track.seconds}\t=> $best"
                        }
                    }
                }.awaitAll().sorted().forEach(report::appendLine)
            }
        }
        File(out!!).writeText(report.toString())
    }
}
