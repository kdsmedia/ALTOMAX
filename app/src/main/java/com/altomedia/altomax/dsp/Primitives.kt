package com.altomedia.altomax.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Direct Form II transposed biquad with RBJ cookbook coefficients. */
class Biquad {
    var b0 = 1f; private set
    var b1 = 0f; private set
    var b2 = 0f; private set
    var a1 = 0f; private set
    var a2 = 0f; private set

    private var z1 = 0f
    private var z2 = 0f

    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    private fun set(b0: Float, b1: Float, b2: Float, a0: Float, a1: Float, a2: Float) {
        val inv = 1f / a0
        this.b0 = b0 * inv
        this.b1 = b1 * inv
        this.b2 = b2 * inv
        this.a1 = a1 * inv
        this.a2 = a2 * inv
    }

    private fun clampF(fs: Float, f: Float): Float = f.coerceIn(8f, fs * 0.46f)

    fun lowpass(fs: Float, freq: Float, q: Float) {
        val f = clampF(fs, freq)
        val w = 2.0 * PI * f / fs
        val cw = cos(w)
        val alpha = sin(w) / (2.0 * q.coerceAtLeast(0.05f))
        val a0 = 1.0 + alpha
        set(
            ((1.0 - cw) / 2.0).toFloat(), (1.0 - cw).toFloat(), ((1.0 - cw) / 2.0).toFloat(),
            a0.toFloat(), (-2.0 * cw).toFloat(), (1.0 - alpha).toFloat()
        )
    }

    fun highpass(fs: Float, freq: Float, q: Float) {
        val f = clampF(fs, freq)
        val w = 2.0 * PI * f / fs
        val cw = cos(w)
        val alpha = sin(w) / (2.0 * q.coerceAtLeast(0.05f))
        val a0 = 1.0 + alpha
        set(
            ((1.0 + cw) / 2.0).toFloat(), (-(1.0 + cw)).toFloat(), ((1.0 + cw) / 2.0).toFloat(),
            a0.toFloat(), (-2.0 * cw).toFloat(), (1.0 - alpha).toFloat()
        )
    }

    fun bandpass(fs: Float, freq: Float, q: Float) {
        val f = clampF(fs, freq)
        val w = 2.0 * PI * f / fs
        val cw = cos(w)
        val alpha = sin(w) / (2.0 * q.coerceAtLeast(0.05f))
        val a0 = 1.0 + alpha
        set(
            alpha.toFloat(), 0f, (-alpha).toFloat(),
            a0.toFloat(), (-2.0 * cw).toFloat(), (1.0 - alpha).toFloat()
        )
    }

    fun notch(fs: Float, freq: Float, q: Float) {
        val f = clampF(fs, freq)
        val w = 2.0 * PI * f / fs
        val cw = cos(w)
        val alpha = sin(w) / (2.0 * q.coerceAtLeast(0.05f))
        val a0 = 1.0 + alpha
        set(1f, (-2.0 * cw).toFloat(), 1f, a0.toFloat(), (-2.0 * cw).toFloat(), (1.0 - alpha).toFloat())
    }

    fun peaking(fs: Float, freq: Float, q: Float, gainDb: Float) {
        val f = clampF(fs, freq)
        val w = 2.0 * PI * f / fs
        val cw = cos(w)
        val alpha = sin(w) / (2.0 * q.coerceAtLeast(0.05f))
        val a = Math.pow(10.0, gainDb / 40.0)
        val a0 = 1.0 + alpha / a
        set(
            (1.0 + alpha * a).toFloat(), (-2.0 * cw).toFloat(), (1.0 - alpha * a).toFloat(),
            a0.toFloat(), (-2.0 * cw).toFloat(), (1.0 - alpha / a).toFloat()
        )
    }

    fun lowShelf(fs: Float, freq: Float, gainDb: Float, slope: Float = 1f) {
        val f = clampF(fs, freq)
        val w = 2.0 * PI * f / fs
        val cw = cos(w)
        val sw = sin(w)
        val a = Math.pow(10.0, gainDb / 40.0)
        val alpha = sw / 2.0 * sqrt((a + 1 / a) * (1 / slope - 1) + 2)
        val sqrtA = sqrt(a)
        val a0 = (a + 1) + (a - 1) * cw + 2 * sqrtA * alpha
        set(
            (a * ((a + 1) - (a - 1) * cw + 2 * sqrtA * alpha)).toFloat(),
            (2 * a * ((a - 1) - (a + 1) * cw)).toFloat(),
            (a * ((a + 1) - (a - 1) * cw - 2 * sqrtA * alpha)).toFloat(),
            a0.toFloat(),
            (-2 * ((a - 1) + (a + 1) * cw)).toFloat(),
            ((a + 1) + (a - 1) * cw - 2 * sqrtA * alpha).toFloat()
        )
    }

