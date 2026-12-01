package com.altomedia.altomax.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

private fun coef(ms: Float, fs: Float): Float = 1f - exp(-1f / (fs * ms / 1000f))

/**
 * Peak-detecting noise gate with hysteresis, hold and a smoothed gain ramp.
 * This is the first stage of the chain and stays active in every preset.
 */
class NoiseGate(private val fs: Float) {
    var isOpen = false
        private set

    private var env = 0f
    private var gain = 0f
    private var holdCounter = 0
    private var noiseFloor = 1e-5f
    private val envAttack = coef(0.5f, fs)
    private val envRelease = coef(80f, fs)
    private val openCoef = coef(0.6f, fs)
    private val detL = Biquad()
    private val detR = Biquad()

    init {
        detL.highpass(fs, 120f, 0.707f)
        detR.highpass(fs, 120f, 0.707f)
    }

    fun reset() {
        env = 0f
        gain = 0f
        holdCounter = 0
        noiseFloor = 1e-5f
        detL.reset()
        detR.reset()
        isOpen = false
    }

    fun process(
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        thresholdDb: Float,
        decayMs: Float,
        holdMs: Float,
        rangeDb: Float,
    ) {
        val threshold = dbToGain(thresholdDb)
        val floor = dbToGain(rangeDb)
        val holdSamples = (holdMs / 1000f * fs).toInt()
        val closeCoef = coef(decayMs.coerceIn(10f, 2000f), fs)

        for (i in 0 until frames) {
            // Detect on a high-passed copy: 50/100 Hz hum must not open the gate.
            val dl = detL.process(left[i])
            val dr = detR.process(right[i])
            val x = max(abs(dl), abs(dr))
            env += (if (x > env) envAttack else envRelease) * (x - env)

            // Track the residual floor only while the gate is closed. Upward
            // tracking is slow so a decaying note is not mistaken for noise.
            val learnCap = dbToGain(-50f)
            if (env < noiseFloor) {
                noiseFloor += (if (isOpen) 0.0005f else 0.001f) * (env - noiseFloor)
            } else if (env < learnCap) {
                // Learn steady low-level hiss even if it initially opened the
                // gate; never learn a normal guitar note.
                noiseFloor += 0.00002f * (env - noiseFloor)
            }
            // A noisy headset must raise the gate above its own hiss; a quiet
            // rig keeps the user threshold and therefore keeps long tails.
            val effective = max(threshold, min(noiseFloor * 3.5f, dbToGain(-30f)))
            val closeThreshold = effective * 0.707f

            if (env > effective) {
                isOpen = true
                holdCounter = holdSamples
            } else if (isOpen) {
                if (holdCounter > 0) holdCounter--
                else if (env < closeThreshold) isOpen = false
            }

            val target = if (isOpen) 1f else floor
            val c = if (target > gain) openCoef else closeCoef
            gain += c * (target - gain)

            left[i] *= gain
            right[i] *= gain
        }
    }
}

/** Feed-forward peak compressor with soft knee and makeup gain. */
class Compressor(private val fs: Float) {
    private var env = 0f
    private var gain = 1f
    private val releaseSmooth = coef(150f, fs)

    fun reset() {
        env = 0f
        gain = 1f
    }

    fun process(
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        thresholdDb: Float,
        ratio: Float,
        attackMs: Float,
        levelDb: Float,
    ) {
        val threshold = dbToGain(thresholdDb)
        val slope = 1f / ratio.coerceIn(1f, 40f) - 1f
        val attack = coef(attackMs.coerceIn(0.1f, 200f), fs)
        val makeup = dbToGain(levelDb)
        val kneeDb = 6f
        val knee = dbToGain(kneeDb)

        for (i in 0 until frames) {
            val x = max(abs(left[i]), abs(right[i]))
            env += (if (x > env) attack else releaseSmooth) * (x - env)

            var target = 1f
            if (env > 1e-7f) {
                val over = env / threshold
                if (over >= knee) {
                    target = over.pow(slope)
                } else if (over > 1f / knee) {
                    // soft knee: quadratic blend in dB domain
                    val dbOver = 20f * ln(over) / ln(10f)
                    val comp = (dbOver + kneeDb) * (dbOver + kneeDb) / (4f * kneeDb) * slope
                    target = dbToGain(comp)
                } else {
                    // Gentle upward sustain for the decaying tail, capped at +5 dB.
                    target = (1f / over.coerceAtLeast(1e-4f)).pow(0.12f).coerceIn(1f, 1.8f)
                }
            }

            val c = if (target < gain) attack else releaseSmooth
            gain += c * (target - gain)
            val g = gain * makeup
            left[i] *= g
            right[i] *= g
        }
    }
}

