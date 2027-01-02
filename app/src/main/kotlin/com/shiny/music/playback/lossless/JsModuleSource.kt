package com.shiny.music.playback.lossless

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.shiny.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

internal data class JsModuleEntry(
    val id: String,
    val name: String,
    val author: String = "",
    val version: String = "",
    val description: String = "",
    val downloadUrl: String,
    val allowDownloads: Boolean = true,
    val checkValidLossless: Boolean = false,
    val formats: List<String> = emptyList(),
    val capabilities: List<String> = emptyList(),
    val settings: List<AddonSettingSpec> = emptyList(),
)

internal sealed interface ExtensionPreview {
    data class HttpAddon(
        val manifestUrl: String,
        val manifest: AddonManifest,
    ) : ExtensionPreview

    data class JsPack(
        val manifestUrl: String,
        val name: String,
        val version: String,
        val description: String,
        val modules: List<JsModuleEntry>,
    ) : ExtensionPreview
}

internal fun normalizeExtensionUrl(raw: String, allowInsecureLocal: Boolean = false): HttpUrl? {
    val trimmed = raw.replace(Regex("[\\r\\n]+"), "").trim()
    if (trimmed.isEmpty()) return null
    val parsed = extensionLocation(trimmed) ?: return null
    if (parsed.username.isNotBlank() || parsed.password.isNotBlank() || parsed.fragment != null) return null
    val schemeAllowed = parsed.isHttps || (allowInsecureLocal && parsed.scheme == "http" && parsed.isPrivateLocalHost())
    if (!schemeAllowed) return null
    return parsed
}

internal fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

internal fun jsModuleFile(dir: File, id: String): File {
    val safeId = id.replace(Regex("""[^A-Za-z0-9._-]"""), "_").take(80).ifBlank { "module" }
    return File(dir, "$safeId.js")
}

