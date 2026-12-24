package com.shiny.music.playback.lossless

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import com.shiny.music.R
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
    @Volatile private var sink = WeakReference<HighResAudioSink>(null)

    val outdated: Boolean get() = sink.get()?.outdated == true

    fun attach(output: HighResAudioSink) {
        sink = WeakReference(output)
    }

    fun attach(track: AudioTrack) {
        active = WeakReference(track)
    }

    fun format(): AudioFormat? = runCatching {
        active.get()?.let {
            AudioFormat.Builder().setEncoding(it.audioFormat).setSampleRate(it.sampleRate)
                .setChannelMask(it.channelConfiguration).build()
        }
    }.getOrNull()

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
        context: Context,
        sourceRate: Int?,
        effects: List<String>,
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
            type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> context.getString(R.string.output_speaker)
            type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> context.getString(R.string.output_earpiece)
            isUsb -> context.getString(R.string.output_usb)
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || type == AudioDeviceInfo.TYPE_WIRED_HEADSET -> context.getString(R.string.output_wired)
            isBt -> if (!bluetoothCodec.isNullOrBlank()) "Bluetooth · $bluetoothCodec" else context.getString(R.string.output_bluetooth)
            device == null -> context.getString(R.string.output_none)
            else -> device.productName.toString().ifBlank { context.getString(R.string.output_system) }
        }
        val rate = runCatching { track?.sampleRate }.getOrNull()?.takeIf { it > 0 && device != null }
        val depth = format()?.let { bitsOf(it.encoding) }.orEmpty()
        val spec = "$depth · $rate Hz"
        val detail = when {
            rate == null -> context.getString(R.string.lossless_unknown)
            isUsb && usbBitPerfectActive && rate == sourceRate && effects.isEmpty() -> context.getString(R.string.path_bit_perfect, spec)
            sourceRate == null -> spec
            sourceRate == rate -> context.getString(R.string.path_source_rate, spec)
            else -> context.getString(R.string.path_resampled, spec)
        }
        return SignalPath(output, detail, effects.joinToString(" · ").ifEmpty { context.getString(R.string.path_bypassed) }, device?.id, isBt, isUsb)
    }
}
