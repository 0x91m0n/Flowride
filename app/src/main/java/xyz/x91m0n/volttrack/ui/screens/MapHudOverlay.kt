package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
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
import androidx.compose.ui.graphics.vector.ImageVector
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

enum class HudAction(val id: String, val label: String) {
    CAMERA("camera", "Режим камеры"),
    DASH("dash", "Приборка"),
    HEATMAP("heatmap", "Теплокарта"),
    BUILDINGS_3D("buildings_3d", "3D-здания"),
    TRAFFIC("traffic", "Пробки"),
    WRAPPED("wrapped", "Итоги года");

    companion object {
        fun fromId(id: String): HudAction? = entries.firstOrNull { it.id == id.trim() }

        fun parsePinned(csv: String): Set<HudAction> {
            if (csv.isBlank()) return emptySet()
            return csv.split(',')
                .mapNotNull { fromId(it) }
                .toSet()
        }

        fun serializePinned(set: Set<HudAction>): String =
            entries.filter { it in set }.joinToString(",") { it.id }

        fun togglePinned(csv: String, action: HudAction): String {
            val next = parsePinned(csv).toMutableSet()
            if (action in next) next.remove(action) else next.add(action)
            return serializePinned(next)
        }
    }
}

@Composable
fun MapHudOverlay(
    telemetry: LiveTelemetryState,
    cameraMode: CameraMode,
    currentVoltage: Double?,
    estimatedRangeKm: Double?,
    showBatteryMetrics: Boolean,
    debugModeEnabled: Boolean,
    pinnedHudActions: Set<HudAction>,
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
    onTogglePinHudAction: (HudAction) -> Unit,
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
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Top row of compact status capsules + Settings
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
                            telemetry.isMockMode -> "TEST"
                            acc != null -> "±${acc.toInt()}м"
                            else -> "GPS…"
                        },
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                }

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
                            imageVector = if (roadAssessment?.level == RoadSurfaceLevel.BLACK_ICE ||
                                roadAssessment?.level == RoadSurfaceLevel.SLIPPERY
                            ) {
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
                onClick = {
                    menuExpanded = false
                    onOpenSettings()
                },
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

        // Clean right rail: single collapsible Menu button + ONLY user-pinned quick buttons
        if (!isInspectingRide) {
            val anyActiveOverlay = showHeatmap || showTrafficLayer
            val isMockActive = telemetry.isMockMode && telemetry.status != TrackingStatus.IDLE

            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 52.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Single compact menu toggle button
                OledIconCircleButton(
                    icon = if (menuExpanded) Icons.Rounded.Close else Icons.Rounded.Tune,
                    contentDescription = if (menuExpanded) "Закрыть меню" else "Инструменты карты",
                    onClick = { menuExpanded = !menuExpanded },
                    size = 42.dp,
                    iconTint = if (menuExpanded || anyActiveOverlay) palette.accent else palette.textPrimary,
                    borderColor = if (menuExpanded || anyActiveOverlay) palette.accent.copy(alpha = 0.7f) else palette.border
                )

                // Dropdown card with all actions + 1-tap Pin to HUD
                AnimatedVisibility(
                    visible = menuExpanded,
                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
                ) {
                    Column(
                        modifier = Modifier
                            .width(244.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.surface.copy(alpha = 0.96f))
                            .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = "ИНСТРУМЕНТЫ КАРТЫ",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "Нажмите 📌 чтобы вынести на экран",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp)
                        )

                        HudMenuRow(
                            icon = when (cameraMode) {
                                CameraMode.FREE -> Icons.Rounded.Explore
                                CameraMode.FOLLOW -> Icons.Rounded.MyLocation
                                CameraMode.COURSE_UP -> Icons.Rounded.Navigation
                            },
                            label = "Камера: ${cameraMode.label}",
                            active = cameraMode != CameraMode.FREE,
                            activeColor = palette.accent,
                            pinned = HudAction.CAMERA in pinnedHudActions,
                            onClick = onCycleCameraMode,
                            onTogglePin = { onTogglePinHudAction(HudAction.CAMERA) }
                        )
                        HudMenuRow(
                            icon = Icons.Rounded.Speed,
                            label = "Приборка",
                            active = false,
                            activeColor = palette.accent,
                            pinned = HudAction.DASH in pinnedHudActions,
                            onClick = {
                                menuExpanded = false
                                onOpenDashMode()
                            },
                            onTogglePin = { onTogglePinHudAction(HudAction.DASH) }
                        )
                        HudMenuRow(
                            icon = Icons.Rounded.Layers,
                            label = "Теплокарта",
                            active = showHeatmap,
                            activeColor = palette.accent,
                            pinned = HudAction.HEATMAP in pinnedHudActions,
                            onClick = onToggleHeatmap,
                            onTogglePin = { onTogglePinHudAction(HudAction.HEATMAP) }
                        )
                        HudMenuRow(
                            icon = Icons.Rounded.ViewInAr,
                            label = "3D-здания",
                            active = enable3dBuildings,
                            activeColor = palette.accent,
                            pinned = HudAction.BUILDINGS_3D in pinnedHudActions,
                            onClick = onToggle3dBuildings,
                            onTogglePin = { onTogglePinHudAction(HudAction.BUILDINGS_3D) }
                        )
                        HudMenuRow(
                            icon = Icons.Rounded.Traffic,
                            label = "Пробки",
                            active = showTrafficLayer,
                            activeColor = palette.warning,
                            pinned = HudAction.TRAFFIC in pinnedHudActions,
                            onClick = onToggleTrafficLayer,
                            onTogglePin = { onTogglePinHudAction(HudAction.TRAFFIC) }
                        )
                        if (showSeasonalWrappedPill) {
                            HudMenuRow(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "Итоги $wrappedYear",
                                active = true,
                                activeColor = palette.accent,
                                pinned = HudAction.WRAPPED in pinnedHudActions,
                                onClick = {
                                    menuExpanded = false
                                    onOpenYearWrapped()
                                },
                                onTogglePin = { onTogglePinHudAction(HudAction.WRAPPED) }
                            )
                        }

                        if (debugModeEnabled || isMockActive) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = palette.border,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 12.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        menuExpanded = false
                                        onToggleMockRide()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMockActive) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircleOutline,
                                    contentDescription = "Тест-заезд",
                                    tint = if (isMockActive) palette.danger else palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isMockActive) "Остановить тест-заезд" else "Тест-заезд (Debug)",
                                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isMockActive) palette.danger else palette.accent
                                )
                            }
                        }
                    }
                }

                // When menu is closed, show ONLY buttons pinned by the user!
                if (!menuExpanded) {
                    if (HudAction.CAMERA in pinnedHudActions) {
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
                                modifier = Modifier.size(16.dp)
                            )
                            Text(cameraMode.label, style = VoltTypography.compactMetric, color = palette.textPrimary)
                        }
                    }

                    if (cameraMode == CameraMode.FREE) {
                        OledIconCircleButton(
                            icon = Icons.Rounded.MyLocation,
                            contentDescription = "Центрировать на позиции",
                            onClick = onRecenter,
                            size = 40.dp,
                            iconTint = palette.accent,
                            borderColor = palette.accent.copy(alpha = 0.65f)
                        )
                    }

                    if (HudAction.DASH in pinnedHudActions) {
                        OledCapsule(onClick = onOpenDashMode) {
                            Icon(Icons.Rounded.Speed, "Приборка", tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text("Приборка", style = VoltTypography.compactMetric, color = palette.textPrimary)
                        }
                    }

                    if (HudAction.HEATMAP in pinnedHudActions) {
                        OledCapsule(
                            onClick = onToggleHeatmap,
                            borderColor = if (showHeatmap) palette.accent.copy(alpha = 0.75f) else palette.border
                        ) {
                            Icon(Icons.Rounded.Layers, "Теплокарта", tint = if (showHeatmap) palette.accent else palette.textSecondary, modifier = Modifier.size(16.dp))
                            Text("Теплокарта", style = VoltTypography.compactMetric, color = if (showHeatmap) palette.accent else palette.textPrimary)
                        }
                    }

                    if (HudAction.BUILDINGS_3D in pinnedHudActions) {
                        OledCapsule(
                            onClick = onToggle3dBuildings,
                            borderColor = if (enable3dBuildings) palette.accent.copy(alpha = 0.7f) else palette.border
                        ) {
                            Icon(Icons.Rounded.ViewInAr, "3D", tint = if (enable3dBuildings) palette.accent else palette.textSecondary, modifier = Modifier.size(15.dp))
                            Text("3D", style = VoltTypography.compactMetric, color = if (enable3dBuildings) palette.accent else palette.textPrimary)
                        }
                    }

                    if (HudAction.TRAFFIC in pinnedHudActions) {
                        OledCapsule(
                            onClick = onToggleTrafficLayer,
                            borderColor = if (showTrafficLayer) palette.warning.copy(alpha = 0.8f) else palette.border
                        ) {
                            Icon(Icons.Rounded.Traffic, "Пробки", tint = if (showTrafficLayer) palette.warning else palette.textSecondary, modifier = Modifier.size(15.dp))
                            Text("Пробки", style = VoltTypography.compactMetric, color = if (showTrafficLayer) palette.warning else palette.textPrimary)
                        }
                    }

                    if (showSeasonalWrappedPill && HudAction.WRAPPED in pinnedHudActions) {
                        OledCapsule(
                            onClick = onOpenYearWrapped,
                            containerColor = palette.accent.copy(alpha = 0.18f),
                            borderColor = palette.accent.copy(alpha = 0.8f)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, "Итоги", tint = palette.accent, modifier = Modifier.size(15.dp))
                            Text("Итоги $wrappedYear", style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                        }
                    }

                    if (!gpxGuideName.isNullOrBlank()) {
                        OledCapsule(
                            onClick = onClearGpxGuide,
                            borderColor = palette.elevation.copy(alpha = 0.7f)
                        ) {
                            Text("GPX: ${gpxGuideName.take(12)}", style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold), color = palette.elevation)
                            Icon(Icons.Rounded.Close, "Убрать GPX", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                        }
                    }

                    if (isMockActive) {
                        OledCapsule(
                            onClick = onToggleMockRide,
                            borderColor = palette.danger.copy(alpha = 0.7f)
                        ) {
                            Icon(Icons.Rounded.StopCircle, "Стоп тест", tint = palette.danger, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("Стоп тест", style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold), color = palette.danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudMenuRow(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    pinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val palette = LocalVoltPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = VoltTypography.compactMetric.copy(
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (active) palette.textPrimary else palette.textSecondary,
                maxLines = 1
            )
        }
        IconButton(
            onClick = onTogglePin,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = if (pinned) "Открепить" else "Закрепить на экране",
                tint = if (pinned) palette.accent else palette.textSecondary.copy(alpha = 0.4f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
