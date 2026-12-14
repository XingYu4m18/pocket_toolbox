package com.toolbox.pocket.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.toolbox.pocket.LightUiState
import com.toolbox.pocket.core.light.LightEstimator
import com.toolbox.pocket.core.light.MeteringMode
import com.toolbox.pocket.hardware.CameraLightAnalyzer
import com.toolbox.pocket.hardware.CameraLightFrame
import com.toolbox.pocket.ui.components.InstrumentCard
import com.toolbox.pocket.ui.components.MetricTile
import com.toolbox.pocket.ui.components.PermissionRequiredCard
import com.toolbox.pocket.ui.components.RealtimeLineChart
import com.toolbox.pocket.ui.theme.TabularDisplayStyle
import com.toolbox.pocket.ui.theme.ToolboxColors
import java.util.concurrent.Executors

@Composable
fun LightMeterScreen(
    state: LightUiState,
    hasCameraHardware: Boolean,
    onFrame: (CameraLightFrame) -> Unit,
    onCameraError: (String?) -> Unit,
    onTogglePause: () -> Unit,
    onToggleFacing: () -> Unit,
    onSetMeteringMode: (MeteringMode) -> Unit,
    onSetCalibration: (Double) -> Unit,
    onAlignToSensor: () -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("摄像头光强仪", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = state.latestMeasurement?.source?.label ?: "APEX 曝光 + Y 亮度物理测算",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.hardwareLightSensorLux != null) {
                    Box(
                        modifier = Modifier
                            .background(
                                ToolboxColors.LightAmber.copy(alpha = 0.14f),
                                RoundedCornerShape(999.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "光感参考 ${String.format("%.0f", state.hardwareLightSensorLux)} lx",
                            style = TabularDisplayStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ToolboxColors.LightAmber
                            )
                        )
                    }
                }
            }
        }

        if (!hasCameraHardware) {
            item {
                PermissionRequiredCard(
                    icon = Icons.Rounded.CameraAlt,
                    title = "当前设备未检测到可用摄像头",
                    description = "光强仪需要调用相机成像传感器读取曝光参数与画面亮度。",
                    accentColor = ToolboxColors.LightAmber,
                    primaryButtonLabel = "我知道了",
                    onPrimaryClick = {}
                )
            }
            return@LazyColumn
        }

        if (!hasCameraPermission) {
            item {
                PermissionRequiredCard(
                    icon = Icons.Rounded.CameraAlt,
                    title = "需要摄像头权限",
                    description = "请授予相机权限，百宝箱将通过实时画面亮度及曝光参数（快门、ISO、光圈）换算环境照度（Lux）。",
                    accentColor = ToolboxColors.LightAmber,
                    primaryButtonLabel = "授予摄像头权限",
                    onPrimaryClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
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

        // Camera preview viewport + metering reticle
        item {
            CameraLightPreviewCard(
                isFrontCamera = state.isFrontCamera,
                isPaused = state.isPaused,
                meteringMode = state.meteringMode,
                calibrationFactor = state.calibrationFactor,
                onFrame = onFrame,
                onError = onCameraError
            )
        }

        if (state.cameraError != null) {
            item {
                InstrumentCard(borderColor = ToolboxColors.DangerRed.copy(alpha = 0.5f)) {
                    Text(
                        text = state.cameraError,
                        color = ToolboxColors.DangerRed,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // Primary Lux readout card
        item {
            val lux = state.smoothedLux ?: 0.0
            val classification = state.latestMeasurement?.classification
            val accent = when (classification?.tier ?: 0) {
                0, 1 -> ToolboxColors.CoolBlue
                2, 3 -> ToolboxColors.SoundEmerald
                4, 5 -> ToolboxColors.LightAmber
                else -> ToolboxColors.WarningOrange
            }

            InstrumentCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = accent.copy(alpha = 0.4f)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "实时照度 (Illuminance)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = formatLuxValue(lux),
                                    style = TabularDisplayStyle.copy(
                                        fontSize = 42.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                                Text(
                                    text = "lx",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accent,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }

                        if (classification != null) {
                            Box(
                                modifier = Modifier
                                    .background(accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = classification.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = accent
                                )
                            }
                        }
                    }

                    if (classification != null) {
                        Text(
                            text = classification.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (state.latestMeasurement?.isClippedHigh == true) {
                        Text(
                            text = "提示：画面已接近高光过曝饱和，极强光下建议微调角度或远离直射光源。",
                            style = MaterialTheme.typography.labelSmall,
                            color = ToolboxColors.WarningOrange
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "最低",
                            value = state.minLux?.let { "${formatLuxValue(it)} lx" } ?: "--",
                            accentColor = ToolboxColors.CoolBlue,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "平均",
                            value = state.avgLux?.let { "${formatLuxValue(it)} lx" } ?: "--",
                            accentColor = ToolboxColors.SoundEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "最高",
                            value = state.maxLux?.let { "${formatLuxValue(it)} lx" } ?: "--",
                            accentColor = ToolboxColors.LightAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Control buttons & metering mode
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
                                containerColor = if (state.isPaused) ToolboxColors.SoundEmerald else ToolboxColors.LightAmber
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
                                text = if (state.isPaused) "继续测量" else "暂停定格",
                                color = Color(0xFF0B1120),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }

                        FilledTonalButton(
                            onClick = onToggleFacing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Cameraswitch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (state.isFrontCamera) "切回后置" else "切到前置",
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = onResetStats,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "重置")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MeteringMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.meteringMode == mode,
                                onClick = { onSetMeteringMode(mode) },
                                label = { Text(mode.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (mode == MeteringMode.CENTER_SPOT) {
                                            Icons.Rounded.CenterFocusStrong
                                        } else {
                                            Icons.Rounded.WbSunny
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Realtime chart
        item {
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("照度波动趋势", style = MaterialTheme.typography.titleMedium)
                    RealtimeLineChart(
                        values = state.history,
                        accentColor = ToolboxColors.LightAmber,
                        unit = "lx"
                    )
                }
            }
        }

        // Camera exposure breakdown + calibration
        item {
            val exp = state.latestExposure
            val meas = state.latestMeasurement
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("相机曝光参数与校准", style = MaterialTheme.typography.titleMedium)
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "快门",
                            value = LightEstimator.formatShutterSpeed(exp.exposureTimeNs),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "ISO",
                            value = exp.iso?.toString() ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "光圈",
                            value = exp.aperture?.let { String.format("f/%.1f", it) } ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "EV₁₀₀",
                            value = meas?.ev100?.let { String.format("%.1f", it) } ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "校准系数：${String.format("%.2fx", state.calibrationFactor)}",
                            style = TabularDisplayStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        if (state.hardwareLightSensorLux != null) {
                            OutlinedButton(
                                onClick = onAlignToSensor,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("一键对齐环境光传感器", fontSize = 12.sp)
                            }
                        }
                    }

                    Slider(
                        value = state.calibrationFactor.toFloat(),
                        onValueChange = { onSetCalibration(it.toDouble()) },
                        valueRange = 0.2f..4.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = ToolboxColors.LightAmber,
                            activeTrackColor = ToolboxColors.LightAmber
                        )
                    )

                    Text(
                        text = "提示：不同手机镜头透光率与测光偏好存在差异，可使用“前置镜头朝上”测环境光或对准标准照度源微调校准系数。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraLightPreviewCard(
    isFrontCamera: Boolean,
    isPaused: Boolean,
    meteringMode: MeteringMode,
    calibrationFactor: Double,
    onFrame: (CameraLightFrame) -> Unit,
    onError: (String?) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentMode by rememberUpdatedState(meteringMode)
    val currentCalibration by rememberUpdatedState(calibrationFactor)
    val currentOnFrame by rememberUpdatedState(onFrame)
    val currentOnError by rememberUpdatedState(onError)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        CameraLightAnalyzer(
            meteringModeProvider = { currentMode },
            calibrationProvider = { currentCalibration },
            onMeasurement = { frame -> currentOnFrame(frame) }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
        }
    }

    DisposableEffect(isFrontCamera, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            try {
                val cameraProvider = providerFuture.get()
                boundProvider = cameraProvider
                cameraProvider.unbindAll()

                val selector = if (isFrontCamera && cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val analysisBuilder = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                analyzer.attachToBuilder(analysisBuilder)

                val analysis = analysisBuilder.build().also {
                    it.setAnalyzer(analyzerExecutor, analyzer)
                }

                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    analysis
                )
                analyzer.attachCameraInfo(camera)
                currentOnError(null)
            } catch (t: Throwable) {
                currentOnError("打开摄像头失败：${t.message ?: "未知异常"}")
            }
        }

        providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            boundProvider?.unbindAll()
        }
    }

    InstrumentCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = ToolboxColors.LightAmber.copy(alpha = 0.35f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(20.dp))
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Reticle overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                if (meteringMode == MeteringMode.CENTER_SPOT) {
                    val boxW = size.width * 0.28f
                    val boxH = size.height * 0.28f
                    drawRect(
                        color = ToolboxColors.LightAmber,
                        topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                        size = Size(boxW, boxH),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = ToolboxColors.LightAmber,
                        radius = 4.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                } else {
                    drawRect(
                        color = Color.White.copy(alpha = 0.35f),
                        topLeft = Offset(16.dp.toPx(), 16.dp.toPx()),
                        size = Size(size.width - 32.dp.toPx(), size.height - 32.dp.toPx()),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }

            // Status pill on top-left
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .background(Color(0xAA0B1120), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${if (isFrontCamera) "前置镜头" else "后置镜头"} · ${meteringMode.label}${if (isPaused) " · 已定格" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}

private fun formatLuxValue(lux: Double): String = when {
    lux >= 10_000.0 -> String.format("%.0f", lux)
    lux >= 100.0 -> String.format("%.0f", lux)
    lux >= 10.0 -> String.format("%.1f", lux)
    else -> String.format("%.2f", lux)
}
