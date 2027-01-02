package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

private val latin = object : ThreadLocal<android.icu.text.Transliterator?>() {
    override fun initialValue(): android.icu.text.Transliterator? =
        if (android.os.Build.VERSION.SDK_INT < 29) null else runCatching {
            android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
        }.getOrNull()
}

private fun roman(text: String): String? {
    if (text.none { it.isLetter() && it.code > 0x02ff }) return null
    return runCatching { latin.get()?.transliterate(text)?.trim() }.getOrNull()
        ?.takeIf { it.length >= 4 && it != text && it.all { c -> !c.isLetter() || c.lowercaseChar() in 'a'..'z' } }
}

internal fun alternateScript(a: String, b: String): Boolean {
    fun key(s: String) = s.lowercase().filter(Char::isLetterOrDigit)
    return roman(a)?.let { key(it) == key(b) } ?: (roman(b)?.let { key(it) == key(a) } == true)
}

internal fun regionalEquivalent(a: String, b: String): Boolean {
    val left = roman(a)
    val right = roman(b)
    if ((left == null) == (right == null)) return false
    fun key(value: String) = value.lowercase().filter(Char::isLetterOrDigit)
        .replace("aa", "a").replace("ee", "i").replace("oo", "u").replace('w', 'v')
    val x = key(left ?: a)
    val y = key(right ?: b)
    return x.length >= 5 && x == y
}

internal fun expandedPhrases(song: MediaMetadata): List<String> {
    val clean = Recording.clean(song.title)
    val credit = song.artists.firstOrNull()?.name.orEmpty().substringBefore(" - Topic")
    val other = Recording.romanized(clean) ?: roman(clean)
    val native = clean.substringBefore(" - ")
    return (searchPhrases(song) + listOfNotNull(
        other, other?.let { "$it " + (roman(credit) ?: credit) },
        native.takeIf { other != null }, roman(credit)?.let { "$clean $it" },
        clean.withoutBrackets(), clean.substringBefore(" | "),
    )).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(8)
}

// Phrase results are not proof of playability. Only stop after a verified open.
internal suspend fun <T, R : Any> verifyBatches(
    batches: List<List<String>>, allowed: () -> Boolean,
    search: suspend (List<String>) -> List<T>, identity: (T) -> String,
    open: suspend (List<T>) -> R,
): R? {
    val tried = mutableSetOf<String>()
    var error: Exception? = null
    for (batch in batches) {
        currentCoroutineContext().ensureActive()
        if (!allowed() || tried.size >= 10) break
        val candidates = try { search(batch) }
        catch (cancel: CancellationException) { throw cancel }
        catch (ambiguous: AmbiguousRecording) { throw ambiguous }
        catch (failure: Exception) { error = failure; continue }
        for (group in candidates.distinctBy(identity).filterNot { identity(it) in tried }
            .take(10 - tried.size).chunked(3)) {
            if (!allowed()) return null
            tried.addAll(group.map(identity))
            try { return open(group) }
            catch (cancel: CancellationException) { throw cancel }
            catch (ambiguous: AmbiguousRecording) { throw ambiguous }
            catch (failure: Exception) { if (error !is QualityAboveCeiling) error = failure }
        }
    }
    if (allowed()) error?.let { throw it }
    return null
}

internal enum class UpgradePolicy(val label: String) {
    Available("Best available"), PreferLossless("Prefer lossless"), LosslessOnly("Lossless upgrades only")
}

internal const val SAAVN_SOURCE = "builtin:jiosaavn"
internal data class CatalogueRow(val id: String, val recording: Recording, val format: String,
    val score: Int?, val eligible: Boolean, val reason: String = "") {
    val selectable get() = eligible && score != null && id.matches(Regex("[a-zA-Z0-9_.:-]{1,150}"))
    val detail get() = when {
        reason.isNotBlank() -> reason
        score == null -> "Different recording"
        !eligible -> "Outside supported quality"
        !selectable -> "No stable track ID"
        score < 10 -> "Recording code matches"
        score >= 30 -> "Needs file verification"
        else -> "Metadata matches"
    }
}

internal data class CataloguePage(val key: String, val name: String, val rows: List<CatalogueRow>, val note: String)
internal data class MatchChoice(val source: String, val id: String, val query: String, val aac: Boolean = false)

