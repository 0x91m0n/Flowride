package xyz.x91m0n.volttrack.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.MetricColumn
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale
import kotlin.math.sqrt

@Composable
fun GMeterWidget(
    telemetry: LiveTelemetryState,
    onToggleMountMode: ((String) -> Unit)? = null,
    onCalibrateMount: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    val isMount = telemetry.phoneMountMode == "mount"
    val totalG = sqrt(telemetry.forwardG * telemetry.forwardG + telemetry.lateralG * telemetry.lateralG)
    val roughColor = when {
        telemetry.roadRoughnessRms >= 2.6f -> palette.danger
        telemetry.roadRoughnessRms >= 1.4f -> palette.warning
        telemetry.roadRoughnessRms >= 0.05f -> palette.success
        else -> palette.textSecondary
    }

    OledCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Sensors, null, tint = palette.accent, modifier = Modifier.size(15.dp))
                    Text("G-МЕТР, КРЕН И ДОРОГА", style = VoltTypography.labelMicro, color = palette.textSecondary)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .clickable(enabled = onToggleMountMode != null) {
                            onToggleMountMode?.invoke(if (isMount) "pocket" else "mount")
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isMount) {
                            if (telemetry.isMountCalibrated) "На руле ✓" else "На руле (нет калибр.)"
                        } else "В кармане (GPS+IMU)",
                        style = VoltTypography.labelMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = if (isMount && !telemetry.isMountCalibrated) palette.warning else palette.accent
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 2D G-Ball Canvas (concentric 0.5G / 1.0G rings + glowing live dot)
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(43.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(43.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(82.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val rMax = size.minDimension / 2f - 4.dp.toPx()

                        // Crosshair axes
                        drawLine(palette.border.copy(alpha = 0.7f), Offset(c.x - rMax, c.y), Offset(c.x + rMax, c.y), 1.dp.toPx())
                        drawLine(palette.border.copy(alpha = 0.7f), Offset(c.x, c.y - rMax), Offset(c.x, c.y + rMax), 1.dp.toPx())

                        // 0.5G and 1.0G circles
                        drawCircle(palette.border, radius = rMax * 0.5f, center = c, style = Stroke(1.dp.toPx()))
                        drawCircle(palette.border.copy(alpha = 0.9f), radius = rMax, center = c, style = Stroke(1.2.dp.toPx()))

                        val gxNorm = (telemetry.lateralG / 1.0f).coerceIn(-1f, 1f)
                        val gyNorm = (-telemetry.forwardG / 1.0f).coerceIn(-1f, 1f)
                        val dotPos = Offset(c.x + gxNorm * rMax * 0.9f, c.y + gyNorm * rMax * 0.9f)
                        val dotColor = if (totalG >= 0.65f) palette.danger else palette.accent
                        drawCircle(dotColor.copy(alpha = 0.30f), radius = 10.dp.toPx(), center = dotPos)
                        drawCircle(dotColor, radius = 5.dp.toPx(), center = dotPos)
                        drawCircle(Color.White, radius = 2.dp.toPx(), center = dotPos)
                    }
                    TnumText(
                        text = String.format(Locale.US, "%.2fG", totalG),
                        style = VoltTypography.labelMicro.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = palette.textSecondary,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                    )
                }

                // Live metrics column
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn(
                            label = "Крен",
                            value = String.format(Locale.US, "%+.0f°", telemetry.leanAngleDeg),
                            valueColor = palette.textPrimary
                        )
                        MetricColumn(
                            label = "Покрытие",
                            value = telemetry.roadQualityLabel,
                            unit = if (telemetry.roadRoughnessRms > 0.05f) String.format(Locale.US, "%.1f", telemetry.roadRoughnessRms) else null,
                            valueColor = roughColor,
                            alignment = Alignment.End
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn(
                            label = "Удары",
                            value = if (telemetry.impactCount > 0) "${telemetry.impactCount}" else "0",
                            unit = telemetry.peakShockG.takeIf { it > 0.3f }?.let { String.format(Locale.US, "пик %.1fG", it) },
                            valueColor = if (telemetry.impactCount > 0) palette.danger else palette.textPrimary
                        )
                        MetricColumn(
                            label = "Барометр",
                            value = if (telemetry.hasBarometer && telemetry.baroPressureHpa != null) {
                                "${(telemetry.baroPressureHpa * 0.750062f).toInt()}"
                            } else "—",
                            unit = if (telemetry.hasBarometer) "мм" else null,
                            alignment = Alignment.End
                        )
                    }
                }
            }

            if (isMount && onCalibrateMount != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onCalibrateMount)
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (telemetry.isMountCalibrated) "Перекалибровать 0° на руле" else "Откалибровать 0° (держите ровно)",
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                        color = palette.accent
                    )
                }
            }
        }
    }
}
