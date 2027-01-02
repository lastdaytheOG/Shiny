package com.shiny.music.playback.lossless

import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.IOException

@Serializable
internal data class AddonSettingOption(
    val label: String = "",
    val value: String = "",
)

@Serializable
internal data class AddonSettingSpec(
    val key: String,
    val type: String = "text",
    val label: String = "",
    val default: String = "",
    val options: List<AddonSettingOption> = emptyList(),
)

internal data class AddonManifest(
    val id: String,
    val name: String,
    val version: String = "",
    val description: String = "",
    val resources: List<String> = emptyList(),
    val allowDownloads: Boolean = true,
    val checkValidLossless: Boolean = false,
    val formats: List<String> = emptyList(),
    val capabilities: List<String> = emptyList(),
    val settings: List<AddonSettingSpec> = emptyList(),
)

internal data class ProbeStep(val label: String, val ok: Boolean, val detail: String)

internal data class SourceProbeResult(
    val ok: Boolean,
    val latencyMs: Long,
    val summary: String,
    val steps: List<ProbeStep>,
    val unverified: Boolean = false,
)

internal fun normalizeAddonManifestUrl(raw: String, allowInsecureLocal: Boolean = false): HttpUrl? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val parsed = extensionLocation(trimmed) ?: return null
    if (parsed.username.isNotBlank() || parsed.password.isNotBlank() || parsed.fragment != null) return null
    val schemeAllowed = parsed.isHttps || (allowInsecureLocal && parsed.scheme == "http" && parsed.isPrivateLocalHost())
    if (!schemeAllowed) return null
    val last = parsed.pathSegments.lastOrNull().orEmpty()
    return if (last.endsWith(".json", ignoreCase = true)) {
        parsed
    } else {
        parsed.newBuilder()
            .apply { if (last.isEmpty() && parsed.pathSegments.isNotEmpty()) removePathSegment(parsed.pathSegments.lastIndex) }
            .addPathSegment("manifest.json")
            .build()
    }
}

internal fun addonBaseUrl(manifestUrl: HttpUrl): HttpUrl {
    val builder = manifestUrl.newBuilder().query(null)
    val lastIndex = manifestUrl.pathSegments.lastIndex
    if (lastIndex >= 0 && manifestUrl.pathSegments[lastIndex].endsWith(".json", ignoreCase = true)) {
        builder.removePathSegment(lastIndex)
    }
    return builder.build()
}

private fun HttpUrl.Builder.copyQueryFrom(source: HttpUrl): HttpUrl.Builder {
    for (i in 0 until source.querySize) {
        val name = source.queryParameterName(i)
        if (name.equals("q", ignoreCase = true) || name.equals("id", ignoreCase = true)) continue
        addQueryParameter(name, source.queryParameterValue(i))
    }
    return this
}

