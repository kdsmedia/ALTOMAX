package com.altomedia.altomax.dsp

import kotlin.math.abs

/** Three band tone stack: low shelf, mid bell, high shelf. */
class EqEffect(private val fs: Float) {
    private val lowL = Biquad()
    private val lowR = Biquad()
    private val midL = Biquad()
    private val midR = Biquad()
    private val highL = Biquad()
    private val highR = Biquad()
    private var lastBass = -99f
    private var lastMid = -99f
    private var lastTreble = -99f

    fun reset() {
        lowL.reset(); lowR.reset(); midL.reset(); midR.reset(); highL.reset(); highR.reset()
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, bassDb: Float, midDb: Float, trebleDb: Float, levelDb: Float) {
        if (abs(bassDb - lastBass) > 0.02f) {
            lastBass = bassDb
            lowL.lowShelf(fs, 120f, bassDb)
            lowR.lowShelf(fs, 120f, bassDb)
        }
        if (abs(midDb - lastMid) > 0.02f) {
            lastMid = midDb
            midL.peaking(fs, 800f, 0.9f, midDb)
            midR.peaking(fs, 800f, 0.9f, midDb)
        }
        if (abs(trebleDb - lastTreble) > 0.02f) {
            lastTreble = trebleDb
            highL.highShelf(fs, 3200f, trebleDb)
            highR.highShelf(fs, 3200f, trebleDb)
        }
        val g = dbToGain(levelDb)
        for (i in 0 until n) {
            l[i] = highL.process(midL.process(lowL.process(l[i]))) * g
            r[i] = highR.process(midR.process(lowR.process(r[i]))) * g
        }
    }
}

/** Guitar speaker simulation: low cut, steep top cut and a presence bump. */
class CabEffect(private val fs: Float) {
    private val hpL = Biquad()
    private val hpR = Biquad()
    private val lp1L = Biquad()
    private val lp1R = Biquad()
    private val lp2L = Biquad()
    private val lp2R = Biquad()
    private val peakL = Biquad()
    private val peakR = Biquad()
    private val dipL = Biquad()
    private val dipR = Biquad()
    private var lastLow = -99f
    private var lastHigh = -99f
    private var lastPresence = -99f

    init {
        dipL.peaking(fs, 500f, 0.8f, -2f)
        dipR.peaking(fs, 500f, 0.8f, -2f)
    }

    fun reset() {
        hpL.reset(); hpR.reset(); lp1L.reset(); lp1R.reset()
        lp2L.reset(); lp2R.reset(); peakL.reset(); peakR.reset()
        dipL.reset(); dipR.reset()
    }

    fun process(l: FloatArray, r: FloatArray, n: Int, low: Float, high: Float, presenceDb: Float, levelDb: Float) {
        if (abs(low - lastLow) > 0.5f) {
            lastLow = low
            hpL.highpass(fs, low, 0.707f)
            hpR.highpass(fs, low, 0.707f)
        }
        if (abs(high - lastHigh) > 1f) {
            lastHigh = high
            lp1L.lowpass(fs, high, 0.62f)
            lp1R.lowpass(fs, high, 0.62f)
            lp2L.lowpass(fs, high * 1.12f, 0.62f)
            lp2R.lowpass(fs, high * 1.12f, 0.62f)
        }
        if (abs(presenceDb - lastPresence) > 0.02f) {
            lastPresence = presenceDb
            peakL.peaking(fs, 1800f, 1.0f, presenceDb)
            peakR.peaking(fs, 1800f, 1.0f, presenceDb)
        }
        val g = dbToGain(levelDb)
        for (i in 0 until n) {
            l[i] = peakL.process(lp2L.process(lp1L.process(hpL.process(dipL.process(l[i]))))) * g
            r[i] = peakR.process(lp2R.process(lp1R.process(hpR.process(dipR.process(r[i]))))) * g
        }
    }
}
