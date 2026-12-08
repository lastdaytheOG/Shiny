package com.shiny.music.ui.menu

import android.content.Context
import com.music.innertube.models.Artist
import com.music.innertube.models.SongItem
import com.music.innertube.pages.SearchResult
import com.music.innertube.pages.SearchSummaryPage
import com.shiny.music.discover.ChartText
import com.shiny.music.search.SearchKind
import com.shiny.music.search.SearchText
import com.shiny.music.search.searchKind
import com.shiny.music.spotifyimport.SpotifyTrackMeta
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

@Serializable
internal data class VersionOriginMeta(
    val title: String,
    val artist: String,
    val durationSec: Int = -1,
)

/**
 * Remembers the original canonical title/artist across non-Spotify version switches so picking a
 * channel-credited upload or music video does not break opening "Choose different version" again.
 */
internal object VersionOriginStore {
    private const val FILE = "version_origins.json"
    private const val MAX_ENTRIES = 2_000
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), VersionOriginMeta.serializer())
    private val memory = ConcurrentHashMap<String, VersionOriginMeta>()

    @Volatile
    private var loadedDir: String? = null

    private fun ensureLoaded(context: Context) {
        val dir = context.filesDir.absolutePath
        if (loadedDir == dir) return
        synchronized(this) {
            if (loadedDir == dir) return
            val file = File(context.filesDir, FILE)
            val stored = runCatching {
                if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyMap()
            }.getOrNull().orEmpty()
            stored.forEach { (id, meta) -> memory.putIfAbsent(id, meta) }
            loadedDir = dir
        }
    }

    fun get(context: Context, videoId: String, currentTitle: String? = null): VersionOriginMeta? {
        if (videoId.isBlank()) return null
        ensureLoaded(context)
        val stored = memory[videoId] ?: return null
        if (!currentTitle.isNullOrBlank() && !titlesShareCore(stored.title, currentTitle)) {
            return null
        }
        return stored
    }

    fun recordSwitch(
        context: Context,
        oldSongId: String,
        newSongId: String,
        oldTitle: String,
        oldArtist: String,
        oldDurationSec: Int,
        newTitle: String = "",
    ) {
        if (newSongId.isBlank() || newSongId.startsWith("content://")) return
        ensureLoaded(context)

        val inherited = if (oldSongId.isNotBlank()) memory[oldSongId] else null
        val cleanOldArtists = splitArtistDisplayNames(oldArtist)
        val candidateMeta = when {
            inherited != null && (newTitle.isBlank() || titlesShareCore(inherited.title, newTitle)) -> inherited
            oldTitle.isNotBlank() && cleanOldArtists.isNotEmpty() -> VersionOriginMeta(
                title = stripVersionTitle(oldTitle),
                artist = cleanOldArtists.joinToString(", "),
                durationSec = oldDurationSec,
            )
            else -> null
        } ?: return

        memory[newSongId] = candidateMeta
        if (oldSongId.isNotBlank() && !oldSongId.startsWith("content://")) {
            memory.putIfAbsent(oldSongId, candidateMeta)
        }
        save(context)
    }

    private fun save(context: Context) {
        val snapshot = memory.entries.take(MAX_ENTRIES).associate { it.key to it.value }
        runCatching {
            val file = File(context.filesDir, FILE)
            val tmp = File(context.filesDir, "$FILE.tmp")
            tmp.writeText(json.encodeToString(serializer, snapshot))
            tmp.renameTo(file) || run { file.delete(); tmp.renameTo(file) }
        }
    }
}

internal data class VersionQuerySpec(
    val baseRefTitle: String,
    val rawTitle: String,
    val primaryArtist: String,
    val primaryQuery: String,
    val rawRefQuery: String,
    val altArtistQueries: List<String>,
    val hintQuery: String,
    val currentQuery: String,
    val broadTitleQuery: String,
    val shouldRunBroadUpfront: Boolean,
    val referenceArtists: List<String>,
    val expectedArtists: List<String>,
    val targetTitleVariants: List<String>,
    val referenceDurationSec: Int,
    val albumName: String?,
)

internal data class VersionFetchResult(
    val items: List<SongItem>,
    val continuations: List<String>,
    val referenceDurationSec: Int,
    val failed: Boolean = false,
)

