package com.toolbox.pocket.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import com.toolbox.pocket.core.sound.AWeightingFilter
import com.toolbox.pocket.core.sound.SoundLevelCalculator
import com.toolbox.pocket.core.sound.TimeWeighting
import com.toolbox.pocket.core.sound.WeightingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlin.math.max

data class AudioFrameSample(
    val instantDb: Double,
    val dbfs: Double,
    val rmsNormalized: Double,
    val dtSeconds: Double,
    val sampleRate: Int,
    val timeWeighting: TimeWeighting
)

class AudioLevelEngine(private val context: Context) {

    fun isUnprocessedSupported(): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
    }

    @SuppressLint("MissingPermission")
    fun streamLevels(
        useRawInput: Boolean,
        weightingProvider: () -> WeightingMode,
        timeWeightingProvider: () -> TimeWeighting,
        calibrationOffsetProvider: () -> Double
    ): Flow<Result<AudioFrameSample>> = flow {
        val sampleRate = 44100
        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufBytes <= 0) {
            emit(Result.failure(IllegalStateException("无法获取麦克风缓冲区配置")))
            return@flow
        }

        val chunkSamples = 2048
        val bufferBytes = max(minBufBytes * 2, chunkSamples * 2 * 2)
        val audioSource = when {
            useRawInput && isUnprocessedSupported() -> MediaRecorder.AudioSource.UNPROCESSED
            useRawInput -> MediaRecorder.AudioSource.VOICE_RECOGNITION
            else -> MediaRecorder.AudioSource.MIC
        }

        val recorder = try {
            AudioRecord(
                audioSource,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes
            )
        } catch (se: SecurityException) {
            emit(Result.failure(IllegalStateException("缺少麦克风录音权限")))
            return@flow
        } catch (t: Throwable) {
            emit(Result.failure(IllegalStateException("初始化音频录制失败: ${t.message}")))
            return@flow
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            emit(Result.failure(IllegalStateException("麦克风初始化失败，可能正被其他应用占用")))
            return@flow
        }

        val pcmBuffer = ShortArray(chunkSamples)
        val aFilter = AWeightingFilter(sampleRate)

        try {
            recorder.startRecording()
            var lastTimeNs = System.nanoTime()

            // Discard initial transient buffer so filter and hardware settle cleanly
            recorder.read(pcmBuffer, 0, pcmBuffer.size)

            while (currentCoroutineContext().isActive) {
                val readCount = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                if (readCount > 0) {
                    val nowNs = System.nanoTime()
                    val dtSec = ((nowNs - lastTimeNs) / 1_000_000_000.0).coerceIn(0.01, 0.5)
                    lastTimeNs = nowNs

                    val weighting = weightingProvider()
                    val filter = if (weighting == WeightingMode.A_WEIGHTED) aFilter else null
                    val rms = SoundLevelCalculator.computeNormalizedRms(pcmBuffer, readCount, filter)
                    val dbfs = SoundLevelCalculator.rmsToDbfs(rms)
                    val spl = SoundLevelCalculator.dbfsToSpl(
                        dbfs = dbfs,
                        userCalibrationDb = calibrationOffsetProvider()
                    )

                    emit(
                        Result.success(
                            AudioFrameSample(
                                instantDb = spl,
                                dbfs = dbfs,
                                rmsNormalized = rms,
                                dtSeconds = dtSec,
                                sampleRate = sampleRate,
                                timeWeighting = timeWeightingProvider()
                            )
                        )
                    )
                } else if (readCount < 0) {
                    emit(Result.failure(IllegalStateException("音频读取异常 (错误码 $readCount)")))
                    break
                }
            }
        } catch (se: SecurityException) {
            emit(Result.failure(IllegalStateException("麦克风权限已被系统收回")))
        } catch (t: Throwable) {
            emit(Result.failure(IllegalStateException("音频采集中断: ${t.message}")))
        } finally {
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            } catch (_: Throwable) {
            }
            recorder.release()
        }
    }.flowOn(Dispatchers.IO)
}
