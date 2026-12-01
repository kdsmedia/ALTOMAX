package com.altomedia.altomax.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import android.util.Log
import com.altomedia.altomax.dsp.EffectChain
import com.altomedia.altomax.model.AppState
import com.altomedia.altomax.model.ChainConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Real-time guitar audio path.
 *
 * Wired headset: the headset microphone is the input and the headset earpieces
 * are the output. Devices are selected explicitly (preferredDevice)
 * so Android does not silently fall back to the built-in mic/speaker while a
 * headset is connected. UNPROCESSED / VOICE_RECOGNITION sources are preferred
 * because AGC, noise suppression and AEC destroy guitar tone.
 */
object AudioEngine {
    private const val TAG = "AltoMaxAudio"

    data class Status(
        val running: Boolean,
        val sampleRate: Int,
        val frames: Int,
        val latencyMs: Float,
        val inputName: String,
        val outputName: String,
        val inputDb: Float,
        val outputDb: Float,
        val gateOpen: Boolean,
        val humHz: Int,
        val xruns: Int,
        val error: String?,
        val headsetInput: Boolean,
        val speakerOutput: Boolean,
    )

    @Volatile private var config: ChainConfig = ChainConfig.default()
    @Volatile private var running = false
    @Volatile private var sampleRate = 48000
    @Volatile private var frames = 128
    @Volatile private var latencyMs = 0f
    @Volatile private var inputDb = -120f
    @Volatile private var outputDb = -120f
    @Volatile private var gateOpen = false
    @Volatile private var humHz = 50
    @Volatile private var xruns = 0
    @Volatile private var error: String? = null
    @Volatile private var inputName = "-"
    @Volatile private var outputName = "-"
    @Volatile private var headsetInput = false
    @Volatile private var speakerOutput = false

    private var thread: Thread? = null
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var chain: EffectChain? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var appContext: Context? = null
    private var stopFlag = AtomicBoolean(false)

    fun updateConfig(cfg: ChainConfig) {
        config = cfg
    }

    fun isRunning(): Boolean = running

    fun status(): Status = Status(
        running = running,
        sampleRate = sampleRate,
        frames = frames,
        latencyMs = latencyMs,
        inputName = inputName,
        outputName = outputName,
        inputDb = inputDb,
        outputDb = outputDb,
        gateOpen = gateOpen,
        humHz = humHz,
        xruns = xruns,
        error = error,
        headsetInput = headsetInput,
        speakerOutput = speakerOutput,
    )

    fun start(context: Context): Boolean {
        if (running) return true
        // A dead audio thread leaves record/track allocated; release before reusing.
        if (record != null || track != null) stop()
        val ctx = context.applicationContext
        appContext = ctx
        error = null
        xruns = 0
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            error = "Izin mikrofon belum diberikan. Tekan HUBUNGKAN dan izinkan mikrofon."
            return false
        }
        config = AppState.snapshot()

        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager = am
        sampleRate = if (AppState.sampleRate == 44100) 44100 else 48000
        frames = when (AppState.bufferMode) {
            1 -> 48
            2 -> 192
            else -> 64
        }

        val inDev = AudioRoute.pickInput(am, AppState.inputSource)
        val pickedOut = AudioRoute.pickOutput(am, AppState.outputRoute)
        // Some ROMs report only the speaker in getDevices() even though the
        // 3.5 mm jack is connected. In that case use the platform default
        // route (null preferred device), not the speaker.
        val legacyWired = AudioRoute.isLegacyWired(am)
        val outDev = if (legacyWired && (pickedOut == null ||
            pickedOut.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)) null else pickedOut
        // Same for input: if the ROM hides the TRRS mic from getDevices(), let
        // the platform choose the default mic (headset mic wins when present).
        val useIn = if (legacyWired && (inDev == null ||
            inDev.type == AudioDeviceInfo.TYPE_BUILTIN_MIC)) null else inDev
        inputName = when {
            legacyWired && useIn == null -> "Jack 3.5 mm (default)"
            else -> AudioRoute.label(useIn)
        }
        outputName = if (legacyWired && outDev == null) "Jack 3.5 mm" else AudioRoute.label(outDev)
        headsetInput = inDev != null && (inDev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            inDev.type == AudioDeviceInfo.TYPE_USB_HEADSET || inDev.type == AudioDeviceInfo.TYPE_USB_DEVICE)
        speakerOutput = outDev != null && outDev.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER

        requestFocus(am)