internal fun parseJsModulePack(
    root: JsonObject,
    manifestUrl: HttpUrl,
    allowInsecureLocal: Boolean = false,
): ExtensionPreview.JsPack? {
    val rawList = (root["category:music"] as? JsonArray)
        ?: (root["modules"] as? JsonArray)
        ?: return null
    val packDownloads = root["allowDownloads"]?.let { el ->
        when ((el as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()) {
            "0", "false", "no" -> false
            else -> true
        }
    } ?: true
    val packCheckOutput = root["checkValidLossless"]?.let { el ->
        when ((el as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()) {
            "1", "true", "yes" -> true
            else -> false
        }
    } ?: false
    val modules = rawList.take(32).mapNotNull { entry ->
        val obj = entry as? JsonObject ?: return@mapNotNull null
        val download = obj.string("download").ifBlank { obj.string("url") }.trim()
        if (download.isBlank()) return@mapNotNull null
        val isModule = obj.string("type").equals("MODULE", true) ||
            download.substringBefore('?').substringBefore('#').endsWith(".js", true)
        if (!isModule) return@mapNotNull null
        val resolved = manifestUrl.resolve(download)?.let { normalizeExtensionUrl(it.toString(), allowInsecureLocal) }
            ?: return@mapNotNull null
        val noCreds = resolved.username.isEmpty() && resolved.password.isEmpty()
        val allowed = noCreds && (resolved.isHttps || (allowInsecureLocal && resolved.scheme == "http" && resolved.isPrivateLocalHost()))
        if (!allowed) return@mapNotNull null
        val name = obj.string("name").ifBlank { obj.string("title") }.trim().take(48).ifBlank { return@mapNotNull null }
        val rawId = obj.string("id").trim().ifBlank { name }
        val id = rawId.replace(Regex("""[^A-Za-z0-9._-]"""), "-").take(64).ifBlank { "module" }
        val labels = ((obj["tags"] as? JsonArray).orEmpty() + (obj["labels"] as? JsonArray).orEmpty())
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.take(24) }
            .filter(String::isNotEmpty)
        val formats = labels.mapNotNull {
            when (it.lowercase()) {
                "flac" -> "FLAC"
                "alac" -> "ALAC"
                else -> null
            }
        }.distinct()
        val caps = labels.mapNotNull {
            when (it.lowercase()) {
                "hi-res", "hires", "hi res" -> "Hi-Res"
                "lossless" -> "Lossless"
                "isrc" -> "isrc"
                else -> null
            }
        }.distinct()
        JsModuleEntry(
            id = id,
            name = name,
            author = obj.string("author").trim().take(40),
            version = obj.string("version").trim().take(24),
            description = obj.string("description").trim().take(160),
            downloadUrl = resolved.toString(),
            allowDownloads = packDownloads,
            checkValidLossless = packCheckOutput,
            formats = formats,
            capabilities = caps,
        )
    }
    if (modules.isEmpty()) return null
    return ExtensionPreview.JsPack(
        manifestUrl = manifestUrl.toString(),
        name = root.string("name").trim().take(48).ifBlank { manifestUrl.host },
        version = root.string("version").trim().take(24),
        description = root.string("description").trim().take(160),
        modules = modules,
    )
}

internal suspend fun inspectExtensionUrl(
    rawUrl: String,
    bearerToken: String = "",
    allowInsecureLocal: Boolean = false,
    proxy: SourceProxySpec? = null,
): ExtensionPreview {
    val parsed = normalizeExtensionUrl(rawUrl, allowInsecureLocal)
        ?: throw IOException(
            if (allowInsecureLocal) "Enter a valid HTTPS URL, or HTTP for a local LAN/localhost address."
            else "Enter a valid HTTPS manifest.json or .js module URL.",
        )
    val last = parsed.pathSegments.lastOrNull().orEmpty()
    if (parsed.githubFile() && bearerToken.isNotBlank()) throw IOException("Use a public GitHub link without a token.")
    val headers = if (bearerToken.isBlank() || parsed.githubFile()) emptyMap() else mapOf("Authorization" to "Bearer ${bearerToken.trim()}")
    if (last.endsWith(".js", ignoreCase = true)) {
        val code = FlacHttp.rawText(
            url = parsed,
            maxBytes = 512L * 1024L,
            headers = headers,
            allowInsecureLocal = allowInsecureLocal,
            proxy = proxy,
        )
        if (code.trimStart().startsWith("<") || !code.contains("search", ignoreCase = true)) {
            throw IOException("JS module does not export searchTracks or search.")
        }
        val inferredName = last.removeSuffix(".js").replace(Regex("[-_]+"), " ")
            .replaceFirstChar { it.uppercase() }.take(48).ifBlank { parsed.host }
        return ExtensionPreview.JsPack(
            manifestUrl = parsed.toString(),
            name = inferredName,
            version = "1.0.0",
            description = "Standalone JavaScript module",
            modules = listOf(
                JsModuleEntry(
                    id = parsed.host + "-" + last.removeSuffix(".js").replace(Regex("""[^A-Za-z0-9._-]"""), "-"),
                    name = inferredName,
                    downloadUrl = parsed.toString(),
                ),
            ),
        )
    }

    val manifestUrl = normalizeAddonManifestUrl(parsed.toString(), allowInsecureLocal)
        ?: throw IOException("Enter a valid HTTPS manifest.json or .js module URL.")
    val json = if (manifestUrl.githubFile()) {
        val text = FlacHttp.rawText(manifestUrl, maxBytes = 1024L * 1024L, proxy = proxy)
        Json.parseToJsonElement(text.removePrefix("\uFEFF"))
    } else FlacHttp.json(
        url = manifestUrl,
        headers = headers,
        origin = manifestUrl,
        allowInsecureLocal = allowInsecureLocal,
        proxy = proxy,
    ) { manifestUrl.accepts(it, allowInsecureLocal) }
    val obj = json as? JsonObject ?: throw IOException("Manifest must be a JSON object.")
    parseJsModulePack(obj, manifestUrl, allowInsecureLocal)?.let { return it }
    val endpoint = if (manifestUrl.githubFile()) {
        val base = obj.string("baseUrl").ifBlank { obj.string("base_url") }.ifBlank { obj.string("endpoint") }
        val api = normalizeAddonManifestUrl(base)
        if (api == null || api.githubFile()) throw IOException("This file needs a hosted add-on API or a JavaScript module pack.")
        api
    } else manifestUrl
    return ExtensionPreview.HttpAddon(
        manifestUrl = endpoint.toString(),
        manifest = parseAddonManifest(obj, manifestUrl.host),
    )
}

internal suspend fun downloadAndSaveJsModule(
    entry: JsModuleEntry,
    sourceId: String,
    modulesDir: File,
    bearerToken: String = "",
    allowInsecureLocal: Boolean = false,
    proxy: SourceProxySpec? = null,
): String {
    val url = normalizeExtensionUrl(entry.downloadUrl, allowInsecureLocal)
        ?: throw IOException("Invalid module script URL.")
    val headers = if (bearerToken.isBlank() || url.githubFile()) emptyMap() else mapOf("Authorization" to "Bearer ${bearerToken.trim()}")
    val script = FlacHttp.rawText(
        url = url,
        maxBytes = 512L * 1024L,
        headers = headers,
        allowInsecureLocal = allowInsecureLocal,
        proxy = proxy,
    )
    if (script.isBlank() || script.trimStart().startsWith("<") || !script.contains("search", ignoreCase = true))
        throw IOException("Expected a Shiny-compatible JavaScript music module.")
    modulesDir.mkdirs()
    val target = jsModuleFile(modulesDir, sourceId)
    val tmp = File(modulesDir, "${target.name}.tmp")
    tmp.writeText(script, Charsets.UTF_8)
    if (!tmp.renameTo(target)) {
        target.writeText(script, Charsets.UTF_8)
        tmp.delete()
    }
    return sha256Hex(script)
}

private val SHINY_SANDBOX_BOOTSTRAP = """
var globalThis = this;
var module = { exports: {} };
var exports = module.exports;
var console = {
  log: function () {},
  info: function () {},
  warn: function () {},
  error: function () {},
  debug: function () {}
};
function Headers(init) {
  this._map = {};
  if (init && typeof init === 'object') {
    var keys = Object.keys(init);
    for (var i = 0; i < keys.length; i++) {
      this._map[keys[i].toLowerCase()] = String(init[keys[i]]);
    }
  }
}
Headers.prototype.get = function (k) {
  var v = this._map[String(k || '').toLowerCase()];
  return v === undefined ? null : v;
};
Headers.prototype.has = function (k) {
  return this._map[String(k || '').toLowerCase()] !== undefined;
};
function AbortController() {
  this.signal = { aborted: false };
}
AbortController.prototype.abort = function () {
  this.signal.aborted = true;
};
var AbortSignal = {
  timeout: function (ms) {
    return { aborted: false, timeoutMs: Number(ms) || 8000 };
  }
};
function setTimeout(fn, ms) {
  if (typeof fn !== 'function') return 0;
  var wait = Math.max(0, Math.min(3000, Number(ms) || 0));
  Promise.resolve().then(function () { return __shiny_sleep(wait); }).then(function () {
    try { fn(); } catch (_) {}
  });
  return 1;
}
function clearTimeout() {}
function URLSearchParams(init) {
  this._pairs = [];
  if (typeof init === 'string') {
    var s = init.charAt(0) === '?' ? init.slice(1) : init;
    if (s) {
      var parts = s.split('&');
      for (var i = 0; i < parts.length; i++) {
        var idx = parts[i].indexOf('=');
        if (idx >= 0) this._pairs.push([decodeURIComponent(parts[i].slice(0, idx)), decodeURIComponent(parts[i].slice(idx + 1))]);
        else if (parts[i]) this._pairs.push([decodeURIComponent(parts[i]), '']);
      }
    }
  } else if (init && typeof init === 'object') {
    var ks = Object.keys(init);
    for (var j = 0; j < ks.length; j++) {
      if (init[ks[j]] != null) this._pairs.push([ks[j], String(init[ks[j]])]);
    }
  }
}
URLSearchParams.prototype.append = function (k, v) { this._pairs.push([String(k), String(v)]); };
URLSearchParams.prototype.set = function (k, v) {
  var key = String(k);
  this._pairs = this._pairs.filter(function (p) { return p[0] !== key; });
  this._pairs.push([key, String(v)]);
};
URLSearchParams.prototype.get = function (k) {
  for (var i = 0; i < this._pairs.length; i++) if (this._pairs[i][0] === k) return this._pairs[i][1];
  return null;
};
URLSearchParams.prototype.toString = function () {
  return this._pairs.map(function (p) { return encodeURIComponent(p[0]) + '=' + encodeURIComponent(p[1]); }).join('&');
};
function URL(raw, base) {
  var s = String(raw || '');
  if (base && !/^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(s)) {
    var b = String(base);
    if (s.charAt(0) === '/') {
      var bm = b.match(/^([a-zA-Z][a-zA-Z0-9+.-]*:\/\/[^/?#]+)/);
      s = (bm ? bm[1] : '') + s;
    } else {
      s = b.replace(/[#?].*$/, '').replace(/[^/]*$/, '') + s;
    }
  }
  var m = s.match(/^([a-zA-Z][a-zA-Z0-9+.-]*):\/\/([^/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/);
  if (!m) throw new TypeError('Invalid URL: ' + raw);
  this.protocol = m[1].toLowerCase() + ':';
  this.host = m[2];
  var hp = m[2].split(':');
  this.hostname = hp[0];
  this.port = hp.length > 1 ? hp[1] : '';
  this.origin = this.protocol + '//' + this.host;
  this.pathname = m[3] || '/';
  this.search = m[4] || '';
  this.hash = m[5] || '';
  this.searchParams = new URLSearchParams(this.search);
  this.href = this.origin + this.pathname + this.search + this.hash;
}
URL.prototype.toString = function () {
  var q = this.searchParams.toString();
  var search = q ? '?' + q : '';
  return this.origin + this.pathname + search + this.hash;
};
function fetch(url, opts) {
  opts = opts || {};
  if (opts.signal && opts.signal.aborted) {
    return Promise.reject(new Error('Aborted'));
  }
  var method = String(opts.method || 'GET').toUpperCase();
  var headers = {};
  if (opts.headers && typeof opts.headers === 'object') {
    if (opts.headers._map && typeof opts.headers._map === 'object') {
      var hks = Object.keys(opts.headers._map);
      for (var h = 0; h < hks.length; h++) headers[hks[h]] = String(opts.headers._map[hks[h]]);
    } else if (Array.isArray(opts.headers)) {
      for (var a = 0; a < opts.headers.length; a++) {
        var pair = opts.headers[a];
        if (pair && pair.length >= 2) headers[String(pair[0])] = String(pair[1]);
      }
    } else {
      var ks = Object.keys(opts.headers);
      for (var i = 0; i < ks.length; i++) headers[ks[i]] = String(opts.headers[ks[i]]);
    }
  }
  var body = opts.body == null ? '' : (typeof opts.body === 'string' ? opts.body : JSON.stringify(opts.body));
  var timeoutMs = (opts.signal && opts.signal.timeoutMs) ? Number(opts.signal.timeoutMs) : 12000;
  return __shiny_fetch(String(url), method, JSON.stringify(headers), body, timeoutMs).then(function (raw) {
    var res = JSON.parse(raw);
    return {
      ok: !!res.ok,
      status: res.status || 0,
      statusText: res.statusText || '',
      url: res.url || String(url),
      headers: new Headers(res.headers || {}),
      text: function () { return Promise.resolve(res.body || ''); },
      json: function () {
        try { return Promise.resolve(JSON.parse(res.body || 'null')); }
        catch (e) { return Promise.reject(e); }
      }
    };
  });
}
var __shiny_b64chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=';
function btoa(input) {
  var str = String(input), out = '';
  for (var i = 0; i < str.length;) {
    var a = str.charCodeAt(i++), b = str.charCodeAt(i++), c = str.charCodeAt(i++);
    var e1 = a >> 2, e2 = ((a & 3) << 4) | (b >> 4), e3 = ((b & 15) << 2) | (c >> 6), e4 = c & 63;
    if (isNaN(b)) e3 = e4 = 64; else if (isNaN(c)) e4 = 64;
    out += __shiny_b64chars.charAt(e1) + __shiny_b64chars.charAt(e2) + __shiny_b64chars.charAt(e3) + __shiny_b64chars.charAt(e4);
  }
  return out;
}
function atob(input) {
  var str = String(input).replace(/=+$/, ''), out = '';
  for (var bc = 0, bs = 0, buf, idx = 0; (buf = str.charAt(idx++)); ~buf && (bs = bc % 4 ? bs * 64 + buf : buf, bc++ % 4) ? out += String.fromCharCode(255 & bs >> (-2 * bc & 6)) : 0) {
    buf = __shiny_b64chars.indexOf(buf);
  }
  return out;
}
""".trimIndent()

internal object JsModuleSandbox {
    private const val MAX_MEMORY_BYTES = 24L * 1024L * 1024L
    private const val MAX_STACK_BYTES = 512L * 1024L
    private const val MAX_REQUESTS_PER_CALL = 12
    private const val MAX_LANES = 3
    private val slots = Semaphore(MAX_LANES)
    private val engineCount = Any()
    private val idleLanes = ConcurrentLinkedQueue<Lane>()
    private val hungScripts = ConcurrentHashMap.newKeySet<String>()
    private val runs = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private class Lane {
        @Volatile private var thread: Thread? = null
        private val executor = ThreadPoolExecutor(1, 1, 60, TimeUnit.SECONDS, LinkedBlockingQueue()) { task ->
            Thread(task, "shiny-quickjs").apply { isDaemon = true }.also { thread = it }
        }.apply { allowCoreThreadTimeOut(true) }
        val dispatcher = executor.asCoroutineDispatcher()

        fun abandon() {
            thread?.priority = Thread.MIN_PRIORITY
            executor.shutdownNow()
        }
    }

    suspend fun invokeSearch(
        script: String,
        query: String,
        limit: Int,
        settings: Map<String, String>,
        allowInsecureLocal: Boolean,
        proxy: SourceProxySpec?,
        timeoutMs: Long = 8_000L,
    ): JsonElement = runSandboxed(
        script = script,
        callJs = buildString {
            val qJson = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(query))
            val ctxJson = Json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("settings", buildJsonObject {
                        settings.forEach { (k, v) -> put(k, v) }
                    })
                },
            )
            append("var __m = (module && module.exports) || exports || {};\n")
            append("var __tracksFn = __m.searchTracks || globalThis.searchTracks;\n")
            append("var __searchFn = __m.search || globalThis.search;\n")
            append("var __res;\n")
            append("if (typeof __tracksFn === 'function') { __res = await __tracksFn(").append(qJson).append(", ").append(limit).append(", ").append(ctxJson).append("); }\n")
            append("else if (typeof __searchFn === 'function') { __res = __searchFn.length <= 2 ? await __searchFn(").append(qJson).append(", ").append(ctxJson).append(") : await __searchFn(").append(qJson).append(", ").append(limit).append(", ").append(ctxJson).append("); }\n")
            append("else { return JSON.stringify({ __error: 'Module does not export searchTracks or search' }); }\n")
            append("return JSON.stringify(__res == null ? [] : __res);")
        },
        allowInsecureLocal = allowInsecureLocal,
        proxy = proxy,
        timeoutMs = timeoutMs,
    )

    suspend fun invokeStream(
        script: String,
        trackId: String,
        quality: String,
        settings: Map<String, String>,
        allowInsecureLocal: Boolean,
        proxy: SourceProxySpec?,
        timeoutMs: Long = 8_000L,
    ): JsonElement = runSandboxed(
        script = script,
        callJs = buildString {
            val idJson = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(trackId))
            val qJson = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(quality))
            val ctxJson = Json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("settings", buildJsonObject {
                        settings.forEach { (k, v) -> put(k, v) }
                    })
                },
            )
            append("var __m = (module && module.exports) || exports || {};\n")
            append("var __fn = __m.getTrackStreamUrl || __m.getStream || __m.resolveStream || globalThis.getTrackStreamUrl || globalThis.getStream;\n")
            append("if (typeof __fn !== 'function') { return JSON.stringify({ __error: 'Module does not export getTrackStreamUrl' }); }\n")
            append("var __res = await __fn(").append(idJson).append(", ").append(qJson).append(", ").append(ctxJson).append(");\n")
            append("return JSON.stringify(__res == null ? null : __res);")
        },
        allowInsecureLocal = allowInsecureLocal,
        proxy = proxy,
        timeoutMs = timeoutMs,
    )

    // QuickJS has no interrupt, so a looping script keeps its thread: leave it behind and never run it again.
    private suspend fun runDetached(scriptId: String, timeoutMs: Long, block: suspend (CoroutineDispatcher) -> Boolean): Boolean {
        slots.acquire()
        if (scriptId in hungScripts) {
            slots.release()
            throw IOException("Module stopped responding. Refresh or remove it.")
        }
        val lane = idleLanes.poll() ?: Lane()
        val task = runs.async { block(lane.dispatcher) }
        runs.launch {
            if (withTimeoutOrNull(timeoutMs + 1_000L) { task.join() } == null) {
                task.cancel()
                if (withTimeoutOrNull(1_000L) { task.join() } == null) {
                    hungScripts += scriptId
                    lane.abandon()
                    slots.release()
                    return@launch
                }
            }
            idleLanes += lane
            slots.release()
        }
        try {
            return withTimeoutOrNull(timeoutMs) { task.await() } ?: false
        } finally {
            task.cancel()
        }
    }

    private suspend fun runSandboxed(
        script: String,
        callJs: String,
        allowInsecureLocal: Boolean,
        proxy: SourceProxySpec?,
        timeoutMs: Long,
    ): JsonElement {
        val requests = AtomicInteger(0)
        val resultRef = AtomicReference<String?>(null)
        val errorRef = AtomicReference<String?>(null)
        val clampedMs = timeoutMs.coerceIn(2_000L, 20_000L)
        val scriptId = sha256Hex(script)
        val completed = runDetached(scriptId, clampedMs) { jsDispatcher ->
            withContext(jsDispatcher) {
                val qjs = synchronized(engineCount) { QuickJs.create(jsDispatcher) }
                try {
                    qjs.memoryLimit = MAX_MEMORY_BYTES
                    qjs.maxStackSize = MAX_STACK_BYTES
                    qjs.function("__shiny_done") { args ->
                        resultRef.compareAndSet(null, args.getOrNull(0)?.toString())
                        ""
                    }
                    qjs.function("__shiny_fail") { args ->
                        errorRef.compareAndSet(null, args.getOrNull(0)?.toString() ?: "Module error")
                        ""
                    }
                    qjs.asyncFunction("__shiny_sleep") { args ->
                        val ms = (args.getOrNull(0) as? Number)?.toLong()?.coerceIn(0L, 3_000L) ?: 0L
                        delay(ms)
                        ""
                    }
                    qjs.asyncFunction("__shiny_fetch") { args ->
                        if (requests.incrementAndGet() > MAX_REQUESTS_PER_CALL) {
                            throw IOException("Module exceeded request limit")
                        }
                        val rawUrl = args.getOrNull(0)?.toString() ?: throw IOException("Missing URL")
                        val method = args.getOrNull(1)?.toString() ?: "GET"
                        val headersJson = args.getOrNull(2)?.toString().orEmpty()
                        val body = args.getOrNull(3)?.toString()?.takeIf { it.isNotEmpty() }
                        val reqTimeout = (args.getOrNull(4) as? Number)?.toLong()?.coerceIn(1_000L, 16_000L) ?: 12_000L
                        val parsedUrl = rawUrl.toHttpUrlOrNull() ?: throw IOException("Invalid URL")
                        val parsedHeaders = runCatching {
                            (Json.parseToJsonElement(headersJson) as? JsonObject)?.mapValues {
                                (it.value as? JsonPrimitive)?.contentOrNull.orEmpty()
                            }.orEmpty()
                        }.getOrDefault(emptyMap())
                        val resp = FlacHttp.rawHttp(
                            url = parsedUrl,
                            method = method,
                            headers = parsedHeaders,
                            bodyText = body,
                            timeoutMs = reqTimeout,
                            maxBytes = 2L * 1024L * 1024L,
                            allowInsecureLocal = allowInsecureLocal,
                            proxy = proxy,
                        )
                        Json.encodeToString(
                            JsonObject.serializer(),
                            buildJsonObject {
                                put("ok", resp.ok)
                                put("status", resp.status)
                                put("statusText", resp.statusText)
                                put("url", resp.url)
                                put("headers", buildJsonObject { resp.headers.forEach { (k, v) -> put(k, v) } })
                                put("body", resp.body)
                            },
                        )
                    }
                    val wrapped = buildString {
                        append(SHINY_SANDBOX_BOOTSTRAP)
                        append("\n")
                        append(script)
                        append("\n;\n(async function(){\n")
                        append("try {\n")
                        append("var __out = await (async function(){\n")
                        append(callJs)
                        append("\n})();\n")
                        append("__shiny_done(__out == null ? 'null' : String(__out));\n")
                        append("} catch (__err) {\n")
                        append("__shiny_fail(__err && __err.message ? String(__err.message) : String(__err));\n")
                        append("}\n")
                        append("})();")
                    }
                    qjs.evaluate<Any?>(wrapped)
                    true
                } finally {
                    withContext(NonCancellable + jsDispatcher) {
                        runCatching { synchronized(engineCount) { qjs.close() } }
                    }
                }
            }
        }
        if (!completed) throw IOException("Module timed out")
        errorRef.get()?.let { throw IOException(it) }
        val rawResult = resultRef.get() ?: throw IOException("Module returned no result")
        val parsed = Json.parseToJsonElement(rawResult)
        val errMsg = (parsed as? JsonObject)?.string("__error")?.takeIf(String::isNotBlank)
        if (errMsg != null) throw IOException(errMsg)
        return parsed
    }
}

