package com.shiny.music.playback.lossless

import java.text.Normalizer
import kotlin.math.abs

import com.shiny.music.models.MediaMetadata

internal data class Recording(
    val title: String, val artist: String, val seconds: Int,
    val others: List<String> = emptyList(), val album: String = "", val isrc: String? = null,
    val remaster: Boolean = false,
    val explicit: Boolean? = null,
) {
    var roman: String? = null
        private set
    val artists get() = listOf(artist) + others
    private val titles get() = listOfNotNull(title, roman).filter(String::isNotBlank)
    internal val titleKeys get() = titles.map(::sounds).distinct()
    fun matches(other: Recording) = score(other) != null

    fun score(other: Recording): Int? {
        val delta = abs(seconds - other.seconds)
        if (seconds <= 0 || other.seconds <= 0 || delta > 2) return null
        if (isrc != null && other.isrc != null) return delta.takeIf { isrc == other.isrc }
        if (!sameTitle(other) || !sharesArtist(other)) return null
        val sameAlbum = album.isNotBlank() && album == other.album
        val spelling = if (sameSpelling(other)) 0 else 4
        return 10 + delta + spelling + (if (remaster != other.remaster) 1 else 0) + when {
            sameAlbum -> 0
            album.isBlank() || other.album.isBlank() -> 3
            else -> 6
        }
    }

    // Search metadata can be rounded or stale. Never relax the decoder's file-duration check.
    private fun leadIn(other: Recording): Boolean {
        val name = joinedUp(artist)
        if (name.isBlank()) return false
        return other.artists.flatMap { listOf(it) + members(it) }.any { credit ->
            val candidate = joinedUp(credit)
            name == candidate || (name.length >= 8 && candidate.length >= 8 &&
                (sounds(name) == sounds(candidate) || oneVowelApart(sounds(name), sounds(candidate)))) ||
                alternateScript(artist, credit)
        }
    }

    fun catalogueRank(other: Recording): Int? {
        if (seconds <= 0 || title.isBlank() || other.title.isBlank()) return null
        if (isrc != null && other.isrc != null && isrc != other.isrc) return null
        if (explicit != null && other.explicit != null && explicit != other.explicit) return null
        if (versions(title) != versions(other.title)) return null
        if (album != other.album && (versions(other.album) - versions(album) - versions(title)).isNotEmpty()) return null
        val exactCode = isrc != null && isrc == other.isrc
        val delta = if (other.seconds > 0) abs(seconds - other.seconds) else 0
        if (delta > 10) return null
        val lead = leadIn(other) || other.leadIn(this)
        if (!lead && !exactCode) return null
        if (!lead && (delta > 2 || other.seconds <= 0 || !sameSpelling(other))) return null
        val sameAlbum = album.isNotBlank() && album == other.album
        val exact = sameSpelling(other)
        val phonetic = sameTitle(other)
        val translated = !phonetic && (alternateScript(title, other.title) ||
            (sameAlbum && delta <= 2 && other.seconds > 0 && regionalEquivalent(title, other.title)))
        if (!phonetic && !(translated && (sameAlbum || exactCode || delta <= 2 && other.seconds > 0))) return null
        if (!exactCode && delta > 2 && !exact && !sameAlbum) return null
        if (!exactCode && delta > 5 && !(sameAlbum && exact)) return null
        if (other.seconds <= 0 && !exact && !exactCode) return null
        if (!exactCode && !exact && !sameAlbum && artist != other.artist && !sharesArtist(other)) return null
        val titleCost = when { exact -> 0; phonetic -> 5; else -> 9 }
        val albumCost = when { sameAlbum -> 0; album.isBlank() || other.album.isBlank() -> 3; else -> 7 }
        val timeCost = when { other.seconds <= 0 -> 32; delta > 2 -> 14 + delta; else -> delta }
        return (if (exactCode) 0 else 10 + titleCost + albumCost) + timeCost +
            (if (remaster != other.remaster) 4 else 0) + (if (!exactCode && artist != other.artist) 2 else 0)
    }

    fun matchesTitleArtist(other: Recording): Boolean =
        sameTitle(other) && sharesArtist(other)

    private fun sameTitle(other: Recording): Boolean =
        sameSpelling(other) || titleKeys.any { it.length >= 4 && it in other.titleKeys }

    private fun sameSpelling(other: Recording): Boolean {
        val names = other.titles.map(::joinedUp)
        return titles.any { joinedUp(it) in names }
    }

    internal val titleKey: String get() = sounds(title)

    internal fun sharesArtist(other: Recording): Boolean {
        val names = credited()
        val others = other.credited()
        if (others.any { it in names }) return true
        val spoken = names.map(::sounds).filter { it.length >= 8 }
        return others.map(::sounds).any { name -> name.length >= 8 && spoken.any { it == name || oneVowelApart(it, name) } }
    }

    private fun credited(): Set<String> = artists.filter(String::isNotBlank)
        .flatMap { listOf(it) + members(it) }.mapTo(HashSet(), ::joinedUp)

    companion object {
        private val explicitTag = Regex("""(?i)[(\[]explicit(?: version)?[)\]]""")
        private val cleanTag = Regex("""(?i)[(\[](?:clean|censored)(?: version)?[)\]]""")
        private val versionTags = Regex("""\b(?:live|acoustic|remix|reprise|karaoke|instrumental|unplugged|concert|cover|demo|edit|slowed|sped up|lo fi|lofi|nightcore|remake|mashup|alternate|extended|reverb|clean|explicit|radio edit|vocals only|acapella|a cappella|backing track|night version|reissue|dub mix|original score|spedup|8d|rework|recreated)\b""")
        private fun versions(text: String) = versionTags.findAll(text).map { it.value }.toSet()
        private val punctuation = Regex("""[^\p{L}\p{M}\p{N}]+""")
        private val credits = Regex("""(?i)\s*(?:,|;|~|•|·|\||\s/\s|\sfeat\.?\s|\sft\.?\s|\sfeaturing\s)\s*""")
        private val softH = Regex("(?<=[bcdgjkpt])h")
        private val bracket = Regex("""\s*[(\[]([^)\]]*)[)\]]""")
        private val otherVersion = Regex("\\b(?:live|remix|remixes|acoustic|unplugged|instrumental|karaoke|session|sessions|concert|tour|demo|demos)\\b")
        private val channel = Regex("""(?i)\s+-\s+topic\s*$""")
        private const val origin = """from\s+(?![^)\]]*\b(?:live|session|sessions|concert|unplugged|tour|remix)\b)[^)\]]+"""
        private const val edition = """(?:explicit(?:\s+ver(?:sion|\.)?)?|album version|original mix|bonus track|original (?:motion picture |film |movie )?soundtrack)"""
        private val tags = Regex("""(?i)[(\[]\s*(?:from\s+["“'‘][^)\]]+|(?:official\s+)?(?:audio|music video|video|lyrics?|lyric[s]? video|audio song|video song)|hd|4k|(?:feat|ft)\.?\s+[^)\]]+|featuring\s+[^)\]]+|movie\s*[:-]\s*[^)\]]+|$origin|$edition)\s*[)\]]""")
        private val suffix = Regex("""(?i)(?:\s+(?:feat|ft)\.?\s+.+|\s*[-|–—]\s*(?:t[- ]?series|zee music company|sony music(?: india)?|saregama(?: music)?|tips (?:music|official)|yrf|official (?:audio|video|lyric video)|from\s+["“'‘].+|$edition))\s*$""")
        private val remasters = Regex("""(?i)\s*(?:[(\[]\s*(?:\d{4}\s+)?(?:digital(?:ly)?\s+)?remaster(?:ed)?(?:\s+(?:in\s+)?\d{4}|\s+version)*\s*[)\]]|[-–—]\s*(?:\d{4}\s+)?(?:digital(?:ly)?\s+)?remaster(?:ed)?(?:\s+(?:in\s+)?\d{4}|\s+version)*\s*$)""")
        private val apostrophes = Regex("['’‘ʼ`´]")
        private val accents = Regex("[\u0300-\u036F]")
        private val joined = Regex(" (?:and|x|vs) ")
        private val versionWord = Regex("\\b(live|remix|acoustic|unplugged|instrumental|karaoke|demo) version\\b")
        private val bandSuffix = Regex("^(?:the|his|her|friends|co|company|sons)\\b.*")
        private val letters = mapOf('ø' to "o", 'ł' to "l", 'đ' to "d", 'ß' to "ss", 'æ' to "ae", 'œ' to "oe", 'ı' to "i")
        private val code = Regex("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}")
        fun romanized(title: String): String? {
            val parts = clean(title).split(" - ")
            if (parts.size != 2 || otherVersion.containsMatchIn(title.lowercase())) return null
            fun latin(char: Char) = Character.UnicodeScript.of(char.code) == Character.UnicodeScript.LATIN
            val (native, roman) = parts
            return roman.trim().takeIf {
                native.any(Char::isLetter) && native.none(::latin) && it.any(::latin) &&
                    it.all { char -> !char.isLetter() || latin(char) }
            }
        }

        fun clean(text: String) = text.replace(tags, " ").trim().replace(suffix, "").trim()
            .let { it.replace(remasters, " ").trim().ifEmpty { it } }

        private fun normalize(text: String): String {
            val plain = Normalizer.normalize(text.replace(apostrophes, ""), Normalizer.Form.NFKD)
                .replace(accents, "").lowercase().replace("&", " and ")
            val latin = buildString { for (char in plain) append(letters[char] ?: char) }
            return Normalizer.normalize(latin, Normalizer.Form.NFKC).replace(punctuation, " ").trim()
        }

        private fun oneVowelApart(a: String, b: String): Boolean {
            val (long, short) = if (a.length > b.length) a to b else b to a
            if (long.length != short.length + 1) return false
            return long.indices.any { long[it] in "aeiouyh" && long.removeRange(it, it + 1) == short }
        }

        private fun sounds(title: String) = joinedUp(title).replace("aa", "a").replace("ee", "i").replace("oo", "u")
            .replace("w", "v").replace(softH, "")

        private fun withoutAlbum(title: String, album: String): String {
            val name = normalize(clean(album))
            if (name.isBlank() || otherVersion.containsMatchIn(name)) return title
            val suffix = title.substringAfterLast(" - ", "")
            if (suffix.isNotEmpty() && normalize(suffix) == name && !versionTags.containsMatchIn(name))
                return title.substringBeforeLast(" - ")
            if (' ' !in name) return title
            return title.replace(bracket) { if (normalize(it.groupValues[1]) == name) " " else it.value }.trim().ifEmpty { title }
        }

        private fun joinedUp(name: String) = name.removePrefix("the ").replace(" ", "")

        private fun members(name: String): List<String> {
            val parts = name.split(joined)
            return if (parts.drop(1).any(bandSuffix::matches)) parts.drop(1) else parts
        }

        fun of(song: MediaMetadata) = of(song.title, song.artists.joinToString(";") { it.name },
            song.duration, song.album?.title.orEmpty(), song.isrc, song.explicit)

        fun of(title: String, artist: String, seconds: Int, album: String = "", isrc: String? = null, explicit: Boolean? = null): Recording {
            val artists = credits.split(artist).map { normalize(it.replace(channel, "")) }.filter(String::isNotEmpty).distinct()
            return Recording(normalize(clean(withoutAlbum(title, album))).replace(versionWord, "$1"), artists.firstOrNull().orEmpty(), seconds, artists.drop(1),
                normalize(clean(album)), isrc?.trim()?.uppercase()?.replace("-", "")?.takeIf(code::matches),
                remasters.containsMatchIn(title), when {
                    explicitTag.containsMatchIn(title) -> true
                    cleanTag.containsMatchIn(title) -> false
                    else -> explicit
                }).also { it.roman = romanized(title)?.let(::normalize) }
        }
    }
}

