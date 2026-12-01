package com.altomedia.altomax.dsp

import com.altomedia.altomax.model.ChainConfig
import com.altomedia.altomax.model.EffectType
import java.util.Arrays

/**
 * Full pedalboard signal path:
 * input gain -> hum notches -> rumble filter -> gate -> comp -> wah -> drive
 * -> modulation -> EQ -> delay -> reverb -> cab -> master -> limiter.
 */
class EffectChain(private val fs: Float) {
    private val gate = NoiseGate(fs)
    private val comp = Compressor(fs)
    private val wah = AutoWahEffect(fs)
    private val drive = DriveEffect(fs, EffectType.DRIVE)
    private val dist = DriveEffect(fs, EffectType.DIST)
    private val fuzz = DriveEffect(fs, EffectType.FUZZ)
    private val chorus = ChorusEffect(fs)
    private val flanger = FlangerEffect(fs)
    private val phaser = PhaserEffect(fs)
    private val tremolo = TremoloEffect()
    private val eq = EqEffect(fs)
    private val delay = DelayEffect(fs)
    private val reverb = ReverbEffect(fs)
    private val cab = CabEffect(fs)
    private val hum = HumFilter(fs)
    private val limiter = Limiter(fs)
    private val noiseLpL = Biquad()
    private val noiseLpR = Biquad()

    private val hpf1L = Biquad()
    private val hpf1R = Biquad()
    private val hpf2L = Biquad()
    private val hpf2R = Biquad()

    private val inputS = Smoothed(1f, 0.004f)
    private val trimS = Smoothed(1f, 0.004f)
    private val masterS = Smoothed(0.7f, 0.003f)
    private var lastHpOn: Boolean? = null
    private val lastTypes = arrayOfNulls<EffectType>(16)

    val inputMeter = PeakMeter()
    val outputMeter = PeakMeter()
    var gateOpen = false
        private set
    val detectedHumHz: Int get() = hum.detectedHz

    init {
        noiseLpL.lowpass(fs, 8000f, 0.707f)
        noiseLpR.lowpass(fs, 8000f, 0.707f)
        hpf1L.highpass(fs, 70f, 0.5412f)
        hpf1R.highpass(fs, 70f, 0.5412f)
        hpf2L.highpass(fs, 70f, 1.3066f)
        hpf2R.highpass(fs, 70f, 1.3066f)
        setHp(true)
    }

    private fun setHp(on: Boolean) {
        lastHpOn = on
        if (on) {
            hpf1L.highpass(fs, 70f, 0.5412f)
            hpf1R.highpass(fs, 70f, 0.5412f)
            hpf2L.highpass(fs, 70f, 1.3066f)
            hpf2R.highpass(fs, 70f, 1.3066f)
        } else {
            hpf1L.reset(); hpf1R.reset(); hpf2L.reset(); hpf2R.reset()
        }
    }

    fun reset() {
        gate.reset(); comp.reset(); wah.reset()
        drive.reset(); dist.reset(); fuzz.reset()
        chorus.reset(); flanger.reset(); phaser.reset(); tremolo.reset()
        eq.reset(); delay.reset(); reverb.reset(); cab.reset()
        hum.reset(); limiter.reset()
        noiseLpL.reset(); noiseLpR.reset()
        inputMeter.reset(); outputMeter.reset()
        inputS.snap(1f); trimS.snap(1f); masterS.snap(0.7f)
        lastTypes.fill(null)
    }

