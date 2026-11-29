package com.altomedia.altomax.dsp

import kotlin.math.pow

/** Stereo delay with smoothed time, tone control in the feedback loop and 12 ms spread. */
class DelayEffect(private val fs: Float) {
    private val dlL = DelayLine((1.6f * fs).toInt())
    private val dlR = DelayLine((1.6f * fs).toInt())
    private val lpL = Biquad()
    private val lpR = Biquad()
    private val hpL = Biquad()
    private val hpR = Biquad()
    private val timeS = Smoothed(0.38f * fs, 0.00035f)
    private val mixS = Smoothed(0f)
    private val fbS = Smoothed(0f)
    private var lastTone = -1f
    private var timeInitialized = false

    init {
        hpL.highpass(fs, 110f, 0.707f)
        hpR.highpass(fs, 110f, 0.707f)
        lpL.lowpass(fs, 5000f, 0.707f)
        lpR.lowpass(fs, 5000f, 0.707f)
    }

    fun reset() {
        dlL.clear(); dlR.clear()
        lpL.reset(); lpR.reset(); hpL.reset(); hpR.reset()
        mixS.snap(0f); fbS.snap(0f)
        timeInitialized = false
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, timeMs: Float, feedback: Float, mix: Float, tone: Float) {
        val target = (timeMs / 1000f * fs).coerceIn(0.02f * fs, 1.3f * fs)
        if (kotlin.math.abs(tone - lastTone) > 0.0005f) {
            lastTone = tone
            val cut = 1100f * (9000f / 1100f).pow(tone.coerceIn(0f, 1f))
            lpL.lowpass(fs, cut, 0.707f)
            lpR.lowpass(fs, cut, 0.707f)
        }
        if (!timeInitialized) {
            timeS.snap(target)
            timeInitialized = true
        }
        val spread = 0.012f * fs
        for (i in 0 until n) {
            val d = timeS.next(target)
            val m = mixS.next(mix)
            val fb = fbS.next(feedback * 0.96f)
            val wetL = dlL.read(d)
            val wetR = dlR.read(d + spread)
            val fbL = hpL.process(lpL.process(wetL))
            val fbR = hpR.process(lpR.process(wetR))
            dlL.push(l[i] + fbL * fb)
            dlR.push(r[i] + fbR * fb)
            l[i] = l[i] * (1f - m * 0.35f) + wetL * m
            r[i] = r[i] * (1f - m * 0.35f) + wetR * m
        }
    }
}

/**
 * Freeverb style stereo reverb (8 damped combs + 4 all-passes per side).
 */
class ReverbEffect(private val fs: Float) {
    private val scale = fs / 44100f
    private val combTune = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val allTune = intArrayOf(556, 441, 341, 225)
    private val combL = Array(combTune.size) { Comb((combTune[it] * scale).toInt()) }
    private val combR = Array(combTune.size) { Comb(((combTune[it] + 23) * scale).toInt()) }
    private val allL = Array(allTune.size) { Allpass((allTune[it] * scale).toInt()) }
    private val allR = Array(allTune.size) { Allpass(((allTune[it] + 23) * scale).toInt()) }
    private val preL = DelayLine((0.12f * fs).toInt())
    private val preR = DelayLine((0.12f * fs).toInt())
    private val mixS = Smoothed(0f)
    private val widthS = Smoothed(0.8f)
    private val dcL = DcBlocker()
    private val dcR = DcBlocker()

    fun reset() {
        combL.forEach { it.clear() }; combR.forEach { it.clear() }
        allL.forEach { it.clear() }; allR.forEach { it.clear() }
        preL.clear(); preR.clear()
        mixS.snap(0f); widthS.snap(0.8f)
        dcL.reset(); dcR.reset()
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, size: Float, damp: Float, mix: Float, width: Float) {
        val feedback = 0.70f + size * 0.28f
        val damping = damp * 0.4f
        val pre = 0.018f * fs
        for (i in 0 until n) {
            val m = mixS.next(mix)
            val w = widthS.next(width)
            val input = (l[i] + r[i]) * 0.015f
            preL.push(input)
            preR.push(input)
            val inL = preL.read(pre)
            val inR = preR.read(pre)

            var wetL = 0f
            var wetR = 0f
            for (c in 0 until combL.size) {
                wetL += combL[c].process(inL, feedback, damping)
                wetR += combR[c].process(inR, feedback, damping)
            }
            for (a in 0 until allL.size) {
                wetL = allL[a].process(wetL, 0.5f)
                wetR = allR[a].process(wetR, 0.5f)
            }
            wetL = dcL.process(wetL) * 0.35f
            wetR = dcR.process(wetR) * 0.35f

            val wet1 = w * 0.5f + 0.5f
            val wet2 = (1f - w) * 0.5f
            l[i] = l[i] * (1f - m * 0.4f) + (wetL * wet1 + wetR * wet2) * m * 3.2f
            r[i] = r[i] * (1f - m * 0.4f) + (wetR * wet1 + wetL * wet2) * m * 3.2f
        }
    }
}

private class Comb(size: Int) {
    private val buf = FloatArray(size.coerceAtLeast(2))
    private var idx = 0
    private var store = 0f

    fun process(x: Float, feedback: Float, damp: Float): Float {
        val out = buf[idx]
        store = out * (1f - damp) + store * damp
        buf[idx] = x + store * feedback
        idx++
        if (idx >= buf.size) idx = 0
        return out
    }

    fun clear() {
        java.util.Arrays.fill(buf, 0f)
        idx = 0
        store = 0f
    }
}

private class Allpass(size: Int) {
    private val buf = FloatArray(size.coerceAtLeast(2))
    private var idx = 0

    fun process(x: Float, feedback: Float): Float {
        val buffered = buf[idx]
        val out = -x + buffered
        buf[idx] = x + buffered * feedback
        idx++
        if (idx >= buf.size) idx = 0
        return out
    }

    fun clear() {
        java.util.Arrays.fill(buf, 0f)
        idx = 0
    }
}
