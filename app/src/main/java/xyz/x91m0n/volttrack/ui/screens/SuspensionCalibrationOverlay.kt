package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.domain.SuspensionCalibrator
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.tracking.ScooterImuEngine
import xyz.x91m0n.volttrack.ui.components.MetricAreaChart
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@Composable
fun SuspensionCalibrationOverlay(
    points: List<LiveTrackPoint>,
    currentScale: Float,
    onSaveCalibration: (Float) -> Unit,
    onResetCalibration: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    val segments = remember(points, currentScale) {
        SuspensionCalibrator.buildSegments(points, targetSegmentCount = 14, currentScale = currentScale)
    }
    var markedIndices by remember(points) { mutableStateOf(emptySet<Int>()) }
    val previewResult = remember(segments, markedIndices) {
        SuspensionCalibrator.computeCalibration(segments, markedIndices)
    }
    val rawSeries = remember(points, currentScale) {
        points.map { (it.roughnessRms ?: 0f) / currentScale.coerceAtLeast(0.1f) }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Калибровка подвески", style = VoltMaterialTypography.titleLarge, color = palette.textPrimary)
                    Text(
                        text = "Отметьте участки, где явно трясло — ровные не трогайте.",
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Закрыть", tint = palette.textPrimary)
                }
            }

            if (rawSeries.size >= 2) {
                OledCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("СЫРАЯ ТРЯСКА ПОЕЗДКИ (до калибровки)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        MetricAreaChart(
                            samples = rawSeries,
                            lineColor = Color(0xFFF59E0B),
                            unitSuffix = "",
                            chartHeight = 90.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (segments.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "В этой поездке мало данных датчика тряски. Запишите хотя бы 150 м с v1.7+.",
                        style = VoltMaterialTypography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(segments, key = { it.index }) { seg ->
                        val marked = seg.index in markedIndices
                        val previewScale = previewResult?.scale ?: currentScale
                        val calibratedLabel = ScooterImuEngine.classifyRoadQuality(seg.medianRms * previewScale)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (marked) palette.warning.copy(alpha = 0.14f) else palette.surface)
                                .border(
                                    1.dp,
                                    if (marked) palette.warning else palette.border,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    markedIndices = if (marked) markedIndices - seg.index else markedIndices + seg.index
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (marked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (marked) palette.warning else palette.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    TnumText(
                                        text = String.format(Locale.US, "%.2f – %.2f км · %.0f км/ч", seg.startKm, seg.endKm, seg.avgSpeedKmh),
                                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                                        color = palette.textPrimary
                                    )
                                    TnumText(
                                        text = String.format(Locale.US, "сырой RMS %.2f (пик %.2f) → %s", seg.medianRms, seg.maxRms, calibratedLabel),
                                        style = VoltTypography.labelMicro,
                                        color = if (marked) palette.warning else palette.textSecondary
                                    )
                                }
                            }
                            if (marked) {
                                Text(
                                    "ТРЯСЛО",
                                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.ExtraBold),
                                    color = palette.warning
                                )
                            }
                        }
                    }
                }
            }

            // Bottom summary & actions
            OledCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.accent.copy(alpha = 0.55f)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TnumText(
                        text = previewResult?.let {
                            String.format(
                                Locale.US,
                                "Новый коэффициент подвески: %.2fx (отмечено: %d, ровных: %d)",
                                it.scale, it.markedCount, it.unmarkedCount
                            )
                        } ?: String.format(Locale.US, "Текущий коэффициент: %.2fx · выберите хотя бы 1 тряский участок", currentScale),
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                        color = if (previewResult != null) palette.accent else palette.textSecondary
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OledActionButton(
                            text = "Сброс (1.0x)",
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textSecondary,
                            borderColor = palette.border,
                            onClick = onResetCalibration,
                            modifier = Modifier.weight(1f),
                            minHeight = 42.dp
                        )
                        OledActionButton(
                            text = "Сохранить",
                            containerColor = if (previewResult != null) palette.accent else palette.surfaceElevated,
                            contentColor = if (previewResult != null) palette.onAccent else palette.textSecondary,
                            borderColor = if (previewResult != null) palette.accent else palette.border,
                            onClick = { previewResult?.let { onSaveCalibration(it.scale) } },
                            modifier = Modifier.weight(1.3f),
                            minHeight = 42.dp
                        )
                    }
                }
            }
        }
    }
}
