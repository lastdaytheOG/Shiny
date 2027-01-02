package com.shiny.music.playback.lossless

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.Request
import java.io.OutputStream

internal enum class SaveState { Saving, Saved, Failed }

internal class LosslessDownloads(private val context: Context) {
    private val index by lazy { context.getSharedPreferences("saved-flac", Context.MODE_PRIVATE) }
    val states = MutableStateFlow<Map<String, SaveState>>(emptyMap())

    fun knows(id: String): Boolean = index.contains(id)

    fun local(id: String): String? {
        val uri = index.getString(id, null) ?: return null
        try {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.close()
        } catch (_: java.io.FileNotFoundException) {
            forget(id)
            return null
        } catch (_: Exception) {
        }
        return uri
    }

    @Synchronized private fun forget(id: String) {
        index.edit().remove(id).remove("duration/$id").apply()
        states.value -= id
    }

    fun isLossless(uri: String, seconds: Int): Boolean = runCatching {
        val parsed = Uri.parse(uri)
        val header = ByteArray(FlacInfo.HEADER_SIZE)
        context.contentResolver.openInputStream(parsed).use { java.io.DataInputStream(checkNotNull(it)).readFully(header) }
        FlacInfo.parse(header, seconds) != null ||
            header.decodeToString(4, 8) == "ftyp" && localAlac(context, parsed, seconds) != null
    }.getOrDefault(false)

    fun duration(id: String): Int? = index.getInt("duration/$id", 0).takeIf { it > 0 }

    @Synchronized fun start(id: String): Boolean {
        if (states.value[id] == SaveState.Saving) return false
        states.value = states.value + (id to SaveState.Saving)
        return true
    }

    @Synchronized fun finish(id: String, success: Boolean) {
        states.value = states.value + (id to if (success) SaveState.Saved else SaveState.Failed)
    }

    suspend fun save(id: String, name: String, duration: Int, audio: PreparedFlac, allowed: () -> Boolean) {
        check(Build.VERSION.SDK_INT >= 29 && allowed())
        val info = audio.info ?: FlacInfo.parseAny(audio.bytes, duration, acceptAlac = true)
        check(info != null)
        val ext = if (info.codec == "ALAC") "m4a" else "flac"
        val mime = if (info.codec == "ALAC") "audio/mp4" else "audio/flac"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name.replace(Regex("""[^\p{L}\p{M}\p{N} ._-]"""), "_").take(72) + ".$ext")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Shiny")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { output ->
                copyVerified(audio, output, allowed)
            }
            currentCoroutineContext().ensureActive()
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1)
            index.edit().putString(id, uri.toString()).putInt("duration/$id", duration).apply()
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private suspend fun copyVerified(audio: PreparedFlac, output: OutputStream, allowed: () -> Boolean) {
        output.write(audio.bytes)
        val start = audio.bytes.size.toLong()
        if (start == audio.length) return
        val request = Request.Builder().url(audio.url).apply {
            audio.headers.forEach { (k, v) -> header(k, v) }
            audio.tag?.let { header("If-Match", it) }
        }.header("Range", "bytes=$start-").header("Accept-Encoding", "identity").build()
        FlacHttp.playbackClientFor(audio.proxySpec).newCall(request).execute().use { response ->
            check(response.code == 206 && response.header("Content-Range") == "bytes $start-${audio.length - 1}/${audio.length}")
            if (audio.tag != null) check(response.header("ETag") == audio.tag)
            val input = checkNotNull(response.body).byteStream()
            var left = audio.length - start
            val buffer = ByteArray(65536)
            while (left > 0) {
                currentCoroutineContext().ensureActive()
                check(allowed())
                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                check(n > 0)
                output.write(buffer, 0, n)
                left -= n
            }
            check(input.read() == -1)
        }
    }
}
