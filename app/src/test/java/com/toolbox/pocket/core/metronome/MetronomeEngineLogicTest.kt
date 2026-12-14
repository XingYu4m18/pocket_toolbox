package com.toolbox.pocket.core.metronome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetronomeEngineLogicTest {

    @Test
    fun infiniteMode_neverProducesAccentBeats() {
        for (i in 0 until 50) {
            assertFalse(
                "Infinite beat mode must never trigger downbeat chime on beat $i",
                MetronomeEngineLogic.isAccentBeat(i, MetronomeEngineLogic.INFINITE_BEATS)
            )
            assertEquals(0, MetronomeEngineLogic.beatInMeasure(i.toLong(), MetronomeEngineLogic.INFINITE_BEATS))
        }
    }

    @Test
    fun finiteMeasureMode_accentsOnlyBeatZero() {
        assertTrue(MetronomeEngineLogic.isAccentBeat(0, 4))
        assertFalse(MetronomeEngineLogic.isAccentBeat(1, 4))
        assertFalse(MetronomeEngineLogic.isAccentBeat(2, 4))
        assertFalse(MetronomeEngineLogic.isAccentBeat(3, 4))
        assertTrue(MetronomeEngineLogic.isAccentBeat(4, 4))

        assertEquals(0, MetronomeEngineLogic.beatInMeasure(0L, 3))
        assertEquals(1, MetronomeEngineLogic.beatInMeasure(1L, 3))
        assertEquals(2, MetronomeEngineLogic.beatInMeasure(2L, 3))
        assertEquals(0, MetronomeEngineLogic.beatInMeasure(3L, 3))
    }

    @Test
    fun tempoAndPendulumKinematics_behavePhysically() {
        assertEquals(MetronomeEngineLogic.MIN_BPM, MetronomeEngineLogic.clampBpm(5))
        assertEquals(MetronomeEngineLogic.MAX_BPM, MetronomeEngineLogic.clampBpm(400))

        // At 120 BPM & 44100 Hz, 1 beat = 0.5 s = 22050 samples
        assertEquals(22050.0, MetronomeEngineLogic.samplesPerBeat(120, 44100), 0.001)

        // Pendulum hits opposite turnarounds on consecutive beats and passes center at 0.5
        assertEquals(-30.0f, MetronomeEngineLogic.pendulumAngleDeg(0.0, 30.0), 0.01f)
        assertEquals(0.0f, MetronomeEngineLogic.pendulumAngleDeg(0.5, 30.0), 0.01f)
        assertEquals(30.0f, MetronomeEngineLogic.pendulumAngleDeg(1.0, 30.0), 0.01f)
        assertEquals(-30.0f, MetronomeEngineLogic.pendulumAngleDeg(2.0, 30.0), 0.01f)

        // Counterweight slides down (higher fraction) as BPM rises
        assertTrue(MetronomeEngineLogic.counterweightFraction(180) > MetronomeEngineLogic.counterweightFraction(60))
    }

    @Test
    fun tapTempoTracker_averagesIntervalsAndResetsOnTimeout() {
        val tracker = TapTempoTracker(resetTimeoutMs = 2000L)
        assertNull(tracker.recordTap(1000L))
        assertEquals(120, tracker.recordTap(1500L)) // 500 ms => 120 BPM
        assertEquals(120, tracker.recordTap(2000L))

        // After timeout gap, resets and waits for second tap
        assertNull(tracker.recordTap(5000L))
        assertEquals(60, tracker.recordTap(6000L)) // 1000 ms => 60 BPM
    }

    @Test
    fun soundSynthesizer_producesNonEmptyDistinctBellAndTick() {
        val tick = MetronomeSoundSynthesizer.synthesizeClick(MetronomeTimbre.MECHANICAL_WOOD, isAccent = false)
        val bell = MetronomeSoundSynthesizer.synthesizeClick(MetronomeTimbre.MECHANICAL_WOOD, isAccent = true)

        assertTrue(tick.isNotEmpty())
        assertTrue(bell.size > tick.size)
        assertTrue(MetronomeSoundSynthesizer.computeRms(tick) > 0.01)
        assertTrue(MetronomeSoundSynthesizer.computeRms(bell) > 0.01)

        MetronomeTimbre.entries.forEach { timbre ->
            val a = MetronomeSoundSynthesizer.synthesizeClick(timbre, isAccent = true)
            val b = MetronomeSoundSynthesizer.synthesizeClick(timbre, isAccent = false)
            assertTrue(a.isNotEmpty() && b.isNotEmpty())
        }
    }
}
