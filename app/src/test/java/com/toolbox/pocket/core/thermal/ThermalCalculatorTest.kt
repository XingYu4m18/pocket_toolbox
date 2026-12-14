package com.toolbox.pocket.core.thermal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalCalculatorTest {

    @Test
    fun noaaHeatIndex_matchesOfficialBenchmarks() {
        // 90°F (32.22°C), 70% RH -> NOAA table = 105°F (40.56°C)
        val hiHot = ThermalCalculator.noaaHeatIndexC(
            tempC = ThermalCalculator.fahrenheitToCelsius(90.0),
            relativeHumidity = 70.0
        )
        assertEquals(40.56, hiHot, 0.6)

        // 80°F (26.67°C), 40% RH -> ~80°F (26.67°C)
        val hiMild = ThermalCalculator.noaaHeatIndexC(
            tempC = ThermalCalculator.fahrenheitToCelsius(80.0),
            relativeHumidity = 40.0
        )
        assertEquals(26.67, hiMild, 0.6)
    }

    @Test
    fun steadmanApparentTemp_respondsToHumidityAndWind() {
        val calmHumid = ThermalCalculator.steadmanApparentTempC(30.0, 80.0, 0.0)
        val breezyHumid = ThermalCalculator.steadmanApparentTempC(30.0, 80.0, 4.0)

        assertTrue(calmHumid > 36.0)
        assertEquals(calmHumid - 2.8, breezyHumid, 0.01)
    }

    @Test
    fun dewPointAndWindChill_behavePhysically() {
        val tdSat = ThermalCalculator.dewPointCelsius(22.0, 100.0)
        assertEquals(22.0, tdSat, 0.05)

        val td50 = ThermalCalculator.dewPointCelsius(25.0, 50.0)
        assertEquals(13.85, td50, 0.3)

        assertNull(ThermalCalculator.windChillC(15.0, 5.0))
        assertNull(ThermalCalculator.windChillC(2.0, 0.5))

        val wc = ThermalCalculator.windChillC(-5.0, 8.0)
        assertNotNull(wc)
        assertTrue(wc!! < -10.0)
    }

    @Test
    fun calculate_populatesComfortAndDelta() {
        val res = ThermalCalculator.calculate(34.0, 85.0, 0.0, ApparentTempMethod.STEADMAN_AT)
        assertTrue(res.deltaFromAmbientC > 6.0)
        assertTrue(res.isHeatIndexApplicable)
        assertTrue(res.comfort.tier >= 5)
    }
}
