package com.toolbox.pocket.core.light

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

enum class MeteringMode(val label: String) {
    FULL_FRAME("全局测光"),
    CENTER_SPOT("中心点测光")
}

enum class LightEstimationSource(val label: String) {
    CAMERA_EXPOSURE("摄像头曝光 + 亮度物理模型"),
    LUMA_FALLBACK("画面相对亮度估算（无曝光元数据）")
}

data class ExposureMetadata(
    val exposureTimeNs: Long? = null,
    val iso: Int? = null,
    val aperture: Float? = null,
    val timestampNs: Long = 0L
)

data class LightClassification(
    val title: String,
    val description: String,
    val tier: Int
)

data class LightMeasurement(
    val lux: Double,
    val ev100: Double?,
    val meanLuma255: Double,
    val linearLuma: Double,
    val isClippedHigh: Boolean,
    val source: LightEstimationSource,
    val classification: LightClassification
)

/**
 * Estimates incident illuminance (lux) from smartphone camera exposure metadata
 * (ISO 2720 / APEX EV100) combined with frame Y-plane linear luminance.
 */
object LightEstimator {

    private const val LN2 = 0.6931471805599453
    private const val MID_GRAY_LINEAR = 0.18
    private const val LUX_AT_EV100_ZERO = 2.5

    fun log2(value: Double): Double = ln(value) / LN2

    /**
     * Computes Exposure Value normalized to ISO 100:
     * EV100 = log2(N^2 / t) - log2(ISO / 100)
     */
    fun computeEv100(exposureTimeNs: Long, iso: Int, aperture: Float): Double {
        require(exposureTimeNs > 0L) { "exposureTimeNs must be positive" }
        require(iso > 0) { "iso must be positive" }
        require(aperture > 0f) { "aperture must be positive" }

        val exposureSeconds = exposureTimeNs.toDouble() / 1_000_000_000.0
        val ap = aperture.toDouble()
        val evAtIso = log2((ap * ap) / exposureSeconds)
        return evAtIso - log2(iso.toDouble() / 100.0)
    }

    /**
     * Estimates illuminance in lux from mean 8-bit luma (0..255) and camera exposure parameters.
     */
    fun estimateLux(
        meanLuma255: Double,
        exposure: ExposureMetadata,
        calibrationFactor: Double = 1.0
    ): LightMeasurement {
        val clampedLuma = meanLuma255.coerceIn(0.0, 255.0)
        val normalizedLuma = clampedLuma / 255.0
        // Approximate sRGB inverse-gamma linearization so mid-gray ~118 maps near 0.18
        val linearLuma = max(normalizedLuma.pow(2.2), 0.002)
        val safeCalibration = calibrationFactor.coerceIn(0.1, 10.0)
        val isClipped = clampedLuma >= 249.0

        val expNs = exposure.exposureTimeNs
        val iso = exposure.iso
        val ev100: Double?
        val rawLux: Double
        val source: LightEstimationSource

        if (expNs != null && expNs > 0L && iso != null && iso > 0) {
            val aperture = exposure.aperture?.takeIf { it > 0f } ?: 1.8f
            val computedEv = computeEv100(expNs, iso, aperture)
            ev100 = computedEv
            val baseLux = LUX_AT_EV100_ZERO * 2.0.pow(computedEv)
            rawLux = (baseLux * (linearLuma / MID_GRAY_LINEAR) * safeCalibration).coerceAtLeast(0.05)
            source = LightEstimationSource.CAMERA_EXPOSURE
        } else {
            ev100 = null
            rawLux = (linearLuma * 1200.0 * safeCalibration).coerceAtLeast(0.1)
            source = LightEstimationSource.LUMA_FALLBACK
        }

        val cappedLux = rawLux.coerceAtMost(200_000.0)
        return LightMeasurement(
            lux = cappedLux,
            ev100 = ev100,
            meanLuma255 = clampedLuma,
            linearLuma = linearLuma,
            isClippedHigh = isClipped,
            source = source,
            classification = classifyLux(cappedLux)
        )
    }

    /**
     * Samples average 8-bit luma from a YUV_420_888 Y-plane buffer.
     */
    fun computeSampledLuma(
        yPlane: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int,
        mode: MeteringMode,
        step: Int = 4
    ): Double {
        if (width <= 0 || height <= 0 || yPlane.isEmpty()) return 0.0
        val safeStep = step.coerceAtLeast(1)

        val startX: Int
        val endX: Int
        val startY: Int
        val endY: Int

        if (mode == MeteringMode.CENTER_SPOT) {
            val boxW = max(1, (width * 0.28).toInt())
            val boxH = max(1, (height * 0.28).toInt())
            startX = (width - boxW) / 2
            endX = startX + boxW
            startY = (height - boxH) / 2
            endY = startY + boxH
        } else {
            startX = 0
            endX = width
            startY = 0
            endY = height
        }

        var sum = 0L
        var count = 0L

        var y = startY
        while (y < endY) {
            val rowOffset = y * rowStride
            var x = startX
            while (x < endX) {
                val idx = rowOffset + x * pixelStride
                if (idx in yPlane.indices) {
                    sum += (yPlane[idx].toInt() and 0xFF)
                    count++
                }
                x += safeStep
            }
            y += safeStep
        }

        return if (count > 0L) sum.toDouble() / count.toDouble() else 0.0
    }

    fun classifyLux(lux: Double): LightClassification = when {
        lux < 2.0 -> LightClassification("极暗微光", "接近夜间暗室环境，仅微弱轮廓可见", 0)
        lux < 25.0 -> LightClassification("昏暗环境", "夜间照明或床头氛围灯，不适合阅读", 1)
        lux < 100.0 -> LightClassification("柔和室内", "卧室、走廊或休息区常见照度", 2)
        lux < 300.0 -> LightClassification("日常起居", "客厅及普通室内活动舒适照度", 3)
        lux < 750.0 -> LightClassification("读写办公", "适合阅读、学习与桌面办公的标准照度", 4)
        lux < 2500.0 -> LightClassification("明亮采光", "商场、教室或靠窗明亮白天室内", 5)
        lux < 15000.0 -> LightClassification("阴天户外", "室外散射天光或树荫下照明条件", 6)
        else -> LightClassification("强光直射", "晴朗日光直射环境，注意眩光防护", 7)
    }

    fun formatShutterSpeed(exposureTimeNs: Long?): String {
        if (exposureTimeNs == null || exposureTimeNs <= 0L) return "--"
        val seconds = exposureTimeNs / 1_000_000_000.0
        return if (seconds >= 0.5) {
            String.format("%.2f s", seconds)
        } else {
            val denom = (1.0 / seconds).toInt().coerceAtLeast(1)
            "1/$denom s"
        }
    }
}
