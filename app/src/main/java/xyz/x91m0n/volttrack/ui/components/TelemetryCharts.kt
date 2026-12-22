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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

data class KmSplit(
    val kmIndex: Int,
    val distanceMeters: Double,
    val avgSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val elevDeltaM: Float,
    val durationSec: Int
)

data class RideDetailedSeries(
    val speedKmh: List<Float>,
    val altitudeM: List<Float>,
    val gradePercent: List<Float>,
    val accelMs2: List<Float>,
    val gpsAccuracyM: List<Float>,
    val heartRateBpm: List<Float>,
    val roughnessRms: List<Float>,
    val leanAngleDeg: List<Float>,
    val hasAltitude: Boolean,
    val hasHeartRate: Boolean,
    val hasRoughness: Boolean,
    val hasLean: Boolean,
    val cumulativeDistKm: List<Float>,
    val elapsedSec: List<Int>,
    val kmSplits: List<KmSplit>
)

fun buildRideDetailedSeries(
    points: List<LiveTrackPoint>,
    rideStartedAtMs: Long
): RideDetailedSeries {
    if (points.isEmpty()) {
        return RideDetailedSeries(
            speedKmh = emptyList(),
            altitudeM = emptyList(),
            gradePercent = emptyList(),
            accelMs2 = emptyList(),
            gpsAccuracyM = emptyList(),
            heartRateBpm = emptyList(),
            roughnessRms = emptyList(),
            leanAngleDeg = emptyList(),
            hasAltitude = false,
            hasHeartRate = false,
            hasRoughness = false,
            hasLean = false,
            cumulativeDistKm = emptyList(),
            elapsedSec = emptyList(),
            kmSplits = emptyList()
        )
    }

    val n = points.size
    val speeds = points.map { it.smoothedSpeedKmh }
    val alts = points.map { it.altitudeMeters.toFloat() }
    val accs = points.map { it.accuracyMeters }
    val hrs = points.mapNotNull { it.heartRateBpm?.toFloat() }
    val roughs = points.map { it.roughnessRms ?: 0f }
    val leans = points.map { it.leanAngleDeg ?: 0f }
    val hasAlt = points.any { it.altitudeMeters != 0.0 }
    val hasHr = hrs.size >= 2
    val hasRough = points.count { (it.roughnessRms ?: 0f) > 0.02f } >= 2
    val hasLeanData = points.count { it.leanAngleDeg != null && kotlin.math.abs(it.leanAngleDeg) > 0.5f } >= 2

    val cumDistM = DoubleArray(n)
    val elapsed = ArrayList<Int>(n)
    val startRef = if (rideStartedAtMs > 0L) minOf(rideStartedAtMs, points.first().timestampMs) else points.first().timestampMs
    for (i in 0 until n) {
        elapsed.add(((points[i].timestampMs - startRef) / 1000L).coerceAtLeast(0L).toInt())
        if (i > 0) {
            val a = points[i - 1]
            val b = points[i]
            cumDistM[i] = cumDistM[i - 1] + SpeedGradientBuilder.haversineMeters(
                a.latitude, a.longitude, b.latitude, b.longitude
            )
        }
    }

    // Smoothed grade (%) over ~20m window
    val rawGrades = FloatArray(n)
    if (hasAlt && n >= 2) {
        var left = 0
        for (i in 0 until n) {
            while (left < i && (cumDistM[i] - cumDistM[left]) > 35.0) {
                left++
            }
            val d = cumDistM[i] - cumDistM[left]
            if (d >= 12.0) {
                val dAlt = points[i].altitudeMeters - points[left].altitudeMeters
                rawGrades[i] = ((dAlt / d) * 100.0).toFloat().coerceIn(-25f, 25f)
            } else {
                rawGrades[i] = if (i > 0) rawGrades[i - 1] else 0f
            }
        }
    }
    val grades = smoothSeries(rawGrades, radius = 2)

    // Longitudinal acceleration (m/s²), 3-point smoothed
    val rawAccels = FloatArray(n)
    if (n >= 2) {
        for (i in 1 until n) {
            val dt = ((points[i].timestampMs - points[i - 1].timestampMs) / 1000.0).coerceAtLeast(0.0)
            if (dt in 0.2..15.0) {
                val dv = (points[i].smoothedSpeedKmh - points[i - 1].smoothedSpeedKmh) / 3.6f
                rawAccels[i] = (dv / dt.toFloat()).coerceIn(-5f, 5f)
            } else {
                rawAccels[i] = 0f
            }
        }
    }
    val accels = smoothSeries(rawAccels, radius = 1)

    // 1-km splits
    val splits = mutableListOf<KmSplit>()
    if (n >= 2 && cumDistM.last() >= 250.0) {
        var segStartIdx = 0
        var nextBoundaryM = 1000.0
        var kmIdx = 1
        while (segStartIdx < n - 1) {
            var segEndIdx = segStartIdx + 1
            while (segEndIdx < n - 1 && cumDistM[segEndIdx] < nextBoundaryM) {
                segEndIdx++
            }
            val segDistM = (cumDistM[segEndIdx] - cumDistM[segStartIdx]).coerceAtLeast(1.0)
            val segDurSec = ((points[segEndIdx].timestampMs - points[segStartIdx].timestampMs) / 1000L).toInt().coerceAtLeast(1)
            val slice = points.subList(segStartIdx, segEndIdx + 1)
            val avgSpd = if (segDurSec > 0) ((segDistM / 1000.0) / (segDurSec / 3600.0)).toFloat() else 0f
            val maxSpd = slice.maxOfOrNull { it.smoothedSpeedKmh } ?: 0f
            val elevDelta = (points[segEndIdx].altitudeMeters - points[segStartIdx].altitudeMeters).toFloat()
            if (segDistM >= 120.0) {
                splits.add(
                    KmSplit(
                        kmIndex = kmIdx,
                        distanceMeters = segDistM,
                        avgSpeedKmh = avgSpd,
                        maxSpeedKmh = maxSpd,
                        elevDeltaM = elevDelta,
                        durationSec = segDurSec
                    )
                )
            }
            segStartIdx = segEndIdx
            nextBoundaryM += 1000.0
            kmIdx++
        }
    }

    return RideDetailedSeries(
        speedKmh = speeds,
        altitudeM = alts,
        gradePercent = grades,
        accelMs2 = accels,
        gpsAccuracyM = accs,
        heartRateBpm = hrs,
        roughnessRms = roughs,
        leanAngleDeg = leans,
        hasAltitude = hasAlt,
        hasHeartRate = hasHr,
        hasRoughness = hasRough,
        hasLean = hasLeanData,
        cumulativeDistKm = cumDistM.map { (it / 1000.0).toFloat() },
        elapsedSec = elapsed,
        kmSplits = splits
    )
}

