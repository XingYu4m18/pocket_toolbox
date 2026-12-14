package com.toolbox.pocket.core.thermal

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

enum class ApparentTempMethod(val title: String, val subtitle: String) {
    STEADMAN_AT("综合体感温度 (Steadman)", "全温域通用公式，综合气温、水汽压与风速"),
    NOAA_HEAT_INDEX("炎热指数 (NOAA Heat Index)", "美国气象局标准，高温高湿热负荷评估"),
    HUMIDEX("湿热指数 (Humidex)", "加拿大气象局闷热指数，基于露点水汽压")
}

data class ThermalComfortInfo(
    val title: String,
    val summary: String,
    val advice: String,
    val tier: Int
)

data class ThermalResult(
    val ambientTempC: Double,
    val relativeHumidity: Double,
    val windSpeedMs: Double,
    val steadmanApparentC: Double,
    val heatIndexC: Double,
    val isHeatIndexApplicable: Boolean,
    val humidex: Double,
    val windChillC: Double?,
    val dewPointC: Double,
    val vaporPressureHpa: Double,
    val saturationVaporPressureHpa: Double,
    val absoluteHumidityGm3: Double,
    val selectedMethod: ApparentTempMethod,
    val primaryApparentC: Double,
    val deltaFromAmbientC: Double,
    val comfort: ThermalComfortInfo
)

/**
 * Meteorological apparent temperature, heat index, humidex, wind chill, and hygrometric calculator.
 */
object ThermalCalculator {

    fun celsiusToFahrenheit(c: Double): Double = c * 9.0 / 5.0 + 32.0

    fun fahrenheitToCelsius(f: Double): Double = (f - 32.0) * 5.0 / 9.0

    /**
     * Saturation vapor pressure (hPa) via Magnus-Tetens formula.
     */
    fun saturationVaporPressureHpa(tempC: Double): Double {
        return 6.105 * exp((17.27 * tempC) / (237.7 + tempC))
    }

    /**
     * Actual water vapor pressure (hPa) from temperature (°C) and relative humidity (%).
     */
    fun actualVaporPressureHpa(tempC: Double, relativeHumidity: Double): Double {
        val rh = relativeHumidity.coerceIn(0.0, 100.0)
        return (rh / 100.0) * saturationVaporPressureHpa(tempC)
    }

    /**
     * Dew point temperature (°C) via Magnus formula.
     */
    fun dewPointCelsius(tempC: Double, relativeHumidity: Double): Double {
        val rh = relativeHumidity.coerceIn(1.0, 100.0)
        val gamma = ln(rh / 100.0) + (17.27 * tempC) / (237.7 + tempC)
        return (237.7 * gamma) / (17.27 - gamma)
    }

    /**
     * Australian Bureau of Meteorology / Steadman Apparent Temperature (°C).
     * Works smoothly across cold, mild, and hot climates.
     */
    fun steadmanApparentTempC(
        tempC: Double,
        relativeHumidity: Double,
        windSpeedMs: Double = 0.0
    ): Double {
        val e = actualVaporPressureHpa(tempC, relativeHumidity)
        val v = windSpeedMs.coerceAtLeast(0.0)
        return tempC + 0.33 * e - 0.70 * v - 4.00
    }

    /**
     * US NOAA Heat Index (°C), using Steadman blend below 80°F and Rothfusz regression >= 80°F.
     */
    fun noaaHeatIndexC(tempC: Double, relativeHumidity: Double): Double {
        val tF = celsiusToFahrenheit(tempC)
        val rh = relativeHumidity.coerceIn(0.0, 100.0)

        val simpleHiF = 0.5 * (tF + 61.0 + (tF - 68.0) * 1.2 + rh * 0.094)
        if (0.5 * (simpleHiF + tF) < 80.0) {
            return fahrenheitToCelsius(simpleHiF)
        }

        var hiF = -42.379 +
            2.04901523 * tF +
            10.14333127 * rh -
            0.22475541 * tF * rh -
            0.00683783 * tF * tF -
            0.05481717 * rh * rh +
            0.00122874 * tF * tF * rh +
            0.00085282 * tF * rh * rh -
            0.00000199 * tF * tF * rh * rh

        if (rh < 13.0 && tF in 80.0..112.0) {
            val adj = ((13.0 - rh) / 4.0) * kotlin.math.sqrt((17.0 - kotlin.math.abs(tF - 95.0)) / 17.0)
            hiF -= adj
        } else if (rh > 85.0 && tF in 80.0..87.0) {
            val adj = ((rh - 85.0) / 10.0) * ((87.0 - tF) / 5.0)
            hiF += adj
        }

        return fahrenheitToCelsius(hiF)
    }

    /**
     * Canadian Humidex (dimensionless / °C-equivalent index).
     */
    fun humidex(tempC: Double, relativeHumidity: Double): Double {
        val td = dewPointCelsius(tempC, relativeHumidity)
        val e = 6.11 * exp(5417.7530 * ((1.0 / 273.16) - (1.0 / (273.15 + td))))
        return tempC + 0.5555 * (e - 10.0)
    }