internal class MatchDesk(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("recording-choices-v1", android.content.Context.MODE_PRIVATE)
    @Volatile private var cachedPolicy = UpgradePolicy.entries.firstOrNull { it.name == prefs.getString("upgrades", null) } ?: UpgradePolicy.Available
    var policy: UpgradePolicy
        get() = cachedPolicy
        set(value) { cachedPolicy = value; prefs.edit().putString("upgrades", value.name).apply() }
    @Volatile var providers = emptyList<FlacProvider>()
    private val slots = Semaphore(3)
    fun recordSpelling(song: MediaMetadata, provider: String, record: Recording) {
        val original = Recording.of(song)
        if (original.catalogueRank(record) == null || original.artist.length < 4 ||
            record.artist == original.artist || record.artist.length < 4 ||
            original.artists.size != 1 || record.artists.size != 1) return
        prefs.edit().putString("alias.$provider." + original.artist, record.artist.take(100)).apply()
    }
    fun phrases(song: MediaMetadata, provider: String): List<String> {
        val base = expandedPhrases(song)
        val alias = prefs.getString("alias.$provider." + Recording.of(song).artist, null) ?: return base
        return (base.take(1) + (Recording.clean(song.title) + " " + alias) + base.drop(1)).distinct().take(8)
    }
    fun choice(track: String): MatchChoice? {
        val fields = prefs.getString("pick.$track", null)?.split('\n', limit = 3) ?: return null
        if (fields.size != 3) return null
        val aac = prefs.getBoolean("aac.$track", false)
        if ((aac || fields[0] == SAAVN_SOURCE) && policy == UpgradePolicy.LosslessOnly) return null
        if (fields[0] != SAAVN_SOURCE && providers.none { it.key == fields[0] }) return null
        return MatchChoice(fields[0], fields[1], fields[2], aac)
    }
    fun excluded(track: String, source: String): Set<String> =
        prefs.getStringSet("skip.$track.$source", null).orEmpty()
    fun choose(track: String, pick: MatchChoice, reject: Boolean) {
        val skips = excluded(track, pick.source)
        val edit = prefs.edit()
        if (reject) {
            if (choice(track)?.let { it.id == pick.id && it.source == pick.source } == true) edit.remove("pick.$track")
        } else edit.putBoolean("aac.$track", pick.aac).putString("pick.$track", listOf(pick.source, pick.id, pick.query).joinToString("\n"))
        edit.putStringSet("skip.$track." + pick.source, if (reject) skips + pick.id else skips - pick.id).apply()
    }
    fun reset(track: String, artist: String) {
        val edit = prefs.edit().remove("pick.$track").remove("aac.$track")
        prefs.all.keys.filter { it.startsWith("skip.$track.") || (it.startsWith("alias.") && it.endsWith(".$artist")) }.forEach { edit.remove(it) }
        edit.apply()
    }
    suspend fun browse(target: Recording, query: String, saavn: JioSaavnSource?, addons: Boolean): List<CataloguePage> =
        coroutineScope {
            val pages = mutableListOf<kotlinx.coroutines.Deferred<CataloguePage>>()
            fun request(key: String, name: String, fetch: suspend () -> List<CatalogueRow>) {
                pages += async(kotlinx.coroutines.Dispatchers.IO) {
                    slots.withPermit {
                        try {
                            val found = withTimeoutOrNull(8000L) { fetch() }
                            val rows = found.orEmpty().distinctBy { it.id.ifBlank { it.recording.toString() } }
                                .sortedWith(compareByDescending<CatalogueRow> { it.selectable }.thenBy { it.score ?: Int.MAX_VALUE })
                            CataloguePage(key, name, rows, when {
                                found == null -> "Timed out"
                                rows.isEmpty() -> "No results"
                                else -> ""
                            })
                        } catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { CataloguePage(key, name, emptyList(), "Provider unavailable or invalid response") }
                    }
                }
            }
            if (saavn != null) request(SAAVN_SOURCE, "JioSaavn") { saavn.browse(query, target) }
            if (addons) providers.filter { it.hasCatalogue && it.usable }.forEach { provider ->
                request(provider.key, provider.name) { provider.browse(query, target) }
            }
            pages.awaitAll()
        }
}
