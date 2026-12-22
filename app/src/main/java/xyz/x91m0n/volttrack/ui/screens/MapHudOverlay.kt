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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.RoadSafetyAnalyzer
import xyz.x91m0n.volttrack.domain.RoadSurfaceLevel
import xyz.x91m0n.volttrack.domain.model.CameraMode
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.network.GeoSearchResult
import xyz.x91m0n.volttrack.network.PlannedRoute
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCapsule
import xyz.x91m0n.volttrack.ui.theme.OledIconCircleButton
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

enum class HudAction(val id: String, val label: String) {
    CAMERA("camera", "Режим камеры"),
    DASH("dash", "Приборка"),
    HEATMAP("heatmap", "Теплокарта"),
    BUILDINGS_3D("buildings_3d", "3D-здания"),
    TRAFFIC("traffic", "Пробки"),
    NAVIGATOR("navigator", "Навигатор"),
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
    compactPinnedHud: Boolean,
    menuExpanded: Boolean,
    showHeatmap: Boolean,
    heatmapStyleMode: String = "thermal",
    enable3dBuildings: Boolean,
    is3dTiltActive: Boolean,
    showTrafficLayer: Boolean,
    mapEngineId: String = "maplibre",
    hasYandexMapKitKey: Boolean = false,
    yandexTrafficLevel: Int? = null,
    showSeasonalWrappedPill: Boolean,
    wrappedYear: Int,
    gpxGuideName: String?,
    isInspectingRide: Boolean,
    activeNavRoute: PlannedRoute?,
    activeNavStepIndex: Int,
    navRouteOptions: List<PlannedRoute> = emptyList(),
    selectedNavRouteIndex: Int = 0,
    isSelectingNavRoute: Boolean = false,
    recentSearchDestinations: List<GeoSearchResult> = emptyList(),
    isRouteSearchOpen: Boolean,
    routeSearchQuery: String,
    routeSearchResults: List<GeoSearchResult>,
    isSearchingPlaces: Boolean,
    isBuildingRoute: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onCycleCameraMode: () -> Unit,
    onRecenter: () -> Unit,
    onToggleHeatmap: () -> Unit,
    onToggleHeatmapStyleMode: () -> Unit = {},
    onToggle3dBuildings: () -> Unit,
    onToggle3dTilt: () -> Unit,
    onToggleTrafficLayer: () -> Unit,
    onToggleMapEngine: () -> Unit = {},
    onToggleCompactPinnedHud: (Boolean) -> Unit,
    onTogglePinHudAction: (HudAction) -> Unit,
    onOpenNavigator: () -> Unit,
    onCloseNavigator: () -> Unit,
    onRouteSearchQueryChange: (String) -> Unit,
    onSearchPlaces: () -> Unit,
    onSelectSearchResult: (GeoSearchResult) -> Unit,
    onSelectNavRouteOption: (Int) -> Unit = {},
    onConfirmSelectedNavRoute: () -> Unit = {},
    onOpenNavRouteSelector: () -> Unit = {},
    onClearActiveRoute: () -> Unit,
    onOpenWeatherDetail: () -> Unit,
    onResetGpsAntiSpoof: () -> Unit = {},
    onOpenYearWrapped: () -> Unit,
    onClearGpxGuide: () -> Unit,
    onOpenDashMode: () -> Unit,
    onOpenDragMode: () -> Unit = {},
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
                    onMenuExpandedChange(false)
                    onOpenSettings()
                },
                size = 38.dp
            )
        }

        // Status alert pills: Freeze Zone or indoor GPS spoof guard
        if ((telemetry.isInFreezeZone || telemetry.gpsSpoofSuspected) && !isInspectingRide && !isRouteSearchOpen) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 50.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (telemetry.isInFreezeZone) {
                    OledCapsule(
                        containerColor = Color(0xFF0C2332).copy(alpha = 0.94f),
                        borderColor = Color(0xFF38BDF8).copy(alpha = 0.85f)
                    ) {
                        Icon(Icons.Rounded.AcUnit, "Заморозка", tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                        Text(
                            text = "Заморозка: ${telemetry.activeFreezeZoneName ?: "зона"}",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF7DD3FC)
                        )
                    }
                }
                if (telemetry.gpsSpoofSuspected) {
                    OledCapsule(
                        onClick = onResetGpsAntiSpoof,
                        containerColor = Color(0xFF2B1308).copy(alpha = 0.94f),
                        borderColor = palette.warning.copy(alpha = 0.9f)
                    ) {
                        Icon(Icons.Rounded.GpsNotFixed, "GPS сбой", tint = palette.warning, modifier = Modifier.size(15.dp))
                        Text(
                            text = buildString {
                                append("GPS сбой")
                                telemetry.gpsSpoofJumpKm?.let { append(String.format(Locale.US, " (%.0f км)", it)) }
                                append(" · сброс")
                            },
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = palette.warning
                        )
                    }
                }
            }
        }

        // Active Navigator turn-by-turn compact banner
        if (activeNavRoute != null && !isInspectingRide && !isRouteSearchOpen && !isSelectingNavRoute) {
            val step = activeNavRoute.steps.getOrNull(activeNavStepIndex)
            val distKm = activeNavRoute.totalDistanceMeters / 1000.0
            val etaMin = (activeNavRoute.estimatedDurationSec / 60).coerceAtLeast(1)
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 50.dp, end = 56.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface.copy(alpha = 0.94f))
                    .border(1.dp, palette.elevation.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.TurnRight, null, tint = palette.elevation, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = step?.instructionRu ?: activeNavRoute.destinationLabel,
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                            maxLines = 2
                        )
                        TnumText(
                            text = String.format(Locale.US, "%.1f км · ~%d мин · %s", distKm, etaMin, activeNavRoute.profileTag),
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onClearActiveRoute, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Сбросить маршрут", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                if (navRouteOptions.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenNavRouteSelector)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.Route, null, tint = palette.elevation, modifier = Modifier.size(13.dp))
                        Text(
                            text = "Варианты (${navRouteOptions.size})",
                            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                            color = palette.elevation
                        )
                    }
                }
            }
        }

        // Route alternatives selector card
        AnimatedVisibility(
            visible = navRouteOptions.isNotEmpty() && isSelectingNavRoute && !isInspectingRide && !isRouteSearchOpen,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 132.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface.copy(alpha = 0.97f))
                    .border(1.dp, palette.elevation.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ВЫБЕРИТЕ МАРШРУТ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        Text(
                            text = navRouteOptions.first().destinationLabel,
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onClearActiveRoute, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Отменить", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    navRouteOptions.forEachIndexed { idx, opt ->
                        val selected = idx == selectedNavRouteIndex
                        val distKm = opt.totalDistanceMeters / 1000.0
                        val etaMin = (opt.estimatedDurationSec / 60).coerceAtLeast(1)
                        val accent = if (selected) palette.elevation else palette.border
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.elevation.copy(alpha = 0.16f) else palette.background)
                                .border(1.dp, accent, RoundedCornerShape(12.dp))
                                .clickable { onSelectNavRouteOption(idx) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = opt.profileTag,
                                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) palette.elevation else palette.textPrimary
                                )
                                Text(
                                    text = "${opt.steps.size} манёвров",
                                    style = VoltTypography.labelMicro,
                                    color = palette.textSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                TnumText(
                                    text = String.format(Locale.US, "%.1f км", distKm),
                                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                                    color = palette.textPrimary
                                )
                                TnumText(
                                    text = "~$etaMin мин",
                                    style = VoltTypography.labelMicro,
                                    color = if (selected) palette.elevation else palette.textSecondary
                                )
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledActionButton(
                        text = "Отмена",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textSecondary,
                        borderColor = palette.border,
                        onClick = onClearActiveRoute,
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp
                    )
                    OledActionButton(
                        text = "Поехали",
                        icon = Icons.Rounded.Navigation,
                        containerColor = palette.elevation,
                        contentColor = Color(0xFF06121C),
                        borderColor = palette.elevation,
                        onClick = onConfirmSelectedNavRoute,
                        modifier = Modifier.weight(1.4f),
                        minHeight = 40.dp
                    )
                }
            }
        }

        // Upgraded place search overlay
        AnimatedVisibility(
            visible = isRouteSearchOpen && !isInspectingRide,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 52.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface.copy(alpha = 0.97f))
                    .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("НАВИГАТОР (A → Б)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    IconButton(onClick = onCloseNavigator, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Close, "Закрыть", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = routeSearchQuery,
                        onValueChange = onRouteSearchQueryChange,
                        placeholder = { Text("Улица, дом, ТЦ или место…", fontSize = 13.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchPlaces() }),
                        trailingIcon = if (routeSearchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { onRouteSearchQueryChange("") },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, "Очистить", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OledActionButton(
                        text = "",
                        icon = Icons.Rounded.Search,
                        onClick = onSearchPlaces,
                        minHeight = 48.dp,
                        modifier = Modifier.width(52.dp)
                    )
                }
                if (isSearchingPlaces || isBuildingRoute) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                        Text(
                            if (isBuildingRoute) "Подбираем варианты маршрутов…" else "Поиск адресов…",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary
                        )
                    }
                }
                routeSearchResults.forEach { res ->
                    val distLabel = res.distanceMeters?.let { d ->
                        if (d < 1000.0) "${d.toInt()} м" else String.format(Locale.US, "%.1f км", d / 1000.0)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceElevated)
                            .clickable { onSelectSearchResult(res) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Route, null, tint = palette.elevation, modifier = Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = res.displayName,
                                style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                                maxLines = 1
                            )
                            if (res.subtitle.isNotBlank()) {
                                Text(
                                    text = res.subtitle,
                                    style = VoltTypography.labelMicro,
                                    color = palette.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                        if (distLabel != null) {
                            TnumText(distLabel, VoltTypography.labelMicro, color = palette.accent)
                        }
                    }
                }
                if (routeSearchQuery.isBlank() && routeSearchResults.isEmpty() && recentSearchDestinations.isNotEmpty()) {
                    Text("НЕДАВНИЕ МЕСТА", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    recentSearchDestinations.forEach { recent ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.background)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                .clickable { onSelectSearchResult(recent) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.History, null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(recent.displayName, style = VoltTypography.compactMetric, color = palette.textPrimary, maxLines = 1)
                                if (recent.subtitle.isNotBlank()) {
                                    Text(recent.subtitle, style = VoltTypography.labelMicro, color = palette.textSecondary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "Или удерживайте палец на карте, чтобы сравнить варианты маршрутов в любую точку.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary.copy(alpha = 0.75f)
                )
            }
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

        // Clean right rail: Menu button + 1-tap 2D/3D Tilt button + ONLY user-pinned quick buttons
        if (!isInspectingRide && !isRouteSearchOpen && !isSelectingNavRoute) {
            val anyActiveOverlay = showHeatmap || showTrafficLayer || activeNavRoute != null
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
                    onClick = { onMenuExpandedChange(!menuExpanded) },
                    size = 42.dp,
                    iconTint = if (menuExpanded || anyActiveOverlay) palette.accent else palette.textPrimary,
                    borderColor = if (menuExpanded || anyActiveOverlay) palette.accent.copy(alpha = 0.7f) else palette.border
                )

                // Effortless 1-tap 2D / 3D camera tilt toggle
                if (!menuExpanded) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.surface.copy(alpha = 0.90f))
                            .border(
                                width = 1.dp,
                                color = if (is3dTiltActive) palette.accent.copy(alpha = 0.8f) else palette.border,
                                shape = CircleShape
                            )
                            .clickable(onClick = onToggle3dTilt),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (is3dTiltActive) "3D" else "2D",
                            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp),
                            color = if (is3dTiltActive) palette.accent else palette.textPrimary
                        )
                    }
                }

                // Dropdown card is now rendered as a spacious wide floating overlay below!

                // When menu is closed, show ONLY buttons pinned by the user (icon-only if compactPinnedHud!)
                if (!menuExpanded) {
                    if (HudAction.CAMERA in pinnedHudActions) {
                        val camIcon = when (cameraMode) {
                            CameraMode.FREE -> Icons.Rounded.Explore
                            CameraMode.FOLLOW -> Icons.Rounded.MyLocation
                            CameraMode.COURSE_UP -> Icons.Rounded.Navigation
                        }
                        val camActive = cameraMode != CameraMode.FREE
                        PinnedHudButton(
                            compact = compactPinnedHud,
                            icon = camIcon,
                            label = cameraMode.label,
                            active = camActive,
                            activeColor = palette.accent,
                            onClick = onCycleCameraMode
                        )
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
                        PinnedHudButton(
                            compact = compactPinnedHud,
                            icon = Icons.Rounded.Speed,
                            label = "Приборка",
                            active = false,
                            activeColor = palette.accent,
                            onClick = onOpenDashMode
                        )
                    }

                    if (HudAction.HEATMAP in pinnedHudActions) {
                        PinnedHudButton(
                            compact = compactPinnedHud,
                            icon = Icons.Rounded.Layers,
                            label = "Теплокарта",
                            active = showHeatmap,
                            activeColor = palette.accent,
                            onClick = onToggleHeatmap
                        )
                    }

                    if (HudAction.BUILDINGS_3D in pinnedHudActions) {
                        PinnedHudButton(
                            compact = compactPinnedHud,
                            icon = Icons.Rounded.ViewInAr,
                            label = "3D",
                            active = enable3dBuildings,
                            activeColor = palette.accent,
                            onClick = onToggle3dBuildings
                        )
                    }

                    if (HudAction.TRAFFIC in pinnedHudActions) {
                        PinnedHudButton(
                            compact = compactPinnedHud,
                            icon = Icons.Rounded.Traffic,
                            label = if (showTrafficLayer && yandexTrafficLevel != null) "$yandexTrafficLevel б." else "Пробки",
                            active = showTrafficLayer,
                            activeColor = palette.warning,
                            onClick = onToggleTrafficLayer
                        )
                    }

                    if (HudAction.NAVIGATOR in pinnedHudActions) {
                        PinnedHudButton(
                            compact = compactPinnedHud,
                            icon = Icons.Rounded.Route,
                            label = "Маршрут",
                            active = activeNavRoute != null,
                            activeColor = palette.elevation,
                            onClick = onOpenNavigator
                        )
                    }

                    if (showSeasonalWrappedPill && HudAction.WRAPPED in pinnedHudActions) {
                        if (compactPinnedHud) {
                            OledIconCircleButton(
                                icon = Icons.Rounded.AutoAwesome,
                                contentDescription = "Итоги $wrappedYear",
                                onClick = onOpenYearWrapped,
                                size = 42.dp,
                                iconTint = palette.accent,
                                borderColor = palette.accent.copy(alpha = 0.8f)
                            )
                        } else {
                            OledCapsule(
                                onClick = onOpenYearWrapped,
                                containerColor = palette.accent.copy(alpha = 0.18f),
                                borderColor = palette.accent.copy(alpha = 0.8f)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, "Итоги", tint = palette.accent, modifier = Modifier.size(15.dp))
                                Text("Итоги $wrappedYear", style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                            }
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

        // Spacious wide Quick-Controls panel with dimmed backdrop
        if (!isInspectingRide && !isRouteSearchOpen && menuExpanded) {
            val isMockActive = telemetry.isMockMode && telemetry.status != TrackingStatus.IDLE
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onMenuExpandedChange(false) }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.surface.copy(alpha = 0.98f))
                    .border(1.dp, palette.border, RoundedCornerShape(24.dp))
                    .clickable(enabled = false, onClick = {})
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ИНСТРУМЕНТЫ КАРТЫ",
                            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Нажмите 📌 в углу плитки, чтобы вынести на экран",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary
                        )
                    }
                    IconButton(onClick = { onMenuExpandedChange(false) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Закрыть", tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }

                // 2-column spacious interactive grid
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudToolTile(
                        icon = when (cameraMode) {
                            CameraMode.FREE -> Icons.Rounded.Explore
                            CameraMode.FOLLOW -> Icons.Rounded.MyLocation
                            CameraMode.COURSE_UP -> Icons.Rounded.Navigation
                        },
                        title = "Камера",
                        subtitle = cameraMode.label,
                        active = cameraMode != CameraMode.FREE,
                        activeColor = palette.accent,
                        pinned = HudAction.CAMERA in pinnedHudActions,
                        onClick = onCycleCameraMode,
                        onTogglePin = { onTogglePinHudAction(HudAction.CAMERA) },
                        modifier = Modifier.weight(1f)
                    )
                    HudToolTile(
                        icon = Icons.Rounded.Speed,
                        title = "Приборка",
                        subtitle = "Полный экран",
                        active = false,
                        activeColor = palette.accent,
                        pinned = HudAction.DASH in pinnedHudActions,
                        onClick = {
                            onMenuExpandedChange(false)
                            onOpenDashMode()
                        },
                        onTogglePin = { onTogglePinHudAction(HudAction.DASH) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudToolTile(
                        icon = Icons.Rounded.Layers,
                        title = "Теплокарта",
                        subtitle = if (showHeatmap) "Включена" else "Выключена",
                        active = showHeatmap,
                        activeColor = palette.accent,
                        pinned = HudAction.HEATMAP in pinnedHudActions,
                        onClick = onToggleHeatmap,
                        onTogglePin = { onTogglePinHudAction(HudAction.HEATMAP) },
                        modifier = Modifier.weight(1f)
                    )
                    HudToolTile(
                        icon = Icons.Rounded.ViewInAr,
                        title = "3D-здания",
                        subtitle = if (enable3dBuildings) "Включены" else "Выключены",
                        active = enable3dBuildings,
                        activeColor = palette.accent,
                        pinned = HudAction.BUILDINGS_3D in pinnedHudActions,
                        onClick = onToggle3dBuildings,
                        onTogglePin = { onTogglePinHudAction(HudAction.BUILDINGS_3D) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudToolTile(
                        icon = Icons.Rounded.Traffic,
                        title = "Пробки",
                        subtitle = when {
                            showTrafficLayer && yandexTrafficLevel != null -> "$yandexTrafficLevel б. (живые)"
                            showTrafficLayer -> "Включены"
                            else -> "Выключены"
                        },
                        active = showTrafficLayer,
                        activeColor = palette.warning,
                        pinned = HudAction.TRAFFIC in pinnedHudActions,
                        onClick = onToggleTrafficLayer,
                        onTogglePin = { onTogglePinHudAction(HudAction.TRAFFIC) },
                        modifier = Modifier.weight(1f)
                    )
                    HudToolTile(
                        icon = Icons.Rounded.Route,
                        title = "Навигатор",
                        subtitle = if (activeNavRoute != null) "Маршрут активен" else "A → Б",
                        active = activeNavRoute != null,
                        activeColor = palette.elevation,
                        pinned = HudAction.NAVIGATOR in pinnedHudActions,
                        onClick = {
                            onMenuExpandedChange(false)
                            onOpenNavigator()
                        },
                        onTogglePin = { onTogglePinHudAction(HudAction.NAVIGATOR) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (showHeatmap) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.background)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .clickable(onClick = onToggleHeatmapStyleMode)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Вид теплокарты", style = VoltTypography.compactMetric, color = palette.textSecondary)
                        Text(
                            text = if (heatmapStyleMode == "classic") "Классика (1 цвет)" else "Частота (4 цвета)",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                    }
                }

                if (showSeasonalWrappedPill) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HudToolTile(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Итоги $wrappedYear",
                            subtitle = "Истории сезона",
                            active = true,
                            activeColor = palette.accent,
                            pinned = HudAction.WRAPPED in pinnedHudActions,
                            onClick = {
                                onMenuExpandedChange(false)
                                onOpenYearWrapped()
                            },
                            onTogglePin = { onTogglePinHudAction(HudAction.WRAPPED) },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.border)

                // Utility strip: compact toggle, engine switch, hidden Drag Mode entry & Debug
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Только иконки на экране", style = VoltTypography.compactMetric, color = palette.textPrimary)
                    Switch(
                        checked = compactPinnedHud,
                        onCheckedChange = onToggleCompactPinnedHud,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.onAccent,
                            checkedTrackColor = palette.accent
                        )
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledActionButton(
                        text = "Драг-замер",
                        icon = Icons.Rounded.Timer,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = {
                            onMenuExpandedChange(false)
                            onOpenDragMode()
                        },
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                    if (hasYandexMapKitKey) {
                        OledActionButton(
                            text = if (mapEngineId == "yandex") "Яндекс" else "OSM 3D",
                            icon = Icons.Rounded.Map,
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.accent,
                            borderColor = palette.accent.copy(alpha = 0.5f),
                            onClick = {
                                onMenuExpandedChange(false)
                                onToggleMapEngine()
                            },
                            modifier = Modifier.weight(1f),
                            minHeight = 38.dp
                        )
                    }
                }

                if (debugModeEnabled || isMockActive) {
                    OledActionButton(
                        text = if (isMockActive) "Остановить тест-заезд" else "Тест-заезд (Debug)",
                        icon = if (isMockActive) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircleOutline,
                        containerColor = if (isMockActive) palette.danger else palette.surfaceElevated,
                        contentColor = if (isMockActive) Color.White else palette.accent,
                        borderColor = if (isMockActive) palette.danger else palette.accent.copy(alpha = 0.5f),
                        onClick = {
                            onMenuExpandedChange(false)
                            onToggleMockRide()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 38.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun HudToolTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    activeColor: Color,
    pinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) activeColor.copy(alpha = 0.14f) else palette.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (active) activeColor.copy(alpha = 0.65f) else palette.border,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (active) activeColor else palette.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                        color = if (active) palette.textPrimary else palette.textPrimary.copy(alpha = 0.9f),
                        maxLines = 1
                    )
                    Text(
                        text = subtitle,
                        style = VoltTypography.labelMicro.copy(fontSize = 10.sp),
                        color = if (active) activeColor else palette.textSecondary,
                        maxLines = 1
                    )
                }
            }
            IconButton(onClick = onTogglePin, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (pinned) "Открепить" else "Закрепить на экране",
                    tint = if (pinned) palette.accent else palette.textSecondary.copy(alpha = 0.38f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PinnedHudButton(
    compact: Boolean,
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalVoltPalette.current
    if (compact) {
        OledIconCircleButton(
            icon = icon,
            contentDescription = label,
            onClick = onClick,
            size = 42.dp,
            iconTint = if (active) activeColor else palette.textPrimary,
            borderColor = if (active) activeColor.copy(alpha = 0.8f) else palette.border
        )
    } else {
        OledCapsule(
            onClick = onClick,
            borderColor = if (active) activeColor.copy(alpha = 0.75f) else palette.border
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = VoltTypography.compactMetric,
                color = if (active) activeColor else palette.textPrimary
            )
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