    fun highShelf(fs: Float, freq: Float, gainDb: Float, slope: Float = 1f) {
        val f = clampF(fs, freq)
        val w = 2.0 * PI * f / fs
        val cw = cos(w)
        val sw = sin(w)
        val a = Math.pow(10.0, gainDb / 40.0)
        val alpha = sw / 2.0 * sqrt((a + 1 / a) * (1 / slope - 1) + 2)
        val sqrtA = sqrt(a)
        val a0 = (a + 1) - (a - 1) * cw + 2 * sqrtA * alpha
        set(
            (a * ((a + 1) + (a - 1) * cw + 2 * sqrtA * alpha)).toFloat(),
            (-2 * a * ((a - 1) + (a + 1) * cw)).toFloat(),
            (a * ((a + 1) + (a - 1) * cw - 2 * sqrtA * alpha)).toFloat(),
            a0.toFloat(),
            (2 * ((a - 1) - (a + 1) * cw)).toFloat(),
            ((a + 1) - (a - 1) * cw - 2 * sqrtA * alpha).toFloat()
        )
    }

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }
}

/** First order all-pass used by the phaser. */
class AllPass1 {
    private var a = 0f
    private var x1 = 0f
    private var y1 = 0f

    fun set(fs: Float, freq: Float) {
        val t = tan((PI * freq.coerceIn(20f, fs * 0.45f) / fs).toFloat())
        a = ((t - 1f) / (t + 1f)).coerceIn(-0.999f, 0.999f)
    }

    fun reset() {
        x1 = 0f; y1 = 0f
    }

    fun process(x: Float): Float {
        val y = -a * x + x1 + a * y1
        x1 = x
        y1 = y
        return y
    }
}

/** Topology preserving state variable filter (stable under modulation). */
class Svf {
    private var ic1 = 0f
    private var ic2 = 0f
    private var k = 1f
    private var a1 = 0f
    private var a2 = 0f
    private var a3 = 0f

    fun set(fs: Float, freq: Float, q: Float) {
        val g = tan((PI * freq.coerceIn(20f, fs * 0.45f) / fs).toFloat())
        k = 1f / q.coerceAtLeast(0.05f)
        a1 = 1f / (1f + g * (g + k))
        a2 = g * a1
        a3 = g * a2
    }

    fun reset() {
        ic1 = 0f; ic2 = 0f
    }

    fun band(x: Float): Float {
        val v3 = x - ic2
        val v1 = a1 * ic1 + a2 * v3
        val v2 = ic2 + a2 * ic1 + a3 * v3
        ic1 = 2f * v1 - ic1
        ic2 = 2f * v2 - ic2
        return v1
    }

    fun low(x: Float): Float {
        val v3 = x - ic2
        val v1 = a1 * ic1 + a2 * v3
        val v2 = ic2 + a2 * ic1 + a3 * v3
        ic1 = 2f * v1 - ic1
        ic2 = 2f * v2 - ic2
        return v2
    }

    fun high(x: Float): Float {
        val v3 = x - ic2
        val v1 = a1 * ic1 + a2 * v3
        val v2 = ic2 + a2 * ic1 + a3 * v3
        ic1 = 2f * v1 - ic1
        ic2 = 2f * v2 - ic2
        return x - k * v1 - v2
    }
}

class OnePole {
    private var a = 0f
    private var z = 0f

    fun lowpass(fs: Float, freq: Float) {
        a = 1f - kotlin.math.exp(-2f * PI.toFloat() * freq.coerceIn(1f, fs * 0.45f) / fs)
    }

    fun reset() {
        z = 0f
    }

    fun process(x: Float): Float {
        z += a * (x - z)
        return z
    }
}

class DcBlocker {
    private var x1 = 0f
    private var y1 = 0f

    fun reset() {
        x1 = 0f; y1 = 0f
    }

    fun process(x: Float): Float {
        val y = x - x1 + 0.995f * y1
        x1 = x
        y1 = y
        return y
    }
}

class Lfo {
    var phase = 0f
    private var inc = 0f

    fun setRate(fs: Float, hz: Float) {
        inc = (hz.coerceIn(0.01f, 20f) / fs)
    }

    fun advance() {
        phase += inc
        if (phase >= 1f) phase -= 1f
    }

    fun sine(offset: Float = 0f): Float {
        val p = phase + offset
        return sin(2.0 * PI * (p - kotlin.math.floor(p))).toFloat()
    }

    /** Sine morphing to a soft square as shape goes 0..1. */
    fun shaped(shape: Float, offset: Float = 0f): Float {
        val s = sine(offset)
        val k = 1f + shape * 8f
        val v = kotlin.math.tanh(s * k) / kotlin.math.tanh(k)
        return v
    }
}