private fun smoothSeries(input: FloatArray, radius: Int): List<Float> {
    val n = input.size
    if (n == 0) return emptyList()
    val out = ArrayList<Float>(n)
    for (i in 0 until n) {
        val lo = (i - radius).coerceAtLeast(0)
        val hi = (i + radius).coerceAtMost(n - 1)
        var sum = 0f
        for (j in lo..hi) sum += input[j]
        out.add(sum / (hi - lo + 1))
    }
    return out
}

@Composable
fun MetricAreaChart(
    samples: List<Float>,
    lineColor: Color,
    emptyLabel: String = "Начните движение для графика",
    showAvgLine: Boolean = true,
    minFloor: Float = 0f,
    unitSuffix: String = "",
    chartHeight: Dp = 84.dp,
    bipolarZeroLine: Boolean = false,
    negativeLineColor: Color = Color(0xFFEF4444),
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
    val minVal: Float
    val maxVal: Float
    if (bipolarZeroLine) {
        val absPeak = maxOf(kotlin.math.abs(rawMin), kotlin.math.abs(rawMax), 1f) * 1.12f
        minVal = -absPeak
        maxVal = absPeak
    } else {
        minVal = if (minFloor == 0f) 0f else rawMin - (rawMax - rawMin).coerceAtLeast(2f) * 0.1f
        maxVal = (rawMax + (rawMax - minVal).coerceAtLeast(5f) * 0.08f).coerceAtLeast(minVal + 1f)
    }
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
                .height(chartHeight)
                .padding(end = 40.dp)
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

            if (bipolarZeroLine) {
                val zeroY = padY + usableH * (1f - ((0f - minVal) / range).coerceIn(0f, 1f))
                drawLine(
                    color = palette.textSecondary.copy(alpha = 0.7f),
                    start = Offset(0f, zeroY),
                    end = Offset(w, zeroY),
                    strokeWidth = 1.2.dp.toPx()
                )
                val posFill = Path()
                val negFill = Path()
                val linePath = Path()
                posFill.moveTo(0f, zeroY)
                negFill.moveTo(0f, zeroY)
                samples.forEachIndexed { idx, value ->
                    val x = (idx.toFloat() / (samples.size - 1)) * w
                    val y = padY + usableH * (1f - ((value - minVal) / range).coerceIn(0f, 1f))
                    if (idx == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
                    posFill.lineTo(x, minOf(y, zeroY))
                    negFill.lineTo(x, maxOf(y, zeroY))
                }
                posFill.lineTo(w, zeroY)
                posFill.close()
                negFill.lineTo(w, zeroY)
                negFill.close()

                drawPath(
                    path = posFill,
                    brush = Brush.verticalGradient(
                        listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.04f)),
                        startY = padY,
                        endY = zeroY
                    )
                )
                drawPath(
                    path = negFill,
                    brush = Brush.verticalGradient(
                        listOf(negativeLineColor.copy(alpha = 0.04f), negativeLineColor.copy(alpha = 0.28f)),
                        startY = zeroY,
                        endY = h - padY
                    )
                )
                drawPath(
                    path = linePath,
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to lineColor,
                            0.49f to lineColor,
                            0.51f to negativeLineColor,
                            1.0f to negativeLineColor
                        ),
                        startY = padY,
                        endY = h - padY
                    ),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            } else {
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
            }

            // Interactive scrub crosshair & point dot
            if (selectedFraction != null) {
                val frac = selectedFraction.coerceIn(0f, 1f)
                val idx = (frac * (samples.size - 1)).toInt().coerceIn(0, samples.size - 1)
                val sx = (idx.toFloat() / (samples.size - 1)) * w
                val sy = padY + usableH * (1f - ((samples[idx] - minVal) / range).coerceIn(0f, 1f))
                val activeDotColor = if (bipolarZeroLine && samples[idx] < 0f) negativeLineColor else lineColor
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(sx, 0f),
                    end = Offset(sx, h),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawCircle(color = activeDotColor.copy(alpha = 0.35f), radius = 8.dp.toPx(), center = Offset(sx, sy))
                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(sx, sy))
            }
        }

        // Right-side min/max labels
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .height(chartHeight)
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            val fmt = if (bipolarZeroLine) "%.1f" else "%.0f"
            val maxTxt = if (bipolarZeroLine && rawMax > 0f) "+" + String.format(Locale.US, fmt, rawMax) else String.format(Locale.US, fmt, rawMax)
            val minTxt = String.format(Locale.US, fmt, rawMin)
            TnumText(
                text = "$maxTxt$unitSuffix",
                style = VoltTypography.labelMicro,
                color = palette.textSecondary
            )
            TnumText(
                text = "$minTxt$unitSuffix",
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
