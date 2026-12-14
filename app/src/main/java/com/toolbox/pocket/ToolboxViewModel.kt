package com.toolbox.pocket

import android.app.Application
import android.hardware.Sensor
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.toolbox.pocket.core.light.ExposureMetadata
import com.toolbox.pocket.core.light.LightEstimationSource
import com.toolbox.pocket.core.light.LightMeasurement
import com.toolbox.pocket.core.light.MeteringMode
import com.toolbox.pocket.core.metronome.MetronomeEngineLogic
import com.toolbox.pocket.core.metronome.MetronomeTimbre
import com.toolbox.pocket.core.metronome.TapTempoTracker
import com.toolbox.pocket.core.sound.SoundLevelCalculator
import com.toolbox.pocket.core.sound.TimeWeighting
import com.toolbox.pocket.core.sound.WeightingMode
import com.toolbox.pocket.core.thermal.ApparentTempMethod
import com.toolbox.pocket.core.thermal.ThermalCalculator
import com.toolbox.pocket.core.thermal.ThermalResult
import com.toolbox.pocket.hardware.AudioFrameSample
import com.toolbox.pocket.hardware.CameraLightFrame
import com.toolbox.pocket.hardware.DeviceCapabilities
import com.toolbox.pocket.hardware.DeviceSensorProbe
import com.toolbox.pocket.hardware.MetronomeAudioEngine
import com.toolbox.pocket.hardware.MetronomePlaybackSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ToolboxTab(val label: String) {
    OVERVIEW("百宝箱"),
    LIGHT("光强仪"),
    SOUND("分贝仪"),
    THERMAL("体感温"),
    METRONOME("节拍器")
}

data class LightUiState(
    val isPaused: Boolean = false,
    val isFrontCamera: Boolean = false,
    val meteringMode: MeteringMode = MeteringMode.FULL_FRAME,
    val calibrationFactor: Double = 1.0,
    val smoothedLux: Double? = null,
    val minLux: Double? = null,
    val maxLux: Double? = null,
    val avgLux: Double? = null,
    val sampleCount: Int = 0,
    val history: List<Float> = emptyList(),
    val latestMeasurement: LightMeasurement? = null,
    val latestExposure: ExposureMetadata = ExposureMetadata(),
    val hardwareLightSensorLux: Float? = null,
    val cameraError: String? = null
)

data class SoundUiState(
    val isPaused: Boolean = false,
    val weightingMode: WeightingMode = WeightingMode.A_WEIGHTED,
    val timeWeighting: TimeWeighting = TimeWeighting.FAST,
    val useRawInput: Boolean = false,
    val calibrationOffsetDb: Double = 0.0,
    val currentDb: Double? = null,
    val dbfs: Double? = null,
    val minDb: Double? = null,
    val maxDb: Double? = null,
    val leqDb: Double? = null,
    val peakHoldDb: Double? = null,
    val history: List<Float> = emptyList(),
    val audioError: String? = null
)

data class ThermalUiState(
    val ambientTempC: Double = 26.0,
    val relativeHumidity: Double = 60.0,
    val windSpeedMs: Double = 0.0,
    val useFahrenheit: Boolean = false,
    val method: ApparentTempMethod = ApparentTempMethod.STEADMAN_AT,
    val result: ThermalResult = ThermalCalculator.calculate(26.0, 60.0, 0.0, ApparentTempMethod.STEADMAN_AT),
    val hardwareTempC: Float? = null,
    val hardwareHumidity: Float? = null
)

data class MetronomeUiState(
    val isPlaying: Boolean = false,
    val bpm: Int = MetronomeEngineLogic.DEFAULT_BPM,
    val beatsPerMeasure: Int = 4,
    val lastFiniteBeats: Int = 4,
    val timbre: MetronomeTimbre = MetronomeTimbre.MECHANICAL_WOOD,
    val volume: Float = 0.9f,
    val errorMessage: String? = null
)

class ToolboxViewModel(application: Application) : AndroidViewModel(application) {

