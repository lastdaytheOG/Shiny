package com.shiny.music.playback.lossless

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun extensionLocation(input: String): HttpUrl? {
    val url = input.trim().toHttpUrlOrNull() ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    if (url.host !in setOf("github.com", "www.github.com", "raw.githubusercontent.com")) return url
    if (!url.isHttps || url.port != 443) return null
    val parts = url.pathSegments.dropLastWhile { it.isEmpty() }
    if (parts.size < 2 || parts.any { it.isBlank() || it.contains('/') || it.contains('\\') }) return null
    val result = HttpUrl.Builder().scheme("https").host("raw.githubusercontent.com")
        .addPathSegment(parts[0]).addPathSegment(parts[1].removeSuffix(".git"))
    val rest = parts.drop(2)
    val path = when {
        url.host == "raw.githubusercontent.com" -> rest
        rest.isEmpty() -> listOf("HEAD", "manifest.json")
        rest.first() == "tree" && rest.size >= 2 -> rest.drop(1) + "manifest.json"
        rest.first() in setOf("blob", "raw") && rest.size >= 3 -> rest.drop(1)
        rest.first() == "releases" && rest.getOrNull(1) in setOf("download", "latest") ->
            return url.newBuilder().fragment(null).build()
        else -> return null
    }
    if (path.size < 2 || !path.last().let { it.endsWith(".json", true) || it.endsWith(".js", true) }) return null
    path.forEach { result.addPathSegment(it) }
    return result.build()
}

internal fun HttpUrl.githubFile() = host == "raw.githubusercontent.com" || host == "github.com" || host == "www.github.com"
