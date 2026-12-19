package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.RoadSafetyAnalyzer
import xyz.x91m0n.volttrack.domain.RoadSurfaceLevel
import xyz.x91m0n.volttrack.domain.model.CameraMode
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledCapsule
import xyz.x91m0n.volttrack.ui.theme.OledIconCircleButton
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltTypography

@Composable
fun MapHudOverlay(
    telemetry: LiveTelemetryState,
    cameraMode: CameraMode,
    currentVoltage: Double?,
    estimatedRangeKm: Double?,
    showBatteryMetrics: Boolean,
    showDevMockButton: Boolean,
    showHeatmap: Boolean,
    enable3dBuildings: Boolean,
    showTrafficLayer: Boolean,
    showSeasonalWrappedPill: Boolean,
    wrappedYear: Int,
    gpxGuideName: String?,
    isInspectingRide: Boolean,
    onCycleCameraMode: () -> Unit,
    onRecenter: () -> Unit,
    onToggleHeatmap: () -> Unit,
    onToggle3dBuildings: () -> Unit,
    onToggleTrafficLayer: () -> Unit,
    onOpenWeatherDetail: () -> Unit,
    onOpenYearWrapped: () -> Unit,
    onClearGpxGuide: () -> Unit,
    onOpenDashMode: () -> Unit,
    onToggleMockRide: () -> Unit,
    onOpenBatteryModal: () -> Unit,
    onOpenSettings: () -> Unit,
    onExitRideInspection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Top row of compact status capsules
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // GPS / Mock status capsule
                val acc = telemetry.currentAccuracyMeters
                val gpsColor = when {
                    telemetry.isMockMode -> palette.accent
                    acc != null && acc <= 15f -> palette.success
                    acc != null && acc <= 25f -> palette.warning
                    else -> palette.textSecondary
                }
                OledCapsule {
                    Icon(
                        imageVector = if (acc != null || telemetry.isMockMode) Icons.Rounded.GpsFixed else Icons.Rounded.GpsNotFixed,
                        contentDescription = "GPS",
                        tint = gpsColor,
                        modifier = Modifier.size(15.dp)
                    )
                    TnumText(
                        text = when {
                            telemetry.isMockMode -> "MOCK"
                            acc != null -> "±${acc.toInt()}м"
                            else -> "GPS…"
                        },
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                }

                // Battery / Range capsule (can be hidden in Settings for winter riding)
                if (showBatteryMetrics) {
                    OledCapsule(onClick = onOpenBatteryModal) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = "Батарея",
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        TnumText(
                            text = buildString {
                                append(Formatters.voltage(currentVoltage ?: telemetry.startVoltage))
                                if (estimatedRangeKm != null) {
                                    append(" · ~${estimatedRangeKm.toInt()}км")
                                }
                            },
                            style = VoltTypography.compactMetric,
                            color = palette.textPrimary
                        )
                    }
                }

                // Live heart rate capsule if Mi Band 9 / BLE HR sensor connected
                val bpm = telemetry.currentHeartRateBpm
                if (bpm != null) {
                    OledCapsule(borderColor = palette.heartRate.copy(alpha = 0.55f)) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Пульс",
                            tint = palette.heartRate,
                            modifier = Modifier.size(14.dp)
                        )
                        TnumText(
                            text = "$bpm",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary
                        )
                    }
                }

                // Weather capsule (clickable -> expanded weather & black ice alert!)
                val temp = telemetry.weatherTempC
                val weatherSnap = telemetry.weatherSnapshot
                val roadAssessment = weatherSnap?.let { RoadSafetyAnalyzer.analyze(it) }
                val weatherBorder = when (roadAssessment?.level) {
                    RoadSurfaceLevel.BLACK_ICE -> palette.danger.copy(alpha = 0.8f)
                    RoadSurfaceLevel.SLIPPERY -> palette.warning.copy(alpha = 0.7f)
                    else -> palette.border
                }
                if (temp != null) {
                    OledCapsule(
                        onClick = onOpenWeatherDetail,
                        borderColor = weatherBorder
                    ) {
                        Icon(
                            imageVector = if (roadAssessment?.level == RoadSurfaceLevel.BLACK_ICE || roadAssessment?.level == RoadSurfaceLevel.SLIPPERY) {
                                Icons.Rounded.AcUnit
                            } else {
                                Icons.Rounded.Thermostat
                            },
                            contentDescription = "Погода и покрытие",
                            tint = when (roadAssessment?.level) {
                                RoadSurfaceLevel.BLACK_ICE -> palette.danger
                                RoadSurfaceLevel.SLIPPERY -> palette.warning
                                else -> palette.elevation
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        TnumText(
                            text = buildString {
                                append("${temp.toInt()}°C")
                                if (roadAssessment?.level == RoadSurfaceLevel.BLACK_ICE) append(" · Лёд")
                            },
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary
                        )
                    }
                }
            }

            OledIconCircleButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Настройки",
                onClick = onOpenSettings,
                size = 38.dp
            )
        }

        // Banner if inspecting a historical ride
        AnimatedVisibility(
            visible = isInspectingRide,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 50.dp)
        ) {
            OledCapsule(
                borderColor = palette.accent.copy(alpha = 0.7f),
                onClick = onExitRideInspection
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                )
                Text(
                    text = "Просмотр маршрута · Назад к live",
                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent
                )
            }
        }

        // Right floating vertical action rail (camera, recenter, Dash/HUD, optional Mock Ride)
        if (!isInspectingRide) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OledCapsule(
                    onClick = onCycleCameraMode,
                    borderColor = if (cameraMode == CameraMode.FREE) palette.border else palette.accent.copy(alpha = 0.65f)
                ) {
                    Icon(
                        imageVector = when (cameraMode) {
                            CameraMode.FREE -> Icons.Rounded.Explore
                            CameraMode.FOLLOW -> Icons.Rounded.MyLocation
                            CameraMode.COURSE_UP -> Icons.Rounded.Navigation
                        },
                        contentDescription = "Режим камеры",
                        tint = if (cameraMode == CameraMode.FREE) palette.textSecondary else palette.accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = cameraMode.label,
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary
                    )
                }

                AnimatedVisibility(visible = cameraMode == CameraMode.FREE) {
                    OledIconCircleButton(
                        icon = Icons.Rounded.MyLocation,
                        contentDescription = "Центрировать на позиции",
                        onClick = onRecenter,
                        iconTint = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.65f)
                    )
                }

                OledCapsule(onClick = onOpenDashMode) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = "Приборка",
                        tint = palette.accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Приборка",
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary
                    )
                }

                OledCapsule(
                    onClick = onToggleHeatmap,
                    borderColor = if (showHeatmap) palette.accent.copy(alpha = 0.75f) else palette.border
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = "Теплокарта",
                        tint = if (showHeatmap) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Теплокарта",
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Medium),
                        color = if (showHeatmap) palette.accent else palette.textPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledCapsule(
                        onClick = onToggle3dBuildings,
                        borderColor = if (enable3dBuildings) palette.accent.copy(alpha = 0.7f) else palette.border
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewInAr,
                            contentDescription = "3D здания",
                            tint = if (enable3dBuildings) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "3D",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                            color = if (enable3dBuildings) palette.accent else palette.textPrimary
                        )
                    }

                    OledCapsule(
                        onClick = onToggleTrafficLayer,
                        borderColor = if (showTrafficLayer) palette.warning.copy(alpha = 0.8f) else palette.border
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Traffic,
                            contentDescription = "Пробки",
                            tint = if (showTrafficLayer) palette.warning else palette.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Пробки",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                            color = if (showTrafficLayer) palette.warning else palette.textPrimary
                        )
                    }
                }

                if (showSeasonalWrappedPill) {
                    OledCapsule(
                        onClick = onOpenYearWrapped,
                        containerColor = palette.accent.copy(alpha = 0.18f),
                        borderColor = palette.accent.copy(alpha = 0.8f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Итоги года",
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Итоги $wrappedYear",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                    }
                }

                if (!gpxGuideName.isNullOrBlank()) {
                    OledCapsule(
                        onClick = onClearGpxGuide,
                        borderColor = palette.elevation.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = "GPX: ${gpxGuideName.take(12)}",
                            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.elevation
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Убрать GPX",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Mock Ride button hidden by default (only shown if explicitly enabled in Settings -> Для разработчиков)
                val isMockActive = telemetry.isMockMode && telemetry.status != TrackingStatus.IDLE
                if (showDevMockButton || isMockActive) {
                    OledCapsule(
                        onClick = onToggleMockRide,
                        borderColor = if (isMockActive) palette.danger.copy(alpha = 0.7f) else palette.accent.copy(alpha = 0.55f)
                    ) {
                        Icon(
                            imageVector = if (isMockActive) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircleOutline,
                            contentDescription = "Симуляция поездки",
                            tint = if (isMockActive) palette.danger else palette.accent,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = if (isMockActive) "Стоп тест" else "Тест-заезд",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isMockActive) palette.danger else palette.accent
                        )
                    }
                }
            }
        }
    }
}
