package com.shiny.music.playback.lossless

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal enum class SourceType(val label: String, val tier: Int) {
    OpenAlbums("Open Albums", 2),
    Netlabels("Netlabels", 2),
    JsModule("JS Module", 1),
    Addon("Lossless addon", 1),
    Subsonic("Subsonic / OpenSubsonic / Navidrome", 1),
    Jellyfin("Jellyfin", 1),
    Api("Custom FLAC API", 2),
    Archive("Internet Archive", 3),
    Commons("Wikimedia Commons", 3),
}

@Serializable
internal data class ProviderSettings(
    val type: SourceType,
    val name: String = type.label,
    val endpoint: String = "",
    val user: String = "",
    val secret: String = "",
    val enabled: Boolean = true,
    val priority: Int = 5,
    val seconds: Int = 8,
    val id: String = UUID.randomUUID().toString(),
    val priorityPinned: Boolean = false,
    val sortOrder: Int? = null,
    val allowInsecureLocal: Boolean = false,
    val proxyMode: SourceProxyMode = SourceProxyMode.App,
    val customProxyUrl: String = "",
    val customProxyType: String = "HTTP",
    val customProxyUser: String = "",
    val customProxyPass: String = "",
    val qualityOverride: String? = null,
    val addonVersion: String = "",
    val addonDescription: String = "",
    val addonAllowDownloads: Boolean = true,
    val addonCheckValidLossless: Boolean = false,
    val addonFormats: List<String> = emptyList(),
    val addonCapabilities: List<String> = emptyList(),
    val addonSettingsSchema: List<AddonSettingSpec> = emptyList(),
    val addonSettings: Map<String, String> = emptyMap(),
    val jsModuleUrl: String = "",
    val jsModuleAuthor: String = "",
    val jsModuleSha256: String = "",
) {
    val builtin get() = type in listOf(SourceType.Archive, SourceType.Commons)
    val effectiveTier get() = if (priorityPinned) 0 else type.tier

    fun proxySpec(): SourceProxySpec {
        if (proxyMode != SourceProxyMode.Custom) return SourceProxySpec(mode = proxyMode)
        val parsed = parseProxyEndpoint(customProxyUrl) ?: return SourceProxySpec(mode = SourceProxyMode.Direct)
        val proxyType = parsed.first ?: if (customProxyType.equals("SOCKS", true)) java.net.Proxy.Type.SOCKS else java.net.Proxy.Type.HTTP
        return SourceProxySpec(
            mode = SourceProxyMode.Custom,
            type = proxyType,
            host = parsed.second.first,
            port = parsed.second.second,
            user = customProxyUser,
            password = customProxyPass,
        )
    }

    fun qualityCeilingOverride(): QualityCeiling? = when (qualityOverride?.uppercase()) {
        "CD" -> QualityCeiling.Cd
        "HIRES" -> QualityCeiling.Uncapped
        else -> null
    }

    fun valid(): Boolean {
        if (name.isBlank() || seconds !in 6..20 || priority !in 1..9) return false
        if (proxyMode == SourceProxyMode.Custom && parseProxyEndpoint(customProxyUrl) == null) return false
        if (builtin || directoryAlbum != null) return true
        if (type == SourceType.JsModule) return normalizeExtensionUrl(jsModuleUrl.ifBlank { endpoint }, allowInsecureLocal) != null
        if (type == SourceType.Addon) return normalizeAddonManifestUrl(endpoint, allowInsecureLocal) != null
        val url = endpoint.toHttpUrlOrNull() ?: return false
        return url.isHttps && url.username.isBlank() && url.password.isBlank() &&
            url.query == null && url.fragment == null &&
            (type == SourceType.Api || secret.isNotBlank()) &&
            (type != SourceType.Subsonic || user.isNotBlank())
    }

    override fun toString() = "ProviderSettings($type, enabled=$enabled, pinned=$priorityPinned, order=$sortOrder)"

    fun provider(
        cache: File,
        modulesDir: File = File(cache, "js-modules"),
        desk: MatchDesk? = null,
        outputSupportsLossless: () -> Boolean = { true },
    ): FlacProvider {
        require(valid())
        val source = when (type) {
            SourceType.OpenAlbums, SourceType.Netlabels -> AlbumSource(checkNotNull(directoryAlbum), proxySpec())
            SourceType.JsModule -> JsModuleSource(this, modulesDir, File(cache, "verified-js/$id"), outputSupportsLossless, desk = desk)
            SourceType.Addon -> AddonSource(this, File(cache, "verified-addons/$id"), outputSupportsLossless, desk = desk)
            SourceType.Archive -> ArchiveSource(proxySpec())
            SourceType.Commons -> CommonsSource(proxySpec())
            else -> ServerSource(this, File(cache, "verified-servers/$id"))
        }
        return object : FlacProvider by source {
            override val key = id
            override val tier = effectiveTier
            override val priority = this@ProviderSettings.priority
            override val explicitRank = this@ProviderSettings.sortOrder
            override val lookupTimeoutMs = when (type) {
                SourceType.JsModule, SourceType.Addon, SourceType.OpenAlbums, SourceType.Netlabels ->
                    maxOf(seconds, 18) * 1000L
                else -> seconds * 1000L
            }
        }
    }
}

