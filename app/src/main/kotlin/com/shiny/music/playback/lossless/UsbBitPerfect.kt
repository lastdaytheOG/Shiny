package com.shiny.music.playback.lossless

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import com.shiny.music.R

internal class UsbBitPerfect(private val context: Context) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mediaAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    @Volatile private var activeDeviceId: Int? = null
    @Volatile private var activeFormat: AudioFormat? = null
    val engaged: Boolean get() = activeFormat != null
    @Volatile private var lastStatus: String = initialStatus()

    private fun initialStatus(): String =
        context.getString(if (Build.VERSION.SDK_INT < 34) R.string.usb_needs_android_14 else R.string.usb_no_dac)

    private fun findUsbOutput(): AudioDeviceInfo? {
        val manager = audioManager ?: return null
        return runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { device ->
                device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            }
        }.getOrNull()
    }

    @Synchronized
    fun status(enabled: Boolean): String {
        if (Build.VERSION.SDK_INT < 34) return context.getString(R.string.usb_needs_android_14)
        val manager = audioManager ?: return context.getString(R.string.lossless_unavailable)
        val usb = findUsbOutput() ?: return context.getString(R.string.usb_no_dac)
        return runCatching {
            val supported = manager.getSupportedMixerAttributes(usb)
                .any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            when {
                !supported -> context.getString(R.string.usb_not_supported)
                enabled && activeDeviceId == usb.id -> context.getString(R.string.usb_requested, describe(activeFormat))
                enabled -> lastStatus
                else -> context.getString(R.string.usb_supported_off)
            }
        }.getOrDefault(context.getString(R.string.lossless_unavailable))
    }

    @Synchronized
    fun isActiveOn(deviceId: Int?, track: AudioFormat?): Boolean {
        if (Build.VERSION.SDK_INT < 34 || deviceId == null || track == null ||
            activeDeviceId != deviceId || activeFormat?.matches(track) != true) return false
        val manager = audioManager ?: return false
        val usb = findUsbOutput()?.takeIf { it.id == deviceId } ?: return false
        return runCatching {
            val mixer = manager.getPreferredMixerAttributes(mediaAttrs, usb)
            mixer?.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                mixer.format.matches(track)
        }.getOrDefault(false)
    }

    fun target(track: AudioFormat): AudioFormat? {
        if (Build.VERSION.SDK_INT < 34) return null
        val manager = audioManager ?: return null
        val usb = findUsbOutput() ?: return null
        return runCatching {
            val formats = manager.getSupportedMixerAttributes(usb)
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }.map { it.format }
            formats.firstOrNull { it.matches(track) } ?: widerEncodings(track.encoding).firstNotNullOfOrNull { encoding ->
                formats.firstOrNull {
                    it.encoding == encoding && it.sampleRate == track.sampleRate && it.channelMask == track.channelMask
                }
            }
        }.getOrNull()
    }

    @Synchronized
    fun apply(enabled: Boolean, track: AudioFormat? = null) {
        if (Build.VERSION.SDK_INT < 34) {
            lastStatus = context.getString(R.string.usb_needs_android_14)
            return
        }
        val manager = audioManager ?: return
        val usb = findUsbOutput()
        if (!enabled || usb == null) {
            clear()
            lastStatus = context.getString(if (usb == null) R.string.usb_no_dac else R.string.usb_supported_off)
            return
        }
        runCatching {
            val candidates = manager.getSupportedMixerAttributes(usb)
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            val chosen = track?.let { wanted -> candidates.firstOrNull { it.format.matches(wanted) } }
            when {
                chosen == null -> {
                    clear()
                    lastStatus = when {
                        candidates.isEmpty() -> context.getString(R.string.usb_not_supported)
                        track == null -> context.getString(R.string.usb_waiting)
                        else -> context.getString(R.string.usb_no_match, describe(track))
                    }
                }
                isActiveOn(usb.id, track) -> Unit
                else -> {
                    clear()
                    if (manager.setPreferredMixerAttributes(mediaAttrs, usb, chosen)) {
                        activeDeviceId = usb.id
                        activeFormat = chosen.format
                    } else {
                        lastStatus = context.getString(R.string.usb_declined)
                    }
                }
            }
        }.onFailure {
            clear()
            lastStatus = context.getString(R.string.lossless_unavailable)
        }
    }

    private fun describe(format: AudioFormat?): String =
        format?.let { "${bitsOf(it.encoding)} · ${it.sampleRate / 1000.0} kHz" }.orEmpty()

    @Synchronized
    fun clear() {
        if (Build.VERSION.SDK_INT < 34) return
        val manager = audioManager ?: return
        val previousId = activeDeviceId ?: return
        activeDeviceId = null
        activeFormat = null
        runCatching {
            val device = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.id == previousId } ?: return@runCatching
            manager.clearPreferredMixerAttributes(mediaAttrs, device)
        }
    }
}

private fun AudioFormat.matches(other: AudioFormat) =
    sampleRate == other.sampleRate && encoding == other.encoding && channelMask == other.channelMask

internal fun bitsOf(encoding: Int): String = when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT -> "16-bit"
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit"
    AudioFormat.ENCODING_PCM_32BIT -> "32-bit"
    AudioFormat.ENCODING_PCM_FLOAT -> "32-bit float"
    else -> "PCM"
}
