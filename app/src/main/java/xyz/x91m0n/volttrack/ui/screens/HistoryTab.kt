package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideIncidentEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.RideAnalytics
import xyz.x91m0n.volttrack.domain.RideMusicStats
import xyz.x91m0n.volttrack.domain.StatsPeriod
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.ui.components.MetricAreaChart
import xyz.x91m0n.volttrack.ui.components.SpeedZonesBarChart
import xyz.x91m0n.volttrack.ui.components.buildRideDetailedSeries
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.MetricColumn
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography

private enum class RideListFilter(val label: String) {
    REAL("Реальные"),
    ALL("Все"),
    MOCK("Тест")
}

@Composable
fun HistoryTabContent(
    rides: List<RideEntity>,
    allTrackPlays: List<RideTrackPlayEntity>,
    showBatteryMetrics: Boolean,
    debugModeEnabled: Boolean,
    wrappedYear: Int,
    onOpenYearWrapped: () -> Unit,
    onSelectRide: (RideEntity) -> Unit
) {
    val palette = LocalVoltPalette.current
    var statsPeriod by remember { mutableStateOf(StatsPeriod.WEEK) }
    var showDetailedAnalytics by remember { mutableStateOf(false) }
    var filter by remember(debugModeEnabled) { mutableStateOf(RideListFilter.REAL) }
    var query by remember { mutableStateOf("") }

    val finished = rides.filter { it.endedAtMs != null }
    val realFinished = finished.filter { !it.isMock }
    val baseForEmptyCheck = if (debugModeEnabled) finished else realFinished
    val activeFilter = if (debugModeEnabled) filter else RideListFilter.REAL
    val filtered = finished.filter { ride ->
        val matchesType = when (activeFilter) {
            RideListFilter.REAL -> !ride.isMock
            RideListFilter.ALL -> true
            RideListFilter.MOCK -> ride.isMock
        }
        val q = query.trim().lowercase()
        val matchesQuery = q.isEmpty() ||
            ride.title.lowercase().contains(q) ||
            ride.notes.lowercase().contains(q) ||
            Formatters.dateTimeShort(ride.startedAtMs).lowercase().contains(q)
        matchesType && matchesQuery
    }

    if (baseForEmptyCheck.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Поездок пока нет",
                    style = VoltMaterialTypography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Запишите первую поездку кнопкой «Старт»",
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        }
        return
    }

    val analytics = remember(finished, allTrackPlays, statsPeriod) {
        RideAnalytics.compute(finished, allTrackPlays, statsPeriod)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Summary Analytics & Records card
        item(key = "analytics_card") {
            OledCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("СВОДКА И РЕКОРДЫ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatsPeriod.entries.forEach { p ->
                                val active = p == statsPeriod
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) palette.accent else palette.surfaceElevated)
                                        .clickable { statsPeriod = p }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = p.label,
                                        style = VoltTypography.labelMicro.copy(
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (active) palette.onAccent else palette.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn(
                            "Пробег",
                            String.format("%.1f", analytics.totalDistanceKm),
                            "км",
                            valueColor = palette.accent
                        )
                        MetricColumn("Поездок", analytics.rideCount.toString())
                        MetricColumn(
                            "Рекорд макс",
                            Formatters.speedInt(analytics.maxSpeedKmh),
                            "км/ч"
                        )
                        MetricColumn(
                            "Дальняя",
                            String.format("%.1f", analytics.longestRideKm),
                            "км",
                            alignment = Alignment.End
                        )
                    }

                    if (analytics.topTracks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("ТОП САУНДТРЕКА", style = VoltTypography.labelMicro, color = palette.textSecondary)
                            analytics.topTracks.take(3).forEachIndexed { idx, tr ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${tr.title}${if (tr.artist.isNotBlank()) " — ${tr.artist}" else ""}",
                                        style = VoltTypography.compactMetric,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    TnumText(
                                        text = "×${tr.playCount}",
                                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                    }

                    // Action pills: Extended Analytics & Spotify-style Year Wrapped
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OledActionButton(
                            text = if (showDetailedAnalytics) "Скрыть аналитику" else "Аналитика",
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textPrimary,
                            borderColor = palette.border,
                            onClick = { showDetailedAnalytics = !showDetailedAnalytics },
                            modifier = Modifier.weight(1f),
                            minHeight = 36.dp
                        )
                        OledActionButton(
                            text = "Итоги $wrappedYear",
                            icon = Icons.Rounded.AutoAwesome,
                            containerColor = palette.accent.copy(alpha = 0.16f),
                            contentColor = palette.accent,
                            borderColor = palette.accent.copy(alpha = 0.65f),
                            onClick = onOpenYearWrapped,
                            modifier = Modifier.weight(1f),
                            minHeight = 36.dp
                        )
                    }

                    if (showDetailedAnalytics) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.background)
                                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Column {
                                    Text(analytics.archetypeTitle, style = VoltMaterialTypography.titleMedium.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                                    Text(analytics.archetypeSubtitle, style = VoltTypography.labelMicro, color = palette.textSecondary)
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MetricColumn("Ср. заезд", String.format("%.1f", analytics.avgRideDistanceKm), "км")
                                MetricColumn("Набор", "+${analytics.totalElevationGainM.toInt()}", "м")
                                MetricColumn("Серия", "${analytics.bestStreakDays}", "дн")
                                MetricColumn(
                                    "Темп.",
                                    analytics.coldestTempC?.let { "${it.toInt()}..${(analytics.warmestTempC ?: it).toInt()}°" } ?: "—",
                                    alignment = Alignment.End
                                )
                            }

                            // Weekday activity bar chart (Пн..Вс)
                            val dayLabels = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
                            val maxDayKm = (analytics.weekdayKm.maxOrNull() ?: 1f).coerceAtLeast(1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("АКТИВНОСТЬ ПО ДНЯМ НЕДЕЛИ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    analytics.weekdayKm.forEachIndexed { idx, km ->
                                        val frac = (km / maxDayKm).coerceIn(0.08f, 1f)
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(24.dp)
                                                    .height((42f * frac).dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (km > 0f) palette.accent else palette.border)
                                            )
                                            Text(dayLabels[idx], style = VoltTypography.labelMicro, color = palette.textSecondary)
                                        }
                                    }
                                }
                            }

                            // Time of day chips
                            val todLabels = listOf("Утро", "День", "Вечер", "Ночь")
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                analytics.timeOfDayCounts.forEachIndexed { idx, count ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.background)
                                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            TnumText("$count", VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                                            Text(todLabels[idx], style = VoltTypography.labelMicro, color = palette.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Filter chips (only shown in Debug Mode!) & search bar
        item(key = "filter_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (debugModeEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RideListFilter.entries.forEach { f ->
                            val active = f == filter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) palette.accent else palette.surfaceElevated)
                                    .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                    .clickable { filter = f }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = f.label,
                                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (active) palette.onAccent else palette.textPrimary
                                )
                            }
                        }
                    }
                }
                if (baseForEmptyCheck.size >= 4 || query.isNotBlank()) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Поиск по названию, заметке или дате…", style = VoltTypography.labelMicro) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { ride ->
            OledCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelectRide(ride) }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ride.title.ifBlank { Formatters.dateTimeShort(ride.startedAtMs) },
                                    style = VoltMaterialTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (ride.isMock) {
                                    Text(
                                        text = "ТЕСТ",
                                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                                        color = palette.accent,
                                        modifier = Modifier
                                            .background(palette.background, RoundedCornerShape(6.dp))
                                            .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (ride.title.isNotBlank()) {
                                Text(
                                    text = Formatters.dateTimeShort(ride.startedAtMs),
                                    style = VoltTypography.labelMicro,
                                    color = palette.textSecondary
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ride.avgHeartRateBpm?.let { hr ->
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Favorite, null, tint = palette.heartRate, modifier = Modifier.size(13.dp))
                                    TnumText("$hr", VoltTypography.compactMetric, color = palette.heartRate)
                                }
                            }
                            if (ride.weatherTempC != null) {
                                TnumText(
                                    text = "${ride.weatherTempC.toInt()}°C",
                                    style = VoltTypography.compactMetric,
                                    color = palette.elevation
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricColumn(
                            label = "Дистанция",
                            value = Formatters.distanceKm(ride.distanceMeters),
                            unit = "км",
                            valueColor = palette.accent
                        )
                        MetricColumn(
                            label = "В движении",
                            value = Formatters.durationHms(ride.movingDurationMs)
                        )
                        MetricColumn(
                            label = "Ср. / Макс",
                            value = "${Formatters.speedInt(ride.movingAvgSpeedKmh)}/${Formatters.speedInt(ride.maxSpeedKmh)}",
                            unit = "км/ч",
                            alignment = Alignment.End
                        )
                    }

                    if (showBatteryMetrics && (ride.whPerKm != null || ride.startVoltage != null)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TnumText(
                                text = if (ride.startVoltage != null && ride.endVoltage != null) {
                                    "${Formatters.voltage(ride.startVoltage)} → ${Formatters.voltage(ride.endVoltage)}"
                                } else {
                                    "Вольтаж не указан"
                                },
                                style = VoltTypography.compactMetric,
                                color = palette.textSecondary
                            )
                            if (ride.whPerKm != null) {
                                TnumText(
                                    text = Formatters.whPerKm(ride.whPerKm),
                                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RideDetailSheet(
    ride: RideEntity,
    points: List<LiveTrackPoint>,
    trackPlays: List<RideTrackPlayEntity>,
    incidents: List<RideIncidentEntity> = emptyList(),
    showBatteryMetrics: Boolean,
    hasMatchedTrack: Boolean,
    useMatchedTrack: Boolean,
    isSnappingToRoads: Boolean,
    isSyncingHealthConnectHr: Boolean,
    privacyTrimmedCount: Int = 0,
    privacyTrimActive: Boolean = false,
    onTogglePrivacyTrimPreview: () -> Unit = {},
    scrubFraction: Float?,
    webhookConfigured: Boolean,
    onToggleMatchedTrack: (Boolean) -> Unit,
    onSnapToRoads: () -> Unit,
    onCleanArtifactsOffline: () -> Unit = {},
    onSyncHeartRateFromHealthConnect: () -> Unit,
    onScrubFractionChange: (Float?) -> Unit,
    onFocusTrackPlay: (RideTrackPlayEntity) -> Unit,
    onAddIncident: () -> Unit = {},
    onFocusIncident: (RideIncidentEntity) -> Unit = {},
    onDeleteIncident: (RideIncidentEntity) -> Unit = {},
    onUpdateRideMeta: (title: String, notes: String) -> Unit,
    onSharePngCard: () -> Unit,
    onStartReplay: () -> Unit = {},
    onStartTrackEdit: () -> Unit = {},
    onOpenSuspensionCalibration: () -> Unit = {},
    onOpenExpandedCharts: (ExpandedChartTab) -> Unit = {},
    onClose: () -> Unit,
    onExportGpx: () -> Unit,
    onExportGeoJson: () -> Unit,
    onSendWebhook: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalVoltPalette.current
    val density = LocalDensity.current
    val closeDragThresholdPx = with(density) { 65.dp.toPx() }
    val hrSamples = points.mapNotNull { it.heartRateBpm }.map { it.toFloat() }
    val detailedSeries = remember(points, ride.startedAtMs) { buildRideDetailedSeries(points, ride.startedAtMs) }
    var showEditDialog by remember(ride.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .border(1.dp, palette.border, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pull-down handle & header to close smoothly
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var dragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onVerticalDrag = { _, dy -> dragY += dy },
                        onDragEnd = {
                            if (dragY > closeDragThresholdPx) onClose()
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.border)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = palette.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ride.title.ifBlank { Formatters.dateTimeShort(ride.startedAtMs) },
                        style = VoltMaterialTypography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (ride.title.isNotBlank()) {
                                append(Formatters.dateTimeShort(ride.startedAtMs))
                                append(" · ")
                            }
                            append(if (ride.isMock) "Тест" else "GPS")
                            append(" · ${points.size} тчк")
                        },
                        style = VoltTypography.labelMicro,
                        color = if (ride.isMock) palette.accent else palette.textSecondary
                    )
                }
            }
            Row {
                IconButton(onClick = { showEditDialog = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Edit, "Редактировать", tint = palette.accent, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, "Удалить поездку", tint = palette.danger)
                }
            }
            }
        }

        // Key metrics
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricColumn(
                "Дистанция",
                Formatters.distanceKm(ride.distanceMeters),
                "км",
                valueStyle = VoltTypography.heroMetric.copy(fontSize = 26.sp),
                valueColor = palette.accent
            )
            MetricColumn(
                "В движении",
                Formatters.durationHms(ride.movingDurationMs),
                valueStyle = VoltTypography.heroMetric.copy(fontSize = 26.sp)
            )
            MetricColumn(
                "Макс",
                Formatters.speedKmh(ride.maxSpeedKmh),
                "км/ч",
                valueStyle = VoltTypography.heroMetric.copy(fontSize = 26.sp),
                alignment = Alignment.End
            )
        }

        // Dual stats + elevation + weather (+ optional battery)
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricColumn("Общее время", Formatters.durationHms(ride.totalDurationMs))
                    MetricColumn("Ср. общая", Formatters.speedKmh(ride.totalAvgSpeedKmh), "км/ч")
                    MetricColumn("Ср. в движ.", Formatters.speedKmh(ride.movingAvgSpeedKmh), "км/ч", alignment = Alignment.End)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (showBatteryMetrics) {
                        MetricColumn(
                            "Батарея",
                            if (ride.startVoltage != null && ride.endVoltage != null) {
                                "${String.format("%.1f", ride.startVoltage)}→${String.format("%.1f", ride.endVoltage)}V"
                            } else "—"
                        )
                        MetricColumn(
                            "Расход",
                            ride.whPerKm?.let { String.format("%.1f", it) } ?: "—",
                            if (ride.whPerKm != null) "Вт·ч/км" else null,
                            valueColor = palette.accent
                        )
                    } else {
                        MetricColumn(
                            "Рельеф",
                            "+${ride.elevationGainMeters.toInt()}/-${ride.elevationLossMeters.toInt()}",
                            "м"
                        )
                        MetricColumn(
                            "Пульс",
                            ride.avgHeartRateBpm?.let { "$it" } ?: "—",
                            ride.maxHeartRateBpm?.let { "макс $it" },
                            valueColor = palette.heartRate
                        )
                    }
                    MetricColumn(
                        "Погода",
                        ride.weatherTempC?.let { "${it.toInt()}°C" } ?: "—",
                        ride.weatherLabel,
                        alignment = Alignment.End
                    )
                }
            }
        }

        // Live ride note if set
        if (ride.notes.isNotBlank()) {
            OledCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = ride.notes,
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Quick interactive ride tools: Replay & Track Waypoint Editor
        if (points.size >= 2) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OledActionButton(
                    text = "Реплей",
                    icon = Icons.Rounded.PlayArrow,
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                    borderColor = palette.accent,
                    onClick = onStartReplay,
                    modifier = Modifier.weight(1f),
                    minHeight = 40.dp
                )
                OledActionButton(
                    text = "Править трек",
                    icon = Icons.Rounded.EditLocationAlt,
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = onStartTrackEdit,
                    modifier = Modifier.weight(1f),
                    minHeight = 40.dp
                )
            }
        }

        // Scrubbing readout bar
        if (scrubFraction != null && points.isNotEmpty()) {
            val idx = (scrubFraction * (points.size - 1)).toInt().coerceIn(0, points.size - 1)
            val pt = points[idx]
            val offsetSec = ((pt.timestampMs - ride.startedAtMs) / 1000L).coerceAtLeast(0L).toInt()
            OledCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.accent.copy(alpha = 0.65f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TnumText(
                        text = "+${Formatters.durationSecCompact(offsetSec)} · ${Formatters.speedKmh(pt.smoothedSpeedKmh)} км/ч · ${pt.altitudeMeters.toInt()} м${pt.heartRateBpm?.let { " · $it bpm" } ?: ""}",
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent
                    )
                    Text(
                        text = "Сброс",
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                        color = palette.textSecondary,
                        modifier = Modifier.clickable { onScrubFractionChange(null) }
                    )
                }
            }
        }

        // Speed & elevation charts (interactive synchronized scrubbing + expandable full-screen view!)
        if (points.size >= 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ГРАФИКИ ПОЕЗДКИ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable { onOpenExpandedCharts(ExpandedChartTab.OVERVIEW) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.OpenInFull, null, tint = palette.accent, modifier = Modifier.size(13.dp))
                    Text("Развернуть", style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                }
            }

            OledCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("СКОРОСТЬ И ЗОНЫ (потяните график)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        Icon(
                            Icons.Rounded.OpenInFull,
                            contentDescription = "Развернуть скорость",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(15.dp).clickable { onOpenExpandedCharts(ExpandedChartTab.SPEED) }
                        )
                    }
                    MetricAreaChart(
                        samples = detailedSeries.speedKmh,
                        lineColor = palette.accent,
                        selectedFraction = scrubFraction,
                        onScrubFractionChange = onScrubFractionChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    SpeedZonesBarChart(
                        speedSamplesKmh = detailedSeries.speedKmh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (detailedSeries.hasAltitude) {
                OledCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ПРОФИЛЬ ВЫСОТЫ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TnumText(
                                    "+${ride.elevationGainMeters.toInt()} / -${ride.elevationLossMeters.toInt()} м",
                                    VoltTypography.labelMicro,
                                    color = palette.elevation
                                )
                                Icon(
                                    Icons.Rounded.OpenInFull,
                                    contentDescription = "Развернуть высоту",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(15.dp).clickable { onOpenExpandedCharts(ExpandedChartTab.ALTITUDE) }
                                )
                            }
                        }
                        MetricAreaChart(
                            samples = detailedSeries.altitudeM,
                            lineColor = palette.elevation,
                            minFloor = 1f,
                            unitSuffix = "м",
                            selectedFraction = scrubFraction,
                            onScrubFractionChange = onScrubFractionChange,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OledCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("УКЛОН ДОРОГИ (%)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                            Icon(
                                Icons.Rounded.OpenInFull,
                                contentDescription = "Развернуть уклон",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp).clickable { onOpenExpandedCharts(ExpandedChartTab.GRADE) }
                            )
                        }
                        MetricAreaChart(
                            samples = detailedSeries.gradePercent,
                            lineColor = Color(0xFF22C55E),
                            negativeLineColor = Color(0xFFEF4444),
                            bipolarZeroLine = true,
                            unitSuffix = "%",
                            selectedFraction = scrubFraction,
                            onScrubFractionChange = onScrubFractionChange,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            OledCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("УСКОРЕНИЕ / ТОРМОЖЕНИЕ (м/с²)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        Icon(
                            Icons.Rounded.OpenInFull,
                            contentDescription = "Развернуть ускорение",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(15.dp).clickable { onOpenExpandedCharts(ExpandedChartTab.ACCEL) }
                        )
                    }
                    MetricAreaChart(
                        samples = detailedSeries.accelMs2,
                        lineColor = palette.accent,
                        negativeLineColor = Color(0xFFEF4444),
                        bipolarZeroLine = true,
                        unitSuffix = " м/с²",
                        selectedFraction = scrubFraction,
                        onScrubFractionChange = onScrubFractionChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            OledCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ТОЧНОСТЬ GPS (±м)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        Icon(
                            Icons.Rounded.OpenInFull,
                            contentDescription = "Развернуть точность GPS",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(15.dp).clickable { onOpenExpandedCharts(ExpandedChartTab.GPS_ACC) }
                        )
                    }
                    MetricAreaChart(
                        samples = detailedSeries.gpsAccuracyM,
                        lineColor = Color(0xFFF59E0B),
                        unitSuffix = "м",
                        selectedFraction = scrubFraction,
                        onScrubFractionChange = onScrubFractionChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (detailedSeries.hasRoughness) {
                OledCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("КАЧЕСТВО ДОРОГИ (ТРЯСКА, м/с²)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                            Icon(
                                Icons.Rounded.OpenInFull,
                                contentDescription = "Развернуть качество дороги",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp).clickable { onOpenExpandedCharts(ExpandedChartTab.ROUGHNESS) }
                            )
                        }
                        MetricAreaChart(
                            samples = detailedSeries.roughnessRms,
                            lineColor = Color(0xFFF59E0B),
                            unitSuffix = "м/с²",
                            selectedFraction = scrubFraction,
                            onScrubFractionChange = onScrubFractionChange,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OledActionButton(
                            text = "Калибровать подвеску по этой поездке",
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.warning,
                            borderColor = palette.warning.copy(alpha = 0.55f),
                            onClick = onOpenSuspensionCalibration,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 36.dp
                        )
                    }
                }
            }

            if (detailedSeries.hasLean) {
                OledCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("КРЕН В ПОВОРОТАХ (°)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                            Icon(
                                Icons.Rounded.OpenInFull,
                                contentDescription = "Развернуть крен",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp).clickable { onOpenExpandedCharts(ExpandedChartTab.LEAN) }
                            )
                        }
                        MetricAreaChart(
                            samples = detailedSeries.leanAngleDeg,
                            lineColor = Color(0xFF38BDF8),
                            negativeLineColor = Color(0xFFA78BFA),
                            bipolarZeroLine = true,
                            unitSuffix = "°",
                            selectedFraction = scrubFraction,
                            onScrubFractionChange = onScrubFractionChange,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (ride.impactCount > 0 || (ride.maxShockG != null && ride.maxShockG >= 2.5f) || incidents.isNotEmpty()) {
            OledCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.danger.copy(alpha = 0.5f)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = palette.danger, modifier = Modifier.size(15.dp))
                            Text("ИНЦИДЕНТЫ И УДАРЫ (${incidents.size})", style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold), color = palette.danger)
                        }
                        if (ride.impactCount > 0 || ride.maxShockG != null) {
                            TnumText(
                                text = "ударов: ${ride.impactCount}${ride.maxShockG?.let { " · пик %.1fG".format(java.util.Locale.US, it) } ?: ""}",
                                style = VoltTypography.labelMicro,
                                color = palette.textSecondary
                            )
                        }
                    }
                    incidents.forEach { inc ->
                        val incColor = IncidentLabels.colorFor(inc.type)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.background)
                                .border(1.dp, incColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable { onFocusIncident(inc) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                Text(
                                    text = buildString {
                                        append(IncidentLabels.labelFor(inc.type))
                                        if (inc.isAutoDetected) append(" (авто)")
                                    },
                                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                                    color = incColor
                                )
                                Text(
                                    text = buildString {
                                        append(Formatters.timeOfDayHms(inc.timestampMs))
                                        inc.speedBeforeKmh?.let { append(" · ${it.toInt()} км/ч") }
                                        inc.peakG?.let { append(String.format(java.util.Locale.US, " · %.1fG", it)) }
                                        if (inc.notes.isNotBlank()) append(" — ${inc.notes}")
                                    },
                                    style = VoltTypography.labelMicro,
                                    color = palette.textSecondary,
                                    maxLines = 2
                                )
                            }
                            IconButton(onClick = { onDeleteIncident(inc) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, "Удалить инцидент", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    OledActionButton(
                        text = "+ Добавить инцидент",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.warning,
                        borderColor = palette.warning.copy(alpha = 0.5f),
                        onClick = onAddIncident,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 36.dp
                    )
                }
            }
        } else {
            OledActionButton(
                text = "+ Отметить инцидент / яму на треке",
                icon = Icons.Rounded.WarningAmber,
                containerColor = palette.surfaceElevated,
                contentColor = palette.warning,
                borderColor = palette.warning.copy(alpha = 0.45f),
                onClick = onAddIncident,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 38.dp
            )
        }

        if (hrSamples.size >= 2) {
            OledCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ПУЛЬС ПОЕЗДКИ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        TnumText(
                            "ср ${ride.avgHeartRateBpm ?: "—"} · макс ${ride.maxHeartRateBpm ?: "—"} bpm",
                            VoltTypography.labelMicro,
                            color = palette.heartRate
                        )
                    }
                    MetricAreaChart(
                        samples = hrSamples,
                        lineColor = palette.heartRate,
                        minFloor = 40f,
                        selectedFraction = scrubFraction,
                        onScrubFractionChange = onScrubFractionChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        OledActionButton(
            text = if (isSyncingHealthConnectHr) {
                "Синхронизация пульса…"
            } else {
                "Подтянуть пульс (Mi Fitness / Health Connect)"
            },
            icon = Icons.Rounded.Sync,
            containerColor = palette.surfaceElevated,
            contentColor = palette.heartRate,
            borderColor = palette.heartRate.copy(alpha = 0.5f),
            onClick = { if (!isSyncingHealthConnectHr) onSyncHeartRateFromHealthConnect() },
            modifier = Modifier.fillMaxWidth(),
            minHeight = 40.dp
        )

        // Privacy Zone quick preview chip when this ride starts/ends inside a privacy zone
        if (privacyTrimmedCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (privacyTrimActive) palette.accent.copy(alpha = 0.14f) else palette.surfaceElevated)
                    .border(1.dp, if (privacyTrimActive) palette.accent.copy(alpha = 0.6f) else palette.border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onTogglePrivacyTrimPreview)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (privacyTrimActive) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        null,
                        tint = if (privacyTrimActive) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Приватная зона: ${if (privacyTrimActive) "скрыто" else "готово скрыть"} $privacyTrimmedCount тчк",
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                        color = if (privacyTrimActive) palette.accent else palette.textPrimary
                    )
                }
                Text(
                    text = if (privacyTrimActive) "Показать" else "Скрыть",
                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                    color = palette.accent
                )
            }
        }

        // Road-snapping controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (hasMatchedTrack) {
                OledActionButton(
                    text = if (useMatchedTrack) "По дорогам ✓" else "По дорогам",
                    icon = Icons.AutoMirrored.Rounded.AltRoute,
                    containerColor = if (useMatchedTrack) palette.accent else palette.surfaceElevated,
                    contentColor = if (useMatchedTrack) palette.onAccent else palette.textPrimary,
                    borderColor = if (useMatchedTrack) palette.accent else palette.border,
                    onClick = { onToggleMatchedTrack(true) },
                    modifier = Modifier.weight(1f),
                    minHeight = 40.dp
                )
                OledActionButton(
                    text = if (!useMatchedTrack) "Сырой GPS ✓" else "Сырой GPS",
                    containerColor = if (!useMatchedTrack) palette.accent else palette.surfaceElevated,
                    contentColor = if (!useMatchedTrack) palette.onAccent else palette.textPrimary,
                    borderColor = if (!useMatchedTrack) palette.accent else palette.border,
                    onClick = { onToggleMatchedTrack(false) },
                    modifier = Modifier.weight(1f),
                    minHeight = 40.dp
                )
                OledActionButton(
                    text = "",
                    icon = Icons.Rounded.Refresh,
                    containerColor = palette.surfaceElevated,
                    contentColor = if (isSnappingToRoads) palette.textSecondary else palette.accent,
                    borderColor = palette.accent.copy(alpha = 0.5f),
                    onClick = { if (!isSnappingToRoads) onSnapToRoads() },
                    modifier = Modifier.width(44.dp),
                    minHeight = 40.dp
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledActionButton(
                        text = if (isSnappingToRoads) "Привязка…" else "К дорогам",
                        icon = Icons.AutoMirrored.Rounded.AltRoute,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = { if (!isSnappingToRoads) onSnapToRoads() },
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp
                    )
                    OledActionButton(
                        text = "Очистить артефакты",
                        icon = Icons.Rounded.AutoFixHigh,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = onCleanArtifactsOffline,
                        modifier = Modifier.weight(1.15f),
                        minHeight = 40.dp
                    )
                }
            }
        }

        // Soundtrack played during the ride (exact HH:mm:ss timestamps + listened duration + speed/distance stats!)
        if (trackPlays.isNotEmpty()) {
            val trackStats = remember(points, trackPlays) { RideMusicStats.computePerTrackStats(points, trackPlays) }
            val fastestId = remember(trackStats) { RideMusicStats.fastestTrackId(trackStats) }
            OledCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MusicNote, null, tint = palette.accent, modifier = Modifier.size(15.dp))
                        Text(
                            text = "САУНДТРЕК ПОЕЗДКИ (${trackPlays.size})",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary
                        )
                    }
                    trackPlays.forEach { play ->
                        val offsetSec = ((play.startedAtMs - ride.startedAtMs) / 1000L).coerceAtLeast(0L).toInt()
                        val hasCoords = play.latitude != null && play.longitude != null
                        val st = trackStats[play.id]
                        val isFastest = play.id == fastestId && trackPlays.size > 1
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isFastest) palette.accent.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable(enabled = hasCoords) { onFocusTrackPlay(play) }
                                .padding(vertical = 4.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = play.title,
                                        style = VoltMaterialTypography.bodyMedium.copy(
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isFastest) {
                                        Text(
                                            text = "⚡ Быстрый",
                                            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                                            color = palette.accent
                                        )
                                    }
                                    if (hasCoords) {
                                        Icon(
                                            Icons.Rounded.LocationOn,
                                            contentDescription = "Показать на карте",
                                            tint = palette.accent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = buildString {
                                        if (play.artist.isNotBlank()) append(play.artist)
                                        if (play.listenedSeconds > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append(Formatters.durationSecCompact(play.listenedSeconds))
                                        }
                                        if (st != null && st.sampleCount >= 2) {
                                            if (isNotEmpty()) append(" · ")
                                            append(String.format(java.util.Locale.US, "%.0f км/ч · %.2f км", st.avgSpeedKmh, st.distanceMeters / 1000.0))
                                        }
                                    },
                                    style = VoltTypography.labelMicro,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                TnumText(
                                    text = Formatters.timeOfDayHms(play.startedAtMs),
                                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.accent
                                )
                                TnumText(
                                    text = "+${Formatters.durationSecCompact(offsetSec)}",
                                    style = VoltTypography.labelMicro,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Share PNG Card
        OledActionButton(
            text = "Поделиться карточкой (PNG)",
            icon = Icons.Rounded.Image,
            containerColor = palette.accent,
            contentColor = palette.onAccent,
            borderColor = palette.accent,
            onClick = onSharePngCard,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 44.dp
        )

        // Export & Webhook actions
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OledActionButton(
                text = "GPX",
                icon = Icons.Rounded.FileUpload,
                containerColor = palette.surfaceElevated,
                contentColor = palette.textPrimary,
                borderColor = palette.border,
                onClick = onExportGpx,
                modifier = Modifier.weight(1f),
                minHeight = 44.dp
            )
            OledActionButton(
                text = "GeoJSON",
                icon = Icons.Rounded.FileUpload,
                containerColor = palette.surfaceElevated,
                contentColor = palette.textPrimary,
                borderColor = palette.border,
                onClick = onExportGeoJson,
                modifier = Modifier.weight(1f),
                minHeight = 44.dp
            )
            if (webhookConfigured) {
                OledActionButton(
                    text = if (ride.webhookSent) "Отпр.✓" else "Webhook",
                    icon = Icons.AutoMirrored.Rounded.Send,
                    containerColor = if (ride.webhookSent) palette.surfaceElevated else palette.accent,
                    contentColor = if (ride.webhookSent) palette.accent else palette.onAccent,
                    borderColor = if (ride.webhookSent) palette.accent.copy(alpha = 0.5f) else palette.accent,
                    onClick = onSendWebhook,
                    modifier = Modifier.weight(1f),
                    minHeight = 44.dp
                )
            }
        }
    }

    if (showEditDialog) {
        EditRideMetaDialog(
            initialTitle = ride.title,
            initialNotes = ride.notes,
            onSave = { title, notes ->
                onUpdateRideMeta(title, notes)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }
}

@Composable
private fun EditRideMetaDialog(
    initialTitle: String,
    initialNotes: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    var title by remember { mutableStateOf(initialTitle) }
    var notes by remember { mutableStateOf(initialNotes) }

    Dialog(onDismissRequest = onDismiss) {
        OledCard(shape = RoundedCornerShape(20.dp)) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Название и заметка", style = VoltMaterialTypography.titleLarge, color = palette.textPrimary)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название (напр. На работу)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Заметка") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OledActionButton(
                        text = "Отмена",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textSecondary,
                        borderColor = palette.border,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    OledActionButton(
                        text = "Сохранить",
                        onClick = { onSave(title, notes) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