/** Fractional delay line with linear interpolation. */
class DelayLine(maxSamples: Int) {
    private val buf = FloatArray(maxSamples.coerceAtLeast(2))
    val size: Int get() = buf.size
    private var writeIdx = 0

    fun clear() {
        java.util.Arrays.fill(buf, 0f)
        writeIdx = 0
    }

    fun push(x: Float) {
        buf[writeIdx] = x
        writeIdx++
        if (writeIdx >= buf.size) writeIdx = 0
    }

    /** [delay] in samples, 1..size-1. Uses floor() so the fractional index
     *  stays exact even when the delay is close to the buffer length. */
    fun read(delay: Float): Float {
        var d = delay
        if (!d.isFinite()) d = 1f
        if (d < 1f) d = 1f
        if (d > buf.size - 2) d = buf.size - 2f
        val pos = writeIdx - d
        val base = floor(pos)
        var i0 = base.toInt() % buf.size
        if (i0 < 0) i0 += buf.size
        val frac = pos - base
        val i1 = if (i0 + 1 >= buf.size) 0 else i0 + 1
        return buf[i0] + (buf[i1] - buf[i0]) * frac
    }
}

/** 4x oversampled saturator with linear-phase-ish FIR anti-imaging filters. */
class Saturator {
    enum class Mode { SOFT, HARD, FUZZ }

    var mode = Mode.SOFT
    var bias = 0.25f

    private val up = Fir(33, 0.125f, gain = 4f)
    private val down = Fir(33, 0.125f, gain = 1f)

    private fun shape(x: Float): Float = when (mode) {
        Mode.SOFT -> {
            val b = bias * 0.6f
            val s = if (x >= 0f) 1f + b else 1f - b * 0.7f
            kotlin.math.tanh(x * s)
        }
        Mode.HARD -> {
            val t = x * 1.4f
            (t / (1f + kotlin.math.abs(t))).coerceIn(-0.98f, 0.98f)
        }
        Mode.FUZZ -> {
            val b = bias * 0.9f
            val s = if (x >= 0f) 1f + b else 1f - b
            val y = kotlin.math.tanh(x * s * 1.6f)
            kotlin.math.sign(y) * kotlin.math.abs(y).pow(0.82f)
        }
    }

    fun process(x: Float): Float {
        var out = 0f
        for (i in 0 until 4) {
            val u = up.process(if (i == 0) x else 0f)
            val v = shape(u)
            val d = down.process(v)
            if (i == 3) out = d
        }
        return out
    }

    fun reset() {
        up.reset(); down.reset()
    }
}

/** Windowed-sinc low-pass FIR used for the 4x oversampler. */
class Fir(taps: Int, cutoff: Float, private val gain: Float = 1f) {
    private val n = if (taps % 2 == 0) taps + 1 else taps
    private val coeff = FloatArray(n)
    private val hist = FloatArray(n)
    private var idx = 0

    init {
        val m = n - 1
        var sum = 0.0
        for (i in 0 until n) {
            val k = i - m / 2.0
            val sinc = if (k == 0.0) 2.0 * cutoff else kotlin.math.sin(2.0 * PI * cutoff * k) / (PI * k)
            val w = 0.54 - 0.46 * cos(2.0 * PI * i / m)
            coeff[i] = (sinc * w).toFloat()
            sum += coeff[i]
        }
        val norm = (gain / sum).toFloat()
        for (i in 0 until n) coeff[i] *= norm
    }

    fun process(x: Float): Float {
        hist[idx] = x
        var acc = 0f
        var h = idx
        for (i in 0 until n) {
            acc += coeff[i] * hist[h]
            h--
            if (h < 0) h = n - 1
        }
        idx++
        if (idx >= n) idx = 0
        return acc
    }

    fun reset() {
        java.util.Arrays.fill(hist, 0f)
        idx = 0
    }
}

fun dbToGain(db: Float): Float = Math.pow(10.0, db / 20.0).toFloat()

/** One-pole parameter smoother to avoid zipper noise on knob moves. */
class Smoothed(initial: Float = 0f, private val coef: Float = 0.002f) {
    var value = initial
        private set

    fun next(target: Float): Float {
        value += coef * (target - value)
        return value
    }

    fun snap(v: Float) {
        value = v
    }
}

fun softClip(x: Float, knee: Float = 0.8f, ceiling: Float = 0.99f): Float {
    val a = kotlin.math.abs(x)
    if (a <= knee) return x
    val room = ceiling - knee
    val y = knee + room * kotlin.math.tanh((a - knee) / room)
    return if (x < 0f) -y else y
}