    val capabilities: DeviceCapabilities = DeviceSensorProbe.inspect(application)

    private val _selectedTab = MutableStateFlow(ToolboxTab.OVERVIEW)
    val selectedTab: StateFlow<ToolboxTab> = _selectedTab.asStateFlow()

    private val _lightState = MutableStateFlow(LightUiState())
    val lightState: StateFlow<LightUiState> = _lightState.asStateFlow()

    private val _soundState = MutableStateFlow(SoundUiState())
    val soundState: StateFlow<SoundUiState> = _soundState.asStateFlow()

    private val _thermalState = MutableStateFlow(ThermalUiState())
    val thermalState: StateFlow<ThermalUiState> = _thermalState.asStateFlow()

    private val _metronomeState = MutableStateFlow(MetronomeUiState())
    val metronomeState: StateFlow<MetronomeUiState> = _metronomeState.asStateFlow()

    private val metronomeEngine = MetronomeAudioEngine()
    private val tapTempoTracker = TapTempoTracker()

    private var luxSum = 0.0
    private val dbSamplesForLeq = ArrayDeque<Double>(300)
    private var lastPeakTimeMs = 0L

    init {
        if (capabilities.hasLightSensor) {
            viewModelScope.launch {
                DeviceSensorProbe.observeSensor(application, Sensor.TYPE_LIGHT).collect { lux ->
                    _lightState.update { it.copy(hardwareLightSensorLux = lux) }
                }
            }
        }
        if (capabilities.hasAmbientTempSensor) {
            viewModelScope.launch {
                DeviceSensorProbe.observeSensor(application, Sensor.TYPE_AMBIENT_TEMPERATURE).collect { t ->
                    _thermalState.update { it.copy(hardwareTempC = t) }
                }
            }
        }
        if (capabilities.hasHumiditySensor) {
            viewModelScope.launch {
                DeviceSensorProbe.observeSensor(application, Sensor.TYPE_RELATIVE_HUMIDITY).collect { rh ->
                    _thermalState.update { it.copy(hardwareHumidity = rh) }
                }
            }
        }
    }

    fun selectTab(tab: ToolboxTab) {
        if (tab == ToolboxTab.SOUND && _metronomeState.value.isPlaying) {
            stopMetronome()
        }
        _selectedTab.value = tab
    }

    // --- Light Meter actions ---

    fun onCameraLightFrame(frame: CameraLightFrame) {
        val current = _lightState.value
        if (current.isPaused) return

        val rawLux = frame.measurement.lux
        val prev = current.smoothedLux
        val smoothed = if (prev == null) rawLux else prev * 0.70 + rawLux * 0.30

        luxSum += smoothed
        val newCount = current.sampleCount + 1
        val newHistory = (current.history + smoothed.toFloat()).takeLast(60)

        _lightState.update {
            it.copy(
                smoothedLux = smoothed,
                minLux = minOf(it.minLux ?: smoothed, smoothed),
                maxLux = maxOf(it.maxLux ?: smoothed, smoothed),
                avgLux = luxSum / newCount.toDouble(),
                sampleCount = newCount,
                history = newHistory,
                latestMeasurement = frame.measurement.copy(lux = smoothed),
                latestExposure = frame.exposure,
                cameraError = null
            )
        }
    }

    fun setCameraError(message: String?) {
        _lightState.update { it.copy(cameraError = message) }
    }

    fun toggleLightPause() {
        _lightState.update { it.copy(isPaused = !it.isPaused) }
    }

    fun toggleCameraFacing() {
        _lightState.update { it.copy(isFrontCamera = !it.isFrontCamera, smoothedLux = null) }
    }

    fun setMeteringMode(mode: MeteringMode) {
        _lightState.update { it.copy(meteringMode = mode) }
    }

    fun setLightCalibrationFactor(factor: Double) {
        _lightState.update { it.copy(calibrationFactor = factor.coerceIn(0.2, 5.0)) }
    }

