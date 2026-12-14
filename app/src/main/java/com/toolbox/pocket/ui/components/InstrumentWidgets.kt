package com.toolbox.pocket.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toolbox.pocket.ui.theme.TabularDisplayStyle
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
fun InstrumentCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, borderColor)
    ) {
        content()
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularDisplayStyle.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            ),
            maxLines = 1
        )
    }
}

@Composable
fun ArcGauge(
    value: Float,
    minValue: Float,
    maxValue: Float,
    primaryText: String,
    unitText: String,
    badgeText: String,
    accentColor: Color,
    peakValue: Float? = null,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val fraction = ((value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f)
    val peakFraction = peakValue?.let { ((it - minValue) / (maxValue - minValue)).coerceIn(0f, 1f) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 18.dp.toPx()
            val inset = strokePx / 2f + 10.dp.toPx()
            val diameter = minOf(size.width, size.height) - inset * 2f
            if (diameter <= 0f) return@Canvas
            val topLeft = Offset(
                x = (size.width - diameter) / 2f,
                y = (size.height - diameter) / 2f
            )
            val arcSize = Size(diameter, diameter)
            val startAngle = 150f
            val totalSweep = 240f

            // Background arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active progress arc
            if (fraction > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to accentColor.copy(alpha = 0.65f),
                        0.6f to accentColor,
                        1.0f to accentColor
                    ),
                    startAngle = startAngle,
                    sweepAngle = totalSweep * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Subtle ticks around inner edge
            val radius = diameter / 2f
            val cx = size.width / 2f
            val cy = size.height / 2f
            for (i in 0..12) {
                val deg = startAngle + (totalSweep * i / 12f)
                val rad = Math.toRadians(deg.toDouble())
                val r1 = radius - strokePx * 0.85f
                val r2 = radius - strokePx * 1.25f
                drawLine(
                    color = tickColor,
                    start = Offset((cx + r1 * cos(rad)).toFloat(), (cy + r1 * sin(rad)).toFloat()),
                    end = Offset((cx + r2 * cos(rad)).toFloat(), (cy + r2 * sin(rad)).toFloat()),
                    strokeWidth = if (i % 3 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Optional peak hold dot
            if (peakFraction != null) {
                val peakDeg = startAngle + totalSweep * peakFraction
                val peakRad = Math.toRadians(peakDeg.toDouble())
                val px = (cx + radius * cos(peakRad)).toFloat()
                val py = (cy + radius * sin(peakRad)).toFloat()
                drawCircle(
                    color = Color.White,
                    radius = 5.dp.toPx(),
                    center = Offset(px, py)
                )
                drawCircle(
                    color = accentColor,
                    radius = 3.dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = primaryText,
                style = TabularDisplayStyle.copy(
                    fontSize = 44.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            )
            Text(
                text = unitText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .background(accentColor.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accentColor
                )
            }
        }
    }
}

@Composable
fun RealtimeLineChart(
    values: List<Float>,
    accentColor: Color,
    unit: String,
    fixedMin: Float? = null,
    fixedMax: Float? = null,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier = modifier) {
        if (values.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "等待实时采样波形...",
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor
                )
            }
            return@Column
        }

        val dataMin = values.minOrNull() ?: 0f
        val dataMax = values.maxOrNull() ?: 1f
        val minVal = fixedMin ?: (dataMin * 0.85f).coerceAtLeast(0f)
        val rawMax = fixedMax ?: max(dataMax * 1.15f, minVal + 1f)
        val span = max(rawMax - minVal, 1f)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "峰值 ${formatChartNumber(dataMax)} $unit",
                style = TabularDisplayStyle.copy(fontSize = 11.sp, color = labelColor)
            )
            Text(
                text = "近 ${values.size} 次采样",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            // Horizontal guide lines
            for (i in 0..2) {
                val y = size.height * i / 2f
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val linePath = Path()
            val fillPath = Path()
            val stepX = size.width / (values.size - 1).coerceAtLeast(1)

            values.forEachIndexed { idx, v ->
                val x = idx * stepX
                val norm = ((v - minVal) / span).coerceIn(0f, 1f)
                val y = size.height - norm * size.height
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }

            fillPath.lineTo((values.size - 1) * stepX, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.35f),
                        accentColor.copy(alpha = 0.02f)
                    )
                )
            )

            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            val lastNorm = ((values.last() - minVal) / span).coerceIn(0f, 1f)
            val lastY = size.height - lastNorm * size.height
            drawCircle(
                color = accentColor,
                radius = 4.dp.toPx(),
                center = Offset((values.size - 1) * stepX, lastY)
            )
        }
    }
}

private fun formatChartNumber(v: Float): String {
    return if (v >= 100f) String.format("%.0f", v) else String.format("%.1f", v)
}

@Composable
fun PermissionRequiredCard(
    icon: ImageVector,
    title: String,
    description: String,
    accentColor: Color,
    primaryButtonLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryButtonLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    InstrumentCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = accentColor.copy(alpha = 0.4f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onPrimaryClick,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = primaryButtonLabel, color = Color(0xFF0B1120), fontWeight = FontWeight.SemiBold)
            }
            if (secondaryButtonLabel != null && onSecondaryClick != null) {
                Button(
                    onClick = onSecondaryClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = secondaryButtonLabel)
                }
            }
        }
    }
}

@Composable
fun ThermalSpectrumBar(
    ambientC: Double,
    apparentC: Double,
    modifier: Modifier = Modifier
) {
    val minT = -20.0
    val maxT = 50.0
    val ambNorm = ((ambientC - minT) / (maxT - minT)).coerceIn(0.0, 1.0).toFloat()
    val appNorm = ((apparentC - minT) / (maxT - minT)).coerceIn(0.0, 1.0).toFloat()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("-20°C 严寒", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("22°C 舒适", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("50°C 酷热", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            val barHeight = 10.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF38BDF8),
                        Color(0xFF34D399),
                        Color(0xFFFBBF24),
                        Color(0xFFFB7185),
                        Color(0xFFEF4444)
                    )
                ),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barHeight / 2f, barHeight / 2f)
            )

            // Ambient temp marker (white ring)
            val ambX = (size.width * ambNorm).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
            drawCircle(
                color = Color.White,
                radius = 7.dp.toPx(),
                center = Offset(ambX, size.height / 2f)
            )
            drawCircle(
                color = Color(0xFF0F172A),
                radius = 4.dp.toPx(),
                center = Offset(ambX, size.height / 2f)
            )

            // Apparent temp marker (coral outer ring)
            val appX = (size.width * appNorm).coerceIn(9.dp.toPx(), size.width - 9.dp.toPx())
            drawCircle(
                color = Color(0xFFFB7185),
                radius = 9.dp.toPx(),
                center = Offset(appX, size.height / 2f),
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color(0xFFFB7185),
                radius = 4.dp.toPx(),
                center = Offset(appX, size.height / 2f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "● 环境温度 (${String.format("%.1f°C", ambientC)})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "◉ 体感温度 (${String.format("%.1f°C", apparentC)})",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFB7185)
            )
        }
    }
}
