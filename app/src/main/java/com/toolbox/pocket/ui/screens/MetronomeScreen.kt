package com.toolbox.pocket.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toolbox.pocket.MetronomeUiState
import com.toolbox.pocket.core.metronome.MetronomeEngineLogic
import com.toolbox.pocket.core.metronome.MetronomeTimbre
import com.toolbox.pocket.hardware.MetronomePlaybackSnapshot
import com.toolbox.pocket.ui.components.InstrumentCard
import com.toolbox.pocket.ui.theme.TabularDisplayStyle
import com.toolbox.pocket.ui.theme.ToolboxColors
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val BPM_PRESETS = listOf(60, 72, 90, 108, 120, 140, 168, 200)
private val MEASURE_PRESETS = listOf(0, 2, 3, 4, 6)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetronomeScreen(
    state: MetronomeUiState,
    readPlaybackSnapshot: () -> MetronomePlaybackSnapshot,
    onTogglePlay: () -> Unit,
    onSetBpm: (Int) -> Unit,
    onSetBeatsPerMeasure: (Int) -> Unit,
    onToggleInfiniteMode: () -> Unit,
    onSetTimbre: (MetronomeTimbre) -> Unit,
    onSetVolume: (Float) -> Unit,
    onTapTempo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    DisposableEffect(state.isPlaying) {
        view.keepScreenOn = state.isPlaying
        onDispose {
            view.keepScreenOn = false
        }
    }

    var snapshot by remember { mutableStateOf(MetronomePlaybackSnapshot()) }
    LaunchedEffect(state.isPlaying) {
        if (!state.isPlaying) {
            snapshot = MetronomePlaybackSnapshot()
            return@LaunchedEffect
        }
        while (isActive) {
            withFrameNanos {
                snapshot = readPlaybackSnapshot()
            }
        }
    }

    var showBpmDialog by remember { mutableStateOf(false) }
    var bpmEditBuffer by remember { mutableStateOf("") }

    if (showBpmDialog) {
        AlertDialog(
            onDismissRequest = { showBpmDialog = false },
            title = { Text("输入目标速度 (${MetronomeEngineLogic.MIN_BPM}–${MetronomeEngineLogic.MAX_BPM} BPM)") },
            text = {
                OutlinedTextField(
                    value = bpmEditBuffer,
                    onValueChange = { bpmEditBuffer = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("BPM") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    bpmEditBuffer.toIntOrNull()?.let { onSetBpm(it) }
                    showBpmDialog = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showBpmDialog = false }) { Text("取消") }
            }
        )
    }

    val isInfinite = state.beatsPerMeasure == MetronomeEngineLogic.INFINITE_BEATS
    val marking = MetronomeEngineLogic.tempoMarking(state.bpm)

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
                    Text("机械节拍器", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = if (isInfinite) {
                            "${marking.italian} (${marking.chinese}) · 无限拍纯哒哒"
                        } else {
                            "${marking.italian} (${marking.chinese}) · ${state.beatsPerMeasure}/4 拍（首拍叮）"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isInfinite) ToolboxColors.MetronomeViolet.copy(alpha = 0.16f)
                            else ToolboxColors.BrassGold.copy(alpha = 0.16f)
                        )
                        .clickable(onClick = onToggleInfiniteMode)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isInfinite) Icons.Rounded.AllInclusive else Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (isInfinite) ToolboxColors.MetronomeViolet else ToolboxColors.BrassGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isInfinite) "无限拍 · 不叮" else "${state.beatsPerMeasure} 拍 · 有叮",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isInfinite) ToolboxColors.MetronomeViolet else ToolboxColors.BrassGold
                        )
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            item {
                InstrumentCard(borderColor = ToolboxColors.DangerRed.copy(alpha = 0.5f)) {
                    Text(
                        text = state.errorMessage,
                        color = ToolboxColors.DangerRed,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // Mechanical Pendulum Card
        item {
            MechanicalPendulumCard(
                bpm = state.bpm,
                beatsPerMeasure = state.beatsPerMeasure,
                snapshot = snapshot
            )
        }

        // BPM Display, Start/Stop, Steppers, Tap Tempo
        item {
            InstrumentCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = ToolboxColors.MetronomeViolet.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "速度 (Tempo)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        bpmEditBuffer = state.bpm.toString()
                                        showBpmDialog = true
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = state.bpm.toString(),
                                    style = TabularDisplayStyle.copy(
                                        fontSize = 46.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                                Text(
                                    text = "BPM",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ToolboxColors.MetronomeViolet,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "编辑 BPM",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(bottom = 11.dp)
                                        .size(16.dp)
                                )
                            }
                        }

                        Button(
                            onClick = onTogglePlay,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isPlaying) ToolboxColors.ThermalCoral else ToolboxColors.MetronomeViolet
                            ),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFF0B1120),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (state.isPlaying) "停止摆动" else "开始打拍",
                                color = Color(0xFF0B1120),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }

                    // Fine adjust & Tap Tempo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onSetBpm(state.bpm - 5) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text("-5", style = TabularDisplayStyle.copy(fontWeight = FontWeight.Bold))
                        }
                        FilledTonalIconButton(onClick = { onSetBpm(state.bpm - 1) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "减 1 BPM")
                        }

                        FilledTonalButton(
                            onClick = onTapTempo,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("点按测速", modifier = Modifier.padding(start = 6.dp), fontWeight = FontWeight.SemiBold)
                        }

                        FilledTonalIconButton(onClick = { onSetBpm(state.bpm + 1) }) {
                            Icon(Icons.Rounded.Add, contentDescription = "加 1 BPM")
                        }
                        OutlinedButton(
                            onClick = { onSetBpm(state.bpm + 5) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text("+5", style = TabularDisplayStyle.copy(fontWeight = FontWeight.Bold))
                        }
                    }

                    Slider(
                        value = state.bpm.toFloat(),
                        onValueChange = { onSetBpm(it.roundToInt()) },
                        valueRange = MetronomeEngineLogic.MIN_BPM.toFloat()..MetronomeEngineLogic.MAX_BPM.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = ToolboxColors.MetronomeViolet,
                            activeTrackColor = ToolboxColors.MetronomeViolet
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BPM_PRESETS.forEach { preset ->
                            SuggestionChip(
                                onClick = { onSetBpm(preset) },
                                label = {
                                    Text(
                                        text = "$preset",
                                        style = TabularDisplayStyle.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Beats Per Measure & Infinite Mode Selector Card
        item {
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
                        Text("每小节节拍数与重音控制", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (isInfinite) "∞ 无限拍" else "${state.beatsPerMeasure} 拍/小节",
                            style = TabularDisplayStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isInfinite) ToolboxColors.MetronomeViolet else ToolboxColors.BrassGold
                            )
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MEASURE_PRESETS.forEach { count ->
                            val selected = state.beatsPerMeasure == count
                            FilterChip(
                                selected = selected,
                                onClick = { onSetBeatsPerMeasure(count) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (count == 0) Icons.Rounded.AllInclusive else Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(if (count == 0) "无限拍（不叮）" else "$count 拍")
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "自定义每小节拍数（2–12 拍）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val target = if (isInfinite) 4 else (state.beatsPerMeasure - 1).coerceAtLeast(2)
                                    onSetBeatsPerMeasure(target)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "减少拍数", modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = if (isInfinite) "∞" else "${state.beatsPerMeasure}",
                                style = TabularDisplayStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                modifier = Modifier.width(26.dp)
                            )
                            FilledTonalIconButton(
                                onClick = {
                                    val target = if (isInfinite) 2 else (state.beatsPerMeasure + 1).coerceAtMost(12)
                                    onSetBeatsPerMeasure(target)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "增加拍数", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isInfinite) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (isInfinite) ToolboxColors.MetronomeViolet else ToolboxColors.BrassGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isInfinite) {
                                "无限拍模式：像拉开机械节拍器重音杆一样关闭“叮”铃，持续均匀“哒、哒、哒”循环。"
                            } else {
                                "小节重音模式：第 1 拍发出机械铃“叮”声提示，其余 ${state.beatsPerMeasure - 1} 拍为干脆木质“哒”声。"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Timbre & Volume Card
        item {
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("机械音色与音量", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetronomeTimbre.entries.forEach { timbre ->
                            FilterChip(
                                selected = state.timbre == timbre,
                                onClick = { onSetTimbre(timbre) },
                                label = { Text(timbre.label) }
                            )
                        }
                    }

                    Text(
                        text = state.timbre.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = ToolboxColors.MetronomeViolet,
                            modifier = Modifier.size(20.dp)
                        )
                        Slider(
                            value = state.volume,
                            onValueChange = onSetVolume,
                            valueRange = 0.05f..1.0f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = ToolboxColors.MetronomeViolet,
                                activeTrackColor = ToolboxColors.MetronomeViolet
                            )
                        )
                        Text(
                            text = "${(state.volume * 100).roundToInt()}%",
                            style = TabularDisplayStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.width(42.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MechanicalPendulumCard(
    bpm: Int,
    beatsPerMeasure: Int,
    snapshot: MetronomePlaybackSnapshot
) {
    val isInfinite = beatsPerMeasure == MetronomeEngineLogic.INFINITE_BEATS
    val maxSwingDeg = 30.0
    val angleDeg = if (snapshot.isPlaying && snapshot.totalBeatCount > 0L) {
        MetronomeEngineLogic.pendulumAngleDeg(snapshot.continuousPhase, maxSwingDeg)
    } else {
        0f
    }
    val beatFraction = snapshot.continuousPhase - snapshot.continuousPhase.toLong().toDouble()
    val impactIntensity = if (snapshot.isPlaying && snapshot.totalBeatCount > 0L && beatFraction < 0.22) {
        (1.0 - beatFraction / 0.22).toFloat()
    } else {
        0f
    }
    val weightFraction = MetronomeEngineLogic.counterweightFraction(bpm)

    val bodyTopColor = MaterialTheme.colorScheme.surfaceVariant
    val bodyBottomColor = MaterialTheme.colorScheme.background
    val scaleLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val rodColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)

    InstrumentCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (snapshot.isPlaying && snapshot.isAccent && impactIntensity > 0.2f) {
            ToolboxColors.BrassGold
        } else {
            ToolboxColors.MetronomeViolet.copy(alpha = 0.35f)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            ) {
                val cx = size.width / 2f
                val topY = 14.dp.toPx()
                val bottomY = size.height - 14.dp.toPx()
                val pivotY = bottomY - 22.dp.toPx()
                val rodLen = pivotY - topY - 8.dp.toPx()

                // Classic mechanical metronome pyramid case silhouette
                val topHalfW = 36.dp.toPx()
                val bottomHalfW = 86.dp.toPx()
                val casePath = Path().apply {
                    moveTo(cx - topHalfW, topY)
                    lineTo(cx + topHalfW, topY)
                    lineTo(cx + bottomHalfW, bottomY)
                    lineTo(cx - bottomHalfW, bottomY)
                    close()
                }
                drawPath(
                    path = casePath,
                    brush = Brush.verticalGradient(listOf(bodyTopColor, bodyBottomColor))
                )
                drawPath(
                    path = casePath,
                    color = ToolboxColors.BrassGold.copy(alpha = 0.32f),
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // Center scale pillar and tempo graduation marks
                drawLine(
                    color = scaleLineColor,
                    start = Offset(cx, topY + 12.dp.toPx()),
                    end = Offset(cx, pivotY - 12.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                for (i in 0..8) {
                    val yTick = topY + 26.dp.toPx() + (rodLen - 42.dp.toPx()) * (i / 8f)
                    val tickHalf = if (i % 2 == 0) 10.dp.toPx() else 6.dp.toPx()
                    drawLine(
                        color = scaleLineColor,
                        start = Offset(cx - tickHalf, yTick),
                        end = Offset(cx + tickHalf, yTick),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }

                // Swing arc guide & left/right turnaround impact halos
                val arcRadius = rodLen * 0.90f
                val leftRad = Math.toRadians((-90.0 - maxSwingDeg))
                val rightRad = Math.toRadians((-90.0 + maxSwingDeg))
                val leftTip = Offset(
                    cx + (arcRadius * cos(leftRad)).toFloat(),
                    pivotY + (arcRadius * sin(leftRad)).toFloat()
                )
                val rightTip = Offset(
                    cx + (arcRadius * cos(rightRad)).toFloat(),
                    pivotY + (arcRadius * sin(rightRad)).toFloat()
                )

                drawArc(
                    color = scaleLineColor.copy(alpha = 0.25f),
                    startAngle = -90f - maxSwingDeg.toFloat(),
                    sweepAngle = (maxSwingDeg * 2.0).toFloat(),
                    useCenter = false,
                    topLeft = Offset(cx - arcRadius, pivotY - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                val strikeColor = if (snapshot.isAccent) ToolboxColors.BrassGold else ToolboxColors.MetronomeViolet
                if (impactIntensity > 0f) {
                    val activeCenter = if (angleDeg < 0f) leftTip else rightTip
                    drawCircle(
                        color = strikeColor.copy(alpha = 0.42f * impactIntensity),
                        radius = (12.dp.toPx() + 10.dp.toPx() * impactIntensity),
                        center = activeCenter
                    )
                }

                // Swinging Pendulum Arm + Sliding Counterweight Bob
                val pivot = Offset(cx, pivotY)
                rotate(degrees = angleDeg, pivot = pivot) {
                    // Counter-extension below pivot
                    drawLine(
                        color = rodColor,
                        start = Offset(cx, pivotY + 12.dp.toPx()),
                        end = Offset(cx, pivotY - rodLen),
                        strokeWidth = 3.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // Small top pointer tip
                    drawCircle(
                        color = strikeColor,
                        radius = 4.dp.toPx(),
                        center = Offset(cx, pivotY - rodLen)
                    )

                    // Sliding trapezoidal counterweight bob (moves down as BPM increases)
                    val bobCenterY = (pivotY - rodLen) + rodLen * weightFraction
                    val bobTopW = 13.dp.toPx()
                    val bobBotW = 17.dp.toPx()
                    val bobH = 22.dp.toPx()
                    val bobPath = Path().apply {
                        moveTo(cx - bobTopW, bobCenterY - bobH / 2f)
                        lineTo(cx + bobTopW, bobCenterY - bobH / 2f)
                        lineTo(cx + bobBotW, bobCenterY + bobH / 2f)
                        lineTo(cx - bobBotW, bobCenterY + bobH / 2f)
                        close()
                    }
                    drawPath(
                        path = bobPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(ToolboxColors.BrassGold, Color(0xFFD97706))
                        )
                    )
                    drawPath(
                        path = bobPath,
                        color = Color.White.copy(alpha = 0.35f),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    // Center screw on counterweight
                    drawCircle(
                        color = Color(0xFF0F172A),
                        radius = 2.6.dp.toPx(),
                        center = Offset(cx, bobCenterY)
                    )
                }

                // Pivot screw cap
                drawCircle(
                    color = ToolboxColors.BrassGold,
                    radius = 7.dp.toPx(),
                    center = pivot
                )
                drawCircle(
                    color = Color(0xFF0F172A),
                    radius = 3.dp.toPx(),
                    center = pivot
                )

                // Base brass nameplate
                drawRoundRect(
                    color = ToolboxColors.BrassGold.copy(alpha = 0.25f),
                    topLeft = Offset(cx - 28.dp.toPx(), bottomY - 12.dp.toPx()),
                    size = Size(56.dp.toPx(), 6.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }

            // Beat indicator row below pendulum
            if (isInfinite) {
                val activeSide = if (snapshot.isPlaying && snapshot.totalBeatCount > 0L) {
                    (snapshot.totalBeatCount % 2L) == 1L
                } else {
                    null
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BeatDot(
                        label = "哒",
                        isActive = activeSide == true,
                        isAccentStyle = false
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (snapshot.isPlaying && snapshot.totalBeatCount > 0L) {
                            "∞ 连续等拍 · 第 ${snapshot.totalBeatCount} 拍"
                        } else {
                            "∞ 无限拍 · 无“叮”声连续打拍"
                        },
                        style = TabularDisplayStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    BeatDot(
                        label = "哒",
                        isActive = activeSide == false,
                        isAccentStyle = false
                    )
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (idx in 0 until beatsPerMeasure) {
                        val isActive = snapshot.isPlaying &&
                            snapshot.totalBeatCount > 0L &&
                            snapshot.currentBeatInMeasure == idx
                        BeatDot(
                            label = if (idx == 0) "叮" else "${idx + 1}",
                            isActive = isActive,
                            isAccentStyle = idx == 0
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BeatDot(
    label: String,
    isActive: Boolean,
    isAccentStyle: Boolean
) {
    val activeColor = if (isAccentStyle) ToolboxColors.BrassGold else ToolboxColors.MetronomeViolet
    val bgColor = when {
        isActive -> activeColor
        isAccentStyle -> ToolboxColors.BrassGold.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        isActive -> Color(0xFF0B1120)
        isAccentStyle -> ToolboxColors.BrassGold
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TabularDisplayStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        )
    }
}