private val BRACKET_TAG_REGEX = Regex("""\s*([(\[【{][^)\]】}]*[)\]】}])""")
private val BRACKET_CAPTURE_REGEX = Regex("""[({\[【]\s*([^)\]}】]+?)\s*[)}\]】]""")
private val PIPE_SUFFIX_REGEX = Regex("""\s*(?:\||｜|//)\s*.+$""")
private val FEAT_SUFFIX_REGEX = Regex("""\s+(?:\(|\[)?\b(?:feat|ft|featuring)\.?\b.*$""", RegexOption.IGNORE_CASE)
private val VERSION_DASH_REGEX = Regex(
    """\s+[-–—]\s+(?:(?:\S+\s+){0,3}?(?:remaster(?:ed)?|live|acoustic|unplugged|remix(?:ed)?|rmx|mix|flip|rework|edit|vip|cover|reprise|mashup|slowed(?:\s*(?:&|and|\+|/)?\s*reverb(?:ed)?)?|reverb(?:ed)?|sped\s+up|speed\s+up|nightcore|daycore|lofi|lo[-\s]?fi|karaoke|instrumental|demo|deluxe(?:\s+edition)?|bonus\s+track|version|ver|edition|anniversary|mono|stereo|8d(?:\s+audio)?|bass\s+boosted|visualizer|lyric(?:s)?(?:\s+video)?|music\s+video|official\s+(?:music\s+)?(?:video|audio|visualizer)|full\s+(?:song|video|audio)|topic|ost|soundtrack)\b.*|(?:at\s+\S.*|from\s+.+|clean|explicit|audio|video))$""",
    RegexOption.IGNORE_CASE,
)
private val VERSION_SUFFIX_REGEX = Regex(
    """\s+(?:slowed(?:\s*(?:&|and|\+|/)?\s*reverb(?:ed)?)?|reverb(?:ed)?|sped\s+up|speed\s+up|nightcore|daycore|lofi|lo[-\s]?fi|remix(?:ed)?|rmx|cover|karaoke|instrumental|acoustic|unplugged|reprise|mashup|remaster(?:ed)?|8d(?:\s+audio)?|bass\s+boosted|(?:female|male|sad|duet|piano|violin|guitar|orchestral)\s+version|(?:radio|single|album|extended|original)\s+(?:edit|version|mix)|official\s+(?:music\s+)?(?:video|audio|lyric(?:s)?(?:\s+video)?|visualizer)|lyric(?:s)?\s+video|full\s+(?:song|video|audio)|music\s+video)(?:\s+.*)?$""",
    RegexOption.IGNORE_CASE,
)
private val DASH_SPLIT_REGEX = Regex("""\s+[-–—]\s+""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|·|•|;|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)\s*""", RegexOption.IGNORE_CASE)
private val ARTIST_AMP_SPLIT_REGEX = Regex("""\s*(?:,|·|•|;|&|\bx\b|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)\s*""", RegexOption.IGNORE_CASE)
private val CHANNEL_SUFFIX_REGEX = Regex("""(?:\s*-\s*topic|\s+official|\s+music|\s+channel|\s+records)+$""", RegexOption.IGNORE_CASE)
private val VEVO_SUFFIX_REGEX = Regex("""vevo$""", RegexOption.IGNORE_CASE)
private val VIEW_COUNT_REGEX = Regex("""^\d+(?:[.,]\d+)?\s*[KMBkmb]?\s+views?$""", RegexOption.IGNORE_CASE)
private val PLAY_COUNT_REGEX = Regex("""^\d+(?:[.,]\d+)?\s*[KMBkmb]?\s+plays?$""", RegexOption.IGNORE_CASE)
private val CLOCK_REGEX = Regex("""^\d+(?::\d{2}){1,2}$""")
private val VERSION_YEAR_TOKEN_REGEX = Regex("""(?:19|20)\d{2}""")
private val COVER_HINT_WORDS = setOf(
    "cover", "violin", "piano", "cello", "guitar", "flute", "saxophone",
    "karaoke", "instrumental", "tribute", "remix", "version", "slowed",
    "reverb", "sped", "speed", "nightcore", "lofi", "unplugged", "acoustic", "live",
)
private val BRACKET_NOISE_WORDS = setOf(
    "official", "video", "audio", "lyrics", "lyric", "visualizer", "mv", "hd", "4k",
    "remaster", "remastered", "explicit", "clean", "feat", "ft", "featuring",
    "with", "full", "song", "music", "edit", "mix", "mixtape", "ost", "soundtrack",
    "from", "deluxe", "edition", "bonus", "track", "single", "album", "original",
    "mono", "stereo", "demo", "session", "sessions", "concert", "tour",
)
private val DERIVATIVE_VERSION_WORDS = setOf(
    "slowed", "reverb", "reverbed", "sped", "speed", "nightcore", "daycore",
    "lofi", "remix", "rmx", "mix", "flip", "rework", "edit", "vip", "cover",
    "karaoke", "instrumental", "acoustic", "unplugged", "live", "remaster",
    "remastered", "8d", "mashup", "reprise", "visualizer", "lyrics", "lyric",
    "extended", "piano", "violin", "guitar", "orchestral", "female", "male",
)
private val LABEL_CHANNEL_TOKENS = setOf(
    "t series", "tseries", "sony music india", "sony music", "zee music company",
    "zee music", "yrf", "tips official", "saregama", "speed records", "desimusicfactory",
    "desi music factory", "t series apna punjab", "atlantic records", "warner music",
    "universal music", "republic records", "interscope", "columbia records",
    "7clouds", "trap nation", "chill nation", "cloudkid", "mrsuicidesheep",
    "proximity", "unique vibes", "lyrics", "lyric",
)

private val WIDE_FOLD_MAP = mapOf(
    '（' to '(', '）' to ')', '［' to '[', '］' to ']',
    '【' to '[', '】' to ']', '｛' to '{', '｝' to '}',
    '｜' to '|', '–' to '-', '—' to '-', '－' to '-',
)

private fun foldWideTitle(raw: String): String = buildString(raw.length) {
    for (c in raw) append(WIDE_FOLD_MAP[c] ?: c)
}

internal fun isBogusArtistToken(token: String): Boolean {
    val trimmed = token.trim()
    if (trimmed.isBlank()) return true
    val lower = trimmed.lowercase()
    return VIEW_COUNT_REGEX.matches(trimmed) ||
        PLAY_COUNT_REGEX.matches(trimmed) ||
        CLOCK_REGEX.matches(trimmed) ||
        lower == "<unknown>" ||
        lower == "unknown" ||
        lower == "unknown artist" ||
        lower == "various artists"
}

internal fun sanitizeArtists(artists: List<Artist>): List<Artist> =
    artists.filter { !isBogusArtistToken(it.name) }

internal fun splitArtistDisplayNames(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return raw.split(ARTIST_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.isNotBlank() && !isBogusArtistToken(it) }
        .distinct()
}

private fun splitArtistAmpNames(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return raw.split(ARTIST_AMP_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.isNotBlank() && !isBogusArtistToken(it) }
        .distinct()
}

internal fun stripVersionTitle(raw: String): String {
    val folded = foldWideTitle(raw).trim()
    if (folded.isEmpty()) return ""
    var stripped = folded
        .replace(PIPE_SUFFIX_REGEX, "")
        .replace(BRACKET_TAG_REGEX, " ")
        .replace(FEAT_SUFFIX_REGEX, "")
        .replace(VERSION_DASH_REGEX, "")
        .replace(VERSION_SUFFIX_REGEX, "")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
    // Repeated pass in case both a dash tag and trailing suffix/bracket stacked.
    val secondPass = stripped
        .replace(BRACKET_TAG_REGEX, " ")
        .replace(VERSION_DASH_REGEX, "")
        .replace(VERSION_SUFFIX_REGEX, "")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
    if (secondPass.isNotBlank()) stripped = secondPass
    return stripped.ifBlank { folded }
}

