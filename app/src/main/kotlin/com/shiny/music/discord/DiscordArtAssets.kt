package com.shiny.music.discord

import com.shiny.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

object DiscordArtAssets {
    private val SNOWFLAKE = Regex("^[0-9]{17,20}$")
    private val client = com.music.innertube.SharedHttp.client
    private val mutex = Mutex()
    private val proxyClient = client.newBuilder()
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(4, TimeUnit.SECONDS)
        .build()
    private val paths = LinkedHashMap<String, Pair<String, Long>>(128, 0.75f, true)
    @Volatile private var retryAfter = 0L

    internal fun mediaImage(path: String?): String? {
        val value = path?.removePrefix("/") ?: return null
        if (!value.startsWith("external/") || value.length !in 16..310 || value.any { it.isWhitespace() }) return null
        return "mp:$value"
    }

    internal suspend fun external(url: String, token: String): String {
        val now = System.currentTimeMillis()
        synchronized(paths) {
            paths[url]?.takeIf { it.second > now }?.let { return it.first }
        }
        if (now < retryAfter) return url
        val body = JSONObject().put("urls", JSONArray().put(url)).toString()
        val request = Request.Builder()
            .url("https://discord.com/api/v10/applications/${BuildConfig.DISCORD_APPLICATION_ID}/external-assets")
            .header("Authorization", "Bearer $token")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val image = suspendCancellableCoroutine<String?> { continuation ->
            val call = proxyClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!call.isCanceled()) DiscordLog.w("Artwork proxy unavailable")
                    continuation.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = response.use {
                        if (it.isSuccessful) {
                            runCatching {
                                val entry = JSONArray(it.body.string()).optJSONObject(0)
                                mediaImage(entry?.optString("external_asset_path"))
                            }.getOrNull()
                        } else {
                            if (it.code == 429) {
                                val seconds = it.header("Retry-After")?.toLongOrNull() ?: 60L
                                retryAfter = System.currentTimeMillis() + seconds.coerceIn(1, 3600) * 1000
                            }
                            null
                        }
                    }
                    DiscordLog.i("Artwork proxy HTTP ${response.code}, resolved=${result != null}")
                    continuation.resume(result)
                }
            })
        }
        synchronized(paths) {
            paths[url] = (image ?: url) to (now + if (image == null) 30_000L else 86_400_000L)
            if (paths.size > 128) paths.remove(paths.keys.first())
        }
        return image ?: url
    }

    @Volatile private var ids: Map<String, String>? = null

    /** The value for `large_image`/`small_image`: an asset ID for a key; IDs and `mp:` images unchanged. */
    suspend fun resolve(image: String): String? {
        val value = image.trim()
        if (value.isEmpty()) return null
        if (SNOWFLAKE.matches(value) || value.contains(':')) return value

        val key = value.lowercase()
        val known = ids ?: mutex.withLock { ids ?: fetch()?.also { ids = it } }
        known?.get(key)?.let { return it }
        DiscordLog.w(
            if (known == null) {
                "Art asset list unavailable; sending \"$key\" as the image"
            } else {
                "Application ${BuildConfig.DISCORD_APPLICATION_ID} has no art asset \"$key\"; sending the key as the image"
            },
        )
        return key
    }

    private suspend fun fetch(): Map<String, String>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("https://discord.com/api/v10/oauth2/applications/${BuildConfig.DISCORD_APPLICATION_ID}/assets")
                    .build()
                client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    val assets = JSONArray(response.body.string())
                    (0 until assets.length()).associate { i ->
                        val asset = assets.getJSONObject(i)
                        asset.getString("name").lowercase() to asset.getString("id")
                    }
                }
            }.onSuccess { DiscordLog.i("Art assets loaded: $it") }
                .onFailure { DiscordLog.w("Art asset list could not be loaded", it) }
                .getOrNull()
        }
}