private fun JsonElement.extractModuleStreamUrl(): String? = when (this) {
    is JsonPrimitive -> contentOrNull?.trim()?.takeIf(String::isNotBlank)
    is JsonObject -> string("streamUrl")
        .ifBlank { string("url") }
        .ifBlank { string("stream_url") }
        .trim()
        .takeIf(String::isNotBlank)
    else -> null
}

private fun JsonElement.extractModuleRows(): JsonArray =
    try { extractAddonRows(this) } catch (_: IOException) { JsonArray(emptyList()) }

private fun JsonObject.moduleFormatHint(): String =
    string("format")
        .ifBlank { string("codec") }
        .ifBlank { string("mimeType") }
        .ifBlank { string("mime") }
        .ifBlank { string("container") }
        .lowercase()

private fun String.moduleIsPossibleLossless(acceptAlac: Boolean): Boolean {
    if (isBlank()) return true
    if (contains("flac") || contains("lossless") || contains("hi-res") || contains("hires")) return true
    return acceptAlac && (contains("alac") || endsWith("m4a") || contains("audio/mp4"))
}

internal class JsModuleSource(
    private val config: ProviderSettings,
    private val modulesDir: File,
    private val cacheDir: File? = null,
    private val outputSupportsLossless: () -> Boolean = { true },
    private val acceptAlac: () -> Boolean = { true },
    private val desk: MatchDesk? = null,
) : FlacProvider {
    override val name = config.name
    override val skipReason: String?
        get() = if (config.addonCheckValidLossless && !outputSupportsLossless()) {
            "Requires wired, USB, or HDMI lossless output"
        } else null
    override val usable: Boolean get() = skipReason == null
    private val verified = VerifiedRecordings(cacheDir)

    private fun readVerifiedScript(): String {
        val file = jsModuleFile(modulesDir, config.id)
        if (!file.isFile || file.length() <= 0L || file.length() > 512L * 1024L) {
            throw IOException("Module script missing. Tap Refresh module.")
        }
        val text = file.readText(Charsets.UTF_8)
        if (config.jsModuleSha256.isNotBlank() && sha256Hex(text) != config.jsModuleSha256) {
            throw IOException("Module integrity check failed. Reinstall module.")
        }
        return text
    }

    private fun desiredQuality(ceiling: QualityCeiling): String {
        val custom = config.addonSettings["quality"]
        if (!custom.isNullOrBlank()) return custom
        return if (ceiling.maxBits <= 16 && ceiling.maxRate <= 48_000) "LOSSLESS" else "HI_RES"
    }

    override fun remembers(target: Recording): Boolean = verified.read(target) != null

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean): PreparedFlac? =
        lookup(song, allowed, QualityCeiling.Uncapped)

    override suspend fun lookup(song: MediaMetadata, allowed: () -> Boolean, ceiling: QualityCeiling): PreparedFlac? {
        if (!usable || !allowed()) return null
        val script = readVerifiedScript()
        val target = Recording.of(song)
        val allowAlac = acceptAlac()
        val effectiveCeiling = config.qualityCeilingOverride()?.let { override ->
            QualityCeiling(minOf(ceiling.maxBits, override.maxBits), minOf(ceiling.maxRate, override.maxRate))
        } ?: ceiling
        val choice = desk?.choice(song.id)?.takeIf { it.source == config.id }
        val skip = desk?.excluded(song.id, config.id).orEmpty()
        verified.read(target)?.takeIf { choice == null && it !in skip }?.let { saved ->
            try {
                return open(script, saved, song.duration, effectiveCeiling, allowAlac)
            } catch (e: CancellationException) {
                throw e
            } catch (_: QualityAboveCeiling) {
            } catch (_: Exception) {
                verified.write(target, null)
            }
            if (!allowed()) return null
        }
        val queries = choice?.let { listOf(it.query) } ?: (listOfNotNull(
            target.isrc?.takeIf { config.addonCapabilities.any { cap -> cap.equals("isrc", true) } }
        ) + (desk?.phrases(song, config.id) ?: expandedPhrases(song)))
        return verifyBatches(queries.chunked(1), allowed, { batch ->
            rows(script, batch.first(), target, allowAlac).filter { hit ->
                hit.id.isNotBlank() && hit.eligible && !hit.format.aacLabel() && hit.score != null && hit.id !in skip &&
                    (choice == null || hit.id == choice.id)
            }.sortedBy { it.score }.also { hits ->
                if (uncertain(hits.map { IdentityEvidence(it.recording, checkNotNull(it.score)) })) throw AmbiguousRecording()
            }
        }, { it.id }) { group ->
            var error: Exception? = null
            for (hit in group) {
                val id = hit.id
                if (!allowed()) throw CancellationException("Lookup stopped")
                try {
                    val result = open(script, id, song.duration, effectiveCeiling, allowAlac)
                    if (choice == null) verified.write(target, id)
                    else desk?.recordSpelling(song, config.id, hit.recording)
                    return@verifyBatches result.copy(evidence = IdentityEvidence(hit.recording, checkNotNull(hit.score)))
                } catch (cancel: CancellationException) { throw cancel }
                catch (failure: Exception) { error = failure }
            }
            throw checkNotNull(error)
        }
    }

    override suspend fun selectedAac(target: Recording, pick: MatchChoice): PreparedFlac? {
        if (!usable || pick.source != config.id || !pick.aac) return null
        val script = readVerifiedScript()
        val hit = rows(script, pick.query, target, false).singleOrNull {
            it.id == pick.id && it.format.aacLabel() && it.selectable
        } ?: return null
        val result = JsModuleSandbox.invokeStream(
            script = script, trackId = pick.id, quality = "HIGH", settings = config.addonSettings,
            allowInsecureLocal = config.allowInsecureLocal, proxy = config.proxySpec(),
            timeoutMs = maxOf(config.seconds * 1000L, 16_000L),
        )
        val url = result.extractModuleStreamUrl()?.toHttpUrlOrNull() ?: return null
        return verifiedAddonAac(url, target, hit.recording, name, config.proxySpec())
    }

    override val hasCatalogue = true
    override suspend fun browse(query: String, target: Recording) = rows(readVerifiedScript(), query, target, acceptAlac())

    private suspend fun rows(script: String, phrase: String, target: Recording, allowAlac: Boolean): List<CatalogueRow> {
        val result = JsModuleSandbox.invokeSearch(
            script = script,
            query = phrase,
            limit = 30,
            settings = config.addonSettings,
            allowInsecureLocal = config.allowInsecureLocal,
            proxy = config.proxySpec(),
            timeoutMs = maxOf(config.seconds * 1000L, 16_000L),
        )
        return result.extractModuleRows().take(60).mapNotNull { el ->
            val row = el as? JsonObject ?: return@mapNotNull null
            val rec = row.addonRecording(row.extractDurationSeconds() ?: 0)
            val format = row.moduleFormatHint()
            CatalogueRow(row.providerTrackId(), rec, format,
                target.catalogueRank(rec), format.moduleIsPossibleLossless(allowAlac) || format.aacLabel())
        }
    }

    private suspend fun open(
        script: String, id: String, duration: Int, ceiling: QualityCeiling, allowAlac: Boolean,
    ): PreparedFlac {
        val proxy = config.proxySpec()
        val result = JsModuleSandbox.invokeStream(
            script = script,
            trackId = id,
            quality = desiredQuality(ceiling),
            settings = config.addonSettings,
            allowInsecureLocal = config.allowInsecureLocal,
            proxy = proxy,
            timeoutMs = maxOf(config.seconds * 1000L, 16_000L),
        )
        val url = result.extractModuleStreamUrl()?.toHttpUrlOrNull() ?: throw NoStream()
        return FlacHttp.prepareAddonStream(
            url = url,
            duration = duration,
            provider = name,
            origin = url,
            headers = emptyMap(),
            allowDownload = config.addonAllowDownloads,
            allowInsecureLocal = config.allowInsecureLocal,
            acceptAlac = allowAlac,
            maxBits = ceiling.maxBits,
            maxRate = ceiling.maxRate,
            proxy = proxy,
        )
    }
}