private fun JsonElement?.asBooleanFlag(default: Boolean): Boolean {
    val text = (this as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase() ?: return default
    return when (text) {
        "1", "true", "yes" -> true
        "0", "false", "no" -> false
        else -> default
    }
}

private fun JsonElement?.asResourceNames(): List<String> =
    (this as? JsonArray)?.mapNotNull { entry ->
        when (entry) {
            is JsonPrimitive -> entry.contentOrNull?.trim()?.lowercase()
            is JsonObject -> entry.string("name").trim().lowercase()
            else -> null
        }?.takeIf(String::isNotEmpty)
    }.orEmpty().distinct()

private fun JsonElement?.asStringList(limit: Int = 8): List<String> =
    (this as? JsonArray)?.take(limit)?.mapNotNull { entry ->
        (entry as? JsonPrimitive)?.contentOrNull?.trim()?.take(24)?.takeIf(String::isNotEmpty)
    }.orEmpty().distinct()

internal fun parseAddonManifest(root: JsonObject, fallbackHost: String): AddonManifest {
    val name = root.string("name").trim().take(48)
    if (name.isBlank()) throw IOException("Addon manifest is missing a name.")
    val modulePack = root["category:music"] is JsonArray || root.values.any { value ->
        (value as? JsonArray)?.any { item ->
            val obj = item as? JsonObject ?: return@any false
            obj.string("type").equals("MODULE", ignoreCase = true) ||
                obj.string("download").endsWith(".js", ignoreCase = true)
        } == true
    }
    if (modulePack) {
        throw IOException("This manifest is a JavaScript module pack, not an HTTP search/stream addon. Shiny doesn’t run remote JS plugins.")
    }
    val rawId = root.string("id").trim().ifBlank { fallbackHost }
    val id = rawId.replace(Regex("""[^A-Za-z0-9._-]"""), "-").take(64).ifBlank { "addon" }
    val version = root.string("version").trim().take(24)
    val description = root.string("description").trim().take(160)
    val resources = root["resources"].asResourceNames()
    if ("search" !in resources || "stream" !in resources) {
        throw IOException("Addon manifest must declare search and stream resources.")
    }
    val allowDownloads = root["allowDownloads"].asBooleanFlag(default = true)
    val checkValidLossless = root["checkValidLossless"].asBooleanFlag(default = false)
    val settings = (root["settings"] as? JsonArray)?.take(16)?.mapNotNull { entry ->
        val obj = entry as? JsonObject ?: return@mapNotNull null
        val key = obj.string("key").trim().take(48)
        if (key.isBlank() || key.equals("q", ignoreCase = true) || key.equals("id", ignoreCase = true)) {
            return@mapNotNull null
        }
        val type = obj.string("type").trim().lowercase().ifBlank { "text" }
        val label = obj.string("label").trim().ifBlank {
            obj.string("title").trim().ifBlank { key }
        }.take(48)
        val default = obj.string("default").take(128)
        val options = (obj["options"] as? JsonArray)?.take(24)?.mapNotNull { opt ->
            when (opt) {
                is JsonPrimitive -> opt.contentOrNull?.trim()?.takeIf(String::isNotEmpty)?.let {
                    AddonSettingOption(label = it.take(40), value = it.take(96))
                }
                is JsonObject -> {
                    val value = opt.string("value").trim().take(96)
                    if (value.isEmpty()) null
                    else AddonSettingOption(opt.string("label").trim().ifBlank { value }.take(40), value)
                }
                else -> null
            }
        }.orEmpty()
        AddonSettingSpec(key = key, type = type, label = label, default = default, options = options)
    }.orEmpty()
    val rawFormats = (root["formats"].asStringList() + root["codecs"].asStringList())
        .map { it.uppercase() }
        .distinct()
    val rawCaps = (root["capabilities"].asStringList() + root["qualities"].asStringList())
        .ifEmpty {
            settings.firstOrNull { it.key.contains("quality", ignoreCase = true) && it.type == "select" }
                ?.options
                ?.mapNotNull { opt ->
                    val lbl = opt.label.lowercase()
                    when {
                        "hi-res" in lbl || "hires" in lbl || "hi res" in lbl -> "Hi-Res"
                        "lossless" in lbl -> "Lossless"
                        else -> null
                    }
                }.orEmpty().distinct()
        }
    return AddonManifest(
        id = id,
        name = name,
        version = version,
        description = description,
        resources = resources,
        allowDownloads = allowDownloads,
        checkValidLossless = checkValidLossless,
        formats = rawFormats,
        capabilities = rawCaps,
        settings = settings,
    )
}

internal fun defaultAddonSettingValues(specs: List<AddonSettingSpec>): Map<String, String> =
    buildMap {
        for (spec in specs) {
            if (spec.default.isNotEmpty()) put(spec.key, spec.default)
        }
    }

internal suspend fun fetchAddonManifest(
    rawUrl: String,
    bearerToken: String = "",
    allowInsecureLocal: Boolean = false,
    proxy: SourceProxySpec? = null,
): Pair<HttpUrl, AddonManifest> {
    val url = normalizeAddonManifestUrl(rawUrl, allowInsecureLocal)
        ?: throw IOException(
            if (allowInsecureLocal) "Enter a valid HTTPS URL, or HTTP for a local LAN/localhost address."
            else "Enter a valid HTTPS manifest.json URL without credentials.",
        )
    val headers = if (bearerToken.isBlank() || url.githubFile()) emptyMap() else mapOf("Authorization" to "Bearer ${bearerToken.trim()}")
    val json = FlacHttp.json(url, headers = headers, origin = url, allowInsecureLocal = allowInsecureLocal, proxy = proxy) {
        url.accepts(it, allowInsecureLocal)
    }
    val obj = json as? JsonObject ?: throw IOException("Manifest must be a JSON object.")
    return url to parseAddonManifest(obj, url.host)
}

internal data class AddonCandidate(
    val id: String,
    val directUrl: String? = null,
    val advertisedScore: Long = 0L,
    val rank: Int = 0,
    val evidence: IdentityEvidence? = null,
)

private fun JsonElement?.extractArtists(): String = when (this) {
    is JsonPrimitive -> contentOrNull.orEmpty()
    is JsonObject -> string("name")
    is JsonArray -> mapNotNull { entry ->
        when (entry) {
            is JsonPrimitive -> entry.contentOrNull
            is JsonObject -> entry.string("name")
            else -> null
        }
    }.joinToString(";")
    else -> ""
}

private fun JsonObject.extractAlbum(): String = when (val raw = get("album")) {
    is JsonPrimitive -> raw.contentOrNull.orEmpty()
    is JsonObject -> raw.string("title").ifBlank { raw.string("name") }
    else -> string("Album").ifBlank { string("albumName") }.ifBlank { string("album_name") }
}

internal fun JsonObject.extractDurationSeconds(): Int? {
    val ms = string("durationMs").toDoubleOrNull()
        ?: string("duration_ms").toDoubleOrNull()
        ?: string("lengthMs").toDoubleOrNull()
        ?: string("length_ms").toDoubleOrNull()
    if (ms != null && ms > 0) return (ms / 1000.0).toInt()
    val clock = string("duration").ifBlank { string("durationText") }.split(':')
    if (clock.size in 2..3 && clock.all { it.toIntOrNull() in 0..999 } && clock.drop(1).all { it.toInt() < 60 })
        return clock.fold(0) { n, part -> n * 60 + part.toInt() }.takeIf { it > 0 }
    val raw = string("duration").toDoubleOrNull()
        ?: string("durationSeconds").toDoubleOrNull()
        ?: string("duration_seconds").toDoubleOrNull()
        ?: string("length").toDoubleOrNull()
        ?: return null
    if (raw <= 0) return null
    return (if (raw > 10_000.0) raw / 1000.0 else raw).toInt()
}

internal fun JsonObject.addonRecording(seconds: Int): Recording {
    val rawTrack = string("track")
    val title = string("title")
        .ifBlank { string("name") }
        .ifBlank { string("Name") }
        .ifBlank { rawTrack.substringBefore(" — ", rawTrack) }
    val artists = listOf(
        this["artist"].extractArtists(),
        string("artistName"),
        string("artist_name"),
        this["primary_artists"].extractArtists(),
        this["primaryArtists"].extractArtists(),
        this["artists"].extractArtists(),
        this["Artists"].extractArtists(),
        rawTrack.substringAfter(" — ", ""),
    ).filter { it.isNotBlank() }.joinToString(";")
    val code = string("isrc").ifBlank { string("ISRC") }.ifBlank { (this["ProviderIds"] as? JsonObject)?.string("ISRC").orEmpty() }
    return Recording.of(title, singingCredits() ?: artists, seconds, extractAlbum(), code, explicitFlag())
}

private fun JsonObject.losslessFormatHint(): String =
    string("format")
        .ifBlank { string("mimeType") }
        .ifBlank { string("codec") }
        .ifBlank { string("mime") }
        .ifBlank { string("container") }
        .ifBlank { string("suffix") }
        .lowercase()

private fun String.isPossibleLosslessFormat(acceptAlac: Boolean): Boolean {
    if (isBlank()) return true
    if (contains("flac") || contains("lossless") || contains("hi-res") || contains("hires")) return true
    return acceptAlac && (contains("alac") || endsWith("m4a") || contains("audio/mp4"))
}

private fun JsonObject.advertisedQualityScore(format: String): Long {
    val bits = string("bitDepth").ifBlank { string("bits") }.ifBlank { string("bit_depth") }.toIntOrNull() ?: 16
    val rate = string("sampleRate").ifBlank { string("sample_rate") }.toIntOrNull() ?: 44_100
    val preferFlac = if (format.contains("flac")) 1L else 0L
    return bits.toLong() * 1_000_000L + rate.toLong() + preferFlac
}

internal fun extractAddonRows(payload: JsonElement): JsonArray {
    fun extract(element: JsonElement, depth: Int): JsonArray? {
        if (element is JsonArray) return element
        if (depth == 0 || element !is JsonObject) return null
        for (key in listOf("tracks", "results", "items", "songs", "data", "response", "result", "collection")) {
            val child = element[key] ?: continue
            extract(child, depth - 1)?.let { return it }
        }
        return null
    }
    return extract(payload, 4) ?: throw IOException("Missing tracks")
}

internal fun JsonObject.providerTrackId() = string("id").ifBlank { string("trackId") }
    .ifBlank { string("track_id") }.ifBlank { string("songId") }.ifBlank { string("song_id") }.trim()

internal class AddonSource(
    private val config: ProviderSettings,
    directory: File? = null,
    private val outputSupportsLossless: () -> Boolean = { true },
    private val acceptAlac: () -> Boolean = { true },
    private val desk: MatchDesk? = null,
) : FlacProvider {
    override val name = config.name
    override val skipReason: String?
        get() = if (config.addonCheckValidLossless && !outputSupportsLossless()) {
            "Requires wired, USB, or HDMI lossless output"
        } else null
    override val usable: Boolean
        get() = skipReason == null

    private val manifestUrl = normalizeAddonManifestUrl(config.endpoint, config.allowInsecureLocal)
        ?: config.endpoint.toHttpUrl()
    private val root = addonBaseUrl(manifestUrl)
    private val verified = VerifiedRecordings(directory)
    private val headers = if (config.secret.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer ${config.secret}")

    private fun HttpUrl.Builder.applyAddonSettings(): HttpUrl.Builder {
        copyQueryFrom(manifestUrl)
        val allowedKeys = config.addonSettingsSchema.map { it.key }.toSet()
        for ((key, value) in config.addonSettings) {
            if (value.isBlank()) continue
            if (allowedKeys.isNotEmpty() && key !in allowedKeys) continue
            if (key.equals("q", ignoreCase = true) || key.equals("id", ignoreCase = true)) continue
            setQueryParameter(key, value)
        }
        return this
    }

    private fun supports(capability: String) = config.addonCapabilities.any { it.equals(capability, true) }

    internal fun searchUrl(query: String): HttpUrl =
        root.newBuilder()
            .addPathSegment("search")
            .applyAddonSettings()
            .apply {
                if (supports("isrc") && query.startsWith("isrc:") &&
                    query.substringAfter(':').matches(Regex("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}"))) {
                    setQueryParameter("isrc", query.substringAfter(':'))
                } else setQueryParameter("q", query)
            }
            .build()

    internal fun streamUrl(candidate: AddonCandidate): HttpUrl {
        val direct = candidate.directUrl?.takeIf(String::isNotBlank)
        if (direct != null) {
            val resolved = root.resolve(direct) ?: throw InvalidFlac()
            val sameOrigin = root.accepts(resolved, config.allowInsecureLocal)
            if (!sameOrigin && !resolved.safeHttps()) throw InvalidFlac()
            return if (sameOrigin) {
                resolved.newBuilder().applyAddonSettings().build()
            } else resolved
        }
        if (candidate.id.isBlank() || candidate.id == "." || candidate.id == "..") throw InvalidFlac()
        return root.newBuilder()
            .addPathSegment("stream")
            .addPathSegment(candidate.id)
            .applyAddonSettings()
            .build()
    }

    internal fun matchingCandidates(payload: JsonElement, target: Recording, allowAlac: Boolean = true): List<AddonCandidate> {
        val rows = extractAddonRows(payload)
        return rows.asSequence().take(100).mapNotNull { entry ->
            val row = entry as? JsonObject ?: return@mapNotNull null
            val format = row.losslessFormatHint()
            if (format.aacLabel() || !format.isPossibleLosslessFormat(allowAlac)) return@mapNotNull null
            val seconds = row.extractDurationSeconds()
            val id = row.providerTrackId().trim()
            val direct = row.string("streamUrl")
                .ifBlank { row.string("stream_url") }
                .ifBlank { row.string("url") }
                .trim()
                .takeIf(String::isNotEmpty)
            if (id.isBlank() && direct == null) return@mapNotNull null
            val recording = row.addonRecording(seconds ?: 0)
            val score = target.catalogueRank(recording) ?: return@mapNotNull null
            AddonCandidate(id = id, directUrl = direct, advertisedScore = row.advertisedQualityScore(format), rank = score, evidence = IdentityEvidence(recording, score)) to score
        }.sortedWith(compareBy<Pair<AddonCandidate, Int>> { it.second }.thenByDescending { it.first.advertisedScore })
            .map { it.first }
            .distinctBy { it.id.ifBlank { it.directUrl.orEmpty() } }
            .take(10)
            .toList()
    }

    override fun remembers(target: Recording): Boolean = verified.read(target) != null

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? =
        lookup(song, allowed, QualityCeiling.Uncapped)

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean, ceiling: QualityCeiling): PreparedFlac? {
        if (!usable || !allowed()) return null
        val target = Recording.of(song)
        val allowAlac = acceptAlac()
        val choice = desk?.choice(song.id)?.takeIf { it.source == config.id }
        val skip = desk?.excluded(song.id, config.id).orEmpty()
        val cached = verified.read(target)?.takeIf { choice == null && it !in skip }
        val effectiveCeiling = config.qualityCeilingOverride()?.let { override ->
            QualityCeiling(minOf(ceiling.maxBits, override.maxBits), minOf(ceiling.maxRate, override.maxRate))
        } ?: ceiling
        var savedFailure: Exception? = null
        val saved = cached?.let { AddonCandidate(it) }
        if (saved != null) {
            try {
                val audio = withTimeoutOrNull(SAVED_OPEN_MS) { open(saved, song.duration, effectiveCeiling, allowAlac) }
                if (audio != null) return audio.also { remember(target, saved) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                savedFailure = e
                if (e !is QualityAboveCeiling && saved.id == cached) verified.write(target, null)
            }
            if (!allowed()) return null
        }
        val phrases = if (choice != null) listOf(choice.query) else
            listOfNotNull(target.isrc?.takeIf { supports("isrc") }?.let { "isrc:$it" }) + (desk?.phrases(song, config.id) ?: expandedPhrases(song))
        val result = verifyBatches(phrases.chunked(2), allowed, { pair ->
            findCandidatesIn(pair, target, allowAlac, allowed).filter {
                it.id !in skip && (choice == null || it.id == choice.id)
            }.also { hits -> if (uncertain(hits.mapNotNull { it.evidence })) throw AmbiguousRecording() }
        }, { it.id.ifBlank { it.directUrl.orEmpty() } }) { group ->
            val (candidate, audio) = firstWorking(group, HEDGE_MS) {
                open(it, song.duration, effectiveCeiling, allowAlac)
            }
            if (choice == null) remember(target, candidate)
            else candidate.evidence?.let { desk?.recordSpelling(song, config.id, it.recording) }
            audio.copy(evidence = candidate.evidence)
        }
        if (result == null) (savedFailure as? QualityAboveCeiling)?.let { throw it }
        return result
    }

    private fun remember(target: Recording, candidate: AddonCandidate) {
        if (candidate.id.isNotBlank()) verified.write(target, candidate.id)
    }

    private suspend fun open(candidate: AddonCandidate, duration: Int, ceiling: QualityCeiling, allowAlac: Boolean) =
        FlacHttp.prepareAddonStream(
            url = streamUrl(candidate),
            duration = duration,
            provider = name,
            origin = root,
            headers = headers,
            allowDownload = config.addonAllowDownloads,
            allowInsecureLocal = config.allowInsecureLocal,
            acceptAlac = allowAlac,
            maxBits = ceiling.maxBits,
            maxRate = ceiling.maxRate,
            proxy = config.proxySpec(),
        )

    private suspend fun findCandidatesIn(
        queries: List<String>,
        target: Recording,
        allowAlac: Boolean,
        allowed: () -> Boolean,
    ): List<AddonCandidate> = coroutineScope {
        if (queries.size == 1) {
            return@coroutineScope if (allowed()) search(queries.first(), target, allowAlac) else emptyList()
        }
        val results = Channel<Result<List<AddonCandidate>>>(queries.size)
        val primaryDone = CompletableDeferred<Unit>()
        val jobs = queries.mapIndexed { index, query ->
            launch {
                if (index == 1) withTimeoutOrNull(PHRASE_HEDGE_MS) { primaryDone.await() }
                val result: Result<List<AddonCandidate>> = try {
                    val hits = if (allowed()) withTimeoutOrNull(4_000L) { search(query, target, allowAlac) }
                        ?: throw java.net.SocketTimeoutException("Search timed out") else emptyList()
                    Result.success(hits)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
                results.send(result)
                if (index == 0) primaryDone.complete(Unit)
            }
        }
        var error: Throwable? = null
        try {
            val pooled = mutableListOf<AddonCandidate>()
            repeat(jobs.size) {
                val result = if (pooled.isEmpty()) results.receive()
                    else if (pooled.any { it.rank < 10 }) {
                        withTimeoutOrNull(160L) { results.receive() } ?: return@coroutineScope pooled
                    } else results.receive()
                result.exceptionOrNull()?.let { error = it }
                val matches = result.getOrNull()
                if (!matches.isNullOrEmpty()) {
                    pooled.addAll(matches)
                }
            }
            if (pooled.isNotEmpty()) return@coroutineScope pooled.sortedWith(
                compareBy<AddonCandidate> { it.rank }.thenByDescending { it.advertisedScore })
            error?.let { throw it }
            emptyList()
        } finally {
            jobs.forEach { it.cancel() }
        }
    }

    override suspend fun selectedAac(target: Recording, pick: MatchChoice): PreparedFlac? {
        if (!usable || pick.source != config.id || !pick.aac) return null
        val row = extractAddonRows(payload(pick.query)).take(100).filterIsInstance<JsonObject>()
            .singleOrNull { it.providerTrackId() == pick.id && it.losslessFormatHint().aacLabel() } ?: return null
        val rec = row.addonRecording(row.extractDurationSeconds() ?: 0)
        if (target.catalogueRank(rec) == null) return null
        val link = row.string("streamUrl").ifBlank { row.string("stream_url") }.ifBlank { row.string("url") }
        val url = streamUrl(AddonCandidate(pick.id, link.ifBlank { null }))
        return verifiedAddonAac(url, target, rec, name, config.proxySpec())
    }

    override val hasCatalogue = true
    override suspend fun browse(query: String, target: Recording): List<CatalogueRow> =
        extractAddonRows(payload(query)).take(100).mapNotNull { entry ->
            val row = entry as? JsonObject ?: return@mapNotNull null
            val rec = row.addonRecording(row.extractDurationSeconds() ?: 0)
            val format = row.losslessFormatHint()
            CatalogueRow(row.providerTrackId(), rec, format, target.catalogueRank(rec),
                format.isPossibleLosslessFormat(acceptAlac()) || format.aacLabel())
        }

    private suspend fun search(query: String, target: Recording, allowAlac: Boolean): List<AddonCandidate> {
        return matchingCandidates(payload(query), target, allowAlac)
    }

    private suspend fun payload(query: String): JsonElement {
        val url = searchUrl(query)
        return FlacHttp.json(
            url = url,
            headers = headers,
            origin = root,
            allowInsecureLocal = config.allowInsecureLocal,
            proxy = config.proxySpec(),
        ) { root.accepts(it, config.allowInsecureLocal) }
    }

    private companion object {
        const val SAVED_OPEN_MS = 4_000L
        const val HEDGE_MS = 1_200L
        const val PHRASE_HEDGE_MS = 300L
    }
}

internal suspend fun probeLosslessSource(
    config: ProviderSettings,
    outputSupportsLossless: () -> Boolean = { true },
): SourceProbeResult {
    val startAll = System.nanoTime()
    val steps = mutableListOf<ProbeStep>()
    fun elapsed(since: Long) = ((System.nanoTime() - since) / 1_000_000L).coerceAtLeast(1L)

    if (!config.valid()) {
        return SourceProbeResult(
            ok = false,
            latencyMs = 0L,
            summary = "Source configuration is incomplete.",
            steps = listOf(ProbeStep("Config", false, "Check URL and required credentials.")),
        )
    }

    return try {
        config.directoryAlbum?.let { return checkAlbum(it, config.proxySpec()) }
        when (config.type) {
            SourceType.Addon -> {
                val proxy = config.proxySpec()
                val t0 = System.nanoTime()
                val (manifestUrl, manifest) = try {
                    fetchAddonManifest(
                        rawUrl = config.endpoint,
                        bearerToken = config.secret,
                        allowInsecureLocal = config.allowInsecureLocal,
                        proxy = proxy,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val reason = (e.message?.removePrefix("Catalogue ")?.take(140)) ?: e.javaClass.simpleName
                    steps += ProbeStep("Manifest", false, reason)
                    return SourceProbeResult(false, elapsed(startAll), "Manifest invalid", steps)
                }
                steps += ProbeStep(
                    "Manifest",
                    true,
                    "${manifest.name}${if (manifest.version.isNotBlank()) " v${manifest.version}" else ""} · ${elapsed(t0)} ms",
                )
                if (manifest.checkValidLossless && !outputSupportsLossless()) {
                    steps += ProbeStep("Output check", false, "Skipped on current output (requires wired, USB, or HDMI)")
                }
                val probeConfig = config.copy(
                    endpoint = manifestUrl.toString(),
                    addonAllowDownloads = manifest.allowDownloads,
                    addonCheckValidLossless = manifest.checkValidLossless,
                    addonFormats = manifest.formats,
                    addonCapabilities = manifest.capabilities,
                    addonSettingsSchema = manifest.settings,
                )
                val source = AddonSource(probeConfig, outputSupportsLossless = outputSupportsLossless)
                val t1 = System.nanoTime()
                val root = addonBaseUrl(manifestUrl)
                val headers = if (config.secret.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer ${config.secret}")
                var queryUsed = "test"
                suspend fun runAddonSearch(q: String): JsonElement = FlacHttp.json(
                    url = source.searchUrl(q),
                    headers = headers,
                    origin = root,
                    allowInsecureLocal = config.allowInsecureLocal,
                    proxy = proxy,
                ) { root.accepts(it, config.allowInsecureLocal) }
                val payload = try {
                    runAddonSearch(queryUsed)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val raw = e.message?.removePrefix("Catalogue ").orEmpty()
                    val reason = if (raw == "HTTP 404") "HTTP 404 (/search endpoint not found)" else raw.take(120).ifBlank { e.javaClass.simpleName }
                    steps += ProbeStep("Search", false, reason)
                    return SourceProbeResult(false, elapsed(startAll), "Failed · $reason", steps)
                }
                var rows = try {
                    extractAddonRows(payload)
                } catch (e: Exception) {
                    steps += ProbeStep("Search", false, e.message?.take(100) ?: "Invalid search JSON")
                    return SourceProbeResult(false, elapsed(startAll), "Search response invalid", steps)
                }
                if (rows.isEmpty()) {
                    queryUsed = "love"
                    val fallbackPayload = try {
                        runAddonSearch(queryUsed)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    if (fallbackPayload != null) {
                        rows = runCatching { extractAddonRows(fallbackPayload) }.getOrDefault(rows)
                    }
                }
                steps += ProbeStep("Search", true, "${rows.size} track(s) for \"$queryUsed\" · ${elapsed(t1)} ms")
                val sample = rows.asSequence().mapNotNull { it as? JsonObject }.firstOrNull {
                    it.losslessFormatHint().isPossibleLosslessFormat(true) &&
                        (it.string("id").isNotBlank() || it.string("streamUrl").isNotBlank() || it.string("stream_url").isNotBlank() || it.string("url").isNotBlank())
                }
                if (sample != null) {
                    val t2 = System.nanoTime()
                    val candidate = AddonCandidate(
                        id = sample.string("id").ifBlank { sample.string("trackId") }.trim(),
                        directUrl = sample.string("streamUrl")
                            .ifBlank { sample.string("stream_url") }
                            .ifBlank { sample.string("url") }
                            .trim()
                            .takeIf(String::isNotEmpty),
                    )
                    val streamResult = runCatching {
                        FlacHttp.prepareAddonStream(
                            url = source.streamUrl(candidate),
                            duration = sample.extractDurationSeconds() ?: 0,
                            provider = config.name,
                            origin = root,
                            headers = headers,
                            allowDownload = manifest.allowDownloads,
                            allowInsecureLocal = config.allowInsecureLocal,
                            acceptAlac = true,
                            proxy = proxy,
                        )
                    }
                    streamResult.onSuccess { audio ->
                        val info = audio.info
                        val spec = if (info != null) "${info.codec} ${info.bits}-bit / ${info.rate / 1000.0} kHz" else audio.codec
                        steps += ProbeStep("Stream 206", true, "$spec · ${elapsed(t2)} ms")
                    }.onFailure { err ->
                        steps += ProbeStep("Stream 206", false, err.message?.take(80) ?: "Range 206 or lossless header check failed")
                    }
                } else {
                    return SourceProbeResult(false, elapsed(startAll), "Reachable · Stream unverified",
                        steps + ProbeStep("Stream", true, "No lossless sample available"), unverified = true)
                }
                val totalMs = elapsed(startAll)
                val ok = steps.all { it.ok }
                SourceProbeResult(
                    ok = ok,
                    latencyMs = totalMs,
                    summary = when {
                        ok -> "Healthy · $totalMs ms"
                        steps.any { it.label == "Output check" } -> "Unsupported output"
                        else -> "Stream check failed"
                    },
                    steps = steps,
                )
            }
            else -> {
                val t0 = System.nanoTime()
                val probeSong = MediaMetadata(
                    "probe",
                    "test",
                    listOf(MediaMetadata.Artist(null, "test")),
                    180,
                )
                val detail = when (config.type) {
                    SourceType.Archive -> {
                        val url = "https://archive.org/advancedsearch.php".toHttpUrl().newBuilder()
                            .addQueryParameter("q", """mediatype:audio AND format:"Flac"""")
                            .addQueryParameter("fl[]", "identifier")
                            .addQueryParameter("rows", "1")
                            .addQueryParameter("output", "json")
                            .build()
                        FlacHttp.json(url, proxy = config.proxySpec())
                        "Reachable · ${elapsed(t0)} ms"
                    }
                    SourceType.Commons -> {
                        val url = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
                            .addQueryParameter("action", "query")
                            .addQueryParameter("format", "json")
                            .addQueryParameter("formatversion", "2")
                            .addQueryParameter("list", "search")
                            .addQueryParameter("srlimit", "1")
                            .addQueryParameter("srsearch", "flac")
                            .build()
                        FlacHttp.json(url, proxy = config.proxySpec())
                        "Reachable · ${elapsed(t0)} ms"
                    }
                    else -> {
                        val server = ServerSource(config)
                        val headers = when (config.type) {
                            SourceType.Jellyfin -> mapOf("X-Emby-Token" to config.secret)
                            SourceType.Api -> if (config.secret.isEmpty()) emptyMap() else mapOf("Authorization" to "Bearer ${config.secret}")
                            else -> emptyMap()
                        }
                        val root = config.endpoint.trimEnd('/').toHttpUrl()
                        val res = FlacHttp.json(server.query(probeSong), headers = headers, origin = root, proxy = config.proxySpec())
                        val count = when (config.type) {
                            SourceType.Subsonic -> {
                                val sr = (res as? JsonObject)?.get("subsonic-response") as? JsonObject
                                if (sr?.string("status") != "ok") throw IOException("Subsonic auth or API error")
                                (sr["searchResult3"] as? JsonObject)?.get("song")?.let { it as? JsonArray }?.size ?: 0
                            }
                            SourceType.Jellyfin -> (res as? JsonObject)?.get("Items")?.let { it as? JsonArray }?.size ?: 0
                            else -> (res as? JsonObject)?.get("tracks")?.let { it as? JsonArray }?.size ?: 0
                        }
                        "$count track(s) · ${elapsed(t0)} ms"
                    }
                }
                val totalMs = elapsed(startAll)
                steps += ProbeStep("Search", true, detail)
                SourceProbeResult(ok = false, latencyMs = totalMs, summary = "Reachable · Stream unverified", steps = steps, unverified = true)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val totalMs = elapsed(startAll)
        val reason = e.message?.take(100)?.takeIf(String::isNotBlank) ?: e.javaClass.simpleName
        steps += ProbeStep("Check", false, reason)
        SourceProbeResult(ok = false, latencyMs = totalMs, summary = "Failed · $reason", steps = steps)
    }
}
