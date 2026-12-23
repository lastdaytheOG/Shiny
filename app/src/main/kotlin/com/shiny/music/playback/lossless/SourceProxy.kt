package com.shiny.music.playback.lossless

import com.music.innertube.YouTube
import kotlinx.serialization.Serializable
import okhttp3.Credentials
import java.net.InetSocketAddress
import java.net.Proxy

@Serializable
enum class SourceProxyMode(val label: String) {
    App("App proxy"),
    Direct("Direct"),
    Custom("Custom proxy"),
}

internal data class SourceProxySpec(
    val mode: SourceProxyMode = SourceProxyMode.App,
    val type: Proxy.Type = Proxy.Type.HTTP,
    val host: String = "",
    val port: Int = 0,
    val user: String = "",
    val password: String = "",
) {
    fun resolveProxy(): Proxy? = when (mode) {
        SourceProxyMode.App -> YouTube.proxy ?: Proxy.NO_PROXY
        SourceProxyMode.Direct -> Proxy.NO_PROXY
        SourceProxyMode.Custom -> {
            if (host.isBlank() || port !in 1..65535) Proxy.NO_PROXY
            else Proxy(type, InetSocketAddress.createUnresolved(host, port))
        }
    }

    fun proxyAuthHeader(): String? = when (mode) {
        SourceProxyMode.App -> YouTube.proxyAuth
        SourceProxyMode.Direct -> null
        SourceProxyMode.Custom -> {
            if (type == Proxy.Type.HTTP && (user.isNotEmpty() || password.isNotEmpty())) {
                Credentials.basic(user, password)
            } else null
        }
    }

    fun cacheKey(): String = when (mode) {
        SourceProxyMode.App -> {
            val p = YouTube.proxy
            "app|${p?.type()}|${p?.address()}|${YouTube.proxyAuth?.hashCode()}"
        }
        SourceProxyMode.Direct -> "direct"
        SourceProxyMode.Custom -> "custom|$type|$host|$port|${user.hashCode()}|${password.hashCode()}"
    }

    override fun toString() = "SourceProxySpec($mode, $type, $host:$port)"
}

internal fun parseProxyEndpoint(raw: String): Pair<Proxy.Type?, Pair<String, Int>>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val inferredType = when {
        trimmed.startsWith("socks://", true) ||
            trimmed.startsWith("socks5://", true) ||
            trimmed.startsWith("socks4://", true) -> Proxy.Type.SOCKS
        trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> Proxy.Type.HTTP
        else -> null
    }
    val withoutScheme = trimmed.substringAfter("://").substringBefore('/').trim()
    val hostPort = withoutScheme.substringAfterLast('@')
    val host: String
    val portStr: String
    if (hostPort.startsWith("[")) {
        val close = hostPort.indexOf(']')
        if (close <= 1 || close + 1 >= hostPort.length || hostPort[close + 1] != ':') return null
        host = hostPort.substring(1, close)
        portStr = hostPort.substring(close + 2)
    } else {
        val colon = hostPort.lastIndexOf(':')
        if (colon <= 0 || colon == hostPort.lastIndex) return null
        host = hostPort.substring(0, colon)
        portStr = hostPort.substring(colon + 1)
    }
    val port = portStr.toIntOrNull() ?: return null
    if (host.isBlank() || port !in 1..65535) return null
    return inferredType to (host to port)
}

internal fun appProxyActive(): Boolean = YouTube.proxy != null
