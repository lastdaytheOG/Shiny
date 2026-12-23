package com.shiny.music.playback.lossless

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build

internal class UsbBitPerfect(context: Context) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mediaAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    @Volatile private var activeDeviceId: Int? = null
    @Volatile private var activeSampleRate: Int? = null
    @Volatile private var lastStatus: String = initialStatus()

    private fun initialStatus(): String =
        if (Build.VERSION.SDK_INT < 34) "Requires Android 14+" else "No USB DAC attached"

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
        if (Build.VERSION.SDK_INT < 34) return "Requires Android 14+"
        val manager = audioManager ?: return "Unavailable"
        val usb = findUsbOutput() ?: return "No USB DAC attached"
        return runCatching {
            val supported = manager.getSupportedMixerAttributes(usb)
                .any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            when {
                !supported -> "Not supported by this DAC"
                enabled && activeDeviceId == usb.id -> "Bit-perfect mixer requested · $activeSampleRate Hz"
                enabled -> lastStatus
                else -> "Supported (off)"
            }
        }.getOrDefault("Unavailable")
    }

    @Synchronized
    fun isActiveOn(deviceId: Int?, rate: Int?): Boolean {
        if (Build.VERSION.SDK_INT < 34 || deviceId == null || rate == null ||
            activeDeviceId != deviceId || activeSampleRate != rate) return false
        val manager = audioManager ?: return false
        val usb = findUsbOutput()?.takeIf { it.id == deviceId } ?: return false
        return runCatching {
            val mixer = manager.getPreferredMixerAttributes(mediaAttrs, usb)
            mixer?.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                mixer.format.sampleRate == rate
        }.getOrDefault(false)
    }

    @Synchronized
    fun apply(enabled: Boolean, sampleRate: Int? = null) {
        if (Build.VERSION.SDK_INT < 34) {
            lastStatus = "Requires Android 14+"
            return
        }
        val manager = audioManager ?: return
        val usb = findUsbOutput()
        if (!enabled || usb == null) {
            clear()
            lastStatus = if (usb == null) "No USB DAC attached" else "Supported (off)"
            return
        }
        val applied = runCatching {
            val candidates = manager.getSupportedMixerAttributes(usb)
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            if (candidates.isEmpty()) {
                clear()
                lastStatus = "Not supported by this DAC"
                return@runCatching false
            }
            val chosen = candidates.firstOrNull { it.format.sampleRate == sampleRate } ?: run {
                clear()
                lastStatus = if (sampleRate == null) "Waiting for audio" else "No exact mixer rate for $sampleRate Hz"
                return@runCatching false
            }
            if (isActiveOn(usb.id, sampleRate)) {
                return@runCatching true
            }
            if (activeDeviceId != null) {
                clear()
            }
            val ok = manager.setPreferredMixerAttributes(mediaAttrs, usb, chosen)
            if (ok) {
                activeDeviceId = usb.id
                activeSampleRate = chosen.format.sampleRate
                lastStatus = "Bit-perfect active · ${chosen.format.sampleRate / 1000.0} kHz"
            } else {
                activeDeviceId = null
                activeSampleRate = null
                lastStatus = "DAC declined bit-perfect mode"
            }
            ok
        }.onFailure {
            clear()
            lastStatus = "Mixer unavailable"
        }.getOrDefault(false)
        if (!applied && activeDeviceId == null && lastStatus.startsWith("Bit-perfect")) {
            lastStatus = "Unavailable"
        }
    }

    @Synchronized
    fun clear() {
        if (Build.VERSION.SDK_INT < 34) return
        val manager = audioManager ?: return
        val previousId = activeDeviceId ?: return
        activeDeviceId = null
        activeSampleRate = null
        runCatching {
            val device = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.id == previousId } ?: return@runCatching
            manager.clearPreferredMixerAttributes(mediaAttrs, device)
        }
    }
}
