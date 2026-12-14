package com.toolbox.pocket.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toolbox.pocket.ThermalUiState
import com.toolbox.pocket.core.thermal.ApparentTempMethod
import com.toolbox.pocket.core.thermal.ThermalCalculator
import com.toolbox.pocket.ui.components.InstrumentCard
import com.toolbox.pocket.ui.components.MetricTile
import com.toolbox.pocket.ui.components.ThermalSpectrumBar
import com.toolbox.pocket.ui.theme.TabularDisplayStyle
import com.toolbox.pocket.ui.theme.ToolboxColors

private data class ThermalPreset(
    val name: String,
    val tempC: Double,
    val humidity: Double,
    val windMs: Double
)

private val PRESETS = listOf(
    ThermalPreset("舒适空调房", 25.0, 50.0, 0.0),
    ThermalPreset("梅雨闷热", 31.0, 86.0, 0.0),
    ThermalPreset("三伏酷暑", 38.0, 62.0, 0.5),
    ThermalPreset("秋高气爽", 21.0, 42.0, 2.0),
    ThermalPreset("冬日湿冷", 3.0, 82.0, 4.5),
    ThermalPreset("桑拿蒸汽", 43.0, 90.0, 0.0)
)

private enum class EditField { TEMP, HUMIDITY, WIND }

