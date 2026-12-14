package com.toolbox.pocket.core.sound

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

enum class WeightingMode(val shortLabel: String, val fullLabel: String) {
    A_WEIGHTED("dB(A)", "A 计权（模拟人耳听觉曲线）"),
    Z_FLAT("dB(Z)", "Z 计权（平直全频段响应）")
}

enum class TimeWeighting(val tauSeconds: Double, val label: String) {
    FAST(0.125, "快响应 F (125ms)"),
    SLOW(1.0, "慢响应 S (1.0s)")
}

data class NoiseClassification(
    val title: String,
    val description: String,
    val tier: Int
)

object SoundLevelCalculator {

    const val DEFAULT_BASE_OFFSET_DB = 96.0
    private const val MIN_RMS = 1e-5

    /**
     * Computes normalized RMS in [0.0, 1.0] for 16-bit signed PCM samples,
     * optionally passing through an A-weighting filter first.
     */
    fun computeNormalizedRms(
        samples: ShortArray,
        count: Int,
        filter: AWeightingFilter? = null
    ): Double {
        if (count <= 0 || samples.isEmpty()) return 0.0
        val n = count.coerceAtMost(samples.size)
        var sumSq = 0.0
        for (i in 0 until n) {
            val normalized = samples[i].toDouble() / 32768.0
            val weighted = filter?.processSample(normalized) ?: normalized
            sumSq += weighted * weighted
        }
        return sqrt(sumSq / n.toDouble())
    }

    fun rmsToDbfs(rmsNormalized: Double): Double {
        val safeRms = max(rmsNormalized, MIN_RMS)
        return 20.0 * log10(safeRms)
    }

    fun dbfsToSpl(
        dbfs: Double,
        baseOffsetDb: Double = DEFAULT_BASE_OFFSET_DB,
        userCalibrationDb: Double = 0.0
    ): Double {
        return (dbfs + baseOffsetDb + userCalibrationDb).coerceIn(0.0, 130.0)
    }

    /**
     * Exponential time weighting smoothing in linear energy domain (IEC 61672 F/S).
     */
    fun applyTimeWeighting(
        previousDb: Double?,
        instantDb: Double,
        dtSeconds: Double,
        timeWeighting: TimeWeighting
    ): Double {
        if (previousDb == null || dtSeconds <= 0.0) return instantDb
        val alpha = 1.0 - exp(-dtSeconds / timeWeighting.tauSeconds)
        val prevEnergy = 10.0.pow(previousDb / 10.0)
        val instEnergy = 10.0.pow(instantDb / 10.0)
        val smoothedEnergy = prevEnergy + alpha * (instEnergy - prevEnergy)
        return (10.0 * log10(max(smoothedEnergy, 1e-12))).coerceIn(0.0, 130.0)
    }

    /**
     * Computes equivalent continuous sound level Leq across a list of dB samples.
     */
    fun computeLeq(dbSamples: List<Double>): Double {
        if (dbSamples.isEmpty()) return 0.0
        var energySum = 0.0
        for (db in dbSamples) {
            energySum += 10.0.pow(db / 10.0)
        }
        return 10.0 * log10(max(energySum / dbSamples.size.toDouble(), 1e-12))
    }

    fun classifyNoise(db: Double): NoiseClassification = when {
        db < 30.0 -> NoiseClassification("极度安静", "深夜卧室或录音室级静谧环境", 0)
        db < 50.0 -> NoiseClassification("安静舒适", "图书馆、轻声交谈与居家舒适区", 1)
        db < 70.0 -> NoiseClassification("日常声景", "办公室、正常对话或轻柔背景音", 2)
        db < 85.0 -> NoiseClassification("较为嘈杂", "繁忙街道、餐厅或电器近距离运行", 3)
        db < 100.0 -> NoiseClassification("高噪警示", "长期暴露可能引起听觉疲劳与损伤", 4)
        else -> NoiseClassification("极度危险", "强噪声冲击，建议立即佩戴隔音护具", 5)
    }
}
