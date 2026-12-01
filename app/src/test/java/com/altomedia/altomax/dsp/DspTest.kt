package com.altomedia.altomax.dsp

import com.altomedia.altomax.model.ChainConfig
import com.altomedia.altomax.model.EffectType
import com.altomedia.altomax.model.FactoryPresets
import com.altomedia.altomax.model.SlotConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class DspTest {

    private val fs = 48000f

    private fun sine(freq: Float, amp: Float, seconds: Float): FloatArray {
        val n = (seconds * fs).toInt()
        return FloatArray(n) { (amp * sin(2.0 * PI * freq * it / fs)).toFloat() }
    }

    private fun rms(a: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        var c = 0
        for (i in from until to.coerceAtMost(a.size)) {
            s += a[i].toDouble() * a[i]
            c++
        }
        return if (c == 0) 0.0 else kotlin.math.sqrt(s / c)
    }

    private fun maxAbs(a: FloatArray): Float {
        var m = 0f
        for (v in a) if (abs(v) > m) m = abs(v)
        return m
    }

    @Test
    fun notchRejectsMainsHumAndPassesGuitar() {
        val bq = Biquad()
        bq.notch(fs, 50f, 18f)
        val hum = sine(50f, 0.5f, 2f)
        val guitar = sine(220f, 0.5f, 2f)
        for (v in hum) bq.process(v)
        val humOut = FloatArray(hum.size) { bq.process(hum[it]) }
        bq.reset()
        val guitarOut = FloatArray(guitar.size) { bq.process(guitar[it]) }

        val humRms = rms(humOut, (0.8 * fs).toInt(), (1.9 * fs).toInt())
        val guitarRms = rms(guitarOut, (0.8 * fs).toInt(), (1.9 * fs).toInt())
        val inRms = 0.5 / kotlin.math.sqrt(2.0)
        assertTrue(
            "hum must be rejected >35 dB, got ${20 * kotlin.math.log10(humRms / inRms)} dB",
            humRms < inRms * 0.018
        )
        assertTrue("guitar must pass", guitarRms > inRms * 0.9)
    }

    @Test
    fun humFilterKills50And100Hz() {
        val hum = HumFilter(fs)
        val n = (2f * fs).toInt()
        val left = sine(50f, 0.2f, 2f)
        val right = left.copyOf()
        val bufL = left.copyOf()
        val bufR = right.copyOf()
        hum.process(bufL, bufR, n, ChainConfig.HUM_50, 1f)
        val r = rms(bufL, (1f * fs).toInt(), n)
        assertTrue("50 Hz must be >40 dB down, rms=$r", r < 0.002)
    }

    @Test
    fun highPassRemovesRumble() {
        val bq = Biquad()
        bq.highpass(fs, 70f, 0.707f)
        val rumble = sine(20f, 0.5f, 2f)
        val out = FloatArray(rumble.size) { bq.process(rumble[it]) }
        val r = rms(out, (1f * fs).toInt(), (1.9f * fs).toInt())
        assertTrue("20 Hz must be attenuated, rms=$r", r < 0.5 / kotlin.math.sqrt(2.0) * 0.25)
    }

    @Test
    fun noiseGateClosesOnSilenceAndOpensOnSignal() {
        val gate = NoiseGate(fs)
        val n = (2f * fs).toInt()
        val rnd = Random(1)
        val l = FloatArray(n) {
            if (it < fs) ((rnd.nextFloat() - 0.5f) * 0.0002f)
            else (0.1f * sin(2.0 * PI * 220 * it / fs)).toFloat()
        }
        val r = l.copyOf()
        gate.process(l, r, n, -55f, 180f, 40f, -60f)
        val quiet = rms(l, (0.7f * fs).toInt(), (0.98f * fs).toInt())
        val loud = rms(l, (1.7f * fs).toInt(), (1.98f * fs).toInt())
        assertTrue("noise must be gated away, quiet=$quiet", quiet < 1e-4)
        assertTrue("guitar must pass, loud=$loud", loud > 0.02)
    }

    @Test
    fun compressorReducesDynamics() {
        val comp = Compressor(fs)
        val n = (2f * fs).toInt()
        val l = sine(220f, 0.4f, 2f)
        val r = l.copyOf()
        comp.process(l, r, n, -24f, 6f, 5f, 0f)
        val out = rms(l, (1f * fs).toInt(), (1.9f * fs).toInt())
        val input = 0.4 / kotlin.math.sqrt(2.0)
        assertTrue("compressor must reduce level, in=$input out=$out", out < input * 0.85)
    }

    @Test
    fun limiterNeverExceedsCeiling() {
        val limiter = Limiter(fs)
        val n = (2f * fs).toInt()
        val l = sine(110f, 3f, 2f)
        val r = sine(113f, 3f, 2f)
        limiter.process(l, r, n)
        assertTrue("limiter ceiling, max=${maxAbs(l)}", maxAbs(l) <= 0.99f)
        assertTrue("limiter ceiling R", maxAbs(r) <= 0.99f)
    }

    @Test
    fun driveProducesHarmonicsWithoutDc() {
        val drive = DriveEffect(fs, EffectType.DRIVE)
        val n = (2f * fs).toInt()
        val l = sine(220f, 0.05f, 2f)
        val r = l.copyOf()
        drive.process(l, r, n, 0.8f, 0.6f, 0.5f, 0.25f)
        var mean = 0.0
        var peak = 0f
        for (i in (1f * fs).toInt() until n) {
            mean += l[i]
            if (abs(l[i]) > peak) peak = abs(l[i])
        }
        mean /= (n - fs)
        assertTrue("output must be alive, peak=$peak", peak > 0.05f)
        assertTrue("no DC offset, mean=$mean", abs(mean) < 0.01)
        assertTrue("finite", l.all { it.isFinite() })
    }

    @Test
    fun fuzzAndDistortionStayStable() {
        for (type in listOf(EffectType.DIST, EffectType.FUZZ)) {
            val fx = DriveEffect(fs, type)
            val n = (2f * fs).toInt()
            val l = sine(110f, 0.08f, 2f)
            val r = l.copyOf()
            fx.process(l, r, n, 1f, 0.7f, 0.6f, 0.5f)
            assertTrue("$type finite", l.all { it.isFinite() })
            assertTrue("$type bounded, max=${maxAbs(l)}", maxAbs(l) <= 1.05f)
            assertTrue("$type audible", maxAbs(l) > 0.02f)
        }
    }

    @Test
    fun delayRepeatsAtSelectedTime() {
        val delay = DelayEffect(fs)
        val n = (1.5f * fs).toInt()
        val l = FloatArray(n)
        val r = FloatArray(n)
        l[0] = 0.5f
        r[0] = 0.5f
        delay.process(l, r, n, 300f, 0.4f, 0.6f, 0.6f)
        val around300 = maxAbs(l.copyOfRange((0.28f * fs).toInt(), (0.33f * fs).toInt()))
        val before = maxAbs(l.copyOfRange((0.1f * fs).toInt(), (0.2f * fs).toInt()))
        assertTrue("echo at 300 ms, peak=$around300", around300 > 0.05f)
        assertTrue("no echo before time, peak=$before", before < around300 * 0.2f)
    }

    @Test
    fun reverbProducesDecayingTail() {
        val reverb = ReverbEffect(fs)
        val n = (3f * fs).toInt()
        val l = FloatArray(n)
        val r = FloatArray(n)
        l[0] = 0.8f
        r[0] = 0.8f
        reverb.process(l, r, n, 0.85f, 0.4f, 1f, 0.9f)
        val early = rms(l, (0.05f * fs).toInt(), (0.2f * fs).toInt())
        val late = rms(l, (1.5f * fs).toInt(), (2f * fs).toInt())
        assertTrue("reverb tail present, early=$early", early > 1e-5)
        assertTrue("reverb tail decays, late=$late", late < early)
        assertTrue("reverb stable, max=${maxAbs(l)}", maxAbs(l) < 1.5f)
    }

    @Test
    fun eqAndCabinetStayNeutralAtDefaults() {
        val eq = EqEffect(fs)
        val cab = CabEffect(fs)
        val n = (1f * fs).toInt()
        val l = sine(440f, 0.2f, 1f)
        val r = l.copyOf()
        eq.process(l, r, n, 0f, 0f, 0f, 0f)
        cab.process(l, r, n, 85f, 5200f, 0f, 0f)
        val out = rms(l, (0.3f * fs).toInt(), (0.9f * fs).toInt())
        val input = 0.2 / kotlin.math.sqrt(2.0)
        assertTrue("cab+eq should not destroy level, in=$input out=$out", out > input * 0.35 && out < input * 1.4)
    }

    @Test
    fun everyFactoryPresetRunsClean() {
        val riff = guitarRiff(fs, 2f)
        for (preset in FactoryPresets.all) {
            val chain = EffectChain(fs)
            val cfg = ChainConfig(
                preset.slots.map { SlotConfig(it.type, it.enabled, it.params.copyOf()) },
                0.7f, 6f, ChainConfig.HUM_50, 1f, true, true, true, preset.trimDb
            )
            val l = riff.copyOf()
            val r = riff.copyOf()
            var pos = 0
            while (pos < l.size) {
                val n = minOf(128, l.size - pos)
                val bl = l.copyOfRange(pos, pos + n)
                val br = r.copyOfRange(pos, pos + n)
                chain.process(bl, br, n, cfg)
                System.arraycopy(bl, 0, l, pos, n)
                System.arraycopy(br, 0, r, pos, n)
                pos += n
            }
            assertTrue("${preset.name} finite", l.all { it.isFinite() })
            assertTrue("${preset.name} bounded, max=${maxAbs(l)}", maxAbs(l) <= 0.99f)
            val level = rms(l, (0.2f * fs).toInt(), l.size)
            assertTrue("${preset.name} audible, rms=$level", level > 0.002)
        }
    }

    @Test
    fun everyEffectTypeSoloIsAudible() {
        val riff = guitarRiff(fs, 1.2f)
        for (type in EffectType.entries) {
            val cfg = ChainConfig(
                slots = listOf(SlotConfig(type, true, type.defaultParams)),
                masterVolume = 1f,
                inputGainDb = 0f,
                humMode = 0,
                humDepth = 0f,
                highPassOn = false,
                limiterOn = true,
                gateMasterOn = true,
            )
            val chain = EffectChain(fs)
            val l = riff.copyOf()
            val r = riff.copyOf()
            var pos = 0
            while (pos < l.size) {
                val n = minOf(128, l.size - pos)
                val bl = l.copyOfRange(pos, pos + n)
                val br = r.copyOfRange(pos, pos + n)
                chain.process(bl, br, n, cfg)
                System.arraycopy(bl, 0, l, pos, n)
                System.arraycopy(br, 0, r, pos, n)
                pos += n
            }
            val peak = maxAbs(l)
            val level = rms(l, (0.2f * fs).toInt(), l.size)
            assertTrue("$type finite", l.all { it.isFinite() })
            assertTrue("$type bounded, peak=$peak", peak <= 1.05f)
            assertTrue("$type audible, rms=$level", level > 0.0005)
        }
    }

    @Test
    fun allEffectTypesCanRunTogether() {
        val slots = listOf(
            SlotConfig(EffectType.GATE, true, EffectType.GATE.defaultParams),
            SlotConfig(EffectType.COMP, true, EffectType.COMP.defaultParams),
            SlotConfig(EffectType.WAH, true, EffectType.WAH.defaultParams),
            SlotConfig(EffectType.DIST, true, EffectType.DIST.defaultParams),
            SlotConfig(EffectType.PHASER, true, EffectType.PHASER.defaultParams),
            SlotConfig(EffectType.EQ, true, EffectType.EQ.defaultParams),
            SlotConfig(EffectType.DELAY, true, EffectType.DELAY.defaultParams),
            SlotConfig(EffectType.REVERB, true, EffectType.REVERB.defaultParams),
            SlotConfig(EffectType.CAB, true, EffectType.CAB.defaultParams),
        )
        val cfg = ChainConfig(slots, 0.8f, 6f, ChainConfig.HUM_AUTO, 1f, true, true, true)
        val chain = EffectChain(fs)
        val n = 128
        val total = (3f * fs).toInt()
        var peak = 0f
        var bad = 0
        var pos = 0
        while (pos < total) {
            val l = guitarRiff(fs, 0.02f)
            val r = l.copyOf()
            chain.process(l, r, n, cfg)
            if (!l.all { it.isFinite() }) bad++
            val m = maxAbs(l)
            if (m > peak) peak = m
            pos += n
        }
        assertEquals("no NaN blocks", 0, bad)
        assertTrue("chain bounded, peak=$peak", peak <= 0.99f)
    }

    private fun render(cfg: ChainConfig, input: FloatArray): FloatArray {
        val chain = EffectChain(fs)
        val out = input.copyOf()
        val right = input.copyOf()
        var pos = 0
        while (pos < out.size) {
            val n = minOf(128, out.size - pos)
            val bl = out.copyOfRange(pos, pos + n)
            val br = right.copyOfRange(pos, pos + n)
            chain.process(bl, br, n, cfg)
            System.arraycopy(bl, 0, out, pos, n)
            System.arraycopy(br, 0, right, pos, n)
            pos += n
        }
        return out
    }

    @Test
    fun factoryPresetLoudnessIsConsistent() {
        val riff = guitarRiff(fs, 4f)
        val levels = LinkedHashMap<String, Double>()
        for (preset in FactoryPresets.all) {
            val cfg = ChainConfig(
                preset.slots.map { SlotConfig(it.type, it.enabled, it.params.copyOf()) },
                0.7f, 6f, ChainConfig.HUM_50, 1f, true, true, true, preset.trimDb
            )
            val out = render(cfg, riff)
            levels[preset.name] = rms(out, (0.4f * fs).toInt(), out.size)
        }
        val min = levels.values.min()
        val max = levels.values.max()
        assertTrue("preset loudness spread too wide: $levels", max / min < 1.6)
    }

    @Test
    fun humFilterRejectsFirstHarmonics() {
        val n = (2f * fs).toInt()
        val hum = FloatArray(n) {
            (0.05f * sin(2.0 * PI * 50.0 * it / fs) +
                0.05f * sin(2.0 * PI * 100.0 * it / fs) +
                0.05f * sin(2.0 * PI * 150.0 * it / fs) +
                0.05f * sin(2.0 * PI * 250.0 * it / fs)).toFloat()
        }
        val right = hum.copyOf()
        HumFilter(fs).process(hum, right, n, ChainConfig.HUM_50, 1f)
        val level = rms(hum, (0.5f * fs).toInt(), n)
        assertTrue("hum harmonics must be >30 dB down, rms=$level", level < 0.002)
    }

    @Test
    fun humFilterAndGateSilenceMainsHum() {
        val n = (2f * fs).toInt()
        val rnd = Random(5)
        val hum = FloatArray(n) {
            (0.03f * sin(2.0 * PI * 50.0 * it / fs) +
                0.012f * sin(2.0 * PI * 100.0 * it / fs) +
                0.006f * sin(2.0 * PI * 150.0 * it / fs) +
                (rnd.nextFloat() - 0.5f) * 0.002f).toFloat()
        }
        val right = hum.copyOf()
        HumFilter(fs).process(hum, right, n, ChainConfig.HUM_50, 1f)
        val gate = NoiseGate(fs)
        gate.process(hum, right, n, -56f, 900f, 240f, -60f)
        val level = rms(hum, (1.5f * fs).toInt(), n)
        assertTrue("gate must silence hum, rms=$level", level < 5e-4)
        assertTrue("gate must be closed", !gate.isOpen)
    }

    @Test
    fun compressorDoesNotLiftNoiseFloor() {
        val comp = Compressor(fs)
        val n = (2f * fs).toInt()
        val l = sine(220f, 0.002f, 2f)
        val r = l.copyOf()
        comp.process(l, r, n, -28f, 4f, 10f, 0f)
        val out = rms(l, (1f * fs).toInt(), n)
        val input = 0.002 / kotlin.math.sqrt(2.0)
        assertTrue("compressor must not lift noise, in=$input out=$out", out <= input * 1.05)
    }

    @Test
    fun tailAfterNoteIsSilent() {
        val n = (2.5f * fs).toInt()
        val noteSamples = (0.5f * fs).toInt()
        val l = FloatArray(n) {
            val t = it / fs
            val note = if (it < noteSamples) (0.2f * sin(2.0 * PI * 196.0 * t)).toFloat() else 0f
            val hum = 0.01f * sin(2.0 * PI * 50.0 * t) + 0.004f * sin(2.0 * PI * 100.0 * t) +
                0.002f * sin(2.0 * PI * 150.0 * t)
            (note + hum).toFloat()
        }
        val r = l.copyOf()
        HumFilter(fs).process(l, r, n, ChainConfig.HUM_50, 1f)
        val gate = NoiseGate(fs)
        gate.process(l, r, n, -56f, 350f, 120f, -60f)
        Compressor(fs).process(l, r, n, -28f, 4f, 10f, 3f)
        val out = rms(l, (2f * fs).toInt(), n)
        assertTrue("tail must be silent, open=${gate.isOpen} rms=$out", out < 5e-4)
    }

    @Test
    fun noiseGateClosesOnSteadyHiss() {
        val n = (3f * fs).toInt()
        val l = sine(300f, 0.003f, 3f)
        val r = l.copyOf()
        val gate = NoiseGate(fs)
        gate.process(l, r, n, -56f, 700f, 180f, -60f)
        val out = rms(l, (2.5f * fs).toInt(), n)
        assertTrue("gate must close on steady hiss, open=${gate.isOpen} rms=$out", !gate.isOpen)
        assertTrue("hiss must be attenuated, rms=$out", out < 5e-4)
    }

    @Test
    fun noiseGateKeepsLowLevelSustain() {
        val n = (2f * fs).toInt()
        val l = sine(220f, 0.004f, 2f)
        val r = l.copyOf()
        val gate = NoiseGate(fs)
        gate.process(l, r, n, -56f, 900f, 240f, -60f)
        val out = rms(l, (1f * fs).toInt(), n)
        assertTrue("gate must open on a quiet sustaining note, rms=$out", gate.isOpen)
        assertTrue("gate must not cut the low-level tail, rms=$out", out > 0.0025)
    }

    companion object {
        /** Plucked-string style test signal with hum and a little noise. */
        fun guitarRiff(fs: Float, seconds: Float): FloatArray {
            val n = (seconds * fs).toInt()
            val out = FloatArray(n)
            val rnd = Random(7)
            val notes = floatArrayOf(82.41f, 110f, 146.83f, 196f, 246.94f, 329.63f, 196f, 146.83f)
            val step = (seconds * fs / notes.size).toInt()
            notes.forEachIndexed { idx, f ->
                val start = idx * step
                val len = (step * 1.6f).toInt().coerceAtMost(n - start)
                if (len <= 0) return@forEachIndexed
                val d = (fs / f).toInt()
                val buf = FloatArray(d) { rnd.nextFloat() * 2f - 1f }
                var wi = 0
                for (i in 0 until len) {
                    val cur = buf[wi]
                    val nxt = buf[(wi + 1) % d]
                    buf[wi] = (cur + nxt) * 0.5f * 0.995f
                    val env = kotlin.math.exp(-3.0 * i / len).toFloat()
                    out[start + i] += cur * env * 0.22f
                    wi = (wi + 1) % d
                }
            }
            for (i in 0 until n) {
                out[i] += (0.004f * sin(2.0 * PI * 50.0 * i / fs)).toFloat()
                out[i] += (rnd.nextFloat() - 0.5f) * 0.0008f
            }
            var peak = 0f
            for (v in out) if (abs(v) > peak) peak = abs(v)
            if (peak > 0.3f) {
                val g = 0.3f / peak
                for (i in out.indices) out[i] *= g
            }
            return out
        }
    }
}