        var rec = createRecord(useIn)
        if (rec == null && (useIn == null || useIn.type != AudioDeviceInfo.TYPE_BUILTIN_MIC)) {
            // Preferred headset input can fail to initialise on some ROMs.
            val fallback = AudioRoute.pickInput(am, 2)
            rec = createRecord(fallback)
            if (rec != null) {
                inputName = AudioRoute.label(fallback)
                headsetInput = false
                Log.w(TAG, "input fallback to ${inputName}")
            }
        }
        if (rec == null) {
            error = "Input audio tidak tersedia. Periksa izin mikrofon / headset."
            abandonFocus(am)
            return false
        }
        var trk = createTrack(outDev)
        if (trk == null && outDev != null) {
            val fallback = AudioRoute.pickOutput(am, 2)
            trk = createTrack(fallback)
            if (trk != null) {
                outputName = AudioRoute.label(fallback)
                speakerOutput = true
                Log.w(TAG, "output fallback to ${outputName}")
            }
        }
        if (trk == null) {
            rec.release()
            error = "Output audio tidak tersedia."
            abandonFocus(am)
            return false
        }

        record = rec
        track = trk
        val fs = sampleRate.toFloat()
        chain = EffectChain(fs)
        chain?.reset()

        val recBufFrames = rec.bufferSizeInFrames
        val trkBufFrames = trk.bufferSizeInFrames
        latencyMs = (recBufFrames + trkBufFrames + frames) * 1000f / sampleRate

        try {
            trk.play()
            rec.startRecording()
        } catch (t: Throwable) {
            error = "Gagal memulai audio: ${t.message}"
            releaseAll()
            abandonFocus(am)
            return false
        }

