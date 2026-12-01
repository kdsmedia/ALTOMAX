package com.altomedia.altomax.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Wired routing for the standard 3.5 mm headset jack.
 *
 * A 4-pole (TRRS) headset has four contacts: Tip = left, Ring 1 = right,
 * Ring 2 = microphone, Sleeve = ground. Android exposes it as
 * TYPE_WIRED_HEADSET (mic input + stereo output). A 3-pole (TRS) headphone
 * exposes output only and appears as TYPE_WIRED_HEADPHONES.
 *
 * We treat the rig as "ready" only when both input and output are external,
 * otherwise the built-in mic + speaker would create a feedback loop.
 */
object AudioRoute {

    data class Info(
        val input: AudioDeviceInfo?,
        val output: AudioDeviceInfo?,
        val inputLabel: String,
        val outputLabel: String,
        val externalInput: Boolean,
        val externalOutput: Boolean,
        val ready: Boolean,
        val fourPole: Boolean,
        val warning: String?,
    )

    @Suppress("DEPRECATION")
    fun isLegacyWired(am: AudioManager): Boolean = try {
        am.isWiredHeadsetOn
    } catch (_: Throwable) {
        false
    }

    private fun isExternalInput(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
        else -> false
    }

    private fun isExternalOutput(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_DOCK -> true
        else -> false
    }

    fun pickInput(am: AudioManager, preference: Int): AudioDeviceInfo? {
        val devices = try {
            am.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
        } catch (_: Throwable) {
            emptyList()
        }
        fun find(vararg types: Int): AudioDeviceInfo? {
            for (t in types) {
                val d = devices.firstOrNull { it.type == t }
                if (d != null) return d
            }
            return null
        }
        val wired = find(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        )
        val usb = find(
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
        )
        val line = find(AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL)
        val bt = find(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        val builtin = find(AudioDeviceInfo.TYPE_BUILTIN_MIC)
        return when (preference) {
            1 -> wired ?: usb ?: line ?: bt ?: builtin ?: devices.firstOrNull()
            2 -> builtin ?: devices.firstOrNull()
            else -> wired ?: usb ?: line ?: bt ?: builtin ?: devices.firstOrNull()
        }
    }

    fun pickOutput(am: AudioManager, preference: Int): AudioDeviceInfo? {
        val devices = try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        } catch (_: Throwable) {
            emptyList()
        }
        fun find(vararg types: Int): AudioDeviceInfo? {
            for (t in types) {
                val d = devices.firstOrNull { it.type == t }
                if (d != null) return d
            }
            return null
        }
        val wired = find(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        val usb = find(
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
        )
        val line = find(AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL)
        val bt = find(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        )
        val speaker = find(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        return when (preference) {
            1 -> wired ?: usb ?: line ?: bt ?: speaker ?: devices.firstOrNull()
            2 -> speaker ?: devices.firstOrNull()
            else -> wired ?: usb ?: line ?: bt ?: speaker ?: devices.firstOrNull()
        }
    }

    fun label(device: AudioDeviceInfo?): String {
        if (device == null) return "Tidak terdeteksi"
        val name = device.productName?.toString()?.trim().orEmpty()
        val type = when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset 4-pole"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Headphone"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
            AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Mic Bawaan"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker Bawaan"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Headset"
            AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line / Jack"
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Digital"
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Audio"
            AudioDeviceInfo.TYPE_HDMI -> "HDMI"
            AudioDeviceInfo.TYPE_DOCK -> "Dock"
            else -> "Audio"
        }
        return if (name.isEmpty()) type else "$type • $name"
    }

    fun detect(am: AudioManager, inputPreference: Int, outputPreference: Int): Info {
        val input = pickInput(am, inputPreference)
        val output = pickOutput(am, outputPreference)
        val legacyWired = isLegacyWired(am)
        val externalInput = input != null && isExternalInput(input.type)
        val externalOutput = (output != null && isExternalOutput(output.type)) || legacyWired
        val fourPole = input?.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            output?.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        val headphonesOnly = externalOutput && !externalInput
        val warning = when {
            !externalOutput && !externalInput ->
                "Headset/jack belum terdeteksi"
            !externalOutput ->
                "Output belum ke headset. Colok headset ke jack 3.5 mm."
            !externalInput && headphonesOnly ->
                "Output headset aktif, tetapi mikrofon headset belum terdeteksi. Input memakai mic HP; gunakan headset 4-pole (TRRS) untuk input dari jack."
            else -> null
        }
        return Info(
            input = input,
            output = output,
            inputLabel = label(input),
            outputLabel = when {
                fourPole && output?.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Headset 4-pole"
                legacyWired && (output == null || output.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) ->
                    "Jack 3.5 mm"
                else -> label(output)
            },
            externalInput = externalInput,
            externalOutput = externalOutput,
            // Output-only (3-pole/TRS) must still play through the jack. The
            // built-in mic is used with a warning instead of refusing to start.
            ready = externalOutput,
            fourPole = fourPole,
            warning = warning,
        )
    }

    fun detect(context: Context, inputPreference: Int, outputPreference: Int): Info {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return detect(am, inputPreference, outputPreference)
    }
}

/** Fires when a headset is plugged or removed so the UI can update live. */
class ConnectionMonitor(context: Context, private val onChange: () -> Unit) {
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private val fire = Runnable { onChange() }
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = schedule()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = schedule()
        private fun schedule() {
            handler.removeCallbacks(fire)
            handler.postDelayed(fire, 250)
        }
    }
    private var started = false

    fun start() {
        if (started) return
        started = true
        try {
            am.registerAudioDeviceCallback(callback, handler)
        } catch (_: Throwable) {
        }
    }

    fun stop() {
        if (!started) return
        started = false
        try {
            am.unregisterAudioDeviceCallback(callback)
        } catch (_: Throwable) {
        }
        handler.removeCallbacks(fire)
    }
}
