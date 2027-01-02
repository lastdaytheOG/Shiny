package com.shiny.music.playback.lossless

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resumeWithException

internal data class PreparedFlac(
    val url: String,
    val bytes: ByteArray,
    val length: Long,
    val provider: String = "Online FLAC",
    val headers: Map<String, String> = emptyMap(),
    val tag: String? = null,
    val allowDownload: Boolean = true,
    val info: FlacInfo? = null,
    val proxySpec: SourceProxySpec? = null,
    val evidence: IdentityEvidence? = null,
    val index: ByteArray? = null,
    val indexAt: Long = 0L,
) {
    val codec: String get() = info?.codec ?: "FLAC"
    val extension: String get() = if (codec == "ALAC") "m4a" else "flac"
    val mimeType: String get() = if (codec == "ALAC") "audio/mp4" else "audio/flac"
    override fun toString() = "PreparedFlac($codec, $length bytes)"
}

internal class InvalidFlac : IOException()

internal class MatchOpening(val onOpen: () -> Unit) : AbstractCoroutineContextElement(MatchOpening) {
    companion object Key : CoroutineContext.Key<MatchOpening>
}

private suspend fun noteOpening() {
    currentCoroutineContext()[MatchOpening]?.onOpen?.invoke()
}

internal class NoStream : IOException("No stream for this track")
internal class QualityAboveCeiling(val info: FlacInfo) : IOException("Exceeds selected quality ceiling")

internal object FlacDns : okhttp3.Dns {
    override fun lookup(hostname: String) =
        okhttp3.Dns.SYSTEM.lookup(hostname).sortedBy { it is java.net.Inet6Address }
}

