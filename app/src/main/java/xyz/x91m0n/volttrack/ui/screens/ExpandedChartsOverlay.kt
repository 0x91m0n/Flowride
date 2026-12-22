package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.ui.components.MetricAreaChart
import xyz.x91m0n.volttrack.ui.components.SpeedZonesBarChart
import xyz.x91m0n.volttrack.ui.components.buildRideDetailedSeries
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.MetricColumn
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

enum class ExpandedChartTab(val id: String, val label: String) {
    OVERVIEW("overview", "Обзор"),
    SPEED("speed", "Скорость"),
    ALTITUDE("altitude", "Высота"),
    GRADE("grade", "Уклон"),
    ACCEL("accel", "Ускорение"),
    ROUGHNESS("roughness", "Дорога"),
    LEAN("lean", "Крен"),
    GPS_ACC("gps", "GPS ±м"),
    HEART_RATE("hr", "Пульс"),
    SPLITS("splits", "Сплиты")
}

@Composable
fun ExpandedChartsOverlay(
    ride: RideEntity,
    points: List<LiveTrackPoint>,
    scrubFraction: Float?,
    initialTab: ExpandedChartTab = ExpandedChartTab.OVERVIEW,
    onScrubFractionChange: (Float?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    val series = remember(points, ride.startedAtMs) {
        buildRideDetailedSeries(points, ride.startedAtMs)
    }
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    val availableTabs = remember(series.hasAltitude, series.hasHeartRate, series.hasRoughness, series.hasLean, series.kmSplits.size) {
        buildList {
            add(ExpandedChartTab.OVERVIEW)
            add(ExpandedChartTab.SPEED)
            if (series.hasAltitude) {
                add(ExpandedChartTab.ALTITUDE)
                add(ExpandedChartTab.GRADE)
            }
            add(ExpandedChartTab.ACCEL)
            if (series.hasRoughness) add(ExpandedChartTab.ROUGHNESS)
            if (series.hasLean) add(ExpandedChartTab.LEAN)
            add(ExpandedChartTab.GPS_ACC)
            if (series.hasHeartRate) add(ExpandedChartTab.HEART_RATE)
            if (series.kmSplits.isNotEmpty()) add(ExpandedChartTab.SPLITS)
        }
    }

    val safeActiveTab = if (activeTab in availableTabs) activeTab else ExpandedChartTab.OVERVIEW

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ride.title.ifBlank { Formatters.dateTimeShort(ride.startedAtMs) },
                        style = VoltMaterialTypography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TnumText(
                        text = "${Formatters.distanceKm(ride.distanceMeters)} км · ${Formatters.durationHms(ride.movingDurationMs)} · ${points.size} тчк",
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Закрыть графики", tint = palette.textPrimary)
                }
            }

            // Tab chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableTabs.forEach { tab ->
                    val selected = tab == safeActiveTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.accent else palette.surfaceElevated)
                            .border(
                                1.dp,
                                if (selected) palette.accent else palette.border,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { activeTab = tab }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = VoltTypography.labelMicro.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) palette.onAccent else palette.textPrimary
                        )
                    }
                }
            }

            // Live scrubbed telemetry readout
            if (points.isNotEmpty()) {
                val frac = scrubFraction ?: 0f
                val idx = (frac * (points.size - 1)).toInt().coerceIn(0, points.size - 1)
                val pt = points[idx]
                val distKm = series.cumulativeDistKm.getOrElse(idx) { 0f }
                val sec = series.elapsedSec.getOrElse(idx) { 0 }
                val grd = series.gradePercent.getOrElse(idx) { 0f }
                val acc = series.accelMs2.getOrElse(idx) { 0f }

                OledCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (scrubFraction != null) palette.accent.copy(alpha = 0.7f) else palette.border
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TnumText(
                                text = if (scrubFraction != null) {
                                    "Точка: ${String.format(Locale.US, "%.2f", distKm)} км · +${Formatters.durationSecCompact(sec)}"
                                } else {
                                    "Потяните любой график для точного замера"
                                },
                                style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                                color = if (scrubFraction != null) palette.accent else palette.textSecondary
                            )
                            if (scrubFraction != null) {
                                Text(
                                    text = "Сброс",
                                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                                    color = palette.textSecondary,
                                    modifier = Modifier.clickable { onScrubFractionChange(null) }
                                )
                            }
                        }
                        if (scrubFraction != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MetricColumn("Скор.", Formatters.speedKmh(pt.smoothedSpeedKmh), "км/ч", valueColor = palette.accent)
                                if (series.hasAltitude) {
                                    MetricColumn("Выс.", "${pt.altitudeMeters.toInt()}", "м", valueColor = palette.elevation)
                                    MetricColumn("Уклон", String.format(Locale.US, "%+.1f", grd), "%")
                                }
                                MetricColumn("Уск.", String.format(Locale.US, "%+.2f", acc), "м/с²")
                                MetricColumn("GPS", "±${pt.accuracyMeters.toInt()}", "м", alignment = Alignment.End)
                            }
                        }
                    }
                }
            }

            // Body content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (safeActiveTab) {
                    ExpandedChartTab.OVERVIEW -> {
                        ChartDetailCard(
                            title = "СКОРОСТЬ (км/ч)",
                            samples = series.speedKmh,
                            color = palette.accent,
                            unit = " км/ч",
                            heightDp = 120,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        OledCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("ЗОНЫ СКОРОСТИ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                                SpeedZonesBarChart(series.speedKmh, Modifier.fillMaxWidth())
                            }
                        }
                        if (series.hasAltitude) {
                            ChartDetailCard(
                                title = "ВЫСОТА (м)",
                                samples = series.altitudeM,
                                color = palette.elevation,
                                minFloor = 1f,
                                unit = " м",
                                heightDp = 115,
                                scrubFraction = scrubFraction,
                                onScrub = onScrubFractionChange
                            )
                            ChartDetailCard(
                                title = "УКЛОН (%)",
                                samples = series.gradePercent,
                                color = Color(0xFF22C55E),
                                negativeColor = Color(0xFFEF4444),
                                bipolarZeroLine = true,
                                unit = "%",
                                heightDp = 110,
                                scrubFraction = scrubFraction,
                                onScrub = onScrubFractionChange
                            )
                        }
                        ChartDetailCard(
                            title = "УСКОРЕНИЕ / ТОРМОЖЕНИЕ (м/с²)",
                            samples = series.accelMs2,
                            color = palette.accent,
                            negativeColor = Color(0xFFEF4444),
                            bipolarZeroLine = true,
                            unit = " м/с²",
                            heightDp = 110,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        if (series.hasRoughness) {
                            ChartDetailCard(
                                title = "КАЧЕСТВО ДОРОГИ (ТРЯСКА, м/с²)",
                                samples = series.roughnessRms,
                                color = Color(0xFFF59E0B),
                                unit = " м/с²",
                                heightDp = 105,
                                scrubFraction = scrubFraction,
                                onScrub = onScrubFractionChange
                            )
                        }
                        if (series.hasLean) {
                            ChartDetailCard(
                                title = "КРЕН В ПОВОРОТАХ (°)",
                                samples = series.leanAngleDeg,
                                color = Color(0xFF38BDF8),
                                negativeColor = Color(0xFFA78BFA),
                                bipolarZeroLine = true,
                                unit = "°",
                                heightDp = 105,
                                scrubFraction = scrubFraction,
                                onScrub = onScrubFractionChange
                            )
                        }
                        ChartDetailCard(
                            title = "ТОЧНОСТЬ GPS (±м)",
                            samples = series.gpsAccuracyM,
                            color = Color(0xFFF59E0B),
                            unit = " м",
                            heightDp = 100,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        if (series.hasHeartRate) {
                            ChartDetailCard(
                                title = "ПУЛЬС (bpm)",
                                samples = series.heartRateBpm,
                                color = palette.heartRate,
                                minFloor = 40f,
                                unit = " bpm",
                                heightDp = 110,
                                scrubFraction = scrubFraction,
                                onScrub = onScrubFractionChange
                            )
                        }
                    }

                    ExpandedChartTab.SPEED -> {
                        ChartDetailCard(
                            title = "ДЕТАЛЬНАЯ СКОРОСТЬ",
                            samples = series.speedKmh,
                            color = palette.accent,
                            unit = " км/ч",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.speedKmh, "км/ч", palette.accent)
                        OledCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("РАСПРЕДЕЛЕНИЕ ПО ЗОНАМ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                                SpeedZonesBarChart(series.speedKmh, Modifier.fillMaxWidth())
                            }
                        }
                    }

                    ExpandedChartTab.ALTITUDE -> {
                        ChartDetailCard(
                            title = "ПРОФИЛЬ ВЫСОТЫ",
                            samples = series.altitudeM,
                            color = palette.elevation,
                            minFloor = 1f,
                            unit = " м",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.altitudeM, "м", palette.elevation)
                    }

                    ExpandedChartTab.GRADE -> {
                        ChartDetailCard(
                            title = "УКЛОН ДОРОГИ (ПОДЪЁМ / СПУСК)",
                            samples = series.gradePercent,
                            color = Color(0xFF22C55E),
                            negativeColor = Color(0xFFEF4444),
                            bipolarZeroLine = true,
                            unit = "%",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.gradePercent, "%", Color(0xFF22C55E))
                    }

                    ExpandedChartTab.ACCEL -> {
                        ChartDetailCard(
                            title = "УСКОРЕНИЕ И ТОРМОЖЕНИЕ",
                            samples = series.accelMs2,
                            color = palette.accent,
                            negativeColor = Color(0xFFEF4444),
                            bipolarZeroLine = true,
                            unit = " м/с²",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.accelMs2, "м/с²", palette.accent)
                    }

                    ExpandedChartTab.ROUGHNESS -> {
                        ChartDetailCard(
                            title = "ТРЯСКА И КАЧЕСТВО ПОКРЫТИЯ (ВЫШЕ = ХУЖЕ)",
                            samples = series.roughnessRms,
                            color = Color(0xFFF59E0B),
                            unit = " м/с²",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.roughnessRms, "м/с²", Color(0xFFF59E0B))
                    }

                    ExpandedChartTab.LEAN -> {
                        ChartDetailCard(
                            title = "КРЕН В ПОВОРОТАХ (ЛЕВО / ПРАВО)",
                            samples = series.leanAngleDeg,
                            color = Color(0xFF38BDF8),
                            negativeColor = Color(0xFFA78BFA),
                            bipolarZeroLine = true,
                            unit = "°",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.leanAngleDeg, "°", Color(0xFF38BDF8))
                    }

                    ExpandedChartTab.GPS_ACC -> {
                        ChartDetailCard(
                            title = "ТОЧНОСТЬ GPS (ЧЕМ НИЖЕ, ТЕМ ЛУЧШЕ)",
                            samples = series.gpsAccuracyM,
                            color = Color(0xFFF59E0B),
                            unit = " м",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.gpsAccuracyM, "м", Color(0xFFF59E0B))
                    }

                    ExpandedChartTab.HEART_RATE -> {
                        ChartDetailCard(
                            title = "ПУЛЬС ПОЕЗДКИ",
                            samples = series.heartRateBpm,
                            color = palette.heartRate,
                            minFloor = 40f,
                            unit = " bpm",
                            heightDp = 240,
                            scrubFraction = scrubFraction,
                            onScrub = onScrubFractionChange
                        )
                        StatsSummaryCard(series.heartRateBpm, "bpm", palette.heartRate)
                    }

                    ExpandedChartTab.SPLITS -> {
                        OledCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("СПЛИТЫ ПО КИЛОМЕТРАМ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("КМ", style = VoltTypography.labelMicro, color = palette.textSecondary, modifier = Modifier.weight(0.7f))
                                    Text("СРЕДН.", style = VoltTypography.labelMicro, color = palette.textSecondary, modifier = Modifier.weight(1f))
                                    Text("МАКС", style = VoltTypography.labelMicro, color = palette.textSecondary, modifier = Modifier.weight(1f))
                                    Text("РЕЛЬЕФ", style = VoltTypography.labelMicro, color = palette.textSecondary, modifier = Modifier.weight(1f))
                                    Text("ВРЕМЯ", style = VoltTypography.labelMicro, color = palette.textSecondary, modifier = Modifier.weight(1f))
                                }
                                HorizontalDivider(color = palette.border)
                                series.kmSplits.forEach { split ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TnumText("${split.kmIndex}", VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.accent, modifier = Modifier.weight(0.7f))
                                        TnumText(Formatters.speedKmh(split.avgSpeedKmh), VoltTypography.compactMetric, color = palette.textPrimary, modifier = Modifier.weight(1f))
                                        TnumText(Formatters.speedKmh(split.maxSpeedKmh), VoltTypography.compactMetric, color = palette.textSecondary, modifier = Modifier.weight(1f))
                                        TnumText(String.format(Locale.US, "%+.0fм", split.elevDeltaM), VoltTypography.compactMetric, color = palette.elevation, modifier = Modifier.weight(1f))
                                        TnumText(Formatters.durationSecCompact(split.durationSec), VoltTypography.compactMetric, color = palette.textPrimary, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartDetailCard(
    title: String,
    samples: List<Float>,
    color: Color,
    heightDp: Int,
    scrubFraction: Float?,
    onScrub: (Float?) -> Unit,
    unit: String = "",
    minFloor: Float = 0f,
    bipolarZeroLine: Boolean = false,
    negativeColor: Color = Color(0xFFEF4444)
) {
    val palette = LocalVoltPalette.current
    OledCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = VoltTypography.labelMicro, color = palette.textSecondary)
            MetricAreaChart(
                samples = samples,
                lineColor = color,
                minFloor = minFloor,
                unitSuffix = unit.trim(),
                chartHeight = heightDp.dp,
                bipolarZeroLine = bipolarZeroLine,
                negativeLineColor = negativeColor,
                selectedFraction = scrubFraction,
                onScrubFractionChange = onScrub,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StatsSummaryCard(
    samples: List<Float>,
    unit: String,
    accentColor: Color
) {
    if (samples.isEmpty()) return
    val sorted = remember(samples) { samples.sorted() }
    val minV = sorted.first()
    val avgV = sorted.average().toFloat()
    val p90V = sorted[((sorted.size - 1) * 0.9f).toInt().coerceIn(0, sorted.lastIndex)]
    val maxV = sorted.last()

    OledCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricColumn("МИН", String.format(Locale.US, "%.1f", minV), unit)
            MetricColumn("СРЕДН.", String.format(Locale.US, "%.1f", avgV), unit)
            MetricColumn("P90", String.format(Locale.US, "%.1f", p90V), unit)
            MetricColumn("МАКС", String.format(Locale.US, "%.1f", maxV), unit, valueColor = accentColor, alignment = Alignment.End)
        }
    }
}
