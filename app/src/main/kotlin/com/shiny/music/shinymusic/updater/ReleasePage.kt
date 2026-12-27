package com.shiny.music.shinymusic.updater

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val RELEASES = "https://github.com/lastdaytheOG/Shiny/releases"

internal data class ReleaseFile(val name: String, val url: String, val bytes: Long)

private val fileLink = Regex("href=\"(/lastdaytheOG/Shiny/releases/download/[^\"]+/([^\"/]+))\"")
private val fileSize = Regex(">\\s*([\\d.]+) (Bytes|KB|MB|GB)\\s*</span>")
private val fileDate = Regex("datetime=\"([^\"]+)\"")

internal fun releaseTag(location: String?): String? =
    location?.substringAfter("/releases/tag/", "")?.substringBefore('?')?.takeIf(String::isNotBlank)

internal fun releaseDate(html: String): String = fileDate.find(html)?.groupValues?.get(1).orEmpty()

internal fun releaseFiles(html: String): List<ReleaseFile> {
    val links = fileLink.findAll(html).toList()
    return links.mapIndexed { index, link ->
        val end = links.getOrNull(index + 1)?.range?.first ?: html.length
        val size = fileSize.find(html.substring(link.range.last, end))
        val unit = when (size?.groupValues?.get(2)) {
            "KB" -> 1024.0
            "MB" -> 1024.0 * 1024
            "GB" -> 1024.0 * 1024 * 1024
            else -> 1.0
        }
        ReleaseFile(link.groupValues[2], "https://github.com" + link.groupValues[1], ((size?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0) * unit).toLong())
    }
}

private fun <T> open(url: String, read: (HttpURLConnection) -> T): T {
    val connection = URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "Shiny-Updater")
        read(connection)
    } finally {
        connection.disconnect()
    }
}

internal fun latestReleaseFromPage(): JSONObject {
    val tag = releaseTag(open("$RELEASES/latest") { it.getHeaderField("Location") }) ?: throw IOException("No release address")
    val html = open("$RELEASES/expanded_assets/$tag") {
        if (it.responseCode != 200) throw IOException("Release page returned HTTP ${it.responseCode}")
        it.inputStream.bufferedReader().use { reader -> reader.readText() }
    }
    val files = JSONArray()
    releaseFiles(html).forEach {
        files.put(JSONObject().put("name", it.name).put("size", it.bytes).put("browser_download_url", it.url))
    }
    return JSONObject().put("tag_name", tag).put("published_at", releaseDate(html)).put("assets", files)
}