    fun process(left: FloatArray, right: FloatArray, frames: Int, cfg: ChainConfig) {
        inputMeter.update(left, right, frames)
        val targetIn = dbToGain(cfg.inputGainDb)
        for (i in 0 until frames) {
            val g = inputS.next(targetIn)
            left[i] *= g
            right[i] *= g
        }

        hum.process(left, right, frames, cfg.humMode, cfg.humDepth, mono = true)

        if (cfg.highPassOn != lastHpOn) setHp(cfg.highPassOn)
        if (cfg.highPassOn) {
            for (i in 0 until frames) {
                left[i] = hpf2L.process(hpf1L.process(left[i]))
                right[i] = hpf2R.process(hpf1R.process(right[i]))
            }
        }

        gateOpen = true
        val slots = cfg.slots
        for (si in 0 until slots.size) {
            val slot = slots[si]
            val type = slot.type
            if (si < lastTypes.size && lastTypes[si] != type) {
                resetProcessor(type)
                lastTypes[si] = type
            }
            if (!slot.enabled) continue
            val p = slot.params
            when (type) {
                EffectType.GATE -> {
                    if (cfg.gateMasterOn) {
                        gate.process(
                            left, right, frames,
                            type.params[0].fromNorm(slot.value(0)),
                            type.params[1].fromNorm(slot.value(1)),
                            type.params[2].fromNorm(slot.value(2)),
                            type.params[3].fromNorm(slot.value(3)),
                        )
                        gateOpen = gate.isOpen
                    }
                }
                EffectType.COMP -> comp.process(
                    left, right, frames,
                    type.params[0].fromNorm(slot.value(0)),
                    type.params[1].fromNorm(slot.value(1)),
                    type.params[2].fromNorm(slot.value(2)),
                    type.params[3].fromNorm(slot.value(3)),
                )
                EffectType.WAH -> wah.process(
                    left, right, frames,
                    slot.value(0), slot.value(1),
                    type.params[2].fromNorm(slot.value(2)),
                    slot.value(3),
                )
                EffectType.DRIVE -> drive.process(
                    left, right, frames,
                    slot.value(0), slot.value(1), slot.value(2), slot.value(3)
                )
                EffectType.DIST -> dist.process(
                    left, right, frames,
                    slot.value(0), slot.value(1), slot.value(2), slot.value(3)
                )
                EffectType.FUZZ -> fuzz.process(
                    left, right, frames,
                    slot.value(0), slot.value(1), slot.value(2), slot.value(3)
                )
                EffectType.CHORUS -> chorus.process(
                    left, right, frames,
                    type.params[0].fromNorm(slot.value(0)),
                    slot.value(1), slot.value(2), slot.value(3),
                )
                EffectType.FLANGER -> flanger.process(
                    left, right, frames,
                    type.params[0].fromNorm(slot.value(0)),
                    slot.value(1), slot.value(2), slot.value(3),
                )
                EffectType.PHASER -> phaser.process(
                    left, right, frames,
                    type.params[0].fromNorm(slot.value(0)),
                    slot.value(1), slot.value(2), slot.value(3),
                )
                EffectType.TREMOLO -> tremolo.process(
                    left, right, frames, fs,
                    type.params[0].fromNorm(slot.value(0)),
                    slot.value(1), slot.value(2), slot.value(3),
                )
                EffectType.EQ -> eq.process(
                    left, right, frames,
                    type.params[0].fromNorm(slot.value(0)),
                    type.params[1].fromNorm(slot.value(1)),
                    type.params[2].fromNorm(slot.value(2)),
                    type.params[3].fromNorm(slot.value(3)),
                )
                EffectType.DELAY -> delay.process(
                    left, right, frames,
                    type.params[0].fromNorm(slot.value(0)),
                    slot.value(1), slot.value(2), slot.value(3),
                )
                EffectType.REVERB -> reverb.process(
                    left, right, frames,
                    slot.value(0), slot.value(1), slot.value(2), slot.value(3)
                )
                EffectType.CAB -> cab.process(
                    left, right, frames,
                    type.params[0].fromNorm(slot.value(0)),
                    type.params[1].fromNorm(slot.value(1)),
                    type.params[2].fromNorm(slot.value(2)),
                    type.params[3].fromNorm(slot.value(3)),
                )
            }
        }

        for (i in 0 until frames) {
            left[i] = noiseLpL.process(left[i])
            right[i] = noiseLpR.process(right[i])
        }

        val targetTrim = dbToGain(cfg.presetTrimDb)
        for (i in 0 until frames) {
            val g = trimS.next(targetTrim) * masterS.next(cfg.masterVolume) * 2f
            left[i] *= g
            right[i] *= g
        }

        if (cfg.limiterOn) limiter.process(left, right, frames)
        outputMeter.update(left, right, frames)

        val last = frames - 1
        if (!left[last].isFinite() || !right[last].isFinite()) {
            reset()
            Arrays.fill(left, 0f)
            Arrays.fill(right, 0f)
        }
    }

    private fun resetProcessor(type: EffectType) {
        when (type) {
            EffectType.GATE -> gate.reset()
            EffectType.COMP -> comp.reset()
            EffectType.WAH -> wah.reset()
            EffectType.DRIVE -> drive.reset()
            EffectType.DIST -> dist.reset()
            EffectType.FUZZ -> fuzz.reset()
            EffectType.CHORUS -> chorus.reset()
            EffectType.FLANGER -> flanger.reset()
            EffectType.PHASER -> phaser.reset()
            EffectType.TREMOLO -> tremolo.reset()
            EffectType.EQ -> eq.reset()
            EffectType.DELAY -> delay.reset()
            EffectType.REVERB -> reverb.reset()
            EffectType.CAB -> cab.reset()
        }
    }
}