internal fun List<ProviderSettings>.orderedForLossless(): List<ProviderSettings> =
    if (any { it.sortOrder != null }) {
        sortedWith(
            compareBy(
                { it.sortOrder ?: Int.MAX_VALUE },
                { if (it.priorityPinned) 0 else 1 },
                { it.effectiveTier },
                { it.priority },
                { it.name.lowercase() },
            ),
        )
    } else {
        sortedWith(compareBy({ it.effectiveTier }, { it.priority }, { it.name.lowercase() }))
    }

internal fun List<ProviderSettings>.setPriorityPinned(id: String, pinned: Boolean): List<ProviderSettings> {
    val current = orderedForLossless()
    val updated = if (pinned) {
        val target = current.firstOrNull { it.id == id } ?: return this
        val rest = current.filterNot { it.id == id }
        val pinnedRest = rest.filter { it.priorityPinned }
        val unpinnedRest = rest.filterNot { it.priorityPinned }
        listOf(target.copy(priorityPinned = true, priority = 1)) + pinnedRest + unpinnedRest
    } else {
        current.map { if (it.id == id) it.copy(priorityPinned = false) else it }
    }
    return updated.mapIndexed { idx, item ->
        val pinnedIndex = if (item.priorityPinned) (updated.take(idx + 1).count { it.priorityPinned }).coerceAtMost(9) else item.priority
        item.copy(sortOrder = idx, priority = pinnedIndex)
    }
}

internal fun List<ProviderSettings>.moveUnified(id: String, delta: Int): List<ProviderSettings> {
    val mutable = orderedForLossless().toMutableList()
    val index = mutable.indexOfFirst { it.id == id }
    val destination = (index + delta).coerceIn(0, mutable.lastIndex)
    if (index < 0 || destination == index) return this
    val moved = mutable.removeAt(index)
    mutable.add(destination, moved)
    return mutable.mapIndexed { idx, item ->
        val prevPinned = idx > 0 && mutable[idx - 1].priorityPinned
        val nextPinned = idx < mutable.lastIndex && mutable[idx + 1].priorityPinned
        val pinned = when {
            item.id == id && nextPinned -> true
            item.id == id && item.priorityPinned && !prevPinned && destination > index -> false
            else -> item.priorityPinned
        }
        item.copy(sortOrder = idx, priorityPinned = pinned)
    }
}

internal fun List<ProviderSettings>.moveWithinGroup(id: String, delta: Int): List<ProviderSettings> =
    moveUnified(id, delta)

internal val defaultSources = listOf(
    ProviderSettings(SourceType.Archive, id = "archive"),
    ProviderSettings(SourceType.Commons, id = "commons"),
)

private val sourceJson = Json { ignoreUnknownKeys = true }

internal fun decodeSources(text: String): List<ProviderSettings> {
    val known = SourceType.entries.map { it.name }.toSet()
    return sourceJson.parseToJsonElement(text).jsonArray
        .filter { (it as? JsonObject)?.string("type") in known }
        .map { sourceJson.decodeFromJsonElement(it) }
}

internal object ProviderStore {
    val revision = MutableStateFlow(0)
    private const val alias = "shiny.lossless.providers.v1"
    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "providers.bin"))
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    @Synchronized fun read(context: Context): List<ProviderSettings> {
        val data = file(context)
        if (!data.baseFile.exists()) return defaultSources
        val bytes = data.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return decodeSources(cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString())
    }

    @Synchronized fun save(context: Context, sources: List<ProviderSettings>) {
        require(sources.all { it.valid() })
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(sourceJson.encodeToString(sources).toByteArray())
        val file = file(context)
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
        revision.value++
    }
}
