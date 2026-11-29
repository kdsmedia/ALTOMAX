package com.altomedia.altomax.dsp

import com.altomedia.altomax.model.EffectType
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class ChorusEffect(private val fs: Float) {
    private val dlL = DelayLine((0.08f * fs).toInt() + 4)
    private val dlR = DelayLine((0.08f * fs).toInt() + 4)
    private val lfo = Lfo()
    private val mixS = Smoothed(0f)
    private val depthS = Smoothed(0f)

    fun reset() {
        dlL.clear(); dlR.clear(); lfo.phase = 0f
        mixS.snap(0f); depthS.snap(0f)
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, rate: Float, depth: Float, mix: Float, width: Float) {
        lfo.setRate(fs, rate)
        val base = 0.012f * fs
        val maxDepth = 0.008f * fs
        val offset = width * 0.5f
        for (i in 0 until n) {
            lfo.advance()
            val d = depthS.next(depth)
            val m = mixS.next(mix)
            val modL = lfo.sine()
            val modR = lfo.sine(offset)
            dlL.push(l[i])
            dlR.push(r[i])
            val wetL = dlL.read(base + maxDepth * d * (0.5f + 0.5f * modL))
            val wetR = dlR.read(base + maxDepth * d * (0.5f + 0.5f * modR))
            l[i] = l[i] * (1f - m) + wetL * m * 1.1f
            r[i] = r[i] * (1f - m) + wetR * m * 1.1f
        }
    }
}

class FlangerEffect(private val fs: Float) {
    private val dlL = DelayLine((0.02f * fs).toInt() + 4)
    private val dlR = DelayLine((0.02f * fs).toInt() + 4)
    private val lfo = Lfo()
    private val mixS = Smoothed(0f)
    private val depthS = Smoothed(0f)
    private val fbS = Smoothed(0f)

    fun reset() {
        dlL.clear(); dlR.clear(); lfo.phase = 0f
        mixS.snap(0f); depthS.snap(0f); fbS.snap(0f)
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, rate: Float, depth: Float, feedback: Float, mix: Float) {
        lfo.setRate(fs, rate)
        val base = 0.0012f * fs
        val sweep = 0.004f * fs
        for (i in 0 until n) {
            lfo.advance()
            val d = depthS.next(depth)
            val m = mixS.next(mix)
            val fb = fbS.next(feedback * 0.92f)
            val modL = lfo.sine()
            val modR = lfo.sine(0.25f)
            val dL = dlL.read(base + sweep * d * (0.5f + 0.5f * modL))
            val dR = dlR.read(base + sweep * d * (0.5f + 0.5f * modR))
            dlL.push(l[i] + dL * fb)
            dlR.push(r[i] + dR * fb)
            l[i] = l[i] * (1f - m) + dL * m
            r[i] = r[i] * (1f - m) + dR * m
        }
    }
}

class PhaserEffect(private val fs: Float) {
    private val stagesL = Array(6) { AllPass1() }
    private val stagesR = Array(6) { AllPass1() }
    private val lfo = Lfo()
    private val mixS = Smoothed(0f)
    private val depthS = Smoothed(0f)
    private val fbS = Smoothed(0f)
    private var fbL = 0f
    private var fbR = 0f

    fun reset() {
        stagesL.forEach { it.reset() }
        stagesR.forEach { it.reset() }
        lfo.phase = 0f
        mixS.snap(0f); depthS.snap(0f); fbS.snap(0f)
        fbL = 0f; fbR = 0f
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, rate: Float, depth: Float, feedback: Float, mix: Float) {
        lfo.setRate(fs, rate)
        for (i in 0 until n) {
            lfo.advance()
            val d = depthS.next(depth)
            val m = mixS.next(mix)
            val fb = fbS.next(feedback * 0.85f)

            val tL = (0.5f + 0.5f * lfo.sine()) * d + (1f - d) * 0.5f
            val tR = (0.5f + 0.5f * lfo.sine(0.25f)) * d + (1f - d) * 0.5f
            val fL = 250f * 8f.pow(tL)
            val fR = 250f * 8f.pow(tR)

            var yl = l[i] + fbL * fb
            var yr = r[i] + fbR * fb
            for (s in 0 until 6) {
                stagesL[s].set(fs, fL * (1f + 0.13f * s))
                stagesR[s].set(fs, fR * (1f + 0.13f * s))
                yl = stagesL[s].process(yl)
                yr = stagesR[s].process(yr)
            }
            fbL = yl
            fbR = yr
            l[i] = l[i] * (1f - m) + yl * m
            r[i] = r[i] * (1f - m) + yr * m
        }
    }
}