private fun cleanArtistChannelName(raw: String): String =
    raw.trim()
        .replace(CHANNEL_SUFFIX_REGEX, "")
        .replace(VEVO_SUFFIX_REGEX, "")
        .trim()
        .ifBlank { raw.trim() }

private fun normalizeArtistKey(raw: String): String =
    ChartText.nameKey(cleanArtistChannelName(raw))

private fun artistWordTokens(key: String): List<String> =
    SearchText.tokens(key).filter { it !in SearchText.STOP && it.isNotEmpty() }

private enum class ArtistClosenessTier {
    NONE,
    TITLE_ONLY,
    WEAK_TOKEN,
    CLOSE_VARIANT,
    EXACT_CO_ARTIST,
    EXACT_PRIMARY_OR_SUPERSET,
    EXACT_FULL_MATCH,
}

private data class ArtistCloseness(
    val tier: ArtistClosenessTier,
    val score: Double,
    val matchedFromRealArtist: Boolean,
)

private fun artistsEqualOrVariant(expectedKey: String, actualKey: String): Double {
    if (expectedKey.isEmpty() || actualKey.isEmpty()) return 0.0
    if (ChartText.sameName(expectedKey, actualKey)) return 1.0

    val expectedTokens = artistWordTokens(expectedKey)
    val actualTokens = artistWordTokens(actualKey)
    if (expectedTokens.isEmpty() || actualTokens.isEmpty()) return 0.0

    if (expectedTokens == actualTokens) return 0.98

    val (shortTokens, longTokens) = if (expectedTokens.size <= actualTokens.size) {
        expectedTokens to actualTokens
    } else {
        actualTokens to expectedTokens
    }
    val shortTotalLen = shortTokens.sumOf { it.length }
    val allShortTokensInLong = shortTokens.all { s -> longTokens.any { it == s } }
    if (allShortTokensInLong && (shortTokens.size >= 2 || shortTotalLen >= 4)) {
        return 0.75 + 0.20 * (shortTokens.size.toDouble() / longTokens.size.toDouble())
    }

    // Tight typo / spacing tolerance for artists >= 5 chars (e.g. "TheWeeknd" vs "The Weeknd").
    val compactA = expectedKey.replace(" ", "")
    val compactB = actualKey.replace(" ", "")
    if (compactA == compactB) return 0.96
    if (compactA.length >= 5 && compactB.length >= 5 && abs(compactA.length - compactB.length) <= 1) {
        if (SearchText.distance(compactA, compactB, 1) <= 1) return 0.85
    }

    // Shared substantial artist word (only for multi-word names sharing a real surname/first name >= 4 chars).
    val sharedSubstantial = expectedTokens.count { t -> t.length >= 4 && t in actualTokens }
    if (sharedSubstantial > 0 && (expectedTokens.size > 1 || actualTokens.size > 1)) {
        val union = (expectedTokens.toSet() union actualTokens.toSet()).size.coerceAtLeast(1)
        return 0.40 + 0.35 * (sharedSubstantial.toDouble() / union)
    }

    return 0.0
}

private fun artistPresentInTitle(artistKey: String, titleTokens: List<String>, titleCompact: String): Boolean {
    if (artistKey.isEmpty() || titleTokens.isEmpty()) return false
    val artistTokens = artistWordTokens(artistKey)
    if (artistTokens.isEmpty()) return false
    if (artistTokens.size >= 2) {
        if (artistTokens.all { it in titleTokens }) return true
    } else {
        val single = artistTokens.first()
        if (single in titleTokens && (single.length >= 3 || titleTokens.size >= 2)) return true
    }
    val artistCompact = artistKey.replace(" ", "")
    return artistCompact.length >= 5 && artistCompact in titleCompact
}

