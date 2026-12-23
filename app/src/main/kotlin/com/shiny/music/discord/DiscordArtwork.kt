package com.shiny.music.discord

import com.music.innertube.SharedHttp
import com.shiny.music.social.ShinyLinks
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

internal class DiscordArtwork(
    private val available: suspend (String) -> Boolean = ::checkCover,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val FALLBACK = "${ShinyLinks.WEB_BASE}/icon-512.webp"
        private val videoId = Regex("[a-zA-Z0-9_-]{11}")
        private val cdns = listOf(
            "googleusercontent.com", "ggpht.com", "ytimg.com", "mzstatic.com",
            "scdn.co", "saavncdn.com", "dzcdn.net", "lastfm.freetls.fastly.net",
            "sndcdn.com", "archive.org", "upload.wikimedia.org", "coverartarchive.org",
        )
        private val shared by lazy {
            SharedHttp.client.newBuilder()
                .followRedirects(false)
                .retryOnConnectionFailure(false)
                .callTimeout(1500, TimeUnit.MILLISECONDS)
                .build()
        }

        private suspend fun checkCover(url: String): Boolean = suspendCancellableCoroutine { continuation ->
            val call = shared.newCall(Request.Builder().url(url).head().build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resume(false)

                override fun onResponse(call: Call, response: Response) {
                    val valid = response.use {
                        it.isSuccessful && it.header("Content-Type")?.substringBefore(';')?.lowercase() in
                            setOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/avif")
                    }
                    continuation.resume(valid)
                }
            })
        }

        private fun publicCover(raw: String?): String? {
            val url = raw?.trim()?.toHttpUrlOrNull() ?: return null
            if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
            if (cdns.none { url.host == it || url.host.endsWith(".$it") }) return null
            if (url.queryParameterNames.any { it.lowercase() !in setOf("w", "h", "size", "s", "quality", "format", "rs", "sqp") }) return null
            return url.newBuilder().fragment(null).build().toString().takeIf { it.length <= 256 }
        }
    }

    private data class Check(val valid: Boolean, val expires: Long)
    private val checks = LinkedHashMap<String, Check>(128, 0.75f, true)

    suspend fun resolve(id: String, local: Boolean, track: String?, album: String?, cached: String?): String {
        val thumbnail = if (!local && videoId.matches(id)) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null
        for (url in listOf(track, album, cached, thumbnail).mapNotNull(::publicCover).distinct()) {
            currentCoroutineContext().ensureActive()
            val known = synchronized(checks) { checks[url] }?.takeIf { it.expires > clock() }
            val valid = known?.valid ?: try {
                available(url)
            } catch (_: IOException) {
                false
            }
            currentCoroutineContext().ensureActive()
            if (known == null) synchronized(checks) {
                checks[url] = Check(valid, clock() + if (valid) 86_400_000L else 60_000L)
                if (checks.size > 128) checks.remove(checks.keys.first())
            }
            if (valid) return url
        }
        return FALLBACK
    }
}