internal fun JsonObject.string(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()

internal object FlacHttp {
    private val http = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(FlacDns)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .build()

    val playbackClient by lazy {
        http.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    }

    private val clientCache = object : LinkedHashMap<String, OkHttpClient>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OkHttpClient>) = size > 6
    }

    private val playbackCache = object : LinkedHashMap<String, OkHttpClient>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OkHttpClient>) = size > 6
    }

    private fun buildWithProxy(base: OkHttpClient, spec: SourceProxySpec): OkHttpClient {
        val proxy = spec.resolveProxy()
        val auth = spec.proxyAuthHeader()
        spec.registerSocksLogin()
        return base.newBuilder()
            .proxy(proxy)
            .apply {
                if (auth != null) {
                    proxyAuthenticator { _, response ->
                        if (response.request.header("Proxy-Authorization") != null) null
                        else response.request.newBuilder().header("Proxy-Authorization", auth).build()
                    }
                }
            }
            .build()
    }

    private fun clientFor(proxy: SourceProxySpec?): OkHttpClient {
        if (proxy == null) return http
        val key = proxy.cacheKey()
        return synchronized(clientCache) {
            clientCache.getOrPut(key) { buildWithProxy(http, proxy) }
        }
    }

    fun playbackClientFor(proxy: SourceProxySpec?): OkHttpClient {
        if (proxy == null) return playbackClient
        val key = proxy.cacheKey()
        return synchronized(playbackCache) {
            playbackCache.getOrPut(key) { buildWithProxy(playbackClient, proxy) }
        }
    }

    private val connectedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun preconnect(host: String) {
        val now = System.nanoTime() / 1_000_000L
        val last = connectedAt[host]
        if (last != null && now - last < 240_000L) return
        connectedAt[host] = now
        val call = http.newCall(Request.Builder().url("https://$host/favicon.ico").head().header("User-Agent", "ShinyMusic/1.0 (Android music player)").build())
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                connectedAt.remove(host)
            }
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }

    private fun request(url: HttpUrl) = Request.Builder().url(url)
        .header("User-Agent", "ShinyMusic/1.0 (Android music player)")

    private suspend fun <T> fetch(request: Request, proxy: SourceProxySpec? = null, read: (Response) -> T): T =
        suspendCancellableCoroutine { continuation ->
            val call = clientFor(proxy).newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching { response.use(read) })
                }
            })
        }

    suspend fun json(
        url: HttpUrl,
        headers: Map<String, String> = emptyMap(),
        origin: HttpUrl? = null,
        allowInsecureLocal: Boolean = false,
        proxy: SourceProxySpec? = null,
        redirect: (HttpUrl) -> Boolean = { false },
    ): JsonElement {
        var current = url
        repeat(3) {
            val body = fetch(
                request(current).apply { headers.forEach { (k, v) -> header(k, v) } }.header("Accept", "application/json").build(),
                proxy,
            ) { response ->
                if (response.isRedirect) {
                    val next = response.header("Location")?.let(current::resolve)
                    val safe = next != null && (origin?.accepts(next, allowInsecureLocal) ?: next.safeHttps())
                    if (!safe || !redirect(next)) throw IOException("Invalid redirect")
                    current = next
                    return@fetch null
                }
                if (!response.isSuccessful) throw IOException("Catalogue HTTP ${response.code}")
                val source = checkNotNull(response.body).source()
                if (source.request(1024 * 1024L)) throw IOException("Oversized catalogue response")
                source.readUtf8()
            }
            if (body != null) return Json.parseToJsonElement(body)
        }
        throw IOException("Too many redirects")
    }

    suspend fun prepareAddonStream(
        url: HttpUrl,
        duration: Int,
        provider: String,
        origin: HttpUrl,
        headers: Map<String, String> = emptyMap(),
        allowDownload: Boolean = true,
        allowInsecureLocal: Boolean = false,
        acceptAlac: Boolean = true,
        maxBits: Int = Int.MAX_VALUE,
        maxRate: Int = Int.MAX_VALUE,
        proxy: SourceProxySpec? = null,
    ): PreparedFlac {
        noteOpening()
        val limit = 96 * 1024L
        val extendedLimit = 256 * 1024L
        var current = url
        var jsonUrlResolved = false
        repeat(5) {
            val sameOrigin = origin.accepts(current, allowInsecureLocal)
            if (!sameOrigin && !current.safeHttps()) throw InvalidFlac()
            val scopedHeaders = if (sameOrigin) headers else emptyMap()
            val req = request(current)
                .apply { scopedHeaders.forEach { (k, v) -> header(k, v) } }
                .header("Accept", if (jsonUrlResolved) "audio/flac, audio/mp4, */*" else "application/json, audio/flac, audio/mp4, */*")
                .header("Range", "bytes=0-${limit - 1}")
                .header("Accept-Encoding", "identity")
                .build()
            val nextStep = fetch(req, proxy) { response ->
                if (response.isRedirect) {
                    val next = response.header("Location")?.let(current::resolve) ?: throw InvalidFlac()
                    return@fetch Triple(next, null, null)
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (!jsonUrlResolved && response.isSuccessful && contentType.contains("json")) {
                    val source = checkNotNull(response.body).source()
                    if (source.request(1024 * 1024L)) throw IOException("Oversized stream response")
                    val obj = runCatching { Json.parseToJsonElement(source.readUtf8()) as? JsonObject }.getOrNull()
                        ?: throw IOException("Invalid stream JSON")
                    val raw = obj.string("url")
                        .ifBlank { obj.string("streamUrl") }
                        .ifBlank { obj.string("stream_url") }
                    val resolved = raw.takeIf(String::isNotBlank)?.let(current::resolve) ?: throw NoStream()
                    jsonUrlResolved = true
                    return@fetch Triple(resolved, null, null)
                }
                if (response.code != 206) {
                    if (!jsonUrlResolved && response.isSuccessful) {
                        val source = checkNotNull(response.body).source()
                        if (!source.request(1024 * 1024L)) {
                            val text = source.readUtf8()
                            if (text.trimStart().startsWith('{')) {
                                val obj = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                                val raw = obj?.string("url").orEmpty()
                                    .ifBlank { obj?.string("streamUrl").orEmpty() }
                                    .ifBlank { obj?.string("stream_url").orEmpty() }
                                val resolved = raw.takeIf(String::isNotBlank)?.let(current::resolve)
                                if (resolved != null) {
                                    jsonUrlResolved = true
                                    return@fetch Triple(resolved, null, null)
                                }
                            }
                        }
                    }
                    throw IOException("Range unavailable")
                }
                val range = response.header("Content-Range") ?: throw InvalidFlac()
                val total = range.substringAfter('/').toLongOrNull() ?: throw InvalidFlac()
                val count = minOf(limit, total)
                if (count < FlacInfo.HEADER_SIZE || range != "bytes 0-${count - 1}/$total") throw InvalidFlac()
                val bytes = checkNotNull(response.body).source().readByteArray(count)
                val tag = response.header("ETag")?.takeIf { it.startsWith('"') && it.endsWith('"') }
                val info = FlacInfo.parseAny(bytes, duration, acceptAlac)
                if (info == null && acceptAlac && total > count &&
                    (FlacInfo.needsMoreMp4Prefix(bytes) || FlacInfo.lateMp4Index(bytes, total) != null)) {
                    return@fetch Triple(null, null, Triple(bytes, total, tag))
                }
                if (info == null) throw InvalidFlac()
                if (info.bits > maxBits || info.rate > maxRate) throw QualityAboveCeiling(info)
                Triple(
                    null,
                    PreparedFlac(
                        url = current.toString(),
                        bytes = bytes,
                        length = total,
                        provider = provider,
                        headers = scopedHeaders,
                        tag = tag,
                        allowDownload = allowDownload,
                        info = info,
                        proxySpec = proxy,
                    ),
                    null,
                )
            }
            nextStep.second?.let { return it }
            nextStep.third?.let { (head, total, tag) ->
                val late = FlacInfo.lateMp4Index(head, total)
                val start = late ?: head.size.toLong()
                val end = minOf(if (late == null) extendedLimit else late + extendedLimit, total) - 1
                val tailReq = request(current)
                    .apply { scopedHeaders.forEach { (k, v) -> header(k, v) } }
                    .apply { tag?.let { header("If-Match", it) } }
                    .header("Range", "bytes=$start-$end")
                    .header("Accept-Encoding", "identity")
                    .build()
                val more = fetch(tailReq, proxy) { resp ->
                    if (resp.code != 206) throw IOException("Range unavailable")
                    val range = resp.header("Content-Range") ?: throw InvalidFlac()
                    if (range != "bytes $start-$end/$total") throw InvalidFlac()
                    checkNotNull(resp.body).source().readByteArray(end - start + 1)
                }
                val extended = if (late == null) head + more else head
                val info = (if (late == null) FlacInfo.alacFromMp4Prefix(extended, duration)
                    else FlacInfo.alacFromLateIndex(head, more, duration)) ?: throw InvalidFlac()
                if (info.bits > maxBits || info.rate > maxRate) throw QualityAboveCeiling(info)
                return PreparedFlac(
                    url = current.toString(),
                    bytes = extended,
                    length = total,
                    provider = provider,
                    headers = scopedHeaders,
                    tag = tag,
                    allowDownload = allowDownload,
                    info = info,
                    proxySpec = proxy,
                    index = more.takeIf { late != null },
                    indexAt = late ?: 0L,
                )
            }
            current = nextStep.first ?: throw InvalidFlac()
        }
        throw InvalidFlac()
    }

    suspend fun prepareAacStream(
        url: HttpUrl,
        duration: Int,
        provider: String,
        minBitrateBps: Int = 256_000,
        proxy: SourceProxySpec? = null,
        allowedHost: (String) -> Boolean,
    ): PreparedFlac {
        val limit = 96 * 1024L
        val extendedLimit = 256 * 1024L
        var current = url
        repeat(4) {
            if (!current.safeHttps() || !allowedHost(current.host)) throw InvalidFlac()
            val req = request(current)
                .header("Range", "bytes=0-${limit - 1}")
                .header("Accept-Encoding", "identity")
                .build()
            val step = fetch(req, proxy) { response ->
                if (response.isRedirect) {
                    val next = response.header("Location")?.let(current::resolve) ?: throw InvalidFlac()
                    return@fetch Triple(next, null, null)
                }
                if (response.code != 206) throw IOException("Range unavailable")
                val range = response.header("Content-Range") ?: throw InvalidFlac()
                val total = range.substringAfter('/').toLongOrNull() ?: throw InvalidFlac()
                val count = minOf(limit, total)
                if (count < 32 || range != "bytes 0-${count - 1}/$total") throw InvalidFlac()
                if (duration > 0 && total * 8L / duration < minBitrateBps) throw IOException("Bitrate below configured minimum")
                val bytes = checkNotNull(response.body).source().readByteArray(count)
                val tag = response.header("ETag")?.takeIf { it.startsWith('"') && it.endsWith('"') }
                val info = FlacInfo.aacFromMp4Prefix(bytes, duration)
                if (info == null && total > count && FlacInfo.needsMoreMp4Prefix(bytes)) {
                    return@fetch Triple(null, null, Triple(bytes, total, tag))
                }
                if (info == null) throw InvalidFlac()
                Triple(
                    null,
                    PreparedFlac(
                        url = current.toString(),
                        bytes = bytes,
                        length = total,
                        provider = provider,
                        tag = tag,
                        allowDownload = false,
                        info = info.copy(bytes = total, provider = provider),
                        proxySpec = proxy,
                    ),
                    null,
                )
            }
            step.second?.let { return it }
            step.third?.let { (head, total, tag) ->
                val end = minOf(extendedLimit, total) - 1
                val tailReq = request(current)
                    .apply { tag?.let { header("If-Match", it) } }
                    .header("Range", "bytes=${head.size}-$end")
                    .header("Accept-Encoding", "identity")
                    .build()
                val extended = fetch(tailReq, proxy) { resp ->
                    if (resp.code != 206) throw IOException("Range unavailable")
                    val range = resp.header("Content-Range") ?: throw InvalidFlac()
                    val expectedCount = (end - head.size + 1).toInt()
                    if (range != "bytes ${head.size}-$end/$total") throw InvalidFlac()
                    head + checkNotNull(resp.body).source().readByteArray(expectedCount.toLong())
                }
                val info = FlacInfo.aacFromMp4Prefix(extended, duration) ?: throw InvalidFlac()
                return PreparedFlac(
                    url = current.toString(),
                    bytes = extended,
                    length = total,
                    provider = provider,
                    tag = tag,
                    allowDownload = false,
                    info = info.copy(bytes = total, provider = provider),
                    proxySpec = proxy,
                )
            }
            current = step.first ?: throw InvalidFlac()
        }
        throw InvalidFlac()
    }

    suspend fun prepare(
        url: HttpUrl,
        duration: Int,
        provider: String,
        headers: Map<String, String> = emptyMap(),
        origin: HttpUrl? = null,
        proxy: SourceProxySpec? = null,
        allowedHost: (String) -> Boolean,
    ): PreparedFlac {
        noteOpening()
        val limit = 96 * 1024L
        var current = url
        repeat(4) {
            if (!allowedHost(current.host) || !(origin?.accepts(current) ?: current.safeHttps())) throw InvalidFlac()
            val request = request(current).apply { headers.forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=0-${limit - 1}")
                .header("Accept-Encoding", "identity").build()
            val prepared = fetch(request, proxy) { response ->
                if (response.isRedirect) {
                    current = response.header("Location")?.let(current::resolve) ?: throw InvalidFlac()
                    return@fetch null
                }
                if (response.code != 206) throw IOException("Range unavailable")
                val range = response.header("Content-Range") ?: throw InvalidFlac()
                val total = range.substringAfter('/').toLongOrNull() ?: throw InvalidFlac()
                val count = minOf(limit, total)
                if (count < FlacInfo.HEADER_SIZE || range != "bytes 0-${count - 1}/$total") throw InvalidFlac()
                val bytes = checkNotNull(response.body).source().readByteArray(count)
                val info = FlacInfo.parse(bytes, duration) ?: throw InvalidFlac()
                PreparedFlac(
                    current.toString(),
                    bytes,
                    total,
                    provider,
                    headers,
                    response.header("ETag")?.takeIf { it.startsWith('"') && it.endsWith('"') },
                    info = info,
                    proxySpec = proxy,
                )
            }
            if (prepared != null) return prepared
        }
        throw InvalidFlac()
    }

    internal data class RawHttpResponse(
        val ok: Boolean,
        val status: Int,
        val statusText: String,
        val url: String,
        val headers: Map<String, String>,
        val body: String,
    )

    suspend fun rawText(
        url: HttpUrl,
        maxBytes: Long = 512L * 1024L,
        headers: Map<String, String> = emptyMap(),
        origin: HttpUrl? = null,
        allowInsecureLocal: Boolean = false,
        proxy: SourceProxySpec? = null,
    ): String {
        val resp = rawHttp(
            url = url,
            method = "GET",
            headers = headers,
            bodyText = null,
            maxBytes = maxBytes,
            allowInsecureLocal = allowInsecureLocal,
            sameOriginRedirectOnly = origin,
            proxy = proxy,
        )
        if (!resp.ok) throw IOException("HTTP ${resp.status}")
        return resp.body
    }

    suspend fun rawHttp(
        url: HttpUrl,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        bodyText: String? = null,
        timeoutMs: Long = 8_000L,
        maxBytes: Long = 2L * 1024L * 1024L,
        allowInsecureLocal: Boolean = false,
        sameOriginRedirectOnly: HttpUrl? = null,
        proxy: SourceProxySpec? = null,
    ): RawHttpResponse {
        val normalizedMethod = method.uppercase().takeIf { it in setOf("GET", "POST", "HEAD", "PUT", "DELETE", "OPTIONS") }
            ?: throw IOException("Unsupported HTTP method")
        var current = url
        var currentHeaders = headers
        val clampedTimeout = timeoutMs.coerceIn(1_000L, 18_000L)
        repeat(5) {
            val allowed = current.isHttps && current.username.isEmpty() && current.password.isEmpty() ||
                (allowInsecureLocal && current.scheme == "http" && current.isPrivateLocalHost() && current.username.isEmpty() && current.password.isEmpty())
            if (!allowed) throw IOException("Blocked non-HTTPS request")
            if (sameOriginRedirectOnly != null && !sameOriginRedirectOnly.accepts(current, allowInsecureLocal)) {
                throw IOException("Invalid redirect")
            }
            val builder = Request.Builder().url(current)
                .header("User-Agent", "ShinyMusic/1.0 (Android music player)")
            currentHeaders.forEach { (k, v) ->
                if (!k.equals("Host", true) && !k.equals("Content-Length", true) && !k.equals("Proxy-Authorization", true)) {
                    builder.header(k, v)
                }
            }
            val mediaBody = if (normalizedMethod in setOf("POST", "PUT") && bodyText != null) {
                okhttp3.RequestBody.create(null, bodyText)
            } else null
            builder.method(normalizedMethod, if (normalizedMethod in setOf("POST", "PUT")) (mediaBody ?: okhttp3.RequestBody.create(null, ByteArray(0))) else null)
            val baseClient = clientFor(proxy)
            val callClient = if (clampedTimeout != 18_000L) {
                baseClient.newBuilder().callTimeout(clampedTimeout, TimeUnit.MILLISECONDS).build()
            } else baseClient
            val nextOrResult = suspendCancellableCoroutine<Pair<HttpUrl?, RawHttpResponse?>> { cont ->
                val call = callClient.newCall(builder.build())
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
                    override fun onResponse(call: Call, response: Response) {
                        cont.resumeWith(runCatching {
                            response.use { r ->
                                if (r.isRedirect) {
                                    val next = r.header("Location")?.let(current::resolve)
                                        ?: throw IOException("Invalid redirect")
                                    return@use next to null
                                }
                                val respHeaders = buildMap {
                                    for (i in 0 until r.headers.size) {
                                        put(r.headers.name(i).lowercase(), r.headers.value(i))
                                    }
                                }
                                val text = if (normalizedMethod == "HEAD") {
                                    ""
                                } else {
                                    val src = r.body.source()
                                    if (src.request(maxBytes)) throw IOException("Response too large")
                                    src.readUtf8()
                                }
                                null to RawHttpResponse(
                                    ok = r.isSuccessful,
                                    status = r.code,
                                    statusText = r.message,
                                    url = current.toString(),
                                    headers = respHeaders,
                                    body = text,
                                )
                            }
                        })
                    }
                })
            }
            nextOrResult.second?.let { return it }
            val next = nextOrResult.first ?: throw IOException("Invalid redirect")
            if (next.host != current.host || next.port != current.port || next.scheme != current.scheme) {
                currentHeaders = currentHeaders.filterKeys {
                    !it.equals("Authorization", true) && !it.equals("Cookie", true) && !it.equals("X-Emby-Token", true)
                }
            }
            current = next
        }
        throw IOException("Too many redirects")
    }
}

internal fun HttpUrl.safeHttps() = isHttps && port == 443 && username.isEmpty() && password.isEmpty()

internal fun HttpUrl.isPrivateLocalHost(): Boolean {
    val h = host.lowercase().removePrefix("[").removeSuffix("]")
    if (h == "localhost" || h == "::1" || h.endsWith(".local")) return true
    if ('.' !in h && ':' !in h && h.isNotEmpty()) return true
    val parts = h.split('.')
    if (parts.size != 4) return false
    val octets = parts.map { it.toIntOrNull() ?: return false }
    if (octets.any { it !in 0..255 }) return false
    return when (octets[0]) {
        10, 127 -> true
        172 -> octets[1] in 16..31
        192 -> octets[1] == 168
        100 -> octets[1] in 64..127
        else -> false
    }
}

internal fun HttpUrl.accepts(other: HttpUrl, allowInsecureLocal: Boolean = false): Boolean {
    if (host != other.host || port != other.port || other.username.isNotEmpty() || other.password.isNotEmpty() || other.fragment != null) {
        return false
    }
    if (isHttps && other.isHttps) return true
    return allowInsecureLocal && !isHttps && !other.isHttps && isPrivateLocalHost()
}