        stopFlag.set(false)
        running = true
        val t = Thread({ audioLoop(rec, trk) }, "AltoMaxAudio")
        t.priority = Thread.MAX_PRIORITY
        thread = t
        t.start()
        Log.i(TAG, "started fs=$sampleRate frames=$frames in=$inputName out=$outputName latency=$latencyMs")
        return true
    }

    fun stop() {
        if (!running && record == null && track == null) return
        running = false
        stopFlag.set(true)
        try {
            record?.stop()
        } catch (_: Throwable) {
        }
        try {
            track?.stop()
        } catch (_: Throwable) {
        }
        thread?.interrupt()
        try {
            thread?.join(600)
        } catch (_: InterruptedException) {
        }
        thread = null
        releaseAll()
        audioManager?.let { abandonFocus(it) }
        inputDb = -120f
        outputDb = -120f
    }

    fun restart(context: Context): Boolean {
        stop()
        return start(context)
    }

    private fun releaseAll() {
        try {
            record?.stop()
        } catch (_: Throwable) {
        }
        try {
            record?.release()
        } catch (_: Throwable) {
        }
        record = null
        try {
            track?.stop()
        } catch (_: Throwable) {
        }
        try {
            track?.release()
        } catch (_: Throwable) {
        }
        track = null
        chain = null
    }

    private fun audioLoop(rec: AudioRecord, trk: AudioTrack) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val n = frames
        val isFloatIn = rec.audioFormat == AudioFormat.ENCODING_PCM_FLOAT
        val isFloatOut = trk.audioFormat == AudioFormat.ENCODING_PCM_FLOAT

        val left = FloatArray(n)
        val right = FloatArray(n)
        val floatIn = if (isFloatIn) FloatArray(n) else null
        val shortIn = if (!isFloatIn) ShortArray(n) else null
        val interleaved = FloatArray(n * 2)
        val shortOut = if (!isFloatOut) ShortArray(n * 2) else null
        var errors = 0

        while (running && !stopFlag.get()) {
            val read = try {
                if (isFloatIn) rec.read(floatIn!!, 0, n, AudioRecord.READ_BLOCKING)
                else rec.read(shortIn!!, 0, n, AudioRecord.READ_BLOCKING)
            } catch (t: Throwable) {
                if (running) {
                    error = "Audio input error: ${t.message}"
                    xruns++
                }
                break
            }

            if (read > 0) {
                errors = 0
                if (isFloatIn) {
                    for (i in 0 until read) {
                        val v = floatIn!![i]
                        left[i] = v
                        right[i] = v
                    }
                } else {
                    for (i in 0 until read) {
                        val v = shortIn!![i] / 32768f
                        left[i] = v
                        right[i] = v
                    }
                }

                val c = chain
                if (c != null) {
                    try {
                        c.process(left, right, read, config)
                    } catch (t: Throwable) {
                        Log.e(TAG, "DSP error", t)
                        c.reset()
                        java.util.Arrays.fill(left, 0f)
                        java.util.Arrays.fill(right, 0f)
                    }
                    inputDb = c.inputMeter.db
                    outputDb = c.outputMeter.db
                    gateOpen = c.gateOpen
                    humHz = c.detectedHumHz
                }

                if (isFloatOut) {
                    for (i in 0 until read) {
                        interleaved[i * 2] = left[i]
                        interleaved[i * 2 + 1] = right[i]
                    }
                    var off = 0
                    while (off < read * 2) {
                        val written = trk.write(interleaved, off, read * 2 - off, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) {
                            xruns++
                            errors++
                            break
                        }
                        off += written
                    }
                } else {
                    for (i in 0 until read) {
                        val l = (left[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        val r = (right[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        shortOut!![i * 2] = l
                        shortOut[i * 2 + 1] = r
                    }
                    var off = 0
                    while (off < read * 2) {
                        val written = trk.write(shortOut!!, off, read * 2 - off, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) {
                            xruns++
                            errors++
                            break
                        }
                        off += written
                    }
                }
                if (errors > 40) {
                    error = "Audio terputus. Coba buffer lebih besar di Seting."
                    break
                }
            } else if (read < 0) {
                xruns++
                errors++
                if (errors > 40) {
                    error = "Audio input error ($read)."
                    break
                }
                Thread.sleep(2)
            } else {
                Thread.sleep(1)
            }
        }
        if (running && error != null) {
            running = false
        }
    }

    @SuppressLint("MissingPermission") // RECORD_AUDIO is checked in start()
    private fun createRecord(device: AudioDeviceInfo?): AudioRecord? {
        val sources = when (AppState.inputSource) {
            1 -> intArrayOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
            2 -> intArrayOf(MediaRecorder.AudioSource.MIC)
            else -> intArrayOf(
                MediaRecorder.AudioSource.UNPROCESSED,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.DEFAULT,
            )
        }
        for (source in sources) {
            for (floatEncoding in booleanArrayOf(true, false)) {
                try {
                    val encoding = if (floatEncoding) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
                    val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, encoding)
                    if (min <= 0) continue
                    val bytesPerSample = if (floatEncoding) 4 else 2
                    val bufferBytes = max(min, frames * bytesPerSample * 4)
                    val builder = AudioRecord.Builder()
                        .setAudioSource(source)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(encoding)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(bufferBytes)
                    val rec = builder.build()
                    if (rec.state != AudioRecord.STATE_INITIALIZED) {
                        rec.release()
                        continue
                    }
                    if (device != null) rec.preferredDevice = device
                    Log.i(TAG, "record source=$source float=$floatEncoding min=$min buf=${rec.bufferSizeInFrames} dev=${device?.productName}")
                    return rec
                } catch (t: Throwable) {
                    Log.w(TAG, "record init failed source=$source float=$floatEncoding: ${t.message}")
                }
            }
        }
        return null
    }

    private fun createTrack(device: AudioDeviceInfo?): AudioTrack? {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        for (floatEncoding in booleanArrayOf(true, false)) {
            try {
                val encoding = if (floatEncoding) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
                val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO, encoding)
                if (min <= 0) continue
                val bytesPerSample = if (floatEncoding) 4 else 2
                val bufferBytes = max(min, frames * bytesPerSample * 4)
                val builder = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(encoding)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                }
                val trk = builder.build()
                if (trk.state != AudioTrack.STATE_INITIALIZED) {
                    trk.release()
                    continue
                }
                if (device != null) trk.preferredDevice = device
                try {
                    trk.setBufferSizeInFrames(frames * 4)
                } catch (_: Throwable) {
                }
                Log.i(TAG, "track float=$floatEncoding min=$min buf=${trk.bufferSizeInFrames} dev=${device?.productName}")
                return trk
            } catch (t: Throwable) {
                Log.w(TAG, "track init failed float=$floatEncoding: ${t.message}")
            }
        }
        return null
    }

    private fun requestFocus(am: AudioManager) {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener { }
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
            am.mode = AudioManager.MODE_NORMAL
            am.isSpeakerphoneOn = AppState.outputRoute == 2
        } catch (_: Throwable) {
        }
    }

    private fun abandonFocus(am: AudioManager) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
            focusRequest = null
        } catch (_: Throwable) {
        }
    }
}