internal suspend fun probeJsModule(
    config: ProviderSettings,
    modulesDir: File,
    outputSupportsLossless: () -> Boolean = { true },
): SourceProbeResult {
    val startAll = System.nanoTime()
    val steps = mutableListOf<ProbeStep>()
    fun elapsed(since: Long) = ((System.nanoTime() - since) / 1_000_000L).coerceAtLeast(1L)
    return try {
        val file = jsModuleFile(modulesDir, config.id)
        if (!file.isFile) {
            return SourceProbeResult(false, 0L, "Module file missing", listOf(ProbeStep("Module", false, "Reinstall or refresh module")))
        }
        val script = file.readText(Charsets.UTF_8)
        if (config.jsModuleSha256.isNotBlank() && sha256Hex(script) != config.jsModuleSha256) {
            return SourceProbeResult(false, 0L, "Integrity check failed", listOf(ProbeStep("Module", false, "SHA-256 mismatch")))
        }
        steps += ProbeStep("Module", true, "${script.length / 1024} KB · QuickJS sandbox")
        if (config.addonCheckValidLossless && !outputSupportsLossless()) {
            steps += ProbeStep("Output check", false, "Skipped on current output (requires wired, USB, or HDMI)")
        }
        val proxy = config.proxySpec()
        val t1 = System.nanoTime()
        var queryUsed = "test"
        var searchRes = JsModuleSandbox.invokeSearch(
            script = script,
            query = queryUsed,
            limit = 10,
            settings = config.addonSettings,
            allowInsecureLocal = config.allowInsecureLocal,
            proxy = proxy,
            timeoutMs = 12_000L,
        )
        var rows = searchRes.extractModuleRows()
        if (rows.isEmpty()) {
            queryUsed = "love"
            searchRes = JsModuleSandbox.invokeSearch(
                script = script,
                query = queryUsed,
                limit = 10,
                settings = config.addonSettings,
                allowInsecureLocal = config.allowInsecureLocal,
                proxy = proxy,
                timeoutMs = 12_000L,
            )
            rows = searchRes.extractModuleRows()
        }
        steps += ProbeStep("Search", true, "${rows.size} track(s) for \"$queryUsed\" · ${elapsed(t1)} ms")
        val objs = rows.mapNotNull { it as? JsonObject }
        val lossyCount = objs.count { !it.moduleFormatHint().moduleIsPossibleLossless(true) }
        val sample = objs.firstOrNull {
            it.moduleFormatHint().moduleIsPossibleLossless(true) && it.string("id").isNotBlank()
        }
        if (sample == null) {
            val detail = when {
                lossyCount > 0 && lossyCount == objs.size -> "$lossyCount lossy/MP3 track(s) skipped — no FLAC/ALAC"
                objs.isNotEmpty() -> "No valid FLAC/ALAC track ID returned for \"$queryUsed\""
                else -> "0 tracks returned (upstream may be down or rate-limited)"
            }
            return SourceProbeResult(
                ok = false,
                latencyMs = elapsed(startAll),
                summary = if (lossyCount > 0 && lossyCount == objs.size) "Lossy only (no FLAC/ALAC)" else "Reachable · No lossless sample",
                steps = steps + ProbeStep("Stream 206", false, detail),
                unverified = objs.isEmpty(),
            )
        }
        val t2 = System.nanoTime()
        val streamRes = try {
            JsModuleSandbox.invokeStream(
                script = script,
                trackId = sample.string("id"),
                quality = config.addonSettings["quality"] ?: "LOSSLESS",
                settings = config.addonSettings,
                allowInsecureLocal = config.allowInsecureLocal,
                proxy = proxy,
                timeoutMs = 16_000L,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.message?.take(120)?.takeIf(String::isNotBlank) ?: e.javaClass.simpleName
            steps += ProbeStep("Stream URL", false, reason)
            return SourceProbeResult(false, elapsed(startAll), "Failed · $reason", steps)
        }
        val streamUrl = streamRes.extractModuleStreamUrl()?.toHttpUrlOrNull()
        if (streamUrl == null) {
            steps += ProbeStep("Stream URL", false, "Module returned no playable stream URL")
            return SourceProbeResult(false, elapsed(startAll), "Stream check failed", steps)
        }
        steps += ProbeStep("Stream URL", true, "${streamUrl.host} · ${elapsed(t2)} ms")
        val t3 = System.nanoTime()
        val prepared = try {
            FlacHttp.prepareAddonStream(
                url = streamUrl,
                duration = sample.extractDurationSeconds() ?: 0,
                provider = config.name,
                origin = streamUrl,
                headers = emptyMap(),
                allowDownload = config.addonAllowDownloads,
                allowInsecureLocal = config.allowInsecureLocal,
                acceptAlac = true,
                proxy = proxy,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.message?.take(120)?.takeIf(String::isNotBlank) ?: e.javaClass.simpleName
            steps += ProbeStep("Stream 206", false, reason)
            return SourceProbeResult(false, elapsed(startAll), "Failed · $reason", steps)
        }
        val info = prepared.info
        val spec = if (info != null) "${info.codec} ${info.bits}-bit / ${info.rate / 1000.0} kHz" else prepared.codec
        steps += ProbeStep("Stream 206", true, "$spec · ${elapsed(t3)} ms")
        val ok = steps.all { it.ok }
        val total = elapsed(startAll)
        SourceProbeResult(ok, total, if (ok) "Healthy · $total ms" else "Unsupported output", steps)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val reason = e.message?.take(120)?.takeIf(String::isNotBlank) ?: e.javaClass.simpleName
        steps += ProbeStep("Check", false, reason)
        SourceProbeResult(false, elapsed(startAll), "Failed · $reason", steps)
    }
}
