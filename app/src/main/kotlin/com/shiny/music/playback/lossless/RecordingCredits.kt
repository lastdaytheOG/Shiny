package com.shiny.music.playback.lossless

import kotlinx.serialization.json.*

internal fun JsonObject.explicitFlag(): Boolean? {
    for (tag in listOf("explicit", "explicit_content", "isExplicit", "is_explicit", "parental_advisory")) {
        when (string(tag).trim().lowercase()) {
            "explicit", "true", "1", "yes" -> return true
            "clean", "false", "0", "no", "censored" -> return false
        }
    }
    return null
}

private val nonSinger = Regex("""\b(composer|producer|lyricist|writer|director|musician|remixer|arranger)\b""")
private val vocalist = Regex("""\b(vocalist|singer|vocals|performer|playback singer)\b""")

internal fun JsonObject.singingCredits(): String? {
    val map = this["artistMap"] as? JsonObject ?: this["artists"] as? JsonObject ?: this
    val singers = linkedSetOf<String>()
    val primary = linkedSetOf<String>()
    val other = linkedSetOf<String>()
    val excluded = linkedSetOf<String>()
    for (key in listOf("singers", "singer", "vocalists", "primary_artists", "primaryArtists", "primary", "artists", "all", "featured_artists", "featuredArtists", "contributors", "composers")) {
        val value = map[key] ?: this[key] ?: continue
        val values = (value as? JsonArray)?.toList() ?: listOf(value)
        for (entry in values.take(48)) {
            val obj = entry as? JsonObject
            val name = (obj?.string("name") ?: (entry as? JsonPrimitive)?.contentOrNull).orEmpty().trim()
            if (name.isEmpty()) continue
            val role = obj?.string("role").orEmpty().lowercase()
            when {
                key in listOf("singers", "singer", "vocalists") || vocalist.containsMatchIn(role) -> singers += name
                key == "composers" || nonSinger.containsMatchIn(role) -> excluded += name
                key.startsWith("primary") -> primary += name
                else -> other += name
            }
        }
    }
    if (singers.isNotEmpty()) return singers.joinToString(";")
    if (excluded.isEmpty() && primary.isEmpty()) return null
    if (primary.isEmpty() && other.isEmpty()) {
        val direct = string("artist").ifBlank { string("artistName") }.ifBlank { string("artist_name") }
        if (direct.isNotBlank() && excluded.none { it.equals(direct, true) }) return direct
    }
    return ((primary + other) - excluded).joinToString(";")
}

internal data class IdentityEvidence(val recording: Recording, val rank: Int)

internal fun uncertain(rows: List<IdentityEvidence>): Boolean {
    val best = rows.minByOrNull { it.rank } ?: return false
    val a = best.recording
    return rows.any {
        val b = it.recording
        it.rank <= best.rank + 2 && when {
            a.explicit != null && b.explicit != null && a.explicit != b.explicit -> true
            a.isrc != null && b.isrc != null -> a.isrc != b.isrc
            a.album.isNotEmpty() && b.album.isNotEmpty() && a.album != b.album &&
                (!a.sharesArtist(b) || kotlin.math.abs(a.seconds - b.seconds) > 2 || a.remaster != b.remaster) -> true
            else -> false
        }
    }
}

internal class AmbiguousRecording : java.io.IOException("Multiple competing recordings")

internal fun String.aacLabel(): Boolean {
    val codec = lowercase().substringBefore(';').trim()
    return codec in setOf("aac", "audio/aac", "mp4a", "aac-lc", "aac lc", "m4a/aac") ||
        codec.startsWith("mp4a.40.") || codec == "audio/mp4" && contains("mp4a", true)
}

internal suspend fun verifiedAddonAac(
    url: okhttp3.HttpUrl, target: Recording, hit: Recording, name: String, proxy: SourceProxySpec?,
): PreparedFlac? {
    val rank = target.catalogueRank(hit) ?: return null
    if (!url.safeHttps() || url.isPrivateLocalHost() || url.fragment != null) return null
    return FlacHttp.prepareAacStream(url, target.seconds, name, 144_000, proxy) { it == url.host }
        .copy(evidence = IdentityEvidence(hit, rank))
}
