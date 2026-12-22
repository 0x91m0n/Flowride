package xyz.x91m0n.volttrack.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.media.NowPlayingState
import xyz.x91m0n.volttrack.ui.components.DashStyle
import xyz.x91m0n.volttrack.ui.components.GMeterWidget
import xyz.x91m0n.volttrack.ui.components.SpeedEffectsOverlay
import xyz.x91m0n.volttrack.ui.components.SpeedometerDisplay
import xyz.x91m0n.volttrack.ui.theme.HoldToStopButton
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.MetricColumn
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCapsule
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.OledIconCircleButton
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@Composable
fun DashModeScreen(
    telemetry: LiveTelemetryState,
    estimatedRangeKm: Double?,
    showBatteryMetrics: Boolean,
    dashStyle: DashStyle,
    maxSpeedKmh: Float,
    speedWarningKmh: Float,
    enableMotionEffects: Boolean,
    nowPlaying: NowPlayingState,
    onCycleDashStyle: () -> Unit,
    onMediaPrev: () -> Unit,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    onMediaExpand: () -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onShortTapStopHint: () -> Unit,
    onExitDash: () -> Unit
) {
    val palette = LocalVoltPalette.current
    val haptic = LocalHapticFeedback.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var burnInStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            burnInStep = (burnInStep + 1) % 4
        }
    }
    val pixelShift = when (burnInStep) {
        1 -> IntOffset(2, 0)
        2 -> IntOffset(2, 2)
        3 -> IntOffset(0, 2)
        else -> IntOffset(0, 0)
    }

    val isRecording = telemetry.status == TrackingStatus.RECORDING
    val isOverSpeed = speedWarningKmh > 0f && telemetry.currentSpeedKmh >= speedWarningKmh

    LaunchedEffect(isOverSpeed) {
        if (isOverSpeed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val topBar: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OledCapsule(
                    borderColor = if (isRecording) palette.danger.copy(alpha = 0.7f) else palette.border
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                when (telemetry.status) {
                                    TrackingStatus.RECORDING -> palette.danger
                                    TrackingStatus.PAUSED, TrackingStatus.AUTO_PAUSED -> palette.warning
                                    TrackingStatus.IDLE -> palette.textSecondary
                                }
                            )
                    )
                    Text(
                        text = when {
                            telemetry.isMockMode && isRecording -> "REC · TEST"
                            telemetry.status == TrackingStatus.RECORDING -> "REC"
                            telemetry.status == TrackingStatus.AUTO_PAUSED -> "АВТО"
                            telemetry.status == TrackingStatus.PAUSED -> "ПАУЗА"
                            else -> "ГОТОВ"
                        },
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                }

                OledCapsule(
                    onClick = onCycleDashStyle,
                    borderColor = palette.accent.copy(alpha = 0.55f)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, "Стиль", tint = palette.accent, modifier = Modifier.size(14.dp))
                    Text(
                        text = dashStyle.label,
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                }

                telemetry.currentHeartRateBpm?.let { bpm ->
                    OledCapsule(borderColor = palette.heartRate.copy(alpha = 0.6f)) {
                        Icon(Icons.Rounded.Favorite, "Пульс", tint = palette.heartRate, modifier = Modifier.size(14.dp))
                        TnumText("$bpm", VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                    }
                }

                if (isOverSpeed) {
                    OledCapsule(
                        containerColor = palette.danger.copy(alpha = 0.25f),
                        borderColor = palette.danger
                    ) {
                        Icon(Icons.Rounded.WarningAmber, "Превышение", tint = palette.danger, modifier = Modifier.size(14.dp))
                        TnumText(
                            ">${speedWarningKmh.toInt()}",
                            VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = palette.danger
                        )
                    }
                }
            }

            OledIconCircleButton(
                icon = Icons.Rounded.CloseFullscreen,
                contentDescription = "Вернуться к карте",
                onClick = onExitDash,
                iconTint = palette.accent
            )
        }
    }

    val controlsRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (telemetry.status) {
                TrackingStatus.IDLE -> {
                    OledActionButton(
                        text = "СТАРТ ПОЕЗДКИ",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartOrResume()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 56.dp
                    )
                }
                TrackingStatus.RECORDING -> {
                    OledActionButton(
                        text = "ПАУЗА",
                        icon = Icons.Rounded.Pause,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPause()
                        },
                        modifier = Modifier.weight(1f),
                        minHeight = 56.dp
                    )
                    HoldToStopButton(
                        text = "СТОП (держать)",
                        icon = Icons.Rounded.Stop,
                        onConfirmedStop = onStop,
                        onShortTapHint = onShortTapStopHint,
                        modifier = Modifier.weight(1f),
                        minHeight = 56.dp
                    )
                }
                TrackingStatus.PAUSED, TrackingStatus.AUTO_PAUSED -> {
                    OledActionButton(
                        text = "ДАЛЬШЕ",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartOrResume()
                        },
                        modifier = Modifier.weight(1f),
                        minHeight = 56.dp
                    )
                    HoldToStopButton(
                        text = "СТОП (держать)",
                        icon = Icons.Rounded.Stop,
                        onConfirmedStop = onStop,
                        onShortTapHint = onShortTapStopHint,
                        modifier = Modifier.weight(1f),
                        minHeight = 56.dp
                    )
                }
            }
        }
    }

    val metricsCard: @Composable () -> Unit = {
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricColumn(
                        label = "Дистанция",
                        value = Formatters.distanceKm(telemetry.distanceMeters),
                        unit = "км",
                        valueStyle = VoltTypography.heroMetric.copy(fontSize = 26.sp),
                        valueColor = palette.accent
                    )
                    MetricColumn(
                        label = "В движении",
                        value = Formatters.durationHms(telemetry.movingDurationMs),
                        valueStyle = VoltTypography.heroMetric.copy(fontSize = 26.sp),
                        alignment = Alignment.End
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricColumn(label = "Макс", value = Formatters.speedKmh(telemetry.maxSpeedKmh), unit = "км/ч")
                    MetricColumn(label = "Средняя", value = Formatters.speedKmh(telemetry.movingAvgSpeedKmh), unit = "км/ч")
                    if (showBatteryMetrics) {
                        MetricColumn(
                            label = "Запас хода",
                            value = estimatedRangeKm?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                            unit = if (estimatedRangeKm != null) "км" else null,
                            alignment = Alignment.End
                        )
                    } else {
                        MetricColumn(
                            label = "Высота",
                            value = telemetry.currentAltitudeMeters?.let { "${it.toInt()}" } ?: "—",
                            unit = if (telemetry.currentAltitudeMeters != null) "м" else null,
                            alignment = Alignment.End
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isOverSpeed) Color(0xFF1A0505) else Color.Black)
    ) {
        if (enableMotionEffects) {
            SpeedEffectsOverlay(
                speedKmh = telemetry.currentSpeedKmh,
                accelMs2 = telemetry.currentAccelMs2,
                accentColor = if (isOverSpeed) palette.danger else palette.accent
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .offset { pixelShift }
        ) {
        if (isLandscape) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                topBar()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        SpeedometerDisplay(
                            speedKmh = telemetry.currentSpeedKmh,
                            maxSpeedKmh = maxSpeedKmh,
                            accelMs2 = telemetry.currentAccelMs2,
                            style = dashStyle,
                            isOverSpeedWarning = isOverSpeed
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1.1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        metricsCard()
                        Spacer(modifier = Modifier.height(6.dp))
                        NowPlayingBar(
                            nowPlaying = nowPlaying,
                            onPrev = onMediaPrev,
                            onPlayPause = onMediaPlayPause,
                            onNext = onMediaNext,
                            onExpand = onMediaExpand
                        )
                        controlsRow()
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                topBar()
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    SpeedometerDisplay(
                        speedKmh = telemetry.currentSpeedKmh,
                        maxSpeedKmh = maxSpeedKmh,
                        accelMs2 = telemetry.currentAccelMs2,
                        style = dashStyle,
                        isOverSpeedWarning = isOverSpeed
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NowPlayingBar(
                        nowPlaying = nowPlaying,
                        onPrev = onMediaPrev,
                        onPlayPause = onMediaPlayPause,
                        onNext = onMediaNext,
                        onExpand = onMediaExpand
                    )
                    metricsCard()
                    GMeterWidget(telemetry = telemetry)
                    controlsRow()
                }
            }
        }
        }
    }
}
