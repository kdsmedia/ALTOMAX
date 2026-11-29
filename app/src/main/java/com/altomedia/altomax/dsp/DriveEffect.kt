package com.altomedia.altomax.dsp

import com.altomedia.altomax.model.EffectType
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/**
 * Overdrive / distortion / fuzz voice. All three run through a 4x oversampled
 * saturator so clipping artefacts fold far above the audio band.
 */
class DriveEffect(private val fs: Float, private val type: EffectType) {
    private val satL = Saturator()
    private val satR = Saturator()
    private val preHpL = Biquad()
    private val preHpR = Biquad()
    private val midL = Biquad()
    private val midR = Biquad()
    private val toneL = Biquad()
    private val toneR = Biquad()
    private val presenceL = Biquad()
    private val presenceR = Biquad()
    private val dcL = DcBlocker()
    private val dcR = DcBlocker()

    private var driveSmooth = 1f
    private var levelSmooth = 0.5f
    private var gateEnv = 0f
    private var gateGain = 1f
    private var lastTone = -1f
    private var lastPresence = -99f

    init {
        satL.mode = when (type) {
            EffectType.DIST -> Saturator.Mode.HARD
            EffectType.FUZZ -> Saturator.Mode.FUZZ
            else -> Saturator.Mode.SOFT
        }
        satR.mode = satL.mode

        val hp = when (type) {
            EffectType.DIST -> 110f
            EffectType.FUZZ -> 170f
            else -> 75f
        }
        val midFreq = when (type) {
            EffectType.DIST -> 620f
            EffectType.FUZZ -> 900f
            else -> 720f
        }
        val midGain = when (type) {
            EffectType.DIST -> 3.5f
            EffectType.FUZZ -> -2f
            else -> 2.5f
        }
        preHpL.highpass(fs, hp, 0.707f)
        preHpR.highpass(fs, hp, 0.707f)
        midL.peaking(fs, midFreq, 1.1f, midGain)
        midR.peaking(fs, midFreq, 1.1f, midGain)
        toneL.lowpass(fs, 4000f, 0.62f)
        toneR.lowpass(fs, 4000f, 0.62f)
        presenceL.highShelf(fs, 2800f, 0f)
        presenceR.highShelf(fs, 2800f, 0f)
    }

    fun reset() {
        satL.reset(); satR.reset()
        preHpL.reset(); preHpR.reset()
        midL.reset(); midR.reset()
        toneL.reset(); toneR.reset()
        presenceL.reset(); presenceR.reset()
        dcL.reset(); dcR.reset()
        driveSmooth = 1f
        levelSmooth = 0.5f
        gateEnv = 0f
        gateGain = 1f
    }

    fun process(
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        drive: Float,
        tone: Float,
        level: Float,
        fourth: Float,
    ) {
        val maxGainDb = when (type) {
            EffectType.DIST -> 40f
            EffectType.FUZZ -> 50f
            else -> 30f
        }
        val toneLo = if (type == EffectType.FUZZ) 800f else if (type == EffectType.DIST) 1200f else 900f
        val toneHi = if (type == EffectType.FUZZ) 5600f else if (type == EffectType.DIST) 7000f else 8200f
        val presenceDb = when (type) {
            EffectType.DIST -> (fourth - 0.5f) * 10f
            EffectType.DRIVE -> (fourth - 0.5f) * 4f
            else -> 0f
        }
        val satBias = when (type) {
            EffectType.DIST -> 0.3f
            EffectType.FUZZ -> 0.6f
            else -> fourth
        }
        val targetDrive = dbToGain(drive * maxGainDb)

        if (abs(tone - lastTone) > 0.0005f) {
            lastTone = tone
            val cut = toneLo * (toneHi / toneLo).pow(tone.coerceIn(0f, 1f))
            toneL.lowpass(fs, cut, 0.62f)
            toneR.lowpass(fs, cut, 0.62f)
        }
        if (abs(presenceDb - lastPresence) > 0.05f) {
            lastPresence = presenceDb
            presenceL.highShelf(fs, 2800f, presenceDb)
            presenceR.highShelf(fs, 2800f, presenceDb)
        }

        satL.bias = satBias
        satR.bias = satBias

        val targetLevel = level * 1.15f
        val fuzzGate = type == EffectType.FUZZ
        val gateThreshold = if (fuzzGate) dbToGain(-80f + fourth * 10f) else 0f
        val gateCoef = 1f - exp(-1f / (fs * 0.15f))

        for (i in 0 until frames) {
            driveSmooth += 0.002f * (targetDrive - driveSmooth)
            levelSmooth += 0.002f * (targetLevel - levelSmooth)

            var l = preHpL.process(left[i])
            var r = preHpR.process(right[i])
            l = midL.process(l)
            r = midR.process(r)

            l = satL.process(l * driveSmooth)
            r = satR.process(r * driveSmooth)

            l = dcL.process(l)
            r = dcR.process(r)

            l = toneL.process(l)
            r = toneR.process(r)
            l = presenceL.process(l)
            r = presenceR.process(r)

            if (fuzzGate) {
                val p = max(abs(l), abs(r))
                gateEnv += (if (p > gateEnv) 0.02f else 0.0006f) * (p - gateEnv)
                val target = if (gateEnv > gateThreshold) 1f else 0.02f
                gateGain += gateCoef * (target - gateGain)
                l *= gateGain
                r *= gateGain
            }

            left[i] = softClip(l * levelSmooth, 0.90f, 0.995f)
            right[i] = softClip(r * levelSmooth, 0.90f, 0.995f)
        }
    }
}