class TremoloEffect {
    private val lfo = Lfo()
    private val depthS = Smoothed(0f)
    private val mixS = Smoothed(0f)

    fun reset() {
        lfo.phase = 0f
        depthS.snap(0f); mixS.snap(0f)
    }

    fun process(
        l: FloatArray,
        r: FloatArray,
        n: Int,
        fs: Float,
        rate: Float,
        depth: Float,
        shape: Float,
        mix: Float,
    ) {
        lfo.setRate(fs, rate)
        for (i in 0 until n) {
            lfo.advance()
            val d = depthS.next(depth)
            val m = mixS.next(mix)
            val modL = lfo.shaped(shape)
            val modR = lfo.shaped(shape, 0.5f)
            val gainL = 1f - d * 0.5f * (1f - modL)
            val gainR = 1f - d * 0.5f * (1f - modR)
            l[i] = l[i] * (1f - m + m * gainL)
            r[i] = r[i] * (1f - m + m * gainR)
        }
    }
}

class AutoWahEffect(private val fs: Float) {
    private val svfL = Svf()
    private val svfR = Svf()
    private var env = 0f
    private val mixS = Smoothed(0f)

    fun reset() {
        svfL.reset(); svfR.reset()
        env = 0f
        mixS.snap(0f)
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, sens: Float, range: Float, q: Float, mix: Float) {
        val envAttack = 0.006f
        val envRelease = 0.0004f
        val minF = 260f
        val maxF = 2400f
        for (i in 0 until n) {
            val m = mixS.next(mix)
            val x = (l[i] + r[i]) * 0.5f
            env += (if (x > env) envAttack else envRelease) * (x - env)
            val level = (env * sens * 22f).coerceIn(0f, 1f)
            val t = level * range
            val f = minF * (maxF / minF).pow(t)
            svfL.set(fs, f, q)
            svfR.set(fs, f * 1.01f, q)
            val wetL = svfL.band(l[i]) * 1.8f
            val wetR = svfR.band(r[i]) * 1.8f
            l[i] = l[i] * (1f - m) + wetL * m
            r[i] = r[i] * (1f - m) + wetR * m
        }
    }
}

/** Factory for the modulation slot. */
fun createModEffect(type: EffectType, fs: Float): ModProcessor = when (type) {
    EffectType.CHORUS -> ChorusMod(ChorusEffect(fs))
    EffectType.FLANGER -> FlangerMod(FlangerEffect(fs))
    EffectType.PHASER -> PhaserMod(PhaserEffect(fs))
    else -> TremoloMod(TremoloEffect(), fs)
}

interface ModProcessor {
    fun process(l: FloatArray, r: FloatArray, n: Int, p: FloatArray)
    fun reset()
}

class ChorusMod(private val e: ChorusEffect) : ModProcessor {
    override fun process(l: FloatArray, r: FloatArray, n: Int, p: FloatArray) =
        e.process(l, r, n, p[0], p[1], p[2], p[3])
    override fun reset() = e.reset()
}

class FlangerMod(private val e: FlangerEffect) : ModProcessor {
    override fun process(l: FloatArray, r: FloatArray, n: Int, p: FloatArray) =
        e.process(l, r, n, p[0], p[1], p[2], p[3])
    override fun reset() = e.reset()
}

class PhaserMod(private val e: PhaserEffect) : ModProcessor {
    override fun process(l: FloatArray, r: FloatArray, n: Int, p: FloatArray) =
        e.process(l, r, n, p[0], p[1], p[2], p[3])
    override fun reset() = e.reset()
}

class TremoloMod(private val e: TremoloEffect, private val fs: Float) : ModProcessor {
    override fun process(l: FloatArray, r: FloatArray, n: Int, p: FloatArray) =
        e.process(l, r, n, fs, p[0], p[1], p[2], p[3])
    override fun reset() = e.reset()
}
