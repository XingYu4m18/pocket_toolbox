package com.toolbox.pocket.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toolbox.pocket.LightUiState
import com.toolbox.pocket.MetronomeUiState
import com.toolbox.pocket.SoundUiState
import com.toolbox.pocket.ThermalUiState
import com.toolbox.pocket.ToolboxTab
import com.toolbox.pocket.core.metronome.MetronomeEngineLogic
import com.toolbox.pocket.core.thermal.ThermalCalculator
import com.toolbox.pocket.hardware.DeviceCapabilities
import com.toolbox.pocket.ui.components.InstrumentCard
import com.toolbox.pocket.ui.theme.TabularDisplayStyle
import com.toolbox.pocket.ui.theme.ToolboxColors

@Composable
fun OverviewScreen(
    capabilities: DeviceCapabilities,
    lightState: LightUiState,
    soundState: SoundUiState,
    thermalState: ThermalUiState,
    metronomeState: MetronomeUiState,
    onOpenTab: (ToolboxTab) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "随身百宝箱",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "集成摄像头测光、麦克风声级计、体感换算与机械节拍器",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            val luxText = lightState.smoothedLux?.let {
                if (it >= 100.0) String.format("%.0f lx", it) else String.format("%.1f lx", it)
            } ?: "点击调用摄像头"
            val luxSub = lightState.latestMeasurement?.classification?.title
                ?: "实时曝光参数与画面亮度综合测算照度"

            ToolLaunchCard(
                icon = Icons.Rounded.WbSunny,
                accentColor = ToolboxColors.LightAmber,
                title = "摄像头光强检测",
                subtitle = luxSub,
                badgeValue = luxText,
                onClick = { onOpenTab(ToolboxTab.LIGHT) }
            )
        }

        item {
            val dbText = soundState.currentDb?.let {
                String.format("%.1f %s", it, soundState.weightingMode.shortLabel)
            } ?: "点击调用麦克风"
            val dbSub = soundState.currentDb?.let {
                com.toolbox.pocket.core.sound.SoundLevelCalculator.classifyNoise(it).title
            } ?: "IEC 61672 A 计权实时声压级监测"

            ToolLaunchCard(
                icon = Icons.Rounded.GraphicEq,
                accentColor = ToolboxColors.SoundEmerald,
                title = "麦克风分贝检测",
                subtitle = dbSub,
                badgeValue = dbText,
                onClick = { onOpenTab(ToolboxTab.SOUND) }
            )
        }

        item {
            val res = thermalState.result
            val unit = if (thermalState.useFahrenheit) "°F" else "°C"
            val appVal = if (thermalState.useFahrenheit) {
                ThermalCalculator.celsiusToFahrenheit(res.primaryApparentC)
            } else {
                res.primaryApparentC
            }
            val ambVal = if (thermalState.useFahrenheit) {
                ThermalCalculator.celsiusToFahrenheit(res.ambientTempC)
            } else {
                res.ambientTempC
            }
            ToolLaunchCard(
                icon = Icons.Rounded.Thermostat,
                accentColor = ToolboxColors.ThermalCoral,
                title = "体感温度换算",
                subtitle = "当前设定 ${String.format("%.1f%s", ambVal, unit)} · 湿度 ${res.relativeHumidity.toInt()}% · ${res.comfort.title}",
                badgeValue = String.format("体感 %.1f%s", appVal, unit),
                onClick = { onOpenTab(ToolboxTab.THERMAL) }
            )
        }

        item {
            val isInfinite = metronomeState.beatsPerMeasure == MetronomeEngineLogic.INFINITE_BEATS
            val modeText = if (isInfinite) "无限拍（纯哒哒）" else "${metronomeState.beatsPerMeasure} 拍/小节（首拍叮）"
            val badgeText = if (metronomeState.isPlaying) {
                "运行中 · ${metronomeState.bpm} BPM"
            } else {
                "${metronomeState.bpm} BPM · ${if (isInfinite) "∞ 无限" else "${metronomeState.beatsPerMeasure} 拍"}"
            }
            ToolLaunchCard(
                icon = Icons.Rounded.MusicNote,
                accentColor = ToolboxColors.MetronomeViolet,
                title = "机械节拍器",
                subtitle = "${MetronomeEngineLogic.tempoMarking(metronomeState.bpm).chinese} · $modeText",
                badgeValue = badgeText,
                onClick = { onOpenTab(ToolboxTab.METRONOME) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "本机硬件与传感器探测",
                        style = MaterialTheme.typography.titleMedium
                    )
                    capabilities.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (item.available) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                                contentDescription = null,
                                tint = if (item.available) ToolboxColors.SoundEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (item.available) "可用" else "无硬件",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (item.available) ToolboxColors.SoundEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolLaunchCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    badgeValue: String,
    onClick: () -> Unit
) {
    InstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        borderColor = accentColor.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .background(accentColor.copy(alpha = 0.14f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeValue,
                        style = TabularDisplayStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "进入",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
