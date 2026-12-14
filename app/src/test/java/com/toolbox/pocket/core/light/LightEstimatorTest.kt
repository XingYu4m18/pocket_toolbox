package com.toolbox.pocket.core.light

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LightEstimatorTest {

    @Test
    fun computeEv100_matchesApexReference() {
        val evZero = LightEstimator.computeEv100(
            exposureTimeNs = 1_000_000_000L,
            iso = 100,
            aperture = 1.0f
        )
        assertEquals(0.0, evZero, 0.001)

        // f/2.0, 1/250s, ISO 100 => EV = log2(4 * 250) = log2(1000) ~= 9.9658
        val evSunny = LightEstimator.computeEv100(
            exposureTimeNs = 4_000_000L,
            iso = 100,
            aperture = 2.0f
        )
        assertEquals(9.9658, evSunny, 0.01)

        // Doubling ISO drops EV100 by 1 stop
        val evIso200 = LightEstimator.computeEv100(
            exposureTimeNs = 4_000_000L,
            iso = 200,
            aperture = 2.0f
        )
        assertEquals(evSunny - 1.0, evIso200, 0.001)
    }

    @Test
    fun estimateLux_scalesWithEvAndLuma() {
        val midGray = 117.0 // (117/255)^2.2 ~= 0.18
        val dimExposure = ExposureMetadata(
            exposureTimeNs = 100_000_000L, // 1/10 s
            iso = 400,
            aperture = 1.8f
        )
        val brightExposure = ExposureMetadata(
            exposureTimeNs = 1_000_000L, // 1/1000 s
            iso = 100,
            aperture = 1.8f
        )

        val dimMeasurement = LightEstimator.estimateLux(midGray, dimExposure)
        val brightMeasurement = LightEstimator.estimateLux(midGray, brightExposure)

        assertEquals(LightEstimationSource.CAMERA_EXPOSURE, dimMeasurement.source)
        assertFalse(dimMeasurement.isClippedHigh)
        assertTrue(brightMeasurement.lux > dimMeasurement.lux * 200.0)
        assertEquals(dimMeasurement.lux * 2.0, LightEstimator.estimateLux(midGray, dimExposure, 2.0).lux, 0.5)
    }

    @Test
    fun estimateLux_handlesMissingMetadataAndHighlightClipping() {
        val result = LightEstimator.estimateLux(252.0, ExposureMetadata())
        assertNull(result.ev100)
        assertEquals(LightEstimationSource.LUMA_FALLBACK, result.source)
        assertTrue(result.isClippedHigh)
        assertTrue(result.lux > 0.0)
    }

    @Test
    fun computeSampledLuma_separatesFullFrameAndCenterSpot() {
        val width = 20
        val height = 20
        val rowStride = 24
        val plane = ByteArray(height * rowStride) { 20 }
        // Make center region bright (200)
        for (y in 7..12) {
            for (x in 7..12) {
                plane[y * rowStride + x] = 200.toByte()
            }
        }

        val full = LightEstimator.computeSampledLuma(plane, width, height, rowStride, 1, MeteringMode.FULL_FRAME, step = 1)
        val spot = LightEstimator.computeSampledLuma(plane, width, height, rowStride, 1, MeteringMode.CENTER_SPOT, step = 1)

        assertTrue(spot > 180.0)
        assertTrue(full < 50.0)
    }
}