    fun alignLightToHardwareSensor() {
        val state = _lightState.value
        val hwLux = state.hardwareLightSensorLux?.toDouble() ?: return
        val currentLux = state.smoothedLux ?: return
        if (hwLux > 0.5 && currentLux > 0.5) {
            val uncalibrated = currentLux / state.calibrationFactor
            val aligned = (hwLux / uncalibrated).coerceIn(0.2, 5.0)
            _lightState.update { it.copy(calibrationFactor = aligned) }
        }
    }

    fun resetLightStats() {
        luxSum = 0.0
        _lightState.update {
            it.copy(
                minLux = it.smoothedLux,
                maxLux = it.smoothedLux,
                avgLux = it.smoothedLux,
                sampleCount = if (it.smoothedLux != null) 1 else 0,
                history = emptyList()
            )
        }
    }

    // --- Sound Meter actions ---

    fun onAudioFrame(sample: AudioFrameSample) {
        val state = _soundState.value
        if (state.isPaused) return

        val smoothed = SoundLevelCalculator.applyTimeWeighting(
            previousDb = state.currentDb,
            instantDb = sample.instantDb,
            dtSeconds = sample.dtSeconds,
            timeWeighting = state.timeWeighting
        )

        if (dbSamplesForLeq.size >= 300) {
            dbSamplesForLeq.removeFirst()
        }
        dbSamplesForLeq.addLast(smoothed)
        val leq = SoundLevelCalculator.computeLeq(dbSamplesForLeq.toList())

        val now = System.currentTimeMillis()
        val currentPeak = state.peakHoldDb
        val peakExpired = (now - lastPeakTimeMs) > 2200L
        val nextPeak = when {
            currentPeak == null || peakExpired || smoothed >= currentPeak -> {
                lastPeakTimeMs = now
                smoothed
            }
            else -> currentPeak
        }

        val newHistory = (state.history + smoothed.toFloat()).takeLast(70)

        _soundState.update {
            it.copy(
                currentDb = smoothed,
                dbfs = sample.dbfs,
                minDb = minOf(it.minDb ?: smoothed, smoothed),
                maxDb = maxOf(it.maxDb ?: smoothed, smoothed),
                leqDb = leq,
                peakHoldDb = nextPeak,
                history = newHistory,
                audioError = null
            )
        }
    }

    fun setAudioError(message: String?) {
        _soundState.update { it.copy(audioError = message) }
    }

    fun toggleSoundPause() {
        _soundState.update { it.copy(isPaused = !it.isPaused) }
    }

    fun setWeightingMode(mode: WeightingMode) {
        _soundState.update { it.copy(weightingMode = mode) }
    }

    fun setTimeWeighting(tw: TimeWeighting) {
        _soundState.update { it.copy(timeWeighting = tw) }
    }

    fun setUseRawInput(useRaw: Boolean) {
        _soundState.update { it.copy(useRawInput = useRaw) }
    }

    fun setSoundCalibrationOffset(offsetDb: Double) {
        _soundState.update { it.copy(calibrationOffsetDb = offsetDb.coerceIn(-20.0, 20.0)) }
    }

    fun resetSoundStats() {
        dbSamplesForLeq.clear()
        lastPeakTimeMs = System.currentTimeMillis()
        _soundState.update {
            val cur = it.currentDb
            it.copy(
                minDb = cur,
                maxDb = cur,
                leqDb = cur,
                peakHoldDb = cur,
                history = emptyList()
            )
        }
    }

    // --- Thermal Calculator actions ---

    fun updateThermalInputs(
        tempC: Double = _thermalState.value.ambientTempC,
        humidity: Double = _thermalState.value.relativeHumidity,
        windMs: Double = _thermalState.value.windSpeedMs,
        method: ApparentTempMethod = _thermalState.value.method
    ) {
        val safeT = tempC.coerceIn(-40.0, 60.0)
        val safeRh = humidity.coerceIn(0.0, 100.0)
        val safeWind = windMs.coerceIn(0.0, 25.0)
        val res = ThermalCalculator.calculate(safeT, safeRh, safeWind, method)
        _thermalState.update {
            it.copy(
                ambientTempC = safeT,
                relativeHumidity = safeRh,
                windSpeedMs = safeWind,
                method = method,
                result = res
            )
        }
    }

