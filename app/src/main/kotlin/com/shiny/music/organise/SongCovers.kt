package com.shiny.music.organise

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil3.SingletonImageLoader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

object SongCovers {
    private const val MAX_PX = 1400
    private val localSong = Regex("^content://media/([^/]+)/audio/media/(\\d+)$")

    fun file(context: Context, volume: String, mediaId: Long): File = File(context.filesDir, "song_covers/$volume-$mediaId.jpg")

    fun file(context: Context, songId: String): File? =
        localSong.matchEntire(songId)?.let { m -> m.groupValues[2].toLongOrNull()?.let { file(context, m.groupValues[1], it) } }

    fun save(context: Context, songId: String, picture: ByteArray) {
        val target = file(context, songId) ?: throw IOException("Not a song on this device")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(picture, 0, picture.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("That picture couldn't be read")
        val bytes = if (maxOf(bounds.outWidth, bounds.outHeight) <= MAX_PX && bounds.outMimeType == "image/jpeg") picture else shrink(picture, bounds)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, "${target.name}.part")
        part.writeBytes(bytes)
        if (!part.renameTo(target)) {
            target.delete()
            if (!part.renameTo(target)) throw IOException("The cover couldn't be saved")
        }
        forget(context, songId)
    }

    fun remove(context: Context, songId: String) {
        if (file(context, songId)?.delete() == true) forget(context, songId)
    }

    fun hasOwnPicture(context: Context, songId: String): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(songId))
            retriever.embeddedPicture != null
        } finally {
            retriever.release()
        }
    }

    private fun shrink(picture: ByteArray, bounds: BitmapFactory.Options): ByteArray {
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_PX) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(picture, 0, picture.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("That picture couldn't be read")
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
    }

    private fun forget(context: Context, songId: String) {
        val cache = SingletonImageLoader.get(context).memoryCache ?: return
        cache.keys.filter { it.key.startsWith("$songId/albumart") }.forEach { cache.remove(it) }
    }
}
