package com.shiny.music.playback.lossless

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import java.lang.ref.WeakReference

internal data class SignalPath(
    val output: String,
    val rate: String,
    val effects: String,
    val deviceId: Int? = null,
    val isBluetooth: Boolean = false,
    val isUsb: Boolean = false,
)

internal class AudioRoute {
    @Volatile private var active = WeakReference<AudioTrack>(null)

    fun attach(track: AudioTrack) {
        active = WeakReference(track)
    }

    fun isLosslessOutput(context: Context? = null): Boolean {
        val routed = runCatching { active.get()?.routedDevice?.type }.getOrNull()
        if (routed != null) return routed.isLosslessDeviceType()
        val manager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return runCatching { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrDefault(emptyArray())
            .any { it.type.isLosslessDeviceType() }
    }

    private fun Int.isLosslessDeviceType(): Boolean = when (this) {
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC -> true
        else -> Build.VERSION.SDK_INT >= 31 && this == AudioDeviceInfo.TYPE_HDMI_EARC
    }

    fun describe(
        sourceRate: Int?,
        effects: String,
        bluetoothCodec: String? = null,
        usbBitPerfectActive: Boolean = false,
    ): SignalPath {
        val track = active.get()
        val device = runCatching { track?.routedDevice }.getOrNull()
        val type = device?.type
        val isBt = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
            type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        val isUsb = type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        val output = when {
            type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "Speaker"
            type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
            isUsb -> "USB audio"
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || type == AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headphones"
            isBt -> if (!bluetoothCodec.isNullOrBlank()) "Bluetooth · $bluetoothCodec" else "Bluetooth"
            device == null -> "No active route"
            else -> device.productName.toString().ifBlank { "System audio" }
        }
        val rate = runCatching { track?.sampleRate }.getOrNull()?.takeIf { it > 0 && device != null }
        val detail = when {
            rate == null -> "Unknown"
            isUsb && usbBitPerfectActive && rate == sourceRate && effects == "Bypassed" ->
                "$rate Hz · Bit-perfect mixer requested"
            sourceRate == null -> "$rate Hz"
            sourceRate == rate -> "$rate Hz · Source rate"
            else -> "$rate Hz · Resampled"
        }
        return SignalPath(output, detail, effects, device?.id, isBt, isUsb)
    }
}