    fun toggleFahrenheit() {
        _thermalState.update { it.copy(useFahrenheit = !it.useFahrenheit) }
    }

    fun applyHardwareThermalSensors() {
        val cur = _thermalState.value
        val t = cur.hardwareTempC?.toDouble() ?: cur.ambientTempC
        val rh = cur.hardwareHumidity?.toDouble() ?: cur.relativeHumidity
        updateThermalInputs(tempC = t, humidity = rh)
    }

    fun lightSourceLabel(): String {
        val src = _lightState.value.latestMeasurement?.source ?: return "待测"
        return if (src == LightEstimationSource.CAMERA_EXPOSURE) "摄像头曝光模型" else "亮度估算"
    }

    // --- Metronome actions ---

    private fun pushMetronomeConfig(state: MetronomeUiState) {
        metronomeEngine.updateConfig(
            bpm = state.bpm,
            beatsPerMeasure = state.beatsPerMeasure,
            timbre = state.timbre,
            volume = state.volume
        )
    }

    fun readMetronomePlaybackSnapshot(): MetronomePlaybackSnapshot {
        return metronomeEngine.readPlaybackSnapshot()
    }

    fun toggleMetronomePlay() {
        if (_metronomeState.value.isPlaying) {
            stopMetronome()
        } else {
            val st = _metronomeState.value
            pushMetronomeConfig(st)
            _metronomeState.update { it.copy(isPlaying = true, errorMessage = null) }
            metronomeEngine.start { err ->
                _metronomeState.update { it.copy(isPlaying = false, errorMessage = err) }
            }
        }
    }

    fun stopMetronome() {
        metronomeEngine.stop()
        _metronomeState.update { it.copy(isPlaying = false) }
    }

    fun setMetronomeBpm(bpm: Int) {
        val clamped = MetronomeEngineLogic.clampBpm(bpm)
        _metronomeState.update { cur ->
            val next = cur.copy(bpm = clamped)
            pushMetronomeConfig(next)
            next
        }
    }

    fun setMetronomeBeatsPerMeasure(beats: Int) {
        val clamped = MetronomeEngineLogic.clampBeatsPerMeasure(beats)
        _metronomeState.update { cur ->
            val next = cur.copy(
                beatsPerMeasure = clamped,
                lastFiniteBeats = if (clamped > 0) clamped else cur.lastFiniteBeats
            )
            pushMetronomeConfig(next)
            next
        }
    }

    fun toggleMetronomeInfiniteMode() {
        val cur = _metronomeState.value
        val target = if (cur.beatsPerMeasure == MetronomeEngineLogic.INFINITE_BEATS) {
            cur.lastFiniteBeats.coerceIn(
                MetronomeEngineLogic.MIN_FINITE_BEATS,
                MetronomeEngineLogic.MAX_FINITE_BEATS
            )
        } else {
            MetronomeEngineLogic.INFINITE_BEATS
        }
        setMetronomeBeatsPerMeasure(target)
    }

    fun setMetronomeTimbre(timbre: MetronomeTimbre) {
        _metronomeState.update { cur ->
            val next = cur.copy(timbre = timbre)
            pushMetronomeConfig(next)
            next
        }
    }

    fun setMetronomeVolume(volume: Float) {
        _metronomeState.update { cur ->
            val next = cur.copy(volume = volume.coerceIn(0.05f, 1.0f))
            pushMetronomeConfig(next)
            next
        }
    }

    fun recordTapTempo() {
        val detected = tapTempoTracker.recordTap(System.currentTimeMillis())
        if (detected != null) {
            setMetronomeBpm(detected)
        }
    }

    override fun onCleared() {
        metronomeEngine.stop()
        super.onCleared()
    }
}