internal data class FlacInfo(val rate: Int, val bits: Int, val samples: Long, val bytes: Long? = null, val provider: String? = null, val codec: String = "FLAC") {
    val qualityRank: Long
        get() = bits.toLong() * 1_000_000L + rate.toLong() + if (codec == "FLAC") 1L else 0L

    companion object {
        const val HEADER_SIZE = 42

        fun alac(config: ByteArray, rate: Int, durationUs: Long, expected: Int): FlacInfo? {
            val offset = config.size - 24
            if (offset < 0 || rate !in 8000..384000 || durationUs <= 0 ||
                (expected > 0 && abs(durationUs - expected * 1_000_000L) > 2_000_000L)
            ) return null
            val depth = config[offset + 5].toInt() and 0xFF
            val channels = config[offset + 9].toInt() and 0xFF
            val actualRate = java.nio.ByteBuffer.wrap(config, offset + 20, 4).int
            if (actualRate != rate || depth !in listOf(16, 20, 24, 32) || channels !in 1..8) return null
            return FlacInfo(rate, depth, durationUs * rate / 1_000_000, codec = "ALAC")
        }

        fun parse(header: ByteArray, duration: Int): FlacInfo? {
            if (header.size < HEADER_SIZE || header.decodeToString(0, 4) != "fLaC" ||
                header[4].toInt() and 127 != 0 || header[5].toInt() != 0 ||
                header[6].toInt() != 0 || header[7].toInt() != 34
            ) return null
            var packed = 0L
            for (i in 18..25) packed = (packed shl 8) or (header[i].toLong() and 255)
            val rate = (packed ushr 44).toInt()
            val bits = ((packed ushr 36).toInt() and 31) + 1
            val samples = packed and 0xfffffffffL
            if (rate !in 8000..384000 || bits !in 8..32 || samples == 0L ||
                (duration > 0 && abs(samples - duration.toLong() * rate) > 3L * rate)
            ) return null
            return FlacInfo(rate, bits, samples)
        }

        fun alacFromMp4Prefix(data: ByteArray, duration: Int): FlacInfo? {
            if (data.size < 32) return null
            val buf = java.nio.ByteBuffer.wrap(data)
            fun readBox(offset: Int, limit: Int): Triple<String, Int, Int>? {
                if (offset + 8 > limit) return null
                val rawSize = buf.getInt(offset).toLong() and 0xFFFFFFFFL
                val type = data.decodeToString(offset + 4, offset + 8)
                val (headerLen, boxEnd) = when (rawSize) {
                    0L -> 8 to limit
                    1L -> {
                        if (offset + 16 > limit) return null
                        val large = buf.getLong(offset + 8)
                        if (large < 16L || offset + large > limit && type !in mp4Containers) return null
                        16 to minOf(offset + large, limit.toLong()).toInt()
                    }
                    else -> {
                        if (rawSize < 8L || offset + rawSize > limit && type !in mp4Containers) return null
                        8 to minOf(offset + rawSize, limit.toLong()).toInt()
                    }
                }
                return Triple(type, offset + headerLen, boxEnd)
            }

            fun childBoxes(start: Int, end: Int): Sequence<Triple<String, Int, Int>> = sequence {
                var pos = start
                while (pos < end) {
                    val box = readBox(pos, end) ?: break
                    yield(box)
                    if (box.third <= pos) break
                    pos = box.third
                }
            }

            val top = childBoxes(0, data.size).toList()
            if (top.none { it.first == "ftyp" }) return null
            val moov = top.firstOrNull { it.first == "moov" } ?: return null
            for (trak in childBoxes(moov.second, moov.third)) {
                if (trak.first != "trak") continue
                val mdia = childBoxes(trak.second, trak.third).firstOrNull { it.first == "mdia" } ?: continue
                val mdhd = childBoxes(mdia.second, mdia.third).firstOrNull { it.first == "mdhd" } ?: continue
                val durationUs = run {
                    val p = mdhd.second
                    if (p + 20 > mdhd.third) return@run null
                    val version = data[p].toInt() and 0xFF
                    val (timescale, ticks) = if (version == 1) {
                        if (p + 32 > mdhd.third) return@run null
                        (buf.getInt(p + 20).toLong() and 0xFFFFFFFFL) to buf.getLong(p + 24)
                    } else if (version == 0) {
                        (buf.getInt(p + 12).toLong() and 0xFFFFFFFFL) to (buf.getInt(p + 16).toLong() and 0xFFFFFFFFL)
                    } else return@run null
                    if (timescale <= 0 || ticks <= 0) null else ticks * 1_000_000L / timescale
                } ?: continue
                val minf = childBoxes(mdia.second, mdia.third).firstOrNull { it.first == "minf" } ?: continue
                val stbl = childBoxes(minf.second, minf.third).firstOrNull { it.first == "stbl" } ?: continue
                val stsd = childBoxes(stbl.second, stbl.third).firstOrNull { it.first == "stsd" } ?: continue
                if (stsd.second + 8 > stsd.third) continue
                val entryCount = buf.getInt(stsd.second + 4)
                if (entryCount <= 0) continue
                for (entry in childBoxes(stsd.second + 8, stsd.third)) {
                    if (entry.first != "alac") continue
                    val childrenStart = entry.second + 28
                    if (childrenStart > entry.third) continue
                    val entryRate = ((buf.getInt(entry.second + 24).toLong() and 0xFFFFFFFFL) ushr 16).toInt()
                    val cookieBox = childBoxes(childrenStart, entry.third).firstOrNull { it.first == "alac" } ?: continue
                    val cookieSize = cookieBox.third - cookieBox.second
                    if (cookieSize < 24 || cookieSize > 128) continue
                    val cookie = data.copyOfRange(cookieBox.second, cookieBox.third)
                    val cookieRate = java.nio.ByteBuffer.wrap(cookie, cookie.size - 4, 4).int
                    val rate = if (cookieRate > 65_535) cookieRate else entryRate
                    alac(cookie, rate, durationUs, duration)?.let { return it }
                }
            }
            return null
        }

        private val mp4Containers = setOf("moov", "trak", "mdia", "minf", "stbl")

        fun lateMp4Index(data: ByteArray, total: Long): Long? {
            if (data.size < 16 || data.decodeToString(4, 8) != "ftyp") return null
            val buf = java.nio.ByteBuffer.wrap(data)
            var pos = 0L
            while (pos + 16 <= data.size) {
                val at = pos.toInt()
                if (data.decodeToString(at + 4, at + 8) == "moov") return null
                val raw = buf.getInt(at).toLong() and 0xFFFFFFFFL
                val size = if (raw == 1L) buf.getLong(at + 8) else raw
                if (size < 8 || size > total - pos) return null
                pos += size
            }
            return pos.takeIf { it > data.size && it < total - 8 }
        }

        fun alacFromLateIndex(data: ByteArray, index: ByteArray, duration: Int): FlacInfo? {
            val typeSize = java.nio.ByteBuffer.wrap(data).int
            if (typeSize !in 8..data.size) return null
            return alacFromMp4Prefix(data.copyOf(typeSize) + index, duration)
        }

        fun needsMoreMp4Prefix(data: ByteArray): Boolean {
            if (data.size < 16 || data.decodeToString(4, 8) != "ftyp") return false
            val buf = java.nio.ByteBuffer.wrap(data)
            var pos = 0
            while (pos + 8 <= data.size) {
                val raw = buf.getInt(pos).toLong() and 0xFFFFFFFFL
                val type = data.decodeToString(pos + 4, pos + 8)
                val size = when (raw) {
                    1L -> if (pos + 16 <= data.size) buf.getLong(pos + 8) else return true
                    0L -> return true
                    else -> raw
                }
                if (type == "moov") return pos + size > data.size
                if (size < 8 || pos + size > data.size) return type == "mdat" || false
                pos += size.toInt()
            }
            return true
        }

        fun aacFromMp4Prefix(data: ByteArray, duration: Int): FlacInfo? {
            if (data.size < 32) return null
            val buf = java.nio.ByteBuffer.wrap(data)
            fun readBox(offset: Int, limit: Int): Triple<String, Int, Int>? {
                if (offset + 8 > limit) return null
                val rawSize = buf.getInt(offset).toLong() and 0xFFFFFFFFL
                val type = data.decodeToString(offset + 4, offset + 8)
                val (headerLen, boxEnd) = when (rawSize) {
                    0L -> 8 to limit
                    1L -> {
                        if (offset + 16 > limit) return null
                        val large = buf.getLong(offset + 8)
                        if (large < 16L || offset + large > limit) return null
                        16 to (offset + large).toInt()
                    }
                    else -> {
                        if (rawSize < 8L || offset + rawSize > limit) return null
                        8 to (offset + rawSize).toInt()
                    }
                }
                return Triple(type, offset + headerLen, boxEnd)
            }

            fun childBoxes(start: Int, end: Int): Sequence<Triple<String, Int, Int>> = sequence {
                var pos = start
                while (pos < end) {
                    val box = readBox(pos, end) ?: break
                    yield(box)
                    if (box.third <= pos) break
                    pos = box.third
                }
            }

            val top = childBoxes(0, data.size).toList()
            if (top.none { it.first == "ftyp" }) return null
            val moov = top.firstOrNull { it.first == "moov" } ?: return null
            for (trak in childBoxes(moov.second, moov.third)) {
                if (trak.first != "trak") continue
                val mdia = childBoxes(trak.second, trak.third).firstOrNull { it.first == "mdia" } ?: continue
                val mdhd = childBoxes(mdia.second, mdia.third).firstOrNull { it.first == "mdhd" } ?: continue
                val durationUs = run {
                    val p = mdhd.second
                    if (p + 20 > mdhd.third) return@run null
                    val version = data[p].toInt() and 0xFF
                    val (timescale, ticks) = if (version == 1) {
                        if (p + 32 > mdhd.third) return@run null
                        (buf.getInt(p + 20).toLong() and 0xFFFFFFFFL) to buf.getLong(p + 24)
                    } else if (version == 0) {
                        (buf.getInt(p + 12).toLong() and 0xFFFFFFFFL) to (buf.getInt(p + 16).toLong() and 0xFFFFFFFFL)
                    } else return@run null
                    if (timescale <= 0 || ticks <= 0) null else ticks * 1_000_000L / timescale
                } ?: continue
                if (duration > 0 && abs(durationUs - duration * 1_000_000L) > 2_000_000L) continue
                val minf = childBoxes(mdia.second, mdia.third).firstOrNull { it.first == "minf" } ?: continue
                val stbl = childBoxes(minf.second, minf.third).firstOrNull { it.first == "stbl" } ?: continue
                val stsd = childBoxes(stbl.second, stbl.third).firstOrNull { it.first == "stsd" } ?: continue
                if (stsd.second + 8 > stsd.third) continue
                if (buf.getInt(stsd.second + 4) <= 0) continue
                for (entry in childBoxes(stsd.second + 8, stsd.third)) {
                    if (entry.first != "mp4a") continue
                    if (entry.second + 28 > entry.third) continue
                    val entryRate = ((buf.getInt(entry.second + 24).toLong() and 0xFFFFFFFFL) ushr 16).toInt()
                    if (entryRate !in 8_000..96_000) continue
                    return FlacInfo(entryRate, 0, durationUs * entryRate / 1_000_000, codec = "AAC")
                }
            }
            return null
        }

        fun parseAny(header: ByteArray, duration: Int, acceptAlac: Boolean = true): FlacInfo? =
            parse(header, duration) ?: if (acceptAlac) alacFromMp4Prefix(header, duration) else null
    }
}