private fun evaluateArtistCloseness(
    candidateArtistsRaw: List<String>,
    candidateTitleRaw: String,
    referenceArtistsRaw: List<String>,
    fallbackArtistsRaw: List<String>,
    candidateKind: SearchKind,
): ArtistCloseness {
    val refKeys = referenceArtistsRaw.map(::normalizeArtistKey).filter { it.isNotEmpty() }.distinct()
    val refAmpKeys = referenceArtistsRaw.flatMap(::splitArtistAmpNames).map(::normalizeArtistKey).filter { it.isNotEmpty() }.distinct()
    val fallbackKeys = fallbackArtistsRaw.map(::normalizeArtistKey).filter { it.isNotEmpty() && it !in refKeys }.distinct()
    val candKeys = candidateArtistsRaw
        .flatMap { name -> listOf(name) + splitArtistDisplayNames(name) + splitArtistAmpNames(name) }
        .map(::normalizeArtistKey)
        .filter { it.isNotEmpty() }
        .distinct()

    val candPrimaryRaw = candidateArtistsRaw.filterNot(::isBogusArtistToken)
    val candStrictKeys = candPrimaryRaw
        .flatMap(::splitArtistDisplayNames)
        .map(::normalizeArtistKey)
        .filter { it.isNotEmpty() }
        .distinct()
    val candAmpKeys = candPrimaryRaw
        .flatMap(::splitArtistAmpNames)
        .map(::normalizeArtistKey)
        .filter { it.isNotEmpty() }
        .distinct()

    fun matchAgainst(expectedKeys: List<String>, expectedAmpKeys: List<String>, weightScale: Double): ArtistCloseness? {
        if (expectedKeys.isEmpty()) return null
        val perExpectedBest = expectedKeys.map { exp ->
            candKeys.maxOfOrNull { cand -> artistsEqualOrVariant(exp, cand) } ?: 0.0
        }
        val strongMatches = perExpectedBest.count { it >= 0.88 }
        val moderateMatches = perExpectedBest.count { it >= 0.65 }
        val primarySimilarity = perExpectedBest.firstOrNull() ?: 0.0

        val exactDirectSet = candStrictKeys.isNotEmpty() &&
            candStrictKeys.size == expectedKeys.size &&
            expectedKeys.all { exp -> candStrictKeys.any { ChartText.sameName(exp, it) } }
        val exactAmpSet = candAmpKeys.isNotEmpty() &&
            candAmpKeys.size == expectedAmpKeys.size &&
            expectedAmpKeys.all { exp -> candAmpKeys.any { ChartText.sameName(exp, it) } }
        val exactSet = exactDirectSet || exactAmpSet

        if (exactSet) {
            val sameLeadOrder = ChartText.sameName(expectedKeys.first(), candStrictKeys.first())
            val hasChannelDecorator = candPrimaryRaw.any {
                CHANNEL_SUFFIX_REGEX.containsMatchIn(it) || VEVO_SUFFIX_REGEX.containsMatchIn(it)
            }
            val score = (100.0 + (if (sameLeadOrder) 3.0 else 0.0) + (if (!hasChannelDecorator) 2.0 else 0.0)) * weightScale
            return ArtistCloseness(ArtistClosenessTier.EXACT_FULL_MATCH, score, true)
        }

        if (strongMatches == expectedKeys.size || (primarySimilarity >= 0.90 && strongMatches >= 1)) {
            val coverage = strongMatches.toDouble() / expectedKeys.size
            val penaltyForExtra = (candStrictKeys.size - expectedKeys.size).coerceAtLeast(0) * 1.5
            val score = (88.0 + coverage * 8.0 - penaltyForExtra.coerceAtMost(6.0)) * weightScale
            return ArtistCloseness(ArtistClosenessTier.EXACT_PRIMARY_OR_SUPERSET, score, true)
        }

        if (strongMatches >= 1) {
            val coverage = strongMatches.toDouble() / expectedKeys.size
            val score = (74.0 + coverage * 10.0) * weightScale
            return ArtistCloseness(ArtistClosenessTier.EXACT_CO_ARTIST, score, true)
        }

        if (moderateMatches >= 1) {
            val bestSim = perExpectedBest.maxOrNull() ?: 0.0
            val score = (60.0 + bestSim * 12.0) * weightScale
            return ArtistCloseness(ArtistClosenessTier.CLOSE_VARIANT, score, true)
        }

        val maxWeak = perExpectedBest.maxOrNull() ?: 0.0
        if (maxWeak >= 0.45) {
            return ArtistCloseness(ArtistClosenessTier.WEAK_TOKEN, (28.0 + maxWeak * 14.0) * weightScale, true)
        }

        return null
    }

    val directRef = matchAgainst(refKeys, refAmpKeys, 1.0)
    if (directRef != null && directRef.tier >= ArtistClosenessTier.CLOSE_VARIANT) {
        return directRef
    }

    val fallbackAmpKeys = fallbackArtistsRaw.flatMap(::splitArtistAmpNames).map(::normalizeArtistKey).filter { it.isNotEmpty() }.distinct()
    val directFallback = matchAgainst(fallbackKeys, fallbackAmpKeys, 0.72)
    val bestDirect = listOfNotNull(directRef, directFallback).maxByOrNull { it.score }
    if (bestDirect != null) return bestDirect

    // Check if the artist is credited inside the track/video title (e.g. "Artist - Song (Lyrics)" uploaded by a channel).
    val titleCanon = SearchText.canonical(candidateTitleRaw)
    val titleTokens = SearchText.tokens(titleCanon)
    val titleCompact = titleCanon.replace(" ", "")
    val refInTitleCount = refKeys.count { artistPresentInTitle(it, titleTokens, titleCompact) }
    if (refInTitleCount > 0) {
        val ratio = refInTitleCount.toDouble() / refKeys.size
        val kindBase = if (candidateKind == SearchKind.MusicVideo) 46.0 else 40.0
        return ArtistCloseness(ArtistClosenessTier.TITLE_ONLY, kindBase + ratio * 8.0, false)
    }

    val fallbackInTitleCount = fallbackKeys.count { artistPresentInTitle(it, titleTokens, titleCompact) }
    if (fallbackInTitleCount > 0) {
        return ArtistCloseness(ArtistClosenessTier.TITLE_ONLY, 30.0, false)
    }

    return ArtistCloseness(ArtistClosenessTier.NONE, 0.0, false)
}

internal fun extractBracketHintArtist(rawTitle: String, currentArtist: String): String {
    val currentCanon = SearchText.canonical(currentArtist)
    val hints = BRACKET_CAPTURE_REGEX.findAll(foldWideTitle(rawTitle))
        .map { it.groupValues[1].trim() }
        .mapNotNull { inside ->
            val words = inside.split(MULTI_SPACE_REGEX)
                .filter { w ->
                    val low = w.lowercase().replace(Regex("""[^a-z0-9]"""), "")
                    low.isNotEmpty() && low !in BRACKET_NOISE_WORDS && low !in COVER_HINT_WORDS
                }
            words.joinToString(" ").takeIf { it.isNotBlank() }
        }
        .filter { SearchText.canonical(it) != currentCanon }
        .toList()
    return hints.firstOrNull().orEmpty()
}

