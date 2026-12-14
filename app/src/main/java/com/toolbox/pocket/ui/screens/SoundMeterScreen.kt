package com.toolbox.pocket.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.toolbox.pocket.SoundUiState
import com.toolbox.pocket.core.sound.SoundLevelCalculator
import com.toolbox.pocket.core.sound.TimeWeighting
import com.toolbox.pocket.core.sound.WeightingMode
import com.toolbox.pocket.hardware.AudioFrameSample
import com.toolbox.pocket.hardware.AudioLevelEngine
import com.toolbox.pocket.ui.components.ArcGauge
import com.toolbox.pocket.ui.components.InstrumentCard
import com.toolbox.pocket.ui.components.MetricTile
import com.toolbox.pocket.ui.components.PermissionRequiredCard
import com.toolbox.pocket.ui.components.RealtimeLineChart
import com.toolbox.pocket.ui.theme.TabularDisplayStyle
import com.toolbox.pocket.ui.theme.ToolboxColors

@Composable
fun SoundMeterScreen(
    state: SoundUiState,
    hasMicHardware: Boolean,
    onFrame: (AudioFrameSample) -> Unit,
    onAudioError: (String?) -> Unit,
    onTogglePause: () -> Unit,
    onSetWeighting: (WeightingMode) -> Unit,
    onSetTimeWeighting: (TimeWeighting) -> Unit,
    onSetRawInput: (Boolean) -> Unit,
    onSetCalibrationOffset: (Double) -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioEngine = remember { AudioLevelEngine(context) }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
    }

    val currentWeighting by rememberUpdatedState(state.weightingMode)
    val currentTimeWeighting by rememberUpdatedState(state.timeWeighting)
    val currentCalibration by rememberUpdatedState(state.calibrationOffsetDb)
    val currentOnFrame by rememberUpdatedState(onFrame)
    val currentOnError by rememberUpdatedState(onAudioError)

    LaunchedEffect(hasAudioPermission, hasMicHardware, state.isPaused, state.useRawInput, lifecycleOwner) {
        if (!hasAudioPermission || !hasMicHardware || state.isPaused) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            audioEngine.streamLevels(
                useRawInput = state.useRawInput,
                weightingProvider = { currentWeighting },
                timeWeightingProvider = { currentTimeWeighting },
                calibrationOffsetProvider = { currentCalibration }
            ).collect { result ->
                result.onSuccess { sample ->
                    currentOnFrame(sample)
                }.onFailure { err ->
                    currentOnError(err.message ?: "麦克风读取失败")
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("麦克风分贝仪", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = state.weightingMode.fullLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!hasMicHardware) {
            item {
                PermissionRequiredCard(
                    icon = Icons.Rounded.Mic,
                    title = "当前设备未检测到麦克风",
                    description = "分贝仪需要调用设备麦克风实时采集 PCM 声波样本。",
                    accentColor = ToolboxColors.SoundEmerald,
                    primaryButtonLabel = "我知道了",
                    onPrimaryClick = {}
                )
            }
            return@LazyColumn
        }

        if (!hasAudioPermission) {
            item {
                PermissionRequiredCard(
                    icon = Icons.Rounded.Mic,
                    title = "需要麦克风录音权限",
                    description = "仅在本地实时计算声音的 RMS 能量与 A 计权分贝值，不会录音保存或上传任何音频数据。",
                    accentColor = ToolboxColors.SoundEmerald,
                    primaryButtonLabel = "授予麦克风权限",
                    onPrimaryClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    secondaryButtonLabel = "前往系统设置",
                    onSecondaryClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    }
                )
            }
            return@LazyColumn
        }

        if (state.audioError != null) {
            item {
                InstrumentCard(borderColor = ToolboxColors.DangerRed.copy(alpha = 0.5f)) {
                    Text(
                        text = state.audioError,
                        color = ToolboxColors.DangerRed,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // Arc Gauge Hero Card
        item {
            val db = state.currentDb ?: 0.0
            val noiseClass = SoundLevelCalculator.classifyNoise(db)
            val gaugeAccent = when (noiseClass.tier) {
                0, 1 -> ToolboxColors.SoundEmerald
                2 -> ToolboxColors.SkyAccent
                3 -> ToolboxColors.LightAmber
                4 -> ToolboxColors.WarningOrange
                else -> ToolboxColors.DangerRed
            }

            InstrumentCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = gaugeAccent.copy(alpha = 0.4f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArcGauge(
                        value = db.toFloat(),
                        minValue = 20f,
                        maxValue = 120f,
                        primaryText = if (state.currentDb != null) String.format("%.1f", db) else "--",
                        unitText = state.weightingMode.shortLabel,
                        badgeText = if (state.isPaused) "已暂停 · ${noiseClass.title}" else noiseClass.title,
                        accentColor = gaugeAccent,
                        peakValue = state.peakHoldDb?.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(225.dp)
                    )

                    Text(
                        text = noiseClass.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "最小",
                            value = state.minDb?.let { String.format("%.1f", it) } ?: "--",
                            accentColor = ToolboxColors.SoundEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "等效均值 Leq",
                            value = state.leqDb?.let { String.format("%.1f", it) } ?: "--",
                            accentColor = ToolboxColors.SkyAccent,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "最大",
                            value = state.maxDb?.let { String.format("%.1f", it) } ?: "--",
                            accentColor = ToolboxColors.WarningOrange,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "峰值保持",
                            value = state.peakHoldDb?.let { String.format("%.1f", it) } ?: "--",
                            accentColor = ToolboxColors.ThermalCoral,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Controls card
        item {
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onTogglePause,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isPaused) ToolboxColors.SoundEmerald else ToolboxColors.SkyAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = Color(0xFF0B1120)
                            )
                            Text(
                                text = if (state.isPaused) "继续检测" else "暂停定格",
                                color = Color(0xFF0B1120),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = onResetStats,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "重置统计", modifier = Modifier.size(18.dp))
                            Text("重置极值", modifier = Modifier.padding(start = 6.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WeightingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.weightingMode == mode,
                                onClick = { onSetWeighting(mode) },
                                label = { Text(mode.shortLabel) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TimeWeighting.entries.forEach { tw ->
                            FilterChip(
                                selected = state.timeWeighting == tw,
                                onClick = { onSetTimeWeighting(tw) },
                                label = { Text(tw.label, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !state.useRawInput,
                            onClick = { onSetRawInput(false) },
                            label = { Text("常规麦克风 (MIC)", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = state.useRawInput,
                            onClick = { onSetRawInput(true) },
                            label = { Text("原始低增益 (RAW)", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Realtime waveform chart
        item {
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("分贝时序曲线", style = MaterialTheme.typography.titleMedium)
                    RealtimeLineChart(
                        values = state.history,
                        accentColor = ToolboxColors.SoundEmerald,
                        unit = state.weightingMode.shortLabel,
                        fixedMin = 20f,
                        fixedMax = 115f
                    )
                }
            }
        }

        // Calibration & reference card
        item {
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "麦克风校准补偿：${String.format("%+.1f dB", state.calibrationOffsetDb)}",
                            style = TabularDisplayStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = state.dbfs?.let { String.format("原始 %.1f dBFS", it) } ?: "",
                            style = TabularDisplayStyle.copy(
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }

                    Slider(
                        value = state.calibrationOffsetDb.toFloat(),
                        onValueChange = { onSetCalibrationOffset(it.toDouble()) },
                        valueRange = -20f..20f,
                        colors = SliderDefaults.colors(
                            thumbColor = ToolboxColors.SoundEmerald,
                            activeTrackColor = ToolboxColors.SoundEmerald
                        )
                    )

                    Text(
                        text = "噪声参考标尺：30 dB 深夜卧室 · 45 dB 安静图书馆 · 60 dB 正常交谈 · 75 dB 临街车流 · 90 dB+ 需注意听力防护。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
