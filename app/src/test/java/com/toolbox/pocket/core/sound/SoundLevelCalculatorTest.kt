package com.toolbox.pocket.core.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class SoundLevelCalculatorTest {

    private fun generateSinePcm(freqHz: Double, sampleRate: Int, totalSamples: Int, amplitude: Double = 0.5): ShortArray {
        return ShortArray(totalSamples) { i ->
            val v = amplitude * sin(2.0 * PI * freqHz * i / sampleRate)
            (v * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun measureFilterGainDb(freqHz: Double, sampleRate: Int = 44100): Double {
        val filter = AWeightingFilter(sampleRate)
        val total = sampleRate // 1 second
        val pcm = generateSinePcm(freqHz, sampleRate, total, amplitude = 0.5)
        // Settle transient on first half, measure steady-state on second half
        val half = total / 2
        var inSumSq = 0.0
        var outSumSq = 0.0
        for (i in 0 until total) {
            val x = pcm[i].toDouble() / 32768.0
            val y = filter.processSample(x)
            if (i >= half) {
                inSumSq += x * x
                outSumSq += y * y
            }
        }
        val inRms = sqrt(inSumSq / half)
        val outRms = sqrt(outSumSq / half)
        return 20.0 * log10(outRms / inRms)
    }

    @Test
    fun aWeightingFilter_matchesIec61672Curve() {
        assertEquals(0.0, measureFilterGainDb(1000.0), 0.25)
        assertEquals(-19.1, measureFilterGainDb(100.0), 0.8)
        assertEquals(1.0, measureFilterGainDb(4000.0), 0.6)
        assertEquals(-2.5, measureFilterGainDb(10000.0), 0.8)
    }

    @Test
    fun rmsAndDbfs_calculateCorrectlyAndHandleSilence() {
        val silence = ShortArray(1024) { 0 }
        val silentRms = SoundLevelCalculator.computeNormalizedRms(silence, silence.size)
        assertEquals(0.0, silentRms, 1e-9)
        val silentDbfs = SoundLevelCalculator.rmsToDbfs(silentRms)
        assertEquals(-100.0, silentDbfs, 0.01)

        val sine = generateSinePcm(1000.0, 44100, 4410, amplitude = 0.5)
        val rms = SoundLevelCalculator.computeNormalizedRms(sine, sine.size)
        assertEquals(0.5 / sqrt(2.0), rms, 0.005)
        assertEquals(-9.03, SoundLevelCalculator.rmsToDbfs(rms), 0.1)
    }

    @Test
    fun computeLeq_averagesInEnergyDomain() {
        val leq = SoundLevelCalculator.computeLeq(listOf(60.0, 70.0))
        // 10*log10((1e6 + 1e7)/2) = 10*log10(5.5e6) ~= 67.40 dB
        assertEquals(67.40, leq, 0.05)
        assertTrue(leq > 65.0)
    }
}
