package com.shiny.music.shinymusic.updater

import android.content.Context
import com.shiny.music.BuildConfig
import com.shiny.music.social.ShinyLinks
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val NOTICE_URL = "https://shinymusic.in/notice.json"
private const val KEY_SEEN_NOTICE = "seen_notice"
private const val MAX_NOTICE_CHARS = 8_192

data class AppNotice(val id: String, val title: String, val text: String, val button: String, val link: String)

internal fun readNotice(json: String, versionCode: Int, seen: String?): AppNotice? = runCatching {
    val notice = Json.parseToJsonElement(json).jsonObject
    val id = notice.text("id", 60) ?: return null
    val title = notice.text("title", 80) ?: return null
    val text = notice.text("text", 500) ?: return null
    val from = notice["from"]?.jsonPrimitive?.intOrNull ?: 0
    val to = notice["to"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE
    if (id == seen || versionCode !in from..to) return null
    AppNotice(
        id = id,
        title = title,
        text = text,
        button = notice.text("button", 16) ?: "Open",
        link = notice.text("link", 300)?.takeIf(::isShinyLink) ?: ShinyLinks.DOWNLOAD,
    )
}.getOrNull()

internal fun isShinyLink(link: String): Boolean = runCatching {
    val address = URI(link)
    address.scheme == "https" && address.userInfo == null && when (address.host) {
        "shinymusic.in" -> true
        "github.com" -> address.normalize().path.startsWith("/lastdaytheOG/Shiny/")
        else -> false
    }
}.getOrDefault(false)

suspend fun newNotice(context: Context): AppNotice? = withContext(Dispatchers.IO) {
    try {
        val connection = URL(NOTICE_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "Shiny-Updater")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val json = connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(MAX_NOTICE_CHARS)
                var length = 0
                while (length < buffer.size) {
                    val read = reader.read(buffer, length, buffer.size - length)
                    if (read < 0) break
                    length += read
                }
                String(buffer, 0, length)
            }
            readNotice(json, BuildConfig.VERSION_CODE, noticePrefs(context).getString(KEY_SEEN_NOTICE, null))
        } finally {
            connection.disconnect()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

fun markNoticeSeen(context: Context, notice: AppNotice) {
    noticePrefs(context).edit().putString(KEY_SEEN_NOTICE, notice.id).apply()
}

private fun noticePrefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

private fun JsonObject.text(key: String, limit: Int): String? =
    get(key)?.jsonPrimitive?.contentOrNull?.trim()?.take(limit)?.takeIf(String::isNotEmpty)
