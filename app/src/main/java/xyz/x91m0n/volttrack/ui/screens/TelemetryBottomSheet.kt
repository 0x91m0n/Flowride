package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.model.AppTab
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.ui.components.GMeterWidget
import xyz.x91m0n.volttrack.ui.components.MetricAreaChart
import xyz.x91m0n.volttrack.ui.components.SpeedZonesBarChart
import xyz.x91m0n.volttrack.ui.theme.HoldToStopButton
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.MetricColumn
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

enum class SheetDetent {
    PEEK,
    HALF,
    FULL
}

@Composable
fun TelemetrySheetContent(
    telemetry: LiveTelemetryState,
    selectedTab: AppTab,
    detent: SheetDetent,
    showBatteryMetrics: Boolean,
    estimatedRangeKm: Double?,
    onSelectTab: (AppTab) -> Unit,
    onSetDetent: (SheetDetent) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onShortTapStopHint: () -> Unit,
    onToggleMountMode: (String) -> Unit = {},
    onCalibrateMount: () -> Unit = {},
    onAddIncident: () -> Unit = {},
    historyContent: @Composable () -> Unit,
    maintenanceContent: @Composable () -> Unit,
    settingsContent: @Composable () -> Unit
) {
    val palette = LocalVoltPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val isExpanded = detent != SheetDetent.PEEK
    val isFullHeight = detent == SheetDetent.FULL

    val halfHeightDp = 350.dp
    val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val fullHeightDp = (screenHeightDp - statusBarTopDp - 300.dp).coerceIn(380.dp, 580.dp)
    val baseBodyHeight = when (detent) {
        SheetDetent.PEEK -> 0.dp
        SheetDetent.HALF -> halfHeightDp
        SheetDetent.FULL -> fullHeightDp
    }

    var liveDragOffsetPx by remember { mutableFloatStateOf(0f) }
    val dragOffsetDp = with(density) { liveDragOffsetPx.toDp() }
    val animatedBodyHeight by animateDpAsState(
        targetValue = (baseBodyHeight - dragOffsetDp).coerceIn(0.dp, fullHeightDp + 24.dp),
        label = "sheetHeight"
    )

    val smallThresholdPx = with(density) { 55.dp.toPx() }
    val largeThresholdPx = with(density) { 170.dp.toPx() }

    val sheetDragModifier = Modifier.pointerInput(detent) {
        var totalDragY = 0f
        detectVerticalDragGestures(
            onDragStart = {
                totalDragY = 0f
                liveDragOffsetPx = 0f
            },
            onVerticalDrag = { _, dy ->
                totalDragY += dy
                liveDragOffsetPx = totalDragY
            },
            onDragCancel = {
                totalDragY = 0f
                liveDragOffsetPx = 0f
            },
            onDragEnd = {
                val target = when (detent) {
                    SheetDetent.PEEK -> when {
                        totalDragY < -largeThresholdPx -> SheetDetent.FULL
                        totalDragY < -smallThresholdPx -> SheetDetent.HALF
                        else -> SheetDetent.PEEK
                    }
                    SheetDetent.HALF -> when {
                        totalDragY < -smallThresholdPx -> SheetDetent.FULL
                        totalDragY > smallThresholdPx -> SheetDetent.PEEK
                        else -> SheetDetent.HALF
                    }
                    SheetDetent.FULL -> when {
                        totalDragY > largeThresholdPx -> SheetDetent.PEEK
                        totalDragY > smallThresholdPx -> SheetDetent.HALF
                        else -> SheetDetent.FULL
                    }
                }
                liveDragOffsetPx = 0f
                if (target != detent) {
                    onSetDetent(target)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .border(1.dp, palette.border, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 14.dp)
    ) {
        // Draggable header zone (handle + speed/metrics cockpit) so pulling down works anywhere up top
        Column(modifier = Modifier.fillMaxWidth().then(sheetDragModifier)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onSetDetent(if (isExpanded) SheetDetent.PEEK else SheetDetent.HALF)
                    }
                    .padding(vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(palette.border)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                        contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (isExpanded) {
                    IconButton(
                        onClick = {
                            onSetDetent(if (isFullHeight) SheetDetent.HALF else SheetDetent.FULL)
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (isFullHeight) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                            contentDescription = if (isFullHeight) "Обычный размер" else "На весь экран",
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Always-visible compact cockpit header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TnumText(
                        text = Formatters.speedKmh(telemetry.currentSpeedKmh),
                        style = VoltTypography.heroMetric,
                        color = if (telemetry.currentSpeedKmh >= 1.8f) palette.accent else palette.textPrimary
                    )
                    Text(
                        text = "КМ/Ч",
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    MetricColumn(
                        label = "Дист.",
                        value = Formatters.distanceKm(telemetry.distanceMeters),
                        unit = "км",
                        alignment = Alignment.End
                    )
                    MetricColumn(
                        label = "Время",
                        value = Formatters.durationHms(telemetry.movingDurationMs),
                        alignment = Alignment.End
                    )
                    MetricColumn(
                        label = "Ср.движ",
                        value = Formatters.speedKmh(telemetry.movingAvgSpeedKmh),
                        unit = "км/ч",
                        alignment = Alignment.End
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Action row: Start / Pause / Stop
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (telemetry.status) {
                TrackingStatus.IDLE -> {
                    OledActionButton(
                        text = "Старт поездки",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartOrResume()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                TrackingStatus.RECORDING -> {
                    OledActionButton(
                        text = "Пауза",
                        icon = Icons.Rounded.Pause,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPause()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    HoldToStopButton(
                        text = "Стоп",
                        icon = Icons.Rounded.Stop,
                        onConfirmedStop = onStop,
                        onShortTapHint = onShortTapStopHint,
                        modifier = Modifier.weight(1f)
                    )
                    OledActionButton(
                        text = "",
                        icon = Icons.Rounded.WarningAmber,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.warning,
                        borderColor = palette.warning.copy(alpha = 0.6f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAddIncident()
                        },
                        modifier = Modifier.width(50.dp)
                    )
                }
                TrackingStatus.PAUSED, TrackingStatus.AUTO_PAUSED -> {
                    OledActionButton(
                        text = "Продолжить",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartOrResume()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    HoldToStopButton(
                        text = "Стоп",
                        icon = Icons.Rounded.Stop,
                        onConfirmedStop = onStop,
                        onShortTapHint = onShortTapStopHint,
                        modifier = Modifier.weight(1f)
                    )
                    OledActionButton(
                        text = "",
                        icon = Icons.Rounded.WarningAmber,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.warning,
                        borderColor = palette.warning.copy(alpha = 0.6f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAddIncident()
                        },
                        modifier = Modifier.width(50.dp)
                    )
                }
            }
        }

        // Expanded tabbed area (also follows live upward pull from PEEK!)
        if (isExpanded || animatedBodyHeight > 12.dp) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = palette.border)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(sheetDragModifier)
                    .background(palette.background, RoundedCornerShape(12.dp))
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AppTab.entries.forEach { tab ->
                    val active = tab == selectedTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) palette.surfaceElevated else palette.background)
                            .border(
                                width = if (active) 1.dp else 0.dp,
                                color = if (active) palette.accent.copy(alpha = 0.55f) else Color.Transparent,
                                shape = RoundedCornerShape(9.dp)
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = VoltTypography.labelMicro.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) palette.accent else palette.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(animatedBodyHeight)
            ) {
                when (selectedTab) {
                    AppTab.TELEMETRY -> TelemetryDetailsTab(
                        telemetry = telemetry,
                        showBatteryMetrics = showBatteryMetrics,
                        estimatedRangeKm = estimatedRangeKm,
                        onToggleMountMode = onToggleMountMode,
                        onCalibrateMount = onCalibrateMount
                    )
                    AppTab.HISTORY -> historyContent()
                    AppTab.MAINTENANCE -> maintenanceContent()
                    AppTab.SETTINGS -> settingsContent()
                }
            }
        }
    }
}

@Composable
private fun TelemetryDetailsTab(
    telemetry: LiveTelemetryState,
    showBatteryMetrics: Boolean,
    estimatedRangeKm: Double?,
    onToggleMountMode: (String) -> Unit = {},
    onCalibrateMount: () -> Unit = {}
) {
    val palette = LocalVoltPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Dual statistics & kinematics card
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("ДВИЖЕНИЕ И ДИНАМИКА", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricColumn("Общее время", Formatters.durationHms(telemetry.totalDurationMs))
                    MetricColumn("Общая средн.", Formatters.speedKmh(telemetry.totalAvgSpeedKmh), "км/ч")
                    MetricColumn(
                        "Макс",
                        Formatters.speedKmh(telemetry.maxSpeedKmh),
                        "км/ч",
                        valueColor = palette.accent,
                        alignment = Alignment.End
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricColumn("В движении", Formatters.durationHms(telemetry.movingDurationMs))
                    MetricColumn("Ср. в движ.", Formatters.speedKmh(telemetry.movingAvgSpeedKmh), "км/ч")
                    MetricColumn(
                        "Ускорение",
                        String.format(Locale.US, "%+.1f", telemetry.currentAccelMs2),
                        "м/с²",
                        alignment = Alignment.End
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricColumn(
                        "Высота",
                        telemetry.currentAltitudeMeters?.let { "${it.toInt()}" } ?: "—",
                        if (telemetry.currentAltitudeMeters != null) "м" else null
                    )
                    MetricColumn(
                        "Уклон",
                        String.format(Locale.US, "%+.1f", telemetry.currentGradePercent),
                        "%"
                    )
                    MetricColumn(
                        "Точек GPS",
                        telemetry.trackPoints.size.toString(),
                        telemetry.currentAccuracyMeters?.let { "±${it.toInt()}м" },
                        alignment = Alignment.End
                    )
                }
            }
        }

        // Live 2D G-Meter, Lean Angle, Road Roughness, Impact Counter & Barometer
        GMeterWidget(
            telemetry = telemetry,
            onToggleMountMode = onToggleMountMode,
            onCalibrateMount = onCalibrateMount
        )

        // Speed chart
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("ГРАФИК СКОРОСТИ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    TnumText(
                        text = "пик ${Formatters.speedKmh(telemetry.maxSpeedKmh)} км/ч",
                        style = VoltTypography.labelMicro,
                        color = palette.accent
                    )
                }
                MetricAreaChart(
                    samples = telemetry.speedHistory,
                    lineColor = palette.accent,
                    unitSuffix = "",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Speed zones distribution
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("РАСПРЕДЕЛЕНИЕ ПО ЗОНАМ СКОРОСТИ (КМ/Ч)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                SpeedZonesBarChart(
                    speedSamplesKmh = telemetry.speedHistory,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Elevation profile chart
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("ПРОФИЛЬ ВЫСОТЫ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    TnumText(
                        text = "+${telemetry.elevationGainMeters.toInt()} м / -${telemetry.elevationLossMeters.toInt()} м",
                        style = VoltTypography.labelMicro,
                        color = palette.elevation
                    )
                }
                MetricAreaChart(
                    samples = telemetry.altitudeHistory,
                    lineColor = palette.elevation,
                    emptyLabel = "Высота появится во время поездки",
                    minFloor = 1f,
                    unitSuffix = "м",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Heart rate chart (shown if BLE HR sensor connected or recorded samples exist)
        if (telemetry.currentHeartRateBpm != null || telemetry.heartRateHistory.isNotEmpty()) {
            OledCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ПУЛЬС (MI BAND / BLE)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        TnumText(
                            text = buildString {
                                telemetry.currentHeartRateBpm?.let { append("$it bpm") }
                                telemetry.avgHeartRateBpm?.let { append(" · ср $it") }
                                telemetry.maxHeartRateBpm?.let { append(" · макс $it") }
                            },
                            style = VoltTypography.labelMicro,
                            color = palette.heartRate
                        )
                    }
                    MetricAreaChart(
                        samples = telemetry.heartRateHistory.map { it.toFloat() },
                        lineColor = palette.heartRate,
                        emptyLabel = "Ожидание данных пульса…",
                        minFloor = 40f,
                        unitSuffix = "",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Optional Battery + Weather summary
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (showBatteryMetrics) {
                    MetricColumn("Старт вольтаж", Formatters.voltage(telemetry.startVoltage))
                    MetricColumn(
                        "Прогноз хода",
                        estimatedRangeKm?.let { String.format("%.0f", it) } ?: "—",
                        if (estimatedRangeKm != null) "км" else null
                    )
                } else {
                    MetricColumn("Погода", telemetry.weatherLabel ?: "—")
                    MetricColumn(
                        "Ветер",
                        telemetry.weatherWindKmh?.let { "${it.toInt()}" } ?: "—",
                        if (telemetry.weatherWindKmh != null) "км/ч" else null
                    )
                }
                MetricColumn(
                    label = if (showBatteryMetrics) "Погода" else "Темп.",
                    value = telemetry.weatherTempC?.let { "${it.toInt()}°C" } ?: "—",
                    unit = if (showBatteryMetrics) telemetry.weatherWindKmh?.let { "${it.toInt()} км/ч" } else null,
                    alignment = Alignment.End
                )
            }
        }
    }
}

@Composable
fun SpeedSparkline(
    samples: List<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    MetricAreaChart(
        samples = samples,
        lineColor = accentColor,
        modifier = modifier
    )
}
