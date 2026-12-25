package com.shiny.music.playback.lossless

import java.io.File
import java.security.MessageDigest

internal class VerifiedRecordings(
    private val directory: File?,
    private val lifetime: Long = KEEP_FOUND_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val validId = Regex("[A-Za-z0-9_-]{1,128}")

    private fun location(recording: Recording): File? {
        val root = directory ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(
            recording.toString().toByteArray(),
        )
        return File(root, digest.joinToString("") { "%02x".format(it) })
    }

    @Synchronized
    fun read(recording: Recording): String? = runCatching {
        val file = location(recording) ?: return null
        if (!file.isFile || file.length() !in 1..128L || now() - file.lastModified() !in 0L..lifetime) {
            return null
        }
        file.readText().takeIf(validId::matches)
    }.getOrNull()

    @Synchronized
    fun write(recording: Recording, id: String?) {
        runCatching {
            val file = location(recording) ?: return
            if (id == null || !validId.matches(id)) {
                file.delete()
                return
            }
            val root = file.parentFile ?: return
            root.mkdirs()
            file.writeText(id)
            file.setLastModified(now())
            val entries = root.listFiles()?.filter { it.isFile }.orEmpty()
            if (entries.size > MAX_ENTRIES) {
                entries.sortedByDescending { it.lastModified() }.drop(MAX_ENTRIES * 3 / 4).forEach { it.delete() }
            }
        }
    }

    companion object {
        const val KEEP_FOUND_MS = 30 * 24 * 60 * 60 * 1000L
        const val KEEP_MISS_MS = 6 * 60 * 60 * 1000L
        const val MAX_ENTRIES = 800
    }
}
