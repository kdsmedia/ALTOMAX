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
        val wired = find(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        val usb = find(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE)
        val builtin = find(AudioDeviceInfo.TYPE_BUILTIN_MIC)
        return when (preference) {
            1 -> wired ?: usb ?: builtin ?: devices.firstOrNull()
            2 -> builtin ?: devices.firstOrNull()
            else -> wired ?: usb ?: builtin ?: devices.firstOrNull()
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
        val usb = find(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE)
        val speaker = find(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        return when (preference) {
            1 -> wired ?: usb ?: speaker ?: devices.firstOrNull()
            2 -> speaker ?: devices.firstOrNull()
            else -> wired ?: usb ?: speaker ?: devices.firstOrNull()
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
            else -> "Audio"
        }
        return if (name.isEmpty()) type else "$type • $name"
    }

    fun detect(am: AudioManager, inputPreference: Int, outputPreference: Int): Info {
        val input = pickInput(am, inputPreference)
        val output = pickOutput(am, outputPreference)
        val externalInput = input != null && (
            input.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                input.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                input.type == AudioDeviceInfo.TYPE_USB_DEVICE
            )
        val externalOutput = output != null && (
            output.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                output.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                output.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                output.type == AudioDeviceInfo.TYPE_USB_DEVICE
            )
        val fourPole = input?.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            output?.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        val headphonesOnly = output?.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES &&
            input?.type != AudioDeviceInfo.TYPE_WIRED_HEADSET
        val warning = when {
            !externalInput && !externalOutput ->
                "Headset 4-pole (TRRS) belum terdeteksi"
            !externalInput && headphonesOnly ->
                "Headphone 3-pole terdeteksi. Gunakan headset 4-pole (TRRS) agar mikrofon aktif."
            !externalInput ->
                "Mikrofon headset belum terdeteksi. Gunakan headset 4-pole (TRRS)."
            !externalOutput ->
                "Output masih speaker HP. Colok headset 4-pole."
            else -> null
        }
        return Info(
            input = input,
            output = output,
            inputLabel = label(input),
            outputLabel = if (fourPole && output?.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES) {
                "Headset 4-pole"
            } else {
                label(output)
            },
            externalInput = externalInput,
            externalOutput = externalOutput,
            ready = externalInput && externalOutput,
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
