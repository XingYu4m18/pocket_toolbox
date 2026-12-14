package com.toolbox.pocket.core.metronome

import kotlin.math.cos
import kotlin.math.roundToInt

enum class MetronomeTimbre(val label: String, val description: String) {
    MECHANICAL_WOOD("经典机械摆", "木质擒纵轮“哒”声，重音带机械铃“叮”声"),
    WOODBLOCK("温暖木鱼", "清润木块敲击音色，适合长时间练习"),
    DIGITAL_BEEP("电子提示音", "干脆电子短脉冲，高穿透易辨识")
}

data class TempoMarking(
    val italian: String,
    val chinese: String
)

/**
 * Pure Kotlin metronome math: tempo bounds, infinite/accent beat rules,
 * mechanical pendulum kinematics, counterweight position, and tap-tempo tracker.
 */
object MetronomeEngineLogic {

    const val MIN_BPM = 30
    const val MAX_BPM = 260
    const val DEFAULT_BPM = 120

    const val INFINITE_BEATS = 0
    const val MIN_FINITE_BEATS = 2
    const val MAX_FINITE_BEATS = 12

    fun clampBpm(bpm: Int): Int = bpm.coerceIn(MIN_BPM, MAX_BPM)

    fun clampBeatsPerMeasure(beats: Int): Int {
        if (beats <= 0) return INFINITE_BEATS
        return beats.coerceIn(MIN_FINITE_BEATS, MAX_FINITE_BEATS)
    }

    /**
     * Exact samples per beat as a Double for zero-drift fractional accumulation.
     */
    fun samplesPerBeat(bpm: Int, sampleRate: Int): Double {
        val safeBpm = clampBpm(bpm)
        val safeSr = sampleRate.coerceAtLeast(8000)
        return safeSr.toDouble() * 60.0 / safeBpm.toDouble()
    }

    /**
     * Returns true only when finite beats-per-measure is active and beatIndexInCycle == 0.
     * In INFINITE_BEATS (0) mode, always returns false so every beat plays identical "哒" ticks
     * without any downbeat bell ("叮").
     */
    fun isAccentBeat(beatIndexInCycle: Int, beatsPerMeasure: Int): Boolean {
        if (beatsPerMeasure <= INFINITE_BEATS) return false
        val normalized = ((beatIndexInCycle % beatsPerMeasure) + beatsPerMeasure) % beatsPerMeasure
        return normalized == 0
    }

    /**
     * Normalized beat index within the measure (0-based), or 0 in infinite mode.
     */
    fun beatInMeasure(totalBeatIndex: Long, beatsPerMeasure: Int): Int {
        if (beatsPerMeasure <= INFINITE_BEATS) return 0
        return ((totalBeatIndex % beatsPerMeasure.toLong()) + beatsPerMeasure.toLong()).toInt() % beatsPerMeasure
    }

    /**
     * Harmonic mechanical pendulum angle in degrees (-maxAngle..+maxAngle).
     * At beat boundaries (continuousPhase = 0, 1, 2, ...), reaches -maxAngle / +maxAngle turnaround.
     */
    fun pendulumAngleDeg(continuousPhase: Double, maxAngleDeg: Double = 30.0): Float {
        return (-maxAngleDeg * cos(Math.PI * continuousPhase)).toFloat()
    }

    /**
     * Normalized position of the sliding counterweight along the pendulum arm from top (0f) to pivot (1f).
     * Mirrors a real mechanical metronome: slower BPM = weight higher near top; faster BPM = weight lower.
     */
    fun counterweightFraction(bpm: Int): Float {
        val norm = (clampBpm(bpm) - MIN_BPM).toFloat() / (MAX_BPM - MIN_BPM).toFloat()
        return (0.16f + norm * 0.66f).coerceIn(0.16f, 0.82f)
    }

    fun tempoMarking(bpm: Int): TempoMarking = when {
        bpm < 46 -> TempoMarking("Grave", "极缓庄板")
        bpm < 60 -> TempoMarking("Largo", "广板")
        bpm < 66 -> TempoMarking("Larghetto", "小广板")
        bpm < 76 -> TempoMarking("Adagio", "柔板")
        bpm < 108 -> TempoMarking("Andante", "行板")
        bpm < 120 -> TempoMarking("Moderato", "中板")
        bpm < 156 -> TempoMarking("Allegro", "快板")
        bpm < 176 -> TempoMarking("Vivace", "活泼快板")
        bpm < 200 -> TempoMarking("Presto", "急板")
        else -> TempoMarking("Prestissimo", "最急板")
    }
}

class TapTempoTracker(
    private val resetTimeoutMs: Long = 2400L,
    private val maxIntervals: Int = 6
) {
    private var lastTapMs: Long? = null
    private val intervalsMs = ArrayDeque<Long>()

    fun recordTap(nowMs: Long): Int? {
        val prev = lastTapMs
        lastTapMs = nowMs

        if (prev == null || (nowMs - prev) > resetTimeoutMs || nowMs <= prev) {
            intervalsMs.clear()
            return null
        }

        val dt = nowMs - prev
        // Ignore accidental double-bounce faster than 180 ms (>333 BPM)
        if (dt < 180L) return currentBpm()

        if (intervalsMs.size >= maxIntervals) {
            intervalsMs.removeFirst()
        }
        intervalsMs.addLast(dt)
        return currentBpm()
    }

    fun currentBpm(): Int? {
        if (intervalsMs.isEmpty()) return null
        val avgMs = intervalsMs.average()
        if (avgMs <= 0.0) return null
        val bpm = (60_000.0 / avgMs).roundToInt()
        return MetronomeEngineLogic.clampBpm(bpm)
    }

    fun reset() {
        lastTapMs = null
        intervalsMs.clear()
    }
}
