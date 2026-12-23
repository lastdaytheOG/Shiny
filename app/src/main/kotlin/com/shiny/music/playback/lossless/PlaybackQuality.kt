package com.shiny.music.playback.lossless

import kotlin.math.roundToInt

enum class FlacStatus(val explanation: String) {
    Disabled("Prefer lossless is off."),
    LocalOnly("No matching local lossless file was found. Online FLAC is off."),
    DataSaver("Data Saver paused online FLAC."),
    Metered("Online FLAC is disabled on metered networks."),
    Offline("No network connection for online FLAC."),
    Download("Playing your existing download to avoid network use."),
    Video("Music videos use their original soundtrack."),
    Metadata("Missing title, artist or duration. Shiny couldn't verify the recording."),
    Searching("Playback started immediately. Checking for a matching FLAC in the background."),
    Retrying("The provider was slow or unavailable. Trying again in the background."),
    Switching("Preparing FLAC while the current stream keeps playing."),
    SwitchFailed("The two streams drifted apart. Shiny kept the current audio playing."),
    SwitchBuffering("FLAC didn’t buffer far enough ahead to switch without a gap."),
    SwitchSource("Shiny found a match but couldn’t read the FLAC stream at this position."),
    SwitchDecoder("The device couldn’t start a second audio decoder or audio output."),
    SwitchSetup("Shiny couldn’t transfer playback to the second player."),
    Ready("A matching FLAC is ready. Switching is paused during transitions and near the end of a song."),
    NoSources("All online sources are disabled. Enable a source in Playback settings."),
    AboveCeiling("A matching stream exceeds your quality ceiling. Change the ceiling in Lossless sources to use it."),
    NoMatch("No matching FLAC was found for this recording."),
    Busy("The FLAC provider is busy. Shiny paused new lookups temporarily."),
    Timeout("The FLAC provider took too long to respond."),
    Unavailable("The FLAC provider could not supply a playable stream."),
    Invalid("The FLAC header, duration or byte range did not match."),
    Interrupted("The FLAC stream was interrupted. Playback resumed on the standard source."),
    Expired("The prepared FLAC has expired. Retry to check for a fresh copy."),
}

data class PlaybackQuality(
    val id: String,
    val provider: String,
    val codec: String,
    val sampleRate: Int?,
    val bits: Int?,
    val bitrate: Int?,
    val estimated: Boolean,
    val channels: Int?,
    val size: Long?,
    val status: FlacStatus?,
    val lookupProvider: String? = null,
    val verified: Boolean = false,
    val online: Boolean = false,
    val skippedSources: List<String> = emptyList(),
) {
    val lossless get() = verified && (codec == "FLAC" || codec == "ALAC")
    val rateLabel get() = sampleRate?.let { if (it % 1000 == 0) "${it / 1000} kHz" else "${it / 1000.0} kHz" }
    val bitrateLabel get() = bitrate?.let { (if (estimated) "≈" else "") + "${(it / 1000.0).roundToInt()} kbps" }
    val label get() = when {
        lossless -> {
            val kind = if ((bits ?: 0) >= 24 && (sampleRate ?: 0) > 48000) "Hi-Res Lossless" else "Lossless"
            if (bits != null && rateLabel != null) "$kind · $bits/${rateLabel?.removeSuffix(" kHz")}" else kind
        }
        status == FlacStatus.Searching || status == FlacStatus.Retrying || status == FlacStatus.Switching -> "$codec · Checking…"
        else -> listOfNotNull(codec, bitrateLabel ?: rateLabel).joinToString(" · ")
    }
}

internal fun streamCodec(mime: String): String = when (mime.lowercase()) {
    "audio/mp4a-latm", "audio/aac" -> "AAC"
    "audio/mpeg" -> "MP3"
    "audio/opus" -> "Opus"
    "audio/vorbis" -> "Vorbis"
    "audio/flac", "audio/x-flac" -> "FLAC"
    "audio/alac", "audio/x-alac" -> "ALAC"
    "audio/raw" -> "PCM"
    else -> mime.substringAfter('/').uppercase()
}

internal fun averageBitrate(bytes: Long?, durationMs: Long): Int? =
    if (bytes == null || bytes <= 0 || durationMs <= 0) null
    else (bytes * 8000.0 / durationMs).roundToInt().takeIf { it > 0 }

internal val FlacStatus.canReuseMatch get() = when (this) {
    FlacStatus.SwitchBuffering, FlacStatus.SwitchFailed, FlacStatus.SwitchDecoder, FlacStatus.SwitchSetup -> true
    else -> false
}

internal val FlacStatus.canRetry get() = canReuseMatch || this in setOf(
    FlacStatus.Timeout, FlacStatus.Invalid, FlacStatus.Busy, FlacStatus.Unavailable,
    FlacStatus.NoMatch, FlacStatus.Interrupted, FlacStatus.Expired, FlacStatus.SwitchSource,
)