/**
 * Mains hum / ground-loop suppressor: narrow notches on the fundamental and
 * its first harmonics, with automatic 50/60 Hz detection.
 */
class HumFilter(private val fs: Float) {
    private val notchesL = Array(HARMONICS) { Biquad() }
    private val notchesR = Array(HARMONICS) { Biquad() }
    private var activeMode = -1
    private var acc50 = 0f
    private var acc60 = 0f
    private var lastDetected = 50
    private var autoHold = 0

    var detectedHz = 50
        private set

    fun reset() {
        notchesL.forEach { it.reset() }
        notchesR.forEach { it.reset() }
        activeMode = -1
    }

    private fun setNotches(hz: Int) {
        for (h in 1..HARMONICS) {
            val f = hz * h
            if (f > fs * 0.4f) break
            notchesL[h - 1].notch(fs, f.toFloat(), 16f)
            notchesR[h - 1].notch(fs, f.toFloat(), 16f)
        }
    }

    private fun updateAuto(left: FloatArray, right: FloatArray, frames: Int) {
        var s1 = 0f
        var s2 = 0f
        val w50 = 2.0 * PI * 50.0 / fs
        val c50 = (2.0 * cos(w50)).toFloat()
        for (i in 0 until frames) {
            val x = (left[i] + right[i]) * 0.5f
            val s = x + c50 * s1 - s2
            s2 = s1
            s1 = s
        }
        val p50 = (s1 * s1 + s2 * s2 - c50 * s1 * s2) / frames
        s1 = 0f; s2 = 0f
        val w60 = 2.0 * PI * 60.0 / fs
        val c60 = (2.0 * cos(w60)).toFloat()
        for (i in 0 until frames) {
            val x = (left[i] + right[i]) * 0.5f
            val s = x + c60 * s1 - s2
            s2 = s1
            s1 = s
        }
        val p60 = (s1 * s1 + s2 * s2 - c60 * s1 * s2) / frames

        acc50 = acc50 * 0.97f + p50 * 0.03f
        acc60 = acc60 * 0.97f + p60 * 0.03f
        autoHold++
        if (autoHold > 40) {
            if (acc50 > acc60 * 1.6f) lastDetected = 50
            else if (acc60 > acc50 * 1.6f) lastDetected = 60
        }
        detectedHz = lastDetected
    }

    fun process(
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        mode: Int,
        depth: Float,
        mono: Boolean = false,
    ) {
        val effective = when (mode) {
            3 -> {
                updateAuto(left, right, frames)
                if (lastDetected == 60) 60 else 50
            }
            2 -> 60
            1 -> 50
            else -> 0
        }
        if (effective != activeMode) {
            activeMode = effective
            if (effective != 0) setNotches(effective)
        }
        if (effective == 0 || depth <= 0.001f) return

        val d = depth.coerceIn(0f, 1f)
        for (i in 0 until frames) {
            var l = left[i]
            for (h in 0 until HARMONICS) {
                l += (notchesL[h].process(l) - l) * d
            }
            left[i] = l
            if (mono) {
                right[i] = l
            } else {
                var r = right[i]
                for (h in 0 until HARMONICS) {
                    r += (notchesR[h].process(r) - r) * d
                }
                right[i] = r
            }
        }
    }

    companion object {
        private const val HARMONICS = 16
    }
}

/** Look-ahead-free brickwall-ish limiter with soft saturation safety net. */
class Limiter(private val fs: Float) {
    private var gain = 1f
    private val attack = coef(1.5f, fs)
    private val release = coef(140f, fs)

    fun reset() {
        gain = 1f
    }

    fun process(left: FloatArray, right: FloatArray, frames: Int, ceiling: Float = 0.95f) {
        for (i in 0 until frames) {
            val peak = max(abs(left[i]), abs(right[i]))
            val target = if (peak > ceiling) ceiling / peak else 1f
            gain += (if (target < gain) attack else release) * (target - gain)
            left[i] = softClip(left[i] * gain, 0.75f, 0.985f)
            right[i] = softClip(right[i] * gain, 0.75f, 0.985f)
        }
    }
}

/** Simple stereo peak meter with fast attack and slow release, in dBFS. */
class PeakMeter {
    var peak = 0f
        private set

    fun update(left: FloatArray, right: FloatArray, frames: Int) {
        var p = 0f
        for (i in 0 until frames) {
            val a = abs(left[i])
            val b = abs(right[i])
            if (a > p) p = a
            if (b > p) p = b
        }
        peak = if (p > peak) p else peak * 0.86f
    }

    fun reset() {
        peak = 0f
    }

    val db: Float
        get() = if (peak < 1e-6f) -120f else (20f * ln(peak) / ln(10f))
}
