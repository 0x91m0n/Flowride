package xyz.x91m0n.volttrack.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@Composable
fun MetricAreaChart(
    samples: List<Float>,
    lineColor: Color,
    emptyLabel: String = "Начните движение для графика",
    showAvgLine: Boolean = true,
    minFloor: Float = 0f,
    unitSuffix: String = "",
    selectedFraction: Float? = null,
    onScrubFractionChange: ((Float?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    if (samples.size < 2) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = emptyLabel,
                style = VoltMaterialTypography.bodyMedium,
                color = palette.textSecondary
            )
        }
        return
    }

    val rawMin = samples.minOrNull() ?: 0f
    val rawMax = samples.maxOrNull() ?: 1f
    val minVal = if (minFloor == 0f) 0f else rawMin - (rawMax - rawMin).coerceAtLeast(2f) * 0.1f
    val maxVal = (rawMax + (rawMax - minVal).coerceAtLeast(5f) * 0.08f).coerceAtLeast(minVal + 1f)
    val avgVal = samples.average().toFloat()

    val scrubModifier = if (onScrubFractionChange != null) {
        Modifier
            .pointerInput(samples.size) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onScrubFractionChange(frac)
                }
            }
            .pointerInput(samples.size) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrubFractionChange(frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrubFractionChange(frac)
                    }
                )
            }
    } else Modifier

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .padding(end = 36.dp)
                .then(scrubModifier)
        ) {
            val w = size.width
            val h = size.height
            val padY = 6.dp.toPx()
            val usableH = (h - padY * 2f).coerceAtLeast(1f)
            val range = (maxVal - minVal).coerceAtLeast(0.01f)

            // Horizontal reference gridlines
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = padY + usableH * frac
                drawLine(
                    color = palette.border.copy(alpha = 0.65f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Average dashed line
            if (showAvgLine) {
                val avgY = padY + usableH * (1f - ((avgVal - minVal) / range).coerceIn(0f, 1f))
                drawLine(
                    color = palette.textSecondary.copy(alpha = 0.55f),
                    start = Offset(0f, avgY),
                    end = Offset(w, avgY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }

            val linePath = Path()
            val fillPath = Path()

            samples.forEachIndexed { idx, value ->
                val x = (idx.toFloat() / (samples.size - 1)) * w
                val y = padY + usableH * (1f - ((value - minVal) / range).coerceIn(0f, 1f))
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.0f))
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Interactive scrub crosshair & point dot
            if (selectedFraction != null) {
                val frac = selectedFraction.coerceIn(0f, 1f)
                val idx = (frac * (samples.size - 1)).toInt().coerceIn(0, samples.size - 1)
                val sx = (idx.toFloat() / (samples.size - 1)) * w
                val sy = padY + usableH * (1f - ((samples[idx] - minVal) / range).coerceIn(0f, 1f))
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(sx, 0f),
                    end = Offset(sx, h),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawCircle(color = lineColor.copy(alpha = 0.35f), radius = 8.dp.toPx(), center = Offset(sx, sy))
                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(sx, sy))
            }
        }

        // Right-side min/max labels
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .height(84.dp)
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            TnumText(
                text = "${String.format(Locale.US, "%.0f", rawMax)}$unitSuffix",
                style = VoltTypography.labelMicro,
                color = palette.textSecondary
            )
            TnumText(
                text = "${String.format(Locale.US, "%.0f", rawMin)}$unitSuffix",
                style = VoltTypography.labelMicro,
                color = palette.textSecondary.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun SpeedZonesBarChart(
    speedSamplesKmh: List<Float>,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    if (speedSamplesKmh.isEmpty()) {
        Box(modifier = modifier.height(52.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Нет данных по зонам скорости",
                style = VoltMaterialTypography.bodyMedium,
                color = palette.textSecondary
            )
        }
        return
    }

    val total = speedSamplesKmh.size.toFloat()
    val buckets = listOf(
        Triple("0–15", speedSamplesKmh.count { it < 15f } / total, Color(0xFF38BDF8)),
        Triple("15–25", speedSamplesKmh.count { it >= 15f && it < 25f } / total, palette.accent),
        Triple("25–35", speedSamplesKmh.count { it >= 25f && it < 35f } / total, Color(0xFFF59E0B)),
        Triple("35+", speedSamplesKmh.count { it >= 35f } / total, Color(0xFFEF4444))
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Combined stacked bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(palette.background)
        ) {
            buckets.forEach { (_, frac, color) ->
                if (frac > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(frac)
                            .height(10.dp)
                            .background(color)
                    )
                }
            }
        }

        // Legend row with exact %
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            buckets.forEach { (label, frac, color) ->
                Column(horizontalAlignment = Alignment.Start) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(2.dp))
                                .background(color)
                                .padding(4.dp)
                        )
                        Text(
                            text = label,
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary
                        )
                    }
                    TnumText(
                        text = "${(frac * 100f).toInt()}%",
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                }
            }
        }
    }
}
