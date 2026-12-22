package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.RoadSafetyAnalyzer
import xyz.x91m0n.volttrack.domain.RoadSurfaceLevel
import xyz.x91m0n.volttrack.domain.model.WeatherSnapshot
import xyz.x91m0n.volttrack.network.OpenMeteoClient
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@Composable
fun WeatherDetailOverlay(
    snapshot: WeatherSnapshot,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 75.dp.toPx() }
    val assessment = RoadSafetyAnalyzer.analyze(snapshot)

    val statusColor = when (assessment.level) {
        RoadSurfaceLevel.BLACK_ICE -> palette.danger
        RoadSurfaceLevel.SLIPPERY -> palette.warning
        RoadSurfaceLevel.WET -> palette.elevation
        RoadSurfaceLevel.HIGH_WIND -> palette.warning
        RoadSurfaceLevel.DRY -> palette.success
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onDismiss)
            .statusBarsPadding()
            .padding(top = 14.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false, onClick = {})
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp, bottom = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pull-down drag header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var totalY = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalY = 0f },
                            onVerticalDrag = { _, dy -> totalY += dy },
                            onDragEnd = { if (totalY > dismissThresholdPx) onDismiss() }
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(palette.border)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TnumText(
                                text = "${snapshot.tempC.toInt()}°C",
                                style = VoltTypography.heroMetric.copy(fontSize = 36.sp),
                                color = palette.textPrimary
                            )
                            Column {
                                Text(snapshot.label, style = VoltMaterialTypography.titleMedium.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                                snapshot.apparentTempC?.let { app ->
                                    TnumText("Ощущается как ${app.toInt()}°C", VoltTypography.labelMicro, color = palette.textSecondary)
                                }
                            }
                        }
                        val sunText = if (!snapshot.sunriseLabel.isNullOrBlank() && !snapshot.sunsetLabel.isNullOrBlank()) {
                            " · ☀ ${snapshot.sunriseLabel}–${snapshot.sunsetLabel}"
                        } else ""
                        Text(
                            "Обновлено в ${Formatters.timeOfDayHms(snapshot.fetchedAtMs)}$sunText",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isRefreshing) {
                            Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.accent
                                )
                            }
                        } else {
                            IconButton(onClick = onRefresh, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.Refresh, "Обновить", tint = palette.accent)
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.Close, "Закрыть", tint = palette.textSecondary)
                        }
                    }
                }
            }

            // Prominent Road Surface / Black Ice Banner
            OledCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = statusColor.copy(alpha = 0.14f),
                borderColor = statusColor.copy(alpha = 0.65f)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.AcUnit, null, tint = statusColor, modifier = Modifier.size(18.dp))
                            Text(
                                text = assessment.title,
                                style = VoltMaterialTypography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = statusColor,
                                maxLines = 2
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusColor)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = assessment.level.badge,
                                style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                                color = Color.Black
                            )
                        }
                    }

                    Text(
                        text = assessment.summary,
                        style = VoltMaterialTypography.bodyMedium,
                        color = palette.textPrimary
                    )

                    // Real measured factors from provider (no fabricated %)
                    if (assessment.measuredFactors.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.background.copy(alpha = 0.7f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            TnumText(
                                text = "Источник: ${snapshot.sourceName}\n${assessment.measuredFactors}",
                                style = VoltTypography.labelMicro,
                                color = statusColor,
                                maxLines = 3
                            )
                        }
                    }

                    Text(
                        text = assessment.maintenanceNote,
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary
                    )

                    assessment.tips.forEach { tip ->
                        Text(
                            text = "• $tip",
                            style = VoltTypography.labelMicro,
                            color = palette.textPrimary.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            if (assessment.batteryColdWarning) {
                OledCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = palette.elevation.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.BatteryAlert, null, tint = palette.elevation, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Холод снижает токоотдачу и реальный пробег аккумулятора — учитывайте просадку напряжения.",
                            style = VoltTypography.labelMicro,
                            color = palette.textPrimary
                        )
                    }
                }
            }

            // 2x3 Detailed Telemetry Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeatherCell(
                    icon = Icons.Rounded.Air,
                    label = "Ветер (${RoadSafetyAnalyzer.windDirectionLabel(snapshot.windDirectionDeg)})",
                    value = "${snapshot.windSpeedKmh.toInt()} км/ч",
                    sub = snapshot.windGustsKmh?.let { "порывы ${it.toInt()}" },
                    modifier = Modifier.weight(1f)
                )
                WeatherCell(
                    icon = Icons.Rounded.WaterDrop,
                    label = "Влажность",
                    value = snapshot.humidityPercent?.let { "$it%" } ?: "—",
                    sub = snapshot.dewPointC?.let { "роса ${it.toInt()}°C" },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val snowValue = when {
                    snapshot.snowDepthCm >= 1.0 -> String.format(Locale.US, "%.0f см", snapshot.snowDepthCm)
                    snapshot.snowDepthCm > 0.0 -> "< 1 см"
                    else -> "нет"
                }
                val snowSub = buildString {
                    if (snapshot.snowfall24hCm >= 0.1) {
                        append(String.format(Locale.US, "за 24ч +%.1f см", snapshot.snowfall24hCm))
                    } else if (snapshot.snowfallCm > 0.0) {
                        append(String.format(Locale.US, "сейчас %.1f см/ч", snapshot.snowfallCm))
                    }
                    if (snapshot.precipitationMm > 0.0) {
                        if (isNotEmpty()) append(" · ")
                        append(String.format(Locale.US, "%.1f мм", snapshot.precipitationMm))
                    }
                    if (isEmpty()) append("без осадков")
                }
                WeatherCell(
                    icon = Icons.Rounded.AcUnit,
                    label = "Снежный покров",
                    value = snowValue,
                    sub = snowSub,
                    modifier = Modifier.weight(1f)
                )
                WeatherCell(
                    icon = Icons.Rounded.Visibility,
                    label = "Видимость",
                    value = snapshot.visibilityMeters?.let {
                        if (it >= 1000) String.format(Locale.US, "%.1f км", it / 1000.0) else "${it.toInt()} м"
                    } ?: "—",
                    sub = if (snapshot.hadFreezeThaw24h) "переход 0°C за 24ч" else null,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeatherCell(
                    icon = Icons.Rounded.Speed,
                    label = "Давление",
                    value = snapshot.pressureHpa?.let { "${RoadSafetyAnalyzer.hpaToMmHg(it)} мм" } ?: "—",
                    sub = snapshot.pressureHpa?.let { "${it.toInt()} гПа" },
                    modifier = Modifier.weight(1f)
                )
                val surfLabel = if (snapshot.surfaceTempC != null) "Почва / Роса" else "Точка росы"
                val surfVal = snapshot.surfaceTempC?.let { String.format(Locale.US, "%.1f°C", it) }
                    ?: snapshot.dewPointC?.let { String.format(Locale.US, "%.1f°C", it) }
                    ?: "—"
                val surfSub = when {
                    snapshot.surfaceTempC != null && snapshot.dewPointC != null ->
                        String.format(Locale.US, "роса %.1f°C", snapshot.dewPointC)
                    snapshot.dewPointC != null && snapshot.tempC - snapshot.dewPointC <= 2.0 -> "риск наледи"
                    else -> "норма"
                }
                WeatherCell(
                    icon = Icons.Rounded.Thermostat,
                    label = surfLabel,
                    value = surfVal,
                    sub = surfSub,
                    modifier = Modifier.weight(1f)
                )
            }

            // Hourly forecast strip
            if (snapshot.hourlyForecast.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ПРОГНОЗ НА БЛИЖАЙШИЕ ЧАСЫ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        snapshot.hourlyForecast.forEach { hr ->
                            OledCard(modifier = Modifier.width(82.dp)) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    TnumText(hr.hourLabel, VoltTypography.labelMicro, color = palette.textSecondary)
                                    TnumText(
                                        "${hr.tempC.toInt()}°",
                                        VoltTypography.cardMetric.copy(fontSize = 18.sp),
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        OpenMeteoClient.describeWmoCode(hr.weatherCode).take(8),
                                        style = VoltTypography.labelMicro.copy(fontSize = 9.sp),
                                        color = palette.textSecondary,
                                        maxLines = 1
                                    )
                                    TnumText(
                                        "${hr.precipProbPercent}% · ${hr.windKmh.toInt()}",
                                        VoltTypography.labelMicro.copy(fontSize = 9.sp),
                                        color = palette.elevation
                                    )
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
private fun WeatherCell(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String?,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    OledCard(modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(icon, null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Text(label, style = VoltTypography.labelMicro, color = palette.textSecondary, maxLines = 1)
            }
            TnumText(value, VoltTypography.cardMetric.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = palette.textPrimary)
            if (!sub.isNullOrBlank()) {
                Text(sub, style = VoltTypography.labelMicro, color = palette.textSecondary, maxLines = 1)
            }
        }
    }
}
