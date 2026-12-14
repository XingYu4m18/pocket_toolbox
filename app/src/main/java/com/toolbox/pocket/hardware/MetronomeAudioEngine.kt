package com.toolbox.pocket.hardware

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import com.toolbox.pocket.core.metronome.MetronomeEngineLogic
import com.toolbox.pocket.core.metronome.MetronomeSoundSynthesizer
import com.toolbox.pocket.core.metronome.MetronomeTimbre
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

data class MetronomePlaybackSnapshot(
    val isPlaying: Boolean = false,
    val totalBeatCount: Long = 0L,
    val currentBeatInMeasure: Int = 0,
    val isAccent: Boolean = false,
    val continuousPhase: Double = 0.0
)

/**
 * Sample-accurate streaming AudioTrack metronome engine.
 * Synthesizes clicks in-memory and writes small PCM chunks continuously on a dedicated audio thread,
 * supporting glitch-free live BPM, beats-per-measure (including infinite unaccented mode), and timbre updates.
 */
class MetronomeAudioEngine(
    private val sampleRate: Int = 44100
) {
    private data class Config(
        val bpm: Int = MetronomeEngineLogic.DEFAULT_BPM,
        val beatsPerMeasure: Int = MetronomeEngineLogic.INFINITE_BEATS,
        val timbre: MetronomeTimbre = MetronomeTimbre.MECHANICAL_WOOD,
        val volume: Float = 0.9f
    )

    private data class BeatTimingAnchor(
        val beatZeroBasedIndex: Long,
        val beatStartSample: Long,
        val beatPeriodSamples: Double,
        val beatInMeasure: Int,
        val isAccent: Boolean
    )

    private data class ActiveVoice(
        val pcm: ShortArray,
        var cursor: Int = 0
    )

    private val configRef = AtomicReference(Config())
    private val anchorLock = Any()
    private val anchorHistory = ArrayDeque<BeatTimingAnchor>(12)
    private val running = AtomicBoolean(false)

    @Volatile
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var workerThread: Thread? = null

    private val voiceCache: Map<Pair<MetronomeTimbre, Boolean>, ShortArray> = buildMap {
        MetronomeTimbre.entries.forEach { t ->
            put(t to false, MetronomeSoundSynthesizer.synthesizeClick(t, isAccent = false, sampleRate = sampleRate))
            put(t to true, MetronomeSoundSynthesizer.synthesizeClick(t, isAccent = true, sampleRate = sampleRate))
        }
    }

    fun updateConfig(
        bpm: Int,
        beatsPerMeasure: Int,
        timbre: MetronomeTimbre,
        volume: Float
    ) {
        configRef.set(
            Config(
                bpm = MetronomeEngineLogic.clampBpm(bpm),
                beatsPerMeasure = MetronomeEngineLogic.clampBeatsPerMeasure(beatsPerMeasure),
                timbre = timbre,
                volume = volume.coerceIn(0f, 1f)
            )
        )
    }

    fun start(onError: (String) -> Unit = {}) {
        if (running.getAndSet(true)) return

        synchronized(anchorLock) {
            anchorHistory.clear()
        }

        val thread = Thread({
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {
            }
            runPlaybackLoop(onError)
        }, "MetronomeAudioThread")
        workerThread = thread
        thread.start()
    }

    fun stop() {
        running.set(false)
        val t = workerThread
        workerThread = null
        try {
            t?.join(400L)
        } catch (_: InterruptedException) {
        }
        synchronized(anchorLock) {
            anchorHistory.clear()
        }
    }

    /**
     * Reads the hardware playback head to compute exact visual pendulum phase synced to acoustic output.
     */
    fun readPlaybackSnapshot(): MetronomePlaybackSnapshot {
        val isPlaying = running.get()
        val track = audioTrack
        if (!isPlaying || track == null) {
            return MetronomePlaybackSnapshot(isPlaying = isPlaying)
        }

        val headSample = try {
            track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        } catch (_: Throwable) {
            0L
        }

        val activeAnchor: BeatTimingAnchor? = synchronized(anchorLock) {
            if (anchorHistory.isEmpty()) {
                null
            } else {
                var matched: BeatTimingAnchor? = null
                for (item in anchorHistory) {
                    if (item.beatStartSample <= headSample) {
                        matched = item
                    } else {
                        break
                    }
                }
                matched ?: anchorHistory.first()
            }
        }

        if (activeAnchor == null) {
            return MetronomePlaybackSnapshot(isPlaying = true)
        }

        val period = activeAnchor.beatPeriodSamples.coerceAtLeast(1.0)
        val progress = ((headSample - activeAnchor.beatStartSample).toDouble() / period).coerceIn(0.0, 0.999)
        val continuousPhase = activeAnchor.beatZeroBasedIndex.toDouble() + progress

        return MetronomePlaybackSnapshot(
            isPlaying = true,
            totalBeatCount = activeAnchor.beatZeroBasedIndex + 1L,
            currentBeatInMeasure = activeAnchor.beatInMeasure,
            isAccent = activeAnchor.isAccent,
            continuousPhase = continuousPhase
        )
    }

    private fun runPlaybackLoop(onError: (String) -> Unit) {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufBytes <= 0) {
            running.set(false)
            onError("无法初始化音频输出缓冲区")
            return
        }

        val bufferBytes = max(minBufBytes, 4096)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = try {
            val builder = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            builder.build()
        } catch (t: Throwable) {
            running.set(false)
            onError("创建节拍器音频轨失败：${t.message}")
            return
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            running.set(false)
            onError("音频设备初始化失败")
            return
        }

        audioTrack = track
        val chunkSamples = 512
        val outChunk = ShortArray(chunkSamples)
        val activeVoices = ArrayList<ActiveVoice>(4)

        var totalSamplesWritten = 0L
        var samplesUntilNextBeat = 0.0
        var totalBeatIndex = 0L
        var measureCursor = 0L
        var lastBeatsPerMeasure = configRef.get().beatsPerMeasure

        try {
            track.play()

            while (running.get()) {
                val cfg = configRef.get()
                if (cfg.beatsPerMeasure != lastBeatsPerMeasure) {
                    lastBeatsPerMeasure = cfg.beatsPerMeasure
                    measureCursor = 0L
                }

                val periodSamples = MetronomeEngineLogic.samplesPerBeat(cfg.bpm, sampleRate)

                for (i in 0 until chunkSamples) {
                    if (samplesUntilNextBeat <= 0.0) {
                        val beatInCycle = MetronomeEngineLogic.beatInMeasure(measureCursor, cfg.beatsPerMeasure)
                        val isAccent = MetronomeEngineLogic.isAccentBeat(beatInCycle, cfg.beatsPerMeasure)
                        val pcm = voiceCache[cfg.timbre to isAccent]
                            ?: voiceCache[MetronomeTimbre.MECHANICAL_WOOD to false]!!
                        activeVoices.add(ActiveVoice(pcm = pcm, cursor = 0))

                        val anchor = BeatTimingAnchor(
                            beatZeroBasedIndex = totalBeatIndex,
                            beatStartSample = totalSamplesWritten + i.toLong(),
                            beatPeriodSamples = periodSamples,
                            beatInMeasure = beatInCycle,
                            isAccent = isAccent
                        )
                        synchronized(anchorLock) {
                            if (anchorHistory.size >= 10) {
                                anchorHistory.removeFirst()
                            }
                            anchorHistory.addLast(anchor)
                        }

                        totalBeatIndex++
                        measureCursor++
                        samplesUntilNextBeat += periodSamples
                    }

                    var mix = 0
                    var vIdx = activeVoices.size - 1
                    while (vIdx >= 0) {
                        val voice = activeVoices[vIdx]
                        if (voice.cursor < voice.pcm.size) {
                            mix += voice.pcm[voice.cursor].toInt()
                            voice.cursor++
                        }
                        if (voice.cursor >= voice.pcm.size) {
                            activeVoices.removeAt(vIdx)
                        }
                        vIdx--
                    }

                    val scaled = (mix.toFloat() * cfg.volume).toInt().coerceIn(-32768, 32767)
                    outChunk[i] = scaled.toShort()
                    samplesUntilNextBeat -= 1.0
                }

                totalSamplesWritten += chunkSamples.toLong()
                val written = track.write(outChunk, 0, chunkSamples, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    onError("节拍器音频输出中断 (错误码 $written)")
                    break
                }
            }
        } catch (t: Throwable) {
            if (running.get()) {
                onError("节拍器运行异常：${t.message}")
            }
        } finally {
            audioTrack = null
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                }
                track.stop()
            } catch (_: Throwable) {
            }
            track.release()
            running.set(false)
        }
    }
}
