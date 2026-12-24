package com.shiny.music.playback

import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.flac.VorbisComment
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import kotlin.math.log10

@Suppress("DEPRECATION")
internal data class ReplayGain(
    val trackGain: Float? = null,
    val trackPeak: Float? = null,
    val albumGain: Float? = null,
    val albumPeak: Float? = null,
) {
    fun gainDb(album: Boolean): Float? {
        val useAlbum = albumGain != null && (album || trackGain == null)
        val gain = (if (useAlbum) albumGain else trackGain) ?: return null
        val peak = if (useAlbum) albumPeak else trackPeak
        val target = gain + STREAMING_LEVEL_OFFSET_DB
        return if (peak != null && peak > 0f) minOf(target, -20f * log10(peak)) else target
    }

    companion object {
        private const val STREAMING_LEVEL_OFFSET_DB = 4f
        private const val R128_OFFSET_DB = 5f
        private const val MAX_TAG_DB = 60f
        private val Number = Regex("[+-]?\\d*\\.?\\d+")

        fun from(metadata: Metadata?): ReplayGain? {
            if (metadata == null) return null
            val tags = HashMap<String, String>()
            for (index in 0 until metadata.length()) {
                when (val entry = metadata.get(index)) {
                    is VorbisComment -> tags[entry.key.lowercase()] = entry.value
                    is InternalFrame -> tags[entry.description.lowercase()] = entry.text
                    is TextInformationFrame ->
                        entry.description?.let { name -> entry.values.firstOrNull()?.let { tags[name.lowercase()] = it } }
                }
            }
            return parse(tags)
        }

        fun parse(tags: Map<String, String>): ReplayGain? {
            fun number(key: String) = tags[key]?.replace(',', '.')?.let(Number::find)?.value?.toFloatOrNull()
            fun gain(kind: String) = (
                number("replaygain_${kind}_gain")
                    ?: tags["r128_${kind}_gain"]?.trim()?.toIntOrNull()?.let { it / 256f + R128_OFFSET_DB }
                )?.takeIf { it in -MAX_TAG_DB..MAX_TAG_DB }
            return ReplayGain(
                gain("track"), number("replaygain_track_peak"),
                gain("album"), number("replaygain_album_peak"),
            ).takeIf { it.trackGain != null || it.albumGain != null }
        }
    }
}
