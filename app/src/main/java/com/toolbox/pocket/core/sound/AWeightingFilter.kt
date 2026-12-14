package com.toolbox.pocket.core.sound

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/**
 * IEC 61672-1 A-weighting digital filter implemented as three cascaded bilinear-transformed
 * second-order IIR sections (biquads), normalized for exact 0 dB gain at 1000 Hz.
 */
class AWeightingFilter(val sampleRate: Int) {

    private data class Biquad(
        var b0: Double,
        var b1: Double,
        var b2: Double,
        val a1: Double,
        val a2: Double
    ) {
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        fun reset() {
            x1 = 0.0
            x2 = 0.0
            y1 = 0.0
            y2 = 0.0
        }

        fun magnitudeAt(omega: Double): Double {
            // H(e^{j*omega}) = (b0 + b1*z^-1 + b2*z^-2) / (1 + a1*z^-1 + a2*z^-2)
            val cos1 = cos(omega)
            val sin1 = sin(omega)
            val cos2 = cos(2.0 * omega)
            val sin2 = sin(2.0 * omega)

            val numRe = b0 + b1 * cos1 + b2 * cos2
            val numIm = -b1 * sin1 - b2 * sin2
            val denRe = 1.0 + a1 * cos1 + a2 * cos2
            val denIm = -a1 * sin1 - a2 * sin2

            return hypot(numRe, numIm) / hypot(denRe, denIm)
        }
    }

    private val sections: List<Biquad>

    init {
        require(sampleRate >= 8000) { "sampleRate must be >= 8000 Hz" }

        val fs = sampleRate.toDouble()
        val c = 2.0 * fs

        fun preWarp(freqHz: Double): Double {
            val clampedFreq = freqHz.coerceAtMost(fs * 0.45)
            return 2.0 * fs * tan(PI * clampedFreq / fs)
        }

        // IEC 61672-1 pole frequencies (Hz)
        val w1 = preWarp(20.598997)
        val w2 = preWarp(107.65265)
        val w3 = preWarp(737.86223)
        val w4 = preWarp(12194.217)

        // Section 1: s^2 / (s + w1)^2
        val s1 = bilinearBiquad(
            c = c,
            nb2 = 1.0, nb1 = 0.0, nb0 = 0.0,
            na2 = 1.0, na1 = 2.0 * w1, na0 = w1 * w1
        )
        // Section 2: s^2 / ((s + w2)(s + w3))
        val s2 = bilinearBiquad(
            c = c,
            nb2 = 1.0, nb1 = 0.0, nb0 = 0.0,
            na2 = 1.0, na1 = w2 + w3, na0 = w2 * w3
        )
        // Section 3: w4^2 / (s + w4)^2 (gain normalized at 1 kHz below)
        val s3 = bilinearBiquad(
            c = c,
            nb2 = 0.0, nb1 = 0.0, nb0 = w4 * w4,
            na2 = 1.0, na1 = 2.0 * w4, na0 = w4 * w4
        )

        val omega1k = 2.0 * PI * 1000.0 / fs
        val gain1k = s1.magnitudeAt(omega1k) * s2.magnitudeAt(omega1k) * s3.magnitudeAt(omega1k)
        if (gain1k > 0.0) {
            val scale = 1.0 / gain1k
            s3.b0 *= scale
            s3.b1 *= scale
            s3.b2 *= scale
        }

        sections = listOf(s1, s2, s3)
    }

    private fun bilinearBiquad(
        c: Double,
        nb2: Double, nb1: Double, nb0: Double,
        na2: Double, na1: Double, na0: Double
    ): Biquad {
        val c2 = c * c
        val d0 = na2 * c2 + na1 * c + na0
        val b0 = (nb2 * c2 + nb1 * c + nb0) / d0
        val b1 = (2.0 * (nb0 - nb2 * c2)) / d0
        val b2 = (nb2 * c2 - nb1 * c + nb0) / d0
        val a1 = (2.0 * (na0 - na2 * c2)) / d0
        val a2 = (na2 * c2 - na1 * c + na0) / d0
        return Biquad(b0, b1, b2, a1, a2)
    }

    fun processSample(sample: Double): Double {
        var v = sample
        for (sec in sections) {
            v = sec.process(v)
        }
        return v
    }

    fun reset() {
        for (sec in sections) {
            sec.reset()
        }
    }
}