@Composable
fun ThermalScreen(
    state: ThermalUiState,
    onUpdateInputs: (tempC: Double, humidity: Double, windMs: Double, method: ApparentTempMethod) -> Unit,
    onToggleFahrenheit: () -> Unit,
    onApplyHardwareSensors: () -> Unit,
    modifier: Modifier = Modifier
) {
    val res = state.result
    val useF = state.useFahrenheit
    val unitSymbol = if (useF) "°F" else "°C"

    fun fmtTemp(c: Double): String {
        val v = if (useF) ThermalCalculator.celsiusToFahrenheit(c) else c
        return String.format("%.1f %s", v, unitSymbol)
    }

    fun fmtDelta(deltaC: Double): String {
        val d = if (useF) deltaC * 9.0 / 5.0 else deltaC
        return String.format("%+.1f %s", d, unitSymbol)
    }

    var activeEdit by remember { mutableStateOf<EditField?>(null) }
    var editBuffer by remember { mutableStateOf("") }

    if (activeEdit != null) {
        val field = activeEdit!!
        val title = when (field) {
            EditField.TEMP -> "输入环境温度 ($unitSymbol)"
            EditField.HUMIDITY -> "输入相对湿度 (%)"
            EditField.WIND -> "输入风速 (m/s)"
        }
        AlertDialog(
            onDismissRequest = { activeEdit = null },
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    value = editBuffer,
                    onValueChange = { editBuffer = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("数值") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = editBuffer.toDoubleOrNull()
                    if (parsed != null) {
                        when (field) {
                            EditField.TEMP -> {
                                val c = if (useF) ThermalCalculator.fahrenheitToCelsius(parsed) else parsed
                                onUpdateInputs(c, state.relativeHumidity, state.windSpeedMs, state.method)
                            }
                            EditField.HUMIDITY -> {
                                onUpdateInputs(state.ambientTempC, parsed, state.windSpeedMs, state.method)
                            }
                            EditField.WIND -> {
                                onUpdateInputs(state.ambientTempC, state.relativeHumidity, parsed, state.method)
                            }
                        }
                    }
                    activeEdit = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { activeEdit = null }) { Text("取消") }
            }
        )
    }

    val tierColor = when (res.comfort.tier) {
        0, 1 -> ToolboxColors.CoolBlue
        2 -> ToolboxColors.SkyAccent
        3 -> ToolboxColors.SoundEmerald
        4 -> ToolboxColors.LightAmber
        5 -> ToolboxColors.WarningOrange
        else -> ToolboxColors.ThermalCoral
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("体感温度换算", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "由环境温度、相对湿度与风速换算人体实际热感受",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onToggleFahrenheit,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(if (useF) "切换 °C" else "切换 °F", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Hero result card
        item {
            InstrumentCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = tierColor.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = state.method.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = fmtTemp(res.primaryApparentC),
                                style = TabularDisplayStyle.copy(
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tierColor
                                )
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(tierColor.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = res.comfort.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = tierColor
                                )
                            }
                            Text(
                                text = "与气温差 ${fmtDelta(res.deltaFromAmbientC)}",
                                style = TabularDisplayStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }

                    ThermalSpectrumBar(
                        ambientC = res.ambientTempC,
                        apparentC = res.primaryApparentC
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = res.comfort.summary,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = res.comfort.advice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick preset chips + optional hardware sensor fill
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.hardwareTempC != null || state.hardwareHumidity != null) {
                    OutlinedButton(
                        onClick = onApplyHardwareSensors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Sensors, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "读取本机温湿度传感器数值",
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRESETS.forEach { preset ->
                        SuggestionChip(
                            onClick = {
                                onUpdateInputs(preset.tempC, preset.humidity, preset.windMs, state.method)
                            },
                            label = { Text(preset.name) }
                        )
                    }
                }
            }
        }

        // Input controls card
        item {
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Ambient Temperature control
                    ParameterControlBlock(
                        label = "环境温度",
                        displayValue = fmtTemp(state.ambientTempC),
                        accentColor = ToolboxColors.ThermalCoral,
                        onDecrease = {
                            onUpdateInputs(state.ambientTempC - 0.5, state.relativeHumidity, state.windSpeedMs, state.method)
                        },
                        onIncrease = {
                            onUpdateInputs(state.ambientTempC + 0.5, state.relativeHumidity, state.windSpeedMs, state.method)
                        },
                        onEditClick = {
                            val v = if (useF) ThermalCalculator.celsiusToFahrenheit(state.ambientTempC) else state.ambientTempC
                            editBuffer = String.format("%.1f", v)
                            activeEdit = EditField.TEMP
                        }
                    ) {
                        Slider(
                            value = state.ambientTempC.toFloat(),
                            onValueChange = {
                                val rounded = kotlin.math.round(it * 2f) / 2.0
                                onUpdateInputs(rounded, state.relativeHumidity, state.windSpeedMs, state.method)
                            },
                            valueRange = -30f..55f,
                            colors = SliderDefaults.colors(
                                thumbColor = ToolboxColors.ThermalCoral,
                                activeTrackColor = ToolboxColors.ThermalCoral
                            )
                        )
                    }

                    // Relative Humidity control
                    ParameterControlBlock(
                        label = "相对湿度",
                        displayValue = "${state.relativeHumidity.toInt()} %",
                        accentColor = ToolboxColors.SkyAccent,
                        onDecrease = {
                            onUpdateInputs(state.ambientTempC, state.relativeHumidity - 1.0, state.windSpeedMs, state.method)
                        },
                        onIncrease = {
                            onUpdateInputs(state.ambientTempC, state.relativeHumidity + 1.0, state.windSpeedMs, state.method)
                        },
                        onEditClick = {
                            editBuffer = String.format("%.0f", state.relativeHumidity)
                            activeEdit = EditField.HUMIDITY
                        }
                    ) {
                        Slider(
                            value = state.relativeHumidity.toFloat(),
                            onValueChange = {
                                val rounded = kotlin.math.round(it).toDouble()
                                onUpdateInputs(state.ambientTempC, rounded, state.windSpeedMs, state.method)
                            },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = ToolboxColors.SkyAccent,
                                activeTrackColor = ToolboxColors.SkyAccent
                            )
                        )
                    }

                    // Optional Wind Speed control
                    ParameterControlBlock(
                        label = "风速（静风可保持 0 m/s）",
                        displayValue = String.format("%.1f m/s", state.windSpeedMs),
                        accentColor = ToolboxColors.SoundEmerald,
                        onDecrease = {
                            onUpdateInputs(state.ambientTempC, state.relativeHumidity, state.windSpeedMs - 0.5, state.method)
                        },
                        onIncrease = {
                            onUpdateInputs(state.ambientTempC, state.relativeHumidity, state.windSpeedMs + 0.5, state.method)
                        },
                        onEditClick = {
                            editBuffer = String.format("%.1f", state.windSpeedMs)
                            activeEdit = EditField.WIND
                        }
                    ) {
                        Slider(
                            value = state.windSpeedMs.toFloat(),
                            onValueChange = {
                                val rounded = kotlin.math.round(it * 2f) / 2.0
                                onUpdateInputs(state.ambientTempC, state.relativeHumidity, rounded, state.method)
                            },
                            valueRange = 0f..20f,
                            colors = SliderDefaults.colors(
                                thumbColor = ToolboxColors.SoundEmerald,
                                activeTrackColor = ToolboxColors.SoundEmerald
                            )
                        )
                    }
                }
            }
        }

        // Formula / method selector & multi-index breakdown
        item {
            InstrumentCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("换算模型与气象衍生指标", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ApparentTempMethod.entries.forEach { m ->
                            FilterChip(
                                selected = state.method == m,
                                onClick = {
                                    onUpdateInputs(state.ambientTempC, state.relativeHumidity, state.windSpeedMs, m)
                                },
                                label = {
                                    val shortTitle = when (m) {
                                        ApparentTempMethod.STEADMAN_AT -> "Steadman 体感"
                                        ApparentTempMethod.NOAA_HEAT_INDEX -> "NOAA 炎热指数"
                                        ApparentTempMethod.HUMIDEX -> "Humidex 湿热"
                                    }
                                    Text(shortTitle)
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Steadman 体感",
                            value = fmtTemp(res.steadmanApparentC),
                            accentColor = ToolboxColors.ThermalCoral,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = if (res.isHeatIndexApplicable) "NOAA 炎热指数" else "炎热指数(参考)",
                            value = fmtTemp(res.heatIndexC),
                            accentColor = ToolboxColors.WarningOrange,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Humidex 湿热",
                            value = String.format("%.1f", res.humidex),
                            accentColor = ToolboxColors.LightAmber,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "风寒温度",
                            value = res.windChillC?.let { fmtTemp(it) } ?: "仅低温有风适用",
                            accentColor = ToolboxColors.CoolBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "露点温度",
                            value = fmtTemp(res.dewPointC),
                            accentColor = ToolboxColors.SkyAccent,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "水汽压 / 绝对湿度",
                            value = String.format("%.1f hPa · %.1f g/m³", res.vaporPressureHpa, res.absoluteHumidityGm3),
                            accentColor = ToolboxColors.SoundEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "公式说明：Steadman 体感温度 AT = T + 0.33e - 0.70v - 4.00（其中 e 为实际水汽压 hPa，由环境温度与相对湿度通过 Magnus 饱和水汽压方程求得）。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ParameterControlBlock(
    label: String,
    displayValue: String,
    accentColor: Color,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onEditClick: () -> Unit,
    sliderContent: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onDecrease,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "减少", modifier = Modifier.size(16.dp))
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .clickable(onClick = onEditClick)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = displayValue,
                        style = TabularDisplayStyle.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    )
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑数值",
                        tint = accentColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
                FilledTonalIconButton(
                    onClick = onIncrease,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "增加", modifier = Modifier.size(16.dp))
                }
            }
        }
        sliderContent()
    }
}
