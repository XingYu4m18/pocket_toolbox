package com.toolbox.pocket.core.metronome

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin PCM 16-bit synthesizer producing realistic mechanical metronome ticks ("哒")
 * and accented bell strikes ("叮"), plus alternative woodblock and digital timbres.
 */
object MetronomeSoundSynthesizer {

    fun synthesizeClick(
        timbre: MetronomeTimbre,
        isAccent: Boolean,
        sampleRate: Int = 44100
    ): ShortArray {
        val raw = when (timbre) {
            MetronomeTimbre.MECHANICAL_WOOD -> synthesizeMechanical(isAccent, sampleRate)
            MetronomeTimbre.WOODBLOCK -> synthesizeWoodblock(isAccent, sampleRate)
            MetronomeTimbre.DIGITAL_BEEP -> synthesizeDigital(isAccent, sampleRate)
        }
        return toPcm16(raw)
    }

    private fun synthesizeMechanical(isAccent: Boolean, sampleRate: Int): DoubleArray {
        // Accent carries the classic mechanical bell ring ("叮") over a crisp tick;
        // regular / infinite beats produce a dry, crisp escapement wood click ("哒").
        val durationSec = if (isAccent) 0.145 else 0.028
        val length = (sampleRate * durationSec).toInt().coerceAtLeast(64)
        val out = DoubleArray(length)

        val attackSamples = (sampleRate * 0.00035).toInt().coerceAtLeast(4)
        var noiseSeed = 0x4E6F6973

        for (i in 0 until length) {
            val t = i.toDouble() / sampleRate.toDouble()
            val attack = if (i < attackSamples) {
                0.5 * (1.0 - cos(PI * i / attackSamples.toDouble()))
            } else {
                1.0
            }

            // Deterministic LCG crisp escapement impulse burst (~2.2 ms)
            noiseSeed = noiseSeed * 1664525 + 1013904223
            val white = ((noiseSeed ushr 16) and 0x7FFF) / 16384.0 - 1.0
            val snapBurst = white * exp(-t / 0.0012) * 0.55

            val body = if (isAccent) {
                val woodTick = (
                    0.55 * sin(2.0 * PI * 1240.0 * t) * exp(-t / 0.0048) +
                        0.35 * sin(2.0 * PI * 2650.0 * t) * exp(-t / 0.0028)
                    )
                // Metallic mechanical metronome bell ("叮")
                val bellChime = (
                    0.62 * sin(2.0 * PI * 2560.0 * t) * exp(-t / 0.044) +
                        0.26 * sin(2.0 * PI * 5180.0 * t) * exp(-t / 0.022)
                    )
                snapBurst + woodTick + bellChime
            } else {
                // Dry wooden escapement "哒"
                val woodTick = (
                    0.75 * sin(2.0 * PI * 980.0 * t) * exp(-t / 0.0046) +
                        0.45 * sin(2.0 * PI * 2180.0 * t) * exp(-t / 0.0026) +
                        0.20 * sin(2.0 * PI * 3650.0 * t) * exp(-t / 0.0014)
                    )
                snapBurst + woodTick
            }

            // Smooth tail fade out on the last 2 ms to guarantee zero discontinuity
            val tailWindow = if (i > length - 88) {
                (length - i) / 88.0
            } else {
                1.0
            }

            out[i] = body * attack * tailWindow
        }

        return normalizePeak(out, if (isAccent) 0.90 else 0.80)
    }

    private fun synthesizeWoodblock(isAccent: Boolean, sampleRate: Int): DoubleArray {
        val durationSec = if (isAccent) 0.055 else 0.042
        val length = (sampleRate * durationSec).toInt().coerceAtLeast(64)
        val out = DoubleArray(length)
        val attackSamples = (sampleRate * 0.0005).toInt().coerceAtLeast(4)
        val f0 = if (isAccent) 1140.0 else 790.0
        val tau = if (isAccent) 0.012 else 0.009

        for (i in 0 until length) {
            val t = i.toDouble() / sampleRate.toDouble()
            val attack = if (i < attackSamples) 0.5 * (1.0 - cos(PI * i / attackSamples)) else 1.0
            val s = 0.80 * sin(2.0 * PI * f0 * t) * exp(-t / tau) +
                0.35 * sin(2.0 * PI * (f0 * 2.04) * t) * exp(-t / (tau * 0.55))
            val tail = if (i > length - 64) (length - i) / 64.0 else 1.0
            out[i] = s * attack * tail
        }
        return normalizePeak(out, if (isAccent) 0.88 else 0.72)
    }

    private fun synthesizeDigital(isAccent: Boolean, sampleRate: Int): DoubleArray {
        val durationSec = if (isAccent) 0.045 else 0.028
        val length = (sampleRate * durationSec).toInt().coerceAtLeast(64)
        val out = DoubleArray(length)
        val freq = if (isAccent) 1760.0 else 987.77
        val fadeSamples = (sampleRate * 0.003).toInt().coerceAtLeast(8)

        for (i in 0 until length) {
            val t = i.toDouble() / sampleRate.toDouble()
            val env = when {
                i < fadeSamples -> 0.5 * (1.0 - cos(PI * i / fadeSamples))
                i > length - fadeSamples -> 0.5 * (1.0 - cos(PI * (length - i) / fadeSamples))
                else -> 1.0
            }
            out[i] = sin(2.0 * PI * freq * t) * env
        }
        return normalizePeak(out, if (isAccent) 0.85 else 0.68)
    }

    private fun normalizePeak(samples: DoubleArray, targetPeak: Double): DoubleArray {
        var maxAbs = 0.0
        for (v in samples) {
            val a = abs(v)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs <= 1e-9) return samples
        val scale = targetPeak / maxAbs
        return DoubleArray(samples.size) { i -> samples[i] * scale }
    }

    private fun toPcm16(samples: DoubleArray): ShortArray {
        return ShortArray(samples.size) { i ->
            (samples[i] * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    fun computeRms(samples: ShortArray): Double {
        if (samples.isEmpty()) return 0.0
        var sumSq = 0.0
        for (s in samples) {
            val x = s.toDouble() / 32768.0
            sumSq += x * x
        }
        return sqrt(sumSq / samples.size.toDouble())
    }
}