private fun splitTitleDashSides(rawTitle: String, knownArtists: List<String>): Pair<String, String?> {
    val folded = foldWideTitle(rawTitle).replace(PIPE_SUFFIX_REGEX, "").trim()
    val noBrackets = folded.replace(BRACKET_TAG_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
    val match = DASH_SPLIT_REGEX.find(noBrackets) ?: return stripVersionTitle(rawTitle) to null
    val left = noBrackets.substring(0, match.range.first).trim()
    val right = noBrackets.substring(match.range.last + 1).trim()
    if (left.isEmpty() || right.isEmpty()) return stripVersionTitle(rawTitle) to null

    // If right side itself is a version tag, normal stripping handles it cleanly.
    if (VERSION_DASH_REGEX.containsMatchIn(" - $right")) {
        return stripVersionTitle(rawTitle) to null
    }

    val knownKeys = knownArtists.map(::normalizeArtistKey).filter { it.isNotEmpty() }
    val leftKey = normalizeArtistKey(left)
    val rightKey = normalizeArtistKey(right)

    val leftMatchesKnown = knownKeys.any { artistsEqualOrVariant(it, leftKey) >= 0.70 }
    val rightMatchesKnown = knownKeys.any { artistsEqualOrVariant(it, rightKey) >= 0.70 }

    return when {
        leftMatchesKnown && !rightMatchesKnown -> stripVersionTitle(right) to left
        rightMatchesKnown && !leftMatchesKnown -> stripVersionTitle(left) to right
        else -> {
            // Heuristic for "Artist - Song (Official Video)" when uploader artist was a channel/label.
            val leftWords = SearchText.tokens(leftKey)
            val rightWords = SearchText.tokens(SearchText.canonical(stripVersionTitle(right)))
            if (leftWords.size in 1..4 && rightWords.isNotEmpty() && rightWords.none { it in COVER_HINT_WORDS }) {
                stripVersionTitle(right) to left
            } else {
                stripVersionTitle(rawTitle) to null
            }
        }
    }
}

internal fun titlesShareCore(a: String, b: String): Boolean {
    val canonA = SearchText.canonical(stripVersionTitle(a))
    val canonB = SearchText.canonical(stripVersionTitle(b))
    if (canonA.isEmpty() || canonB.isEmpty()) return false
    if (canonA == canonB) return true
    val tokensA = SearchText.tokens(canonA).filter { it !in SearchText.STOP && it !in SearchText.NOISE }
    val tokensB = SearchText.tokens(canonB).filter { it !in SearchText.STOP && it !in SearchText.NOISE }
    if (tokensA.isEmpty() || tokensB.isEmpty()) return false
    return tokensA.toSet().intersect(tokensB.toSet()).isNotEmpty()
}

internal fun buildVersionQuerySpec(
    title: String,
    artist: String,
    albumName: String?,
    durationSec: Int,
    spotifyOrigin: SpotifyTrackMeta?,
    localOrigin: VersionOriginMeta?,
): VersionQuerySpec {
    val rawTitle = title.trim()
    val currentArtistsClean = splitArtistDisplayNames(artist)
    val currentPrimaryArtist = currentArtistsClean.firstOrNull().orEmpty()

    val validLocalOrigin = localOrigin?.takeIf { titlesShareCore(it.title, rawTitle) }

    val refTitle = spotifyOrigin?.title?.takeIf { it.isNotBlank() }
        ?: validLocalOrigin?.title?.takeIf { it.isNotBlank() }
        ?: rawTitle
    val refArtistsClean = when {
        spotifyOrigin?.artist?.isNotBlank() == true -> splitArtistDisplayNames(spotifyOrigin.artist)
        validLocalOrigin?.artist?.isNotBlank() == true -> splitArtistDisplayNames(validLocalOrigin.artist)
        else -> currentArtistsClean
    }

    val (dashStrippedCurrent, inferredTitleArtist) = splitTitleDashSides(
        rawTitle = rawTitle,
        knownArtists = (refArtistsClean + currentArtistsClean).distinct(),
    )
    val currentArtistLooksChannel = currentPrimaryArtist.isNotBlank() &&
        normalizeArtistKey(currentPrimaryArtist) in LABEL_CHANNEL_TOKENS
    val refLooksWeak = refArtistsClean.isEmpty() ||
        (spotifyOrigin == null && validLocalOrigin == null && currentArtistLooksChannel)

    val strippedRef = stripVersionTitle(refTitle)
    val baseRefTitle = if (spotifyOrigin == null && validLocalOrigin == null && dashStrippedCurrent.isNotBlank() && inferredTitleArtist != null) {
        val leftCanon = SearchText.canonical(inferredTitleArtist)
        if (currentArtistsClean.any { normalizeArtistKey(it) == leftCanon } || refLooksWeak) {
            dashStrippedCurrent
        } else {
            strippedRef
        }
    } else {
        strippedRef
    }

    val effectiveRefArtists = buildList {
        addAll(refArtistsClean)
        if (spotifyOrigin == null && validLocalOrigin == null && !inferredTitleArtist.isNullOrBlank()) {
            addAll(splitArtistDisplayNames(inferredTitleArtist))
        }
    }.distinct()

    val primaryArtist = effectiveRefArtists.firstOrNull().orEmpty()
    val refDurationSec = (spotifyOrigin?.durationMs?.div(1000))?.takeIf { it > 0 }
        ?: validLocalOrigin?.durationSec?.takeIf { it > 0 }
        ?: durationSec

    val bracketHint = extractBracketHintArtist(rawTitle, currentPrimaryArtist)
    val primaryQuery = listOf(baseRefTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" ").trim()
    val rawRefQuery = listOf(refTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" ").trim()
    val hintQuery = if (bracketHint.isNotBlank()) "$baseRefTitle $bracketHint".trim() else ""
    val currentQuery = if (spotifyOrigin != null || validLocalOrigin != null) {
        listOf(dashStrippedCurrent, currentPrimaryArtist).filter { it.isNotBlank() }.joinToString(" ").trim()
    } else {
        ""
    }

    val altArtistQueries = effectiveRefArtists
        .drop(1)
        .take(2)
        .map { coArtist -> listOf(baseRefTitle, coArtist).filter { it.isNotBlank() }.joinToString(" ").trim() }
        .filter { it.isNotBlank() && it != primaryQuery }
        .distinct()

    val titleVariants = listOf(baseRefTitle, strippedRef, dashStrippedCurrent)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()

    val expectedArtists = (effectiveRefArtists + currentArtistsClean + listOfNotNull(bracketHint.takeIf { it.isNotBlank() })).distinct()
    val allReferenceArtists = if (bracketHint.isNotBlank() && spotifyOrigin == null && validLocalOrigin == null) {
        (listOf(bracketHint) + effectiveRefArtists).distinct()
    } else {
        effectiveRefArtists.ifEmpty { expectedArtists }
    }

    val looksLikeCoverOrAlt = COVER_HINT_WORDS.any { rawTitle.contains(it, ignoreCase = true) }
    val shouldRunBroadUpfront = baseRefTitle.isNotBlank() &&
        baseRefTitle != primaryQuery &&
        (effectiveRefArtists.isEmpty() || refLooksWeak || (hintQuery.isBlank() && (looksLikeCoverOrAlt || (baseRefTitle.contains(" ") && baseRefTitle.length >= 12))))

    return VersionQuerySpec(
        baseRefTitle = baseRefTitle,
        rawTitle = rawTitle,
        primaryArtist = primaryArtist,
        primaryQuery = primaryQuery,
        rawRefQuery = rawRefQuery,
        altArtistQueries = altArtistQueries,
        hintQuery = hintQuery,
        currentQuery = currentQuery,
        broadTitleQuery = baseRefTitle,
        shouldRunBroadUpfront = shouldRunBroadUpfront,
        referenceArtists = allReferenceArtists,
        expectedArtists = expectedArtists,
        targetTitleVariants = titleVariants,
        referenceDurationSec = refDurationSec,
        albumName = albumName?.takeIf { it.isNotBlank() },
    )
}

internal fun SongItem.isReasonableVersionDuration(referenceSec: Int): Boolean {
    val d = duration ?: return true
    if (d <= 0) return true
    val maxAllowed = if (referenceSec > 0) maxOf(referenceSec * 4, 1800) else 1800
    val minAllowed = if (referenceSec > 30) 15 else 1
    return d in minAllowed..maxAllowed
}

internal fun SongItem.mergeRicher(other: SongItem): SongItem {
    val selfClean = artists.filterNot { isBogusArtistToken(it.name) }
    val otherClean = other.artists.filterNot { isBogusArtistToken(it.name) }
    val mergedArtists = when {
        selfClean.size >= otherClean.size && selfClean.isNotEmpty() -> selfClean
        otherClean.isNotEmpty() -> otherClean
        else -> artists.ifEmpty { other.artists }
    }
    return copy(
        artists = mergedArtists,
        album = album ?: other.album,
        duration = duration ?: other.duration,
        musicVideoType = musicVideoType ?: other.musicVideoType,
        thumbnail = thumbnail.ifBlank { other.thumbnail },
        explicit = explicit || other.explicit,
        libraryAddToken = libraryAddToken ?: other.libraryAddToken,
        libraryRemoveToken = libraryRemoveToken ?: other.libraryRemoveToken,
    )
}

private fun candidateCoreTitleVariants(
    candidateTitle: String,
    expectedArtistKeys: List<String>,
    candidateArtists: List<String>,
): List<String> {
    val variants = LinkedHashSet<String>()
    variants += stripVersionTitle(candidateTitle)

    val folded = foldWideTitle(candidateTitle).replace(PIPE_SUFFIX_REGEX, "").trim()
    val noBrackets = folded.replace(BRACKET_TAG_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
    val allKnownKeys = (expectedArtistKeys + candidateArtists.map(::normalizeArtistKey)).filter { it.isNotEmpty() }.distinct()
    DASH_SPLIT_REGEX.findAll(noBrackets).forEach { match ->
        val left = noBrackets.substring(0, match.range.first).trim()
        val right = noBrackets.substring(match.range.last + 1).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) {
            val leftKey = normalizeArtistKey(left)
            val rightKey = normalizeArtistKey(right)
            if (allKnownKeys.any { artistsEqualOrVariant(it, leftKey) >= 0.70 } ||
                rightKey.isNotEmpty() && !VERSION_DASH_REGEX.containsMatchIn(" - $right")
            ) {
                variants += stripVersionTitle(right)
            }
            if (allKnownKeys.any { artistsEqualOrVariant(it, rightKey) >= 0.70 }) {
                variants += stripVersionTitle(left)
            }
        }
    }
    return variants.filter { it.isNotBlank() }
}

private data class TitleMatchEvaluation(
    val matches: Boolean,
    val exactCore: Boolean,
    val score: Double,
)

private fun evaluateTitleMatch(
    candidateTitle: String,
    candidateArtists: List<String>,
    targetTitleVariants: List<String>,
    rawTargetTitle: String,
    expectedArtists: List<String>,
    albumName: String?,
): TitleMatchEvaluation {
    val expectedArtistKeys = expectedArtists.map(::normalizeArtistKey).filter { it.isNotEmpty() }
    val artistTokens = expectedArtistKeys
        .flatMap(::artistWordTokens)
        .filter { it !in SearchText.STOP && it !in SearchText.NOISE }
        .toSet()
    val albumTokens = albumName
        ?.let { SearchText.tokens(SearchText.canonical(it)) }
        .orEmpty()
        .filter { it !in SearchText.STOP && it !in SearchText.NOISE }
        .toSet()

    fun stripExtraTokens(tokens: List<String>, coreRequiredSize: Int): List<String> =
        tokens.filterNot { token ->
            token in SearchText.STOP ||
                token in SearchText.NOISE ||
                token in DERIVATIVE_VERSION_WORDS ||
                VERSION_YEAR_TOKEN_REGEX.matches(token) ||
                (token in artistTokens && tokens.size > coreRequiredSize)
        }

    val targetCores = targetTitleVariants.map { SearchText.canonical(it) }.filter { it.isNotEmpty() }.distinct()
    if (targetCores.isEmpty()) return TitleMatchEvaluation(false, false, 0.0)

    val rawTargetCanon = SearchText.canonical(rawTargetTitle)
    val candRawCanon = SearchText.canonical(candidateTitle)
    val candVariants = candidateCoreTitleVariants(candidateTitle, expectedArtistKeys, candidateArtists)
        .map { SearchText.canonical(it) }
        .filter { it.isNotEmpty() }
        .distinct()

    val isCleanCandidate = candVariants.any { it == candRawCanon } ||
        SearchText.tokens(candRawCanon).none { it in DERIVATIVE_VERSION_WORDS }

    for (tCore in targetCores) {
        for (cCore in candVariants) {
            if (cCore == tCore || cCore.replace(" ", "") == tCore.replace(" ", "")) {
                val rawBonus = when {
                    rawTargetCanon.isNotEmpty() && candRawCanon == rawTargetCanon -> 4.0
                    isCleanCandidate -> 3.0
                    else -> 0.0
                }
                return TitleMatchEvaluation(true, exactCore = true, score = 36.0 + rawBonus)
            }
        }
    }

    for (tCore in targetCores) {
        val rawTTokens = SearchText.tokens(tCore)
        val tFiltered = rawTTokens.filterNot { it in SearchText.STOP || it in SearchText.NOISE }
        val tClean = if (tFiltered.size > artistTokens.size) {
            stripExtraTokens(rawTTokens, coreRequiredSize = 1).ifEmpty { tFiltered }
        } else {
            tFiltered
        }
        if (tClean.isEmpty()) continue

        val tCleanSet = tClean.toSet()
        for (cCore in candVariants) {
            val rawCTokens = SearchText.tokens(cCore)
            val cClean = stripExtraTokens(rawCTokens, coreRequiredSize = tClean.size)
                .filterNot { token -> token in albumTokens && token !in tCleanSet && rawCTokens.size > tClean.size }
            if (cClean == tClean || (cClean.size == tClean.size && cClean.toSet() == tCleanSet)) {
                return TitleMatchEvaluation(true, exactCore = false, score = 30.0)
            }
        }
    }

    // Also allow candidate whose core contains the full ordered target sequence ONLY when any extra tokens
    // on candidate are known artist/album/derivative tokens (checked above), never random extra words like "Strangers".
    return TitleMatchEvaluation(false, false, 0.0)
}

internal fun SongItem.isSameSongVersion(
    spec: VersionQuerySpec,
    currentId: String,
    fromArtistScopedQuery: Boolean,
): Boolean {
    if (id == currentId) return true
    if (searchKind() == SearchKind.Unsupported) return false
    if (!isReasonableVersionDuration(spec.referenceDurationSec)) return false

    val cleanCandArtists = artists.map { it.name.trim() }.filter { it.isNotBlank() && !isBogusArtistToken(it) }
    val titleEval = evaluateTitleMatch(
        candidateTitle = title,
        candidateArtists = cleanCandArtists,
        targetTitleVariants = spec.targetTitleVariants,
        rawTargetTitle = spec.rawTitle,
        expectedArtists = spec.expectedArtists,
        albumName = spec.albumName,
    )
    if (!titleEval.matches) return false

    if (spec.expectedArtists.isEmpty()) {
        // E.g. local file with "<unknown>" artist — allow exact title matches.
        return true
    }

    val artistCloseness = evaluateArtistCloseness(
        candidateArtistsRaw = cleanCandArtists,
        candidateTitleRaw = title,
        referenceArtistsRaw = spec.referenceArtists,
        fallbackArtistsRaw = spec.expectedArtists,
        candidateKind = searchKind(),
    )

    if (artistCloseness.tier != ArtistClosenessTier.NONE) {
        return true
    }

    // If no expected artist appears in candidate artists OR title, reject unrelated songs by different artists!
    // Exception: official Music Video / tagged upload from an artist-scoped query with tight duration match
    // (covers label uploads like "Sony Music India" where the video title didn't repeat the singer's name).
    if (fromArtistScopedQuery && searchKind() != SearchKind.Song && titleEval.exactCore) {
        val refDur = spec.referenceDurationSec
        val candDur = duration ?: 0
        val tightDuration = refDur > 0 && candDur > 0 && abs(candDur - refDur) <= 15
        if (tightDuration && cleanCandArtists.any { normalizeArtistKey(it) in LABEL_CHANNEL_TOKENS }) {
            return true
        }
    }

    return false
}

internal fun scoreVersionCandidate(
    item: SongItem,
    spec: VersionQuerySpec,
    currentId: String,
    originalOrder: Int,
): Double {
    val cleanCandArtists = item.artists.map { it.name.trim() }.filter { it.isNotBlank() && !isBogusArtistToken(it) }

    val artistCloseness = evaluateArtistCloseness(
        candidateArtistsRaw = cleanCandArtists,
        candidateTitleRaw = item.title,
        referenceArtistsRaw = spec.referenceArtists,
        fallbackArtistsRaw = spec.expectedArtists,
        candidateKind = item.searchKind(),
    )

    val titleEval = evaluateTitleMatch(
        candidateTitle = item.title,
        candidateArtists = cleanCandArtists,
        targetTitleVariants = spec.targetTitleVariants,
        rawTargetTitle = spec.rawTitle,
        expectedArtists = spec.expectedArtists,
        albumName = spec.albumName,
    )

    val kindScore = when (item.searchKind()) {
        SearchKind.Song -> 16.0
        SearchKind.MusicVideo -> 9.0
        SearchKind.Video -> 2.0
        else -> 0.0
    }

    val refDur = spec.referenceDurationSec
    val itemDur = item.duration
    val durationScore = if (refDur > 0 && itemDur != null && itemDur > 0) {
        val diff = abs(itemDur - refDur)
        when {
            diff <= 3 -> 10.0
            diff <= 8 -> 7.0
            diff <= 20 -> 4.0
            diff <= 45 -> 1.0
            diff > 120 -> -8.0
            else -> 0.0
        }
    } else {
        0.0
    }

    val currentTieBreak = if (item.id == currentId) 3.5 else 0.0
    val orderTieBreak = -originalOrder * 0.02
    return artistCloseness.score + titleEval.score + kindScore + durationScore + currentTieBreak + orderTieBreak
}

internal fun buildVersionFetchResult(
    spec: VersionQuerySpec,
    currentItem: SongItem?,
    songsPrimary: SearchResult? = null,
    videosPrimary: SearchResult? = null,
    summary: SearchSummaryPage? = null,
    rawSongs: SearchResult? = null,
    hintSongs: SearchResult? = null,
    hintVideos: SearchResult? = null,
    currentSongs: SearchResult? = null,
    altArtistSongs: List<SearchResult> = emptyList(),
    broadSongs: SearchResult? = null,
    allowUnmatchedConsensusFallback: Boolean = false,
): VersionFetchResult {
    val scopedResults = listOfNotNull(
        songsPrimary,
        videosPrimary,
        rawSongs,
        hintSongs,
        hintVideos,
        currentSongs,
    ) + altArtistSongs

    val anySucceeded = scopedResults.isNotEmpty() || summary != null || broadSongs != null
    if (!anySucceeded) {
        return VersionFetchResult(
            items = emptyList(),
            continuations = emptyList(),
            referenceDurationSec = spec.referenceDurationSec,
            failed = true,
        )
    }

    val byId = LinkedHashMap<String, SongItem>()
    fun collect(candidate: SongItem, fromScoped: Boolean, relaxedArtist: Boolean = false) {
        if (candidate.searchKind() == SearchKind.Unsupported) return
        if (!candidate.isReasonableVersionDuration(spec.referenceDurationSec)) return
        val accepted = if (relaxedArtist) {
            val cleanCandArtists = candidate.artists.map { it.name.trim() }.filter { it.isNotBlank() && !isBogusArtistToken(it) }
            evaluateTitleMatch(
                candidateTitle = candidate.title,
                candidateArtists = cleanCandArtists,
                targetTitleVariants = spec.targetTitleVariants,
                rawTargetTitle = spec.rawTitle,
                expectedArtists = spec.expectedArtists,
                albumName = spec.albumName,
            ).exactCore
        } else {
            candidate.isSameSongVersion(
                spec = spec,
                currentId = currentItem?.id.orEmpty(),
                fromArtistScopedQuery = fromScoped,
            )
        }
        if (!accepted) return
        val previous = byId[candidate.id]
        byId[candidate.id] = previous?.mergeRicher(candidate) ?: candidate
    }

    summary?.summaries.orEmpty().flatMap { it.items }.filterIsInstance<SongItem>().forEach { collect(it, fromScoped = true) }
    val songsList = songsPrimary?.items.orEmpty().filterIsInstance<SongItem>()
    val videosList = videosPrimary?.items.orEmpty().filterIsInstance<SongItem>()
    val maxPrimary = maxOf(songsList.size, videosList.size)
    for (index in 0 until maxPrimary) {
        songsList.getOrNull(index)?.let { collect(it, fromScoped = true) }
        videosList.getOrNull(index)?.let { collect(it, fromScoped = true) }
    }
    rawSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach { collect(it, fromScoped = true) }
    hintSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach { collect(it, fromScoped = true) }
    hintVideos?.items.orEmpty().filterIsInstance<SongItem>().forEach { collect(it, fromScoped = true) }
    currentSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach { collect(it, fromScoped = true) }
    altArtistSongs.flatMap { it.items }.filterIsInstance<SongItem>().forEach { collect(it, fromScoped = true) }
    broadSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach { collect(it, fromScoped = false) }

    // If artist was a label/channel and yielded zero other versions, rescue ONLY the dominant
    // exact-core-title + duration-matched Songs from the summary/broad results without pulling in random artists.
    val otherFoundCount = byId.keys.count { it != currentItem?.id }
    if (allowUnmatchedConsensusFallback && otherFoundCount == 0) {
        val rescuePool = (summary?.summaries.orEmpty().flatMap { it.items } + broadSongs?.items.orEmpty())
            .filterIsInstance<SongItem>()
            .filter { item ->
                item.id != currentItem?.id &&
                    item.searchKind() != SearchKind.Unsupported &&
                    (spec.referenceDurationSec <= 0 || item.duration == null || abs((item.duration ?: 0) - spec.referenceDurationSec) <= 25)
            }
        val exactTitleMatches = rescuePool.filter { item ->
            val cleanCandArtists = item.artists.map { it.name.trim() }.filter { it.isNotBlank() && !isBogusArtistToken(it) }
            evaluateTitleMatch(
                candidateTitle = item.title,
                candidateArtists = cleanCandArtists,
                targetTitleVariants = spec.targetTitleVariants,
                rawTargetTitle = spec.rawTitle,
                expectedArtists = spec.expectedArtists,
                albumName = spec.albumName,
            ).exactCore
        }
        val anchorArtist = exactTitleMatches
            .firstOrNull { it.searchKind() == SearchKind.Song }
            ?.artists
            ?.firstOrNull { !isBogusArtistToken(it.name) }
            ?.name
            ?.let(::normalizeArtistKey)

        if (!anchorArtist.isNullOrBlank()) {
            exactTitleMatches
                .filter { cand ->
                    cand.artists.any { !isBogusArtistToken(it.name) && artistsEqualOrVariant(anchorArtist, normalizeArtistKey(it.name)) >= 0.75 }
                }
                .forEach { collect(it, fromScoped = false, relaxedArtist = true) }
        }
    }

    currentItem?.let { current ->
        val previous = byId[current.id]
        byId[current.id] = previous?.mergeRicher(current) ?: current
    }

    val sorted = byId.values.mapIndexed { index, item ->
        item to scoreVersionCandidate(
            item = item,
            spec = spec,
            currentId = currentItem?.id.orEmpty(),
            originalOrder = index,
        )
    }.sortedByDescending { it.second }.map { it.first }

    val continuations = listOfNotNull(
        songsPrimary?.continuation,
        videosPrimary?.continuation,
        hintSongs?.continuation,
        hintVideos?.continuation,
        altArtistSongs.firstOrNull()?.continuation,
    ).distinct()

    return VersionFetchResult(
        items = sorted,
        continuations = continuations,
        referenceDurationSec = spec.referenceDurationSec,
        failed = false,
    )
}