    /**
     * NWS / Environment Canada Wind Chill (°C), valid when T <= 10°C and wind > 4.8 km/h.
     */
    fun windChillC(tempC: Double, windSpeedMs: Double): Double? {
        val windKmh = windSpeedMs.coerceAtLeast(0.0) * 3.6
        if (tempC > 10.0 || windKmh <= 4.8) return null
        val vPow = windKmh.pow(0.16)
        return 13.12 + 0.6215 * tempC - 11.37 * vPow + 0.3965 * tempC * vPow
    }

    fun calculate(
        tempC: Double,
        relativeHumidity: Double,
        windSpeedMs: Double = 0.0,
        method: ApparentTempMethod = ApparentTempMethod.STEADMAN_AT
    ): ThermalResult {
        val safeTemp = tempC.coerceIn(-50.0, 65.0)
        val safeRh = relativeHumidity.coerceIn(0.0, 100.0)
        val safeWind = windSpeedMs.coerceIn(0.0, 40.0)

        val es = saturationVaporPressureHpa(safeTemp)
        val e = (safeRh / 100.0) * es
        val td = dewPointCelsius(safeTemp, safeRh)
        val absHumidity = (216.7 * e) / (safeTemp + 273.15)

        val steadman = steadmanApparentTempC(safeTemp, safeRh, safeWind)
        val hi = noaaHeatIndexC(safeTemp, safeRh)
        val hx = humidex(safeTemp, safeRh)
        val wc = windChillC(safeTemp, safeWind)

        val primary = when (method) {
            ApparentTempMethod.STEADMAN_AT -> steadman
            ApparentTempMethod.NOAA_HEAT_INDEX -> hi
            ApparentTempMethod.HUMIDEX -> hx
        }

        return ThermalResult(
            ambientTempC = safeTemp,
            relativeHumidity = safeRh,
            windSpeedMs = safeWind,
            steadmanApparentC = steadman,
            heatIndexC = hi,
            isHeatIndexApplicable = safeTemp >= 26.7,
            humidex = hx,
            windChillC = wc,
            dewPointC = td,
            vaporPressureHpa = e,
            saturationVaporPressureHpa = es,
            absoluteHumidityGm3 = absHumidity,
            selectedMethod = method,
            primaryApparentC = primary,
            deltaFromAmbientC = primary - safeTemp,
            comfort = evaluateComfort(primary, safeRh)
        )
    }

    fun evaluateComfort(apparentC: Double, relativeHumidity: Double): ThermalComfortInfo {
        val humidityNote = when {
            relativeHumidity < 30.0 -> "空气偏干，注意皮肤保湿与多喝水。"
            relativeHumidity > 75.0 -> "湿度较高，汗液蒸发受阻，体感会更闷或更阴冷。"
            else -> "当前相对湿度处于人体舒适区间（30%–75%）。"
        }

        return when {
            apparentC < -10.0 -> ThermalComfortInfo(
                title = "极寒刺骨",
                summary = "强低温冷感，露肤极易冻伤",
                advice = "穿着防风羽绒服、帽子及手套，缩短户外停留。$humidityNote",
                tier = 0
            )
            apparentC < 5.0 -> ThermalComfortInfo(
                title = "寒冷感",
                summary = "明显偏冷，需加强保暖防风",
                advice = "建议厚外套或抓绒叠穿，注意颈部与手脚保暖。$humidityNote",
                tier = 1
            )
            apparentC < 16.0 -> ThermalComfortInfo(
                title = "清凉偏冷",
                summary = "微凉舒爽或略带寒意",
                advice = "适合长袖、卫衣或轻薄风衣，早晚注意添衣。$humidityNote",
                tier = 2
            )
            apparentC < 25.0 -> ThermalComfortInfo(
                title = "舒适宜人",
                summary = "体感温和，最适合办公与户外活动",
                advice = "单层长袖或短袖即可维持良好热平衡。$humidityNote",
                tier = 3
            )
            apparentC < 30.0 -> ThermalComfortInfo(
                title = "略感温热",
                summary = "轻度暖热，高湿环境下会有微闷感",
                advice = "选择透气棉麻衣物，适当开窗通风或使用风扇。$humidityNote",
                tier = 4
            )
            apparentC < 36.0 -> ThermalComfortInfo(
                title = "炎热闷热",
                summary = "热负荷上升，户外运动易大量出汗",
                advice = "及时补充水分与电解质，避免正午暴晒。$humidityNote",
                tier = 5
            )
            apparentC < 43.0 -> ThermalComfortInfo(
                title = "酷热警戒",
                summary = "热射与中暑风险显著上升",
                advice = "建议开启空调降温，尽量减少室外体力劳动。$humidityNote",
                tier = 6
            )
            else -> ThermalComfortInfo(
                title = "极度危险",
                summary = "极高热应激，易迅速诱发热衰竭",
                advice = "立即撤离高温高湿环境并采取物理降温措施！$humidityNote",
                tier = 7
            )
        }
    }
}
