package xyz.x91m0n.volttrack.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import xyz.x91m0n.volttrack.BuildConfig
import xyz.x91m0n.volttrack.ble.HeartRateBleState
import xyz.x91m0n.volttrack.ble.HrConnectionState
import xyz.x91m0n.volttrack.data.db.FreezeZoneEntity
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.domain.GraphicsPreset
import xyz.x91m0n.volttrack.map.MapStyleOption
import xyz.x91m0n.volttrack.map.OfflineMapUiState
import xyz.x91m0n.volttrack.map.RiderMarkerStyle
import xyz.x91m0n.volttrack.network.GitHubReleaseInfo
import xyz.x91m0n.volttrack.tracking.RideControlReceiver
import xyz.x91m0n.volttrack.ui.FeatureBadgeTracker
import xyz.x91m0n.volttrack.ui.components.DashStyle
import xyz.x91m0n.volttrack.ui.theme.AppThemePreset
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.net.URLEncoder
import java.util.Locale

private enum class SettingsSection(val id: String, val searchBlob: String) {
    APPEARANCE("appearance", "тема оформление цвет снег новый год батарея экран компактные иконки закреплённые кнопки"),
    MAP("map", "карта стиль день ночь 3d здания пробки яндекс mapkit osm офлайн район город пресеты графика эконом ультра оптимизация теплокарта частота номера домов"),
    MARKER_DASH("marker_dash", "указатель курсор точка фото приборка спидометр скорость лимит драг замер разгон эффекты фара стоп сигнал пульсация датчики imu акселерометр карман руль калибровка крен g-метр"),
    WEATHER_MUSIC("weather_music", "погода яндекс open-meteo снег музыка плеер скипы приватные зоны заморозка лифт мост тоннель обрезка gpx"),
    BATTERY_PERMS("battery_perms", "батарея вольтаж одометр пробег ёмкость банки автопауза светофор разрешения права геолокация фон физическая активность движение"),
    UPDATES_FEEDBACK("updates_feedback", "обновления версия github автообновление apk обратная связь telegram телеграм gnomecore баг идея вопрос отзыв"),
    ADVANCED("advanced", "дополнительно gpx маршрут резервная копия бэкап экспорт импорт webhook tasker nfc debug тест часы браслет mi band ble пульс health connect")
}

@Composable
fun SettingsTabContent(
    profile: ScooterProfileEntity,
    privacyZones: List<PrivacyZoneEntity>,
    freezeZones: List<FreezeZoneEntity> = emptyList(),
    offlineMapState: OfflineMapUiState,
    heartRateState: HeartRateBleState,
    isMiFitnessInstalled: Boolean,
    isHealthConnectAvailable: Boolean,
    hasHealthConnectHrPermission: Boolean,
    hasMusicListenerAccess: Boolean,
    isMockRideRunning: Boolean,
    gpxGuideName: String?,
    mapCenterLat: Double,
    mapCenterLng: Double,
    solarStatusLabel: String,
    autoUpdateEnabled: Boolean = true,
    isCheckingUpdate: Boolean = false,
    availableUpdate: GitHubReleaseInfo? = null,
    updateDownloadProgress: Int? = null,
    updateStatusText: String? = null,
    seenFeatureIds: Set<String> = emptySet(),
    totalOdometerKm: Double = 0.0,
    onSelectMapStyle: (MapStyleOption) -> Unit,
    onToggleAutoMapDayNight: (Boolean) -> Unit,
    onSelectDayMapStyle: (MapStyleOption) -> Unit,
    onSelectNightMapStyle: (MapStyleOption) -> Unit,
    onToggleCompactPinnedHud: (Boolean) -> Unit,
    onSelectTheme: (AppThemePreset) -> Unit,
    onSelectDashStyle: (DashStyle) -> Unit,
    onSetDashMaxSpeedKmh: (Float) -> Unit,
    onSetSpeedWarningKmh: (Float) -> Unit,
    onOpenDragMode: () -> Unit = {},
    onImportGpxGuide: () -> Unit,
    onClearGpxGuide: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onToggle3dBuildings: (Boolean) -> Unit,
    onToggleTrafficLayer: (Boolean) -> Unit,
    onSelectMapEngine: (String) -> Unit,
    onSaveYandexMapKitApiKey: (String) -> Unit,
    onSaveYandexWeatherApiKey: (String) -> Unit,
    onToggleFestiveSnow: (Boolean) -> Unit,
    onSelectRiderMarkerStyle: (RiderMarkerStyle) -> Unit,
    onPickCustomMarkerImage: () -> Unit,
    onToggleRiderMarkerPulse: (Boolean) -> Unit,
    onToggleMotionEffects: (Boolean) -> Unit,
    onToggleShowBattery: (Boolean) -> Unit,
    onToggleDebugMode: (Boolean) -> Unit,
    onToggleMockRide: () -> Unit,
    onSetMinTrackListenSec: (Int) -> Unit,
    onScanHrSensors: () -> Unit,
    onConnectHrSensor: (address: String, name: String) -> Unit,
    onDisconnectHrSensor: () -> Unit,
    onToggleAutoLaunchMiFitness: (Boolean) -> Unit,
    onLaunchMiFitnessWorkout: () -> Unit,
    onRequestHealthConnectPermission: () -> Unit,
    onDownloadOfflineRegion: (name: String, radiusKm: Double, pixelRatio: Float) -> Unit,
    onDeleteOfflineRegion: (Long) -> Unit,
    onSaveBatteryProfile: (series: Int, fullV: Double, cutoffV: Double, capacityWh: Double, initOdoKm: Double) -> Unit,
    onToggleAutoPause: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onSaveWebhook: (url: String, wifiOnly: Boolean) -> Unit,
    onOpenPrivacyZonePicker: () -> Unit,
    onEditPrivacyZone: (PrivacyZoneEntity) -> Unit = {},
    onTogglePrivacyZone: (PrivacyZoneEntity) -> Unit,
    onDeletePrivacyZone: (PrivacyZoneEntity) -> Unit,
    onToggleHidePrivacyZonesOnMap: (Boolean) -> Unit = {},
    onOpenFreezeZonePicker: () -> Unit = {},
    onEditFreezeZone: (FreezeZoneEntity) -> Unit = {},
    onToggleFreezeZone: (FreezeZoneEntity) -> Unit = {},
    onDeleteFreezeZone: (FreezeZoneEntity) -> Unit = {},
    onToggleCrashDetection: (Boolean) -> Unit = {},
    onSetCrashDetectionSensitivity: (String) -> Unit = {},
    onSetPhoneMountMode: (String) -> Unit = {},
    onCalibratePhoneMount: () -> Unit = {},
    onApplyGraphicsPreset: (GraphicsPreset) -> Unit = {},
    onSetBuildings3dMinZoom: (Float) -> Unit = {},
    onToggleShowHouseNumbers: (Boolean) -> Unit = {},
    onSetHeatmapStyleMode: (String) -> Unit = {},
    onResetSuspensionCalibration: () -> Unit = {},
    onSetCurrentTotalOdometerKm: (Double) -> Unit = {},
    onMarkFeatureSeen: (String) -> Unit = {},
    onToggleAutoUpdate: (Boolean) -> Unit = {},
    onCheckUpdatesNow: () -> Unit = {},
    onDownloadAndInstallUpdate: () -> Unit = {},
    onRequestPermissions: () -> Unit,
    onRequestBluetoothPermissions: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val palette = LocalVoltPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current

    var searchQuery by remember { mutableStateOf("") }
    var expandedSection by remember { mutableStateOf<SettingsSection?>(null) }

    var seriesStr by remember(profile.seriesCells) { mutableStateOf(profile.seriesCells.toString()) }
    var fullVStr by remember(profile.fullVoltage) { mutableStateOf(String.format(Locale.US, "%.1f", profile.fullVoltage)) }
    var cutoffVStr by remember(profile.cutoffVoltage) { mutableStateOf(String.format(Locale.US, "%.1f", profile.cutoffVoltage)) }
    var capWhStr by remember(profile.capacityWh) { mutableStateOf(profile.capacityWh.toInt().toString()) }
    var initOdoStr by remember(profile.initialOdometerKm) { mutableStateOf(String.format(Locale.US, "%.1f", profile.initialOdometerKm)) }
    var webhookUrlStr by remember(profile.webhookUrl) { mutableStateOf(profile.webhookUrl) }
    var yandexMapKitKeyStr by remember(profile.yandexMapKitApiKey) { mutableStateOf(profile.yandexMapKitApiKey) }
    var yandexWeatherKeyStr by remember(profile.yandexWeatherApiKey) { mutableStateOf(profile.yandexWeatherApiKey) }
    var watchSectionExpanded by remember { mutableStateOf(heartRateState.connectionState == HrConnectionState.CONNECTED) }

    var feedbackKind by remember { mutableStateOf("Идея") }
    var feedbackText by remember { mutableStateOf("") }

    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasBg = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasNotif = if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
    val hasActivity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    } else true
    val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else true
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val ignoringBattery = pm.isIgnoringBatteryOptimizations(context.packageName)

    val q = searchQuery.trim().lowercase(Locale.ROOT)
    fun matches(section: SettingsSection): Boolean =
        q.isEmpty() || section.searchBlob.contains(q)

    fun isOpen(section: SettingsSection): Boolean =
        if (q.isNotEmpty()) matches(section) else expandedSection == section

    fun toggle(section: SettingsSection) {
        expandedSection = if (expandedSection == section) null else section
    }

    val activeTheme = AppThemePreset.fromId(profile.themeId)
    val activeMarker = RiderMarkerStyle.fromId(profile.riderMarkerStyleId)
    val activeDash = DashStyle.fromId(profile.dashStyleId)
    val isOsmEngine = profile.mapEngineId != "yandex"
    val isNew: (String) -> Boolean = { id -> id !in seenFeatureIds }
    val hasNewInMap = isNew(FeatureBadgeTracker.GRAPHICS_PRESETS) || isNew(FeatureBadgeTracker.HEATMAP_THERMAL)
    val hasNewInMarker = isNew(FeatureBadgeTracker.IMU_MOUNT_MODE) ||
        isNew(FeatureBadgeTracker.SUSPENSION_CALIBRATION) ||
        isNew(FeatureBadgeTracker.CRASH_DETECTION)
    val hasNewInWeather = isNew(FeatureBadgeTracker.FREEZE_ZONES) || isNew(FeatureBadgeTracker.PRIVACY_MAP_HIDE)
    val hasNewInBattery = isNew(FeatureBadgeTracker.ODOMETER_SYNC)
    var currentOdoStr by remember(totalOdometerKm) { mutableStateOf(String.format(Locale.US, "%.1f", totalOdometerKm)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Instant Settings search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Поиск по настройкам…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = palette.textSecondary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, "Очистить", tint = palette.textSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.border,
                focusedContainerColor = palette.surfaceElevated,
                unfocusedContainerColor = palette.surfaceElevated
            ),
            modifier = Modifier.fillMaxWidth()
        )

        // 1. Appearance & Display
        if (matches(SettingsSection.APPEARANCE)) {
            SettingsAccordionCard(
                icon = Icons.Rounded.Palette,
                title = "Оформление и экран",
                subtitle = "${activeTheme.label} · ${if (profile.compactPinnedHud) "иконки" else "подписи"} · ${if (profile.showBatteryMetrics) "батарея вкл." else "батарея скрыта"}",
                expanded = isOpen(SettingsSection.APPEARANCE),
                onToggle = { toggle(SettingsSection.APPEARANCE) }
            ) {
                Text("ТЕМА", style = VoltTypography.labelMicro, color = palette.textSecondary)
                AppThemePreset.entries.chunked(2).forEach { rowPresets ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowPresets.forEach { preset ->
                            val selected = preset == activeTheme
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(preset.palette.surfaceElevated)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) preset.palette.accent else palette.border,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectTheme(preset) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(preset.palette.accent)
                                        .border(1.dp, preset.palette.background, CircleShape)
                                )
                                Text(
                                    text = preset.label,
                                    style = VoltTypography.compactMetric.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                        if (rowPresets.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = palette.border)
                ToggleRow("Новогодний снег на фоне", profile.enableFestiveSnow, onToggleFestiveSnow)
                ToggleRow("Компактные закреплённые кнопки (иконки)", profile.compactPinnedHud, onToggleCompactPinnedHud)
                ToggleRow("Показывать заряд и вольтаж батареи", profile.showBatteryMetrics, onToggleShowBattery)
                ToggleRow("Не гасить экран во время поездки", profile.keepScreenOn, onToggleKeepScreenOn)
            }
        }

        // 2. Map, 3D & Live Traffic
        if (matches(SettingsSection.MAP)) {
            val engineSummary = if (isOsmEngine) "OSM 3D" else "Яндекс Карты"
            val styleSummary = if (profile.autoMapDayNight) "авто День/Ночь" else MapStyleOption.fromId(profile.mapStyleId).shortTitle
            SettingsAccordionCard(
                icon = Icons.Rounded.Map,
                title = "Карта, 3D и пробки",
                subtitle = "$engineSummary · $styleSummary · ${if (profile.showTrafficLayer) "пробки вкл." else "пробки выкл."}",
                expanded = isOpen(SettingsSection.MAP),
                hasNew = hasNewInMap,
                onToggle = { toggle(SettingsSection.MAP) }
            ) {
                Text("ДВИЖОК КАРТЫ И ЖИВЫЕ ПРОБКИ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledActionButton(
                        text = "OSM 3D (офлайн)",
                        containerColor = if (isOsmEngine) palette.accent else palette.surfaceElevated,
                        contentColor = if (isOsmEngine) palette.onAccent else palette.textPrimary,
                        borderColor = if (isOsmEngine) palette.accent else palette.border,
                        onClick = { onSelectMapEngine("maplibre") },
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                    OledActionButton(
                        text = "Яндекс Карты",
                        containerColor = if (!isOsmEngine) palette.accent else palette.surfaceElevated,
                        contentColor = if (!isOsmEngine) palette.onAccent else palette.textPrimary,
                        borderColor = if (!isOsmEngine) palette.accent else palette.border,
                        onClick = { onSelectMapEngine("yandex") },
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                }
                OutlinedTextField(
                    value = yandexMapKitKeyStr,
                    onValueChange = { yandexMapKitKeyStr = it },
                    label = { Text("Yandex MapKit API Key") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accent, unfocusedBorderColor = palette.border),
                    modifier = Modifier.fillMaxWidth()
                )
                OledActionButton(
                    text = if (yandexMapKitKeyStr.isBlank()) "Очистить ключ Яндекс Карт" else "Сохранить и включить Яндекс Карты",
                    containerColor = palette.surfaceElevated,
                    contentColor = if (yandexMapKitKeyStr.isBlank()) palette.textSecondary else palette.accent,
                    borderColor = if (yandexMapKitKeyStr.isBlank()) palette.border else palette.accent.copy(alpha = 0.55f),
                    onClick = {
                        onSaveYandexMapKitApiKey(yandexMapKitKeyStr.trim())
                        onShowMessage(
                            if (yandexMapKitKeyStr.isBlank()) "Ключ очищен — активен движок OSM 3D"
                            else "Ключ сохранён — включаем Яндекс Карты с пробками"
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 38.dp
                )
                Text(
                    text = "Бесплатный ключ (до 1000 польз./день): developer.tech.yandex.ru → MapKit Mobile SDK.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                ToggleRow("Авто-смена карты (День / Ночь)", profile.autoMapDayNight, onToggleAutoMapDayNight)
                if (profile.autoMapDayNight) {
                    if (solarStatusLabel.isNotBlank()) {
                        Text(solarStatusLabel, style = VoltTypography.labelMicro, color = palette.accent)
                    }
                    Text("Дневная:", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    val dayStyle = MapStyleOption.fromId(profile.dayMapStyleId)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(MapStyleOption.OPENFREEMAP_BRIGHT, MapStyleOption.OPENFREEMAP_LIBERTY).forEach { option ->
                            val active = option == dayStyle
                            OledActionButton(
                                text = option.shortTitle,
                                containerColor = if (active) palette.accent else palette.surfaceElevated,
                                contentColor = if (active) palette.onAccent else palette.textPrimary,
                                borderColor = if (active) palette.accent else palette.border,
                                onClick = { onSelectDayMapStyle(option) },
                                modifier = Modifier.weight(1f),
                                minHeight = 36.dp
                            )
                        }
                    }
                    Text("Ночная:", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    val nightStyle = MapStyleOption.fromId(profile.nightMapStyleId)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(MapStyleOption.OPENFREEMAP_DARK, MapStyleOption.OPENFREEMAP_FIORD, MapStyleOption.CARTO_DARK).forEach { option ->
                            val active = option == nightStyle
                            OledActionButton(
                                text = option.shortTitle.replace("OSM ", "").replace(" Min", ""),
                                containerColor = if (active) palette.accent else palette.surfaceElevated,
                                contentColor = if (active) palette.onAccent else palette.textPrimary,
                                borderColor = if (active) palette.accent else palette.border,
                                onClick = { onSelectNightMapStyle(option) },
                                modifier = Modifier.weight(1f),
                                minHeight = 36.dp
                            )
                        }
                    }
                } else {
                    val currentStyle = MapStyleOption.fromId(profile.mapStyleId)
                    MapStyleOption.entries.chunked(2).forEach { rowOptions ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowOptions.forEach { option ->
                                val active = option == currentStyle
                                OledActionButton(
                                    text = option.shortTitle,
                                    containerColor = if (active) palette.accent else palette.surfaceElevated,
                                    contentColor = if (active) palette.onAccent else palette.textPrimary,
                                    borderColor = if (active) palette.accent else palette.border,
                                    onClick = { onSelectMapStyle(option) },
                                    modifier = Modifier.weight(1f),
                                    minHeight = 38.dp
                                )
                            }
                            if (rowOptions.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                ToggleRow("3D-здания на карте", profile.enable3dBuildings, onToggle3dBuildings)
                ToggleRow("Слой пробок (при наличии сети)", profile.showTrafficLayer, onToggleTrafficLayer)

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                SectionLabelWithNew("ПРЕСЕТЫ ГРАФИКИ И ОПТИМИЗАЦИЯ 3D", isNew(FeatureBadgeTracker.GRAPHICS_PRESETS))
                val activeGfx = GraphicsPreset.fromId(profile.graphicsPresetId)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(GraphicsPreset.POTATO, GraphicsPreset.BALANCED, GraphicsPreset.ULTRA).forEach { preset ->
                        val selected = preset == activeGfx
                        OledActionButton(
                            text = preset.label,
                            containerColor = if (selected) palette.accent else palette.surfaceElevated,
                            contentColor = if (selected) palette.onAccent else palette.textPrimary,
                            borderColor = if (selected) palette.accent else palette.border,
                            onClick = { onApplyGraphicsPreset(preset) },
                            modifier = Modifier.weight(1f),
                            minHeight = 36.dp
                        )
                    }
                }
                Text(activeGfx.subtitle, style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Порог 3D-зданий (зум):", style = VoltMaterialTypography.bodyMedium, color = palette.textPrimary)
                    TnumText(String.format(Locale.US, "%.1fx", profile.buildings3dMinZoom), VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                }
                Slider(
                    value = profile.buildings3dMinZoom.coerceIn(11.0f, 16.0f),
                    onValueChange = { onSetBuildings3dMinZoom((it * 2f).toInt() / 2f) },
                    valueRange = 11.0f..16.0f,
                    steps = 9,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                )
                Text("Меньше — 3D видно издалека (красивее). Больше — выше FPS на слабом телефоне.", style = VoltTypography.labelMicro, color = palette.textSecondary)
                ToggleRow("Показывать номера домов", profile.showHouseNumbers, onToggleShowHouseNumbers)

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                SectionLabelWithNew("СТИЛЬ ТЕПЛОКАРТЫ (ЧАСТОТА ПОЕЗДОК)", isNew(FeatureBadgeTracker.HEATMAP_THERMAL))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isThermal = profile.heatmapStyleMode != "classic"
                    OledActionButton(
                        text = "Частота (цвета)",
                        containerColor = if (isThermal) palette.accent else palette.surfaceElevated,
                        contentColor = if (isThermal) palette.onAccent else palette.textPrimary,
                        borderColor = if (isThermal) palette.accent else palette.border,
                        onClick = { onSetHeatmapStyleMode("thermal") },
                        modifier = Modifier.weight(1f),
                        minHeight = 36.dp
                    )
                    OledActionButton(
                        text = "Классика (1 цвет)",
                        containerColor = if (!isThermal) palette.accent else palette.surfaceElevated,
                        contentColor = if (!isThermal) palette.onAccent else palette.textPrimary,
                        borderColor = if (!isThermal) palette.accent else palette.border,
                        onClick = { onSetHeatmapStyleMode("classic") },
                        modifier = Modifier.weight(1f),
                        minHeight = 36.dp
                    )
                }
                Text("1 заезд — голубой, 2–3 — зелёный, 4–7 — янтарь, 8+ — ярко-малиновый.", style = VoltTypography.labelMicro, color = palette.textSecondary)

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Text("ОФЛАЙН-КАРТЫ (ВЕКТОР OSM)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Text(
                    text = "Вокруг (${String.format(Locale.US, "%.3f, %.3f", mapCenterLat, mapCenterLng)})",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                val dl = offlineMapState.activeDownload
                if (dl != null) {
                    TnumText(
                        text = "Загрузка «${dl.regionName}»: ${dl.percent}% (${String.format(Locale.US, "%.1f", dl.downloadedMb)} МБ)",
                        style = VoltTypography.compactMetric,
                        color = palette.accent
                    )
                    LinearProgressIndicator(
                        progress = { dl.percent / 100f },
                        color = palette.accent,
                        trackColor = palette.background,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OledActionButton(
                            text = "Район 5 км",
                            icon = Icons.Rounded.CloudDownload,
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.accent,
                            borderColor = palette.accent.copy(alpha = 0.5f),
                            onClick = { onDownloadOfflineRegion("Район 5 км", 5.0, density.density) },
                            modifier = Modifier.weight(1f),
                            minHeight = 38.dp
                        )
                        OledActionButton(
                            text = "Город 15 км",
                            icon = Icons.Rounded.CloudDownload,
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textPrimary,
                            borderColor = palette.border,
                            onClick = { onDownloadOfflineRegion("Город 15 км", 15.0, density.density) },
                            modifier = Modifier.weight(1f),
                            minHeight = 38.dp
                        )
                    }
                }
                offlineMapState.lastError?.let { Text(it, style = VoltTypography.labelMicro, color = palette.danger) }
                offlineMapState.regions.forEach { region ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.background, RoundedCornerShape(10.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(region.name, style = VoltMaterialTypography.titleMedium, color = palette.textPrimary)
                            TnumText(
                                text = "${String.format(Locale.US, "%.1f", region.completedBytes / (1024.0 * 1024.0))} МБ · ${if (region.isComplete) "Готово" else "${region.completedResources}/${region.requiredResources}"}",
                                style = VoltTypography.labelMicro,
                                color = if (region.isComplete) palette.success else palette.warning
                            )
                        }
                        IconButton(onClick = { onDeleteOfflineRegion(region.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, "Удалить", tint = palette.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // 3. Marker, Speedometer & Drag Mode
        if (matches(SettingsSection.MARKER_DASH)) {
            SettingsAccordionCard(
                icon = Icons.Rounded.Speed,
                title = "Указатель, приборка и драг",
                subtitle = "${activeMarker.label} · ${activeDash.label} · до ${profile.dashMaxSpeedKmh.toInt()} км/ч",
                expanded = isOpen(SettingsSection.MARKER_DASH),
                hasNew = hasNewInMarker,
                onToggle = { toggle(SettingsSection.MARKER_DASH) }
            ) {
                Text("УКАЗАТЕЛЬ ПОЗИЦИИ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiderMarkerStyle.entries.forEach { st ->
                        val selected = st == activeMarker
                        OledActionButton(
                            text = st.label,
                            containerColor = if (selected) palette.accent else palette.surfaceElevated,
                            contentColor = if (selected) palette.onAccent else palette.textPrimary,
                            borderColor = if (selected) palette.accent else palette.border,
                            onClick = { onSelectRiderMarkerStyle(st) },
                            modifier = Modifier.weight(1f),
                            minHeight = 38.dp
                        )
                    }
                }
                OledActionButton(
                    text = if (profile.customMarkerPath.isNotBlank()) "Заменить своё фото" else "Загрузить свою картинку",
                    icon = Icons.Rounded.Image,
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.accent,
                    borderColor = palette.accent.copy(alpha = 0.5f),
                    onClick = onPickCustomMarkerImage,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 38.dp
                )
                ToggleRow("Эффекты скорости, фары и стоп-сигнала", profile.enableMotionEffects, onToggleMotionEffects)
                ToggleRow("Пульсация (мигание) указателя", profile.riderMarkerPulse, onToggleRiderMarkerPulse)

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Text("СТИЛЬ СПИДОМЕТРА", style = VoltTypography.labelMicro, color = palette.textSecondary)
                DashStyle.entries.chunked(2).forEach { rowStyles ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowStyles.forEach { st ->
                            val selected = st == activeDash
                            OledActionButton(
                                text = st.label,
                                containerColor = if (selected) palette.accent else palette.surfaceElevated,
                                contentColor = if (selected) palette.onAccent else palette.textPrimary,
                                borderColor = if (selected) palette.accent else palette.border,
                                onClick = { onSelectDashStyle(st) },
                                modifier = Modifier.weight(1f),
                                minHeight = 38.dp
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Макс. шкала спидометра:", style = VoltMaterialTypography.bodyMedium, color = palette.textPrimary)
                    TnumText("${profile.dashMaxSpeedKmh.toInt()} км/ч", VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                }
                Slider(
                    value = profile.dashMaxSpeedKmh.coerceIn(25f, 120f),
                    onValueChange = { onSetDashMaxSpeedKmh((it / 5f).toInt() * 5f) },
                    valueRange = 25f..120f,
                    steps = 18,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Сигнал превышения скорости:", style = VoltMaterialTypography.bodyMedium, color = palette.textPrimary)
                    TnumText(
                        if (profile.speedWarningKmh <= 0f) "Выкл" else "${profile.speedWarningKmh.toInt()} км/ч",
                        VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                        color = if (profile.speedWarningKmh > 0f) palette.danger else palette.textSecondary
                    )
                }
                Slider(
                    value = profile.speedWarningKmh.coerceIn(0f, 100f),
                    onValueChange = { raw ->
                        val stepped = (raw / 5f).toInt() * 5f
                        onSetSpeedWarningKmh(if (stepped < 15f) 0f else stepped)
                    },
                    valueRange = 0f..100f,
                    steps = 19,
                    colors = SliderDefaults.colors(thumbColor = palette.danger, activeTrackColor = palette.danger)
                )

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                SectionLabelWithNew("ДАТЧИКИ (IMU / КРЕН / ПОКРЫТИЕ)", isNew(FeatureBadgeTracker.IMU_MOUNT_MODE) || isNew(FeatureBadgeTracker.SUSPENSION_CALIBRATION))
                Text(
                    text = "В режиме «В кармане» тряска и удары определяются по 3D-вектору гравитации, а крен и боковые G считаются по траектории GPS.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isPocket = profile.phoneMountMode != "mount"
                    OledActionButton(
                        text = "В кармане",
                        containerColor = if (isPocket) palette.accent else palette.surfaceElevated,
                        contentColor = if (isPocket) palette.onAccent else palette.textPrimary,
                        borderColor = if (isPocket) palette.accent else palette.border,
                        onClick = {
                            onMarkFeatureSeen(FeatureBadgeTracker.IMU_MOUNT_MODE)
                            onSetPhoneMountMode("pocket")
                        },
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                    OledActionButton(
                        text = "На руле",
                        containerColor = if (!isPocket) palette.accent else palette.surfaceElevated,
                        contentColor = if (!isPocket) palette.onAccent else palette.textPrimary,
                        borderColor = if (!isPocket) palette.accent else palette.border,
                        onClick = {
                            onMarkFeatureSeen(FeatureBadgeTracker.IMU_MOUNT_MODE)
                            onSetPhoneMountMode("mount")
                        },
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                }
                if (profile.phoneMountMode == "mount") {
                    OledActionButton(
                        text = "Калибровать 0° на руле",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.55f),
                        onClick = {
                            onMarkFeatureSeen(FeatureBadgeTracker.IMU_MOUNT_MODE)
                            onCalibratePhoneMount()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 38.dp
                    )
                }
                Text(
                    text = if (profile.roughnessCalibrated) {
                        String.format(Locale.US, "Подвеска откалибрована: %.2fx", profile.roughnessCalibrationScale)
                    } else {
                        "Подвеска: стандарт (1.00x). Для точной оценки откройте любую поездку → «Калибровать подвеску»."
                    },
                    style = VoltTypography.labelMicro,
                    color = if (profile.roughnessCalibrated) palette.accent else palette.textSecondary
                )
                if (profile.roughnessCalibrated) {
                    OledActionButton(
                        text = "Сбросить калибровку подвески (1.0x)",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textSecondary,
                        borderColor = palette.border,
                        onClick = onResetSuspensionCalibration,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 36.dp
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                SectionLabelWithNew("ОБНАРУЖЕНИЕ АВАРИЙ И ПАДЕНИЙ", isNew(FeatureBadgeTracker.CRASH_DETECTION))
                Text(
                    text = "Многоступенчатая проверка: удар + резкая остановка или завал самоката (игнорирует кочки и хлопки в кармане).",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                ToggleRow(
                    title = "Автоопределение аварий",
                    checked = profile.crashDetectionEnabled,
                    onCheckedChange = onToggleCrashDetection
                )
                if (profile.crashDetectionEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("low" to "Низкая", "medium" to "Средняя", "high" to "Высокая").forEach { (id, label) ->
                            val active = profile.crashDetectionSensitivity == id
                            OledActionButton(
                                text = label,
                                containerColor = if (active) palette.accent else palette.surfaceElevated,
                                contentColor = if (active) palette.onAccent else palette.textPrimary,
                                borderColor = if (active) palette.accent else palette.border,
                                onClick = { onSetCrashDetectionSensitivity(id) },
                                modifier = Modifier.weight(1f),
                                minHeight = 34.dp
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                OledActionButton(
                    text = "Открыть Драг-замер (0–30 / 0–60)",
                    icon = Icons.Rounded.Timer,
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.accent,
                    borderColor = palette.accent.copy(alpha = 0.55f),
                    onClick = onOpenDragMode,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 40.dp
                )
            }
        }

        // 4. Weather, Music & Privacy Zones
        if (matches(SettingsSection.WEATHER_MUSIC)) {
            SettingsAccordionCard(
                icon = Icons.Rounded.Thermostat,
                title = "Погода, музыка и приватность",
                subtitle = "${if (profile.yandexWeatherApiKey.isNotBlank()) "Яндекс + Open-Meteo" else "Open-Meteo"} · зон: ${privacyZones.size}",
                expanded = isOpen(SettingsSection.WEATHER_MUSIC),
                hasNew = hasNewInWeather,
                onToggle = { toggle(SettingsSection.WEATHER_MUSIC) }
            ) {
                Text("ИСТОЧНИК ПОГОДЫ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Text(
                    text = "По умолчанию Open-Meteo (снежный покров + ECMWF). С ключом Яндекс Погоды подключается Meteum.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                OutlinedTextField(
                    value = yandexWeatherKeyStr,
                    onValueChange = { yandexWeatherKeyStr = it },
                    label = { Text("Яндекс Погода API Key (опц.)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accent, unfocusedBorderColor = palette.border),
                    modifier = Modifier.fillMaxWidth()
                )
                OledActionButton(
                    text = "Сохранить ключ погоды",
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = {
                        onSaveYandexWeatherApiKey(yandexWeatherKeyStr.trim())
                        onShowMessage(if (yandexWeatherKeyStr.isBlank()) "Источник: Open-Meteo" else "Ключ Яндекс Погоды сохранён")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 38.dp
                )

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Text("МУЗЫКА И САУНДТРЕК", style = VoltTypography.labelMicro, color = palette.textSecondary)
                PermRow("Доступ к локальному плееру", hasMusicListenerAccess)
                if (!hasMusicListenerAccess) {
                    OledActionButton(
                        text = "Выдать доступ к плееру",
                        icon = Icons.Rounded.MusicNote,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 38.dp
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Не записывать скипы быстрее:", style = VoltMaterialTypography.bodyMedium)
                    TnumText("${profile.minTrackListenSec} сек", VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                }
                Slider(
                    value = profile.minTrackListenSec.toFloat(),
                    onValueChange = { onSetMinTrackListenSec(it.toInt()) },
                    valueRange = 5f..30f,
                    steps = 24,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                )

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                SectionLabelWithNew("ПРИВАТНЫЕ ЗОНЫ (ЗОНА ДОМА)", isNew(FeatureBadgeTracker.PRIVACY_MAP_HIDE))
                Text(
                    text = "Скрывает реальный адрес старта/финиша при экспорте GPX/GeoJSON и на PNG-карточках (локально трек сохраняется полностью). Включите переключатель ниже, чтобы скрывать концы и на карте.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                ToggleRow(
                    title = "Скрывать концы трека и на карте",
                    checked = profile.hidePrivacyZonesOnMap,
                    onCheckedChange = onToggleHidePrivacyZonesOnMap
                )
                OledActionButton(
                    text = "Выбрать зону на карте",
                    icon = Icons.Rounded.AddLocationAlt,
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.accent,
                    borderColor = palette.accent.copy(alpha = 0.5f),
                    onClick = onOpenPrivacyZonePicker,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 40.dp
                )
                privacyZones.forEach { zone ->
                    val trimLabel = buildString {
                        if (zone.trimStart && zone.trimEnd) append("старт + финиш")
                        else if (zone.trimStart) append("только старт")
                        else if (zone.trimEnd) append("только финиш")
                        else append("выключена")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.background, RoundedCornerShape(10.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(zone.name, style = VoltMaterialTypography.titleMedium, color = palette.textPrimary)
                            TnumText("${zone.radiusMeters.toInt()} м · $trimLabel", VoltTypography.labelMicro, color = palette.textSecondary)
                        }
                        IconButton(onClick = { onEditPrivacyZone(zone) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Edit, "Изменить", tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                        Switch(
                            checked = zone.enabled,
                            onCheckedChange = { onTogglePrivacyZone(zone) },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent)
                        )
                        IconButton(onClick = { onDeletePrivacyZone(zone) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, "Удалить", tint = palette.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                SectionLabelWithNew("ТОЧКИ ЗАМОРОЗКИ GPS (ЛИФТ / МОСТ / ТОННЕЛЬ)", isNew(FeatureBadgeTracker.FREEZE_ZONES))
                Text(
                    text = "Внутри зоны трек и дистанция встают на мягкую паузу (20–150 м), чтобы подъём в лифте не ломал маршрут.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                OledActionButton(
                    text = "Добавить точку заморозки",
                    icon = Icons.Rounded.AcUnit,
                    containerColor = palette.surfaceElevated,
                    contentColor = Color(0xFF38BDF8),
                    borderColor = Color(0xFF38BDF8).copy(alpha = 0.55f),
                    onClick = {
                        onMarkFeatureSeen(FeatureBadgeTracker.FREEZE_ZONES)
                        onOpenFreezeZonePicker()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 40.dp
                )
                freezeZones.forEach { fz ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.background, RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fz.name, style = VoltMaterialTypography.titleMedium, color = palette.textPrimary)
                            TnumText("${fz.radiusMeters.toInt()} м · заморозка GPS", VoltTypography.labelMicro, color = Color(0xFF38BDF8))
                        }
                        IconButton(onClick = { onEditFreezeZone(fz) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Edit, "Изменить", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        }
                        Switch(
                            checked = fz.enabled,
                            onCheckedChange = { onToggleFreezeZone(fz) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF06131C), checkedTrackColor = Color(0xFF38BDF8))
                        )
                        IconButton(onClick = { onDeleteFreezeZone(fz) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, "Удалить", tint = palette.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // 5. Battery, Odometer & Permissions
        if (matches(SettingsSection.BATTERY_PERMS)) {
            val allPermsOk = hasFine && hasBg && hasNotif && ignoringBattery
            SettingsAccordionCard(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Батарея, одометр и права",
                subtitle = "${profile.seriesCells}S · ${profile.capacityWh.toInt()} Вт·ч · ${if (allPermsOk) "права ОК" else "нужны права"}",
                expanded = isOpen(SettingsSection.BATTERY_PERMS),
                hasNew = hasNewInBattery,
                onToggle = { toggle(SettingsSection.BATTERY_PERMS) }
            ) {
                SectionLabelWithNew("ОДОМЕТР САМОКАТА (ОБЩИЙ ПРОБЕГ)", isNew(FeatureBadgeTracker.ODOMETER_SYNC))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CompactField("Сейчас на экране, км", currentOdoStr, { currentOdoStr = it }, Modifier.weight(1f))
                    OledActionButton(
                        text = "Задать",
                        onClick = {
                            val target = currentOdoStr.replace(',', '.').toDoubleOrNull()
                            if (target != null && target >= 0.0) {
                                onSetCurrentTotalOdometerKm(target)
                            } else {
                                onShowMessage("Введите корректное число км")
                            }
                        },
                        minHeight = 48.dp
                    )
                }
                Text(
                    text = String.format(Locale.US, "Итого сейчас: %.1f км (базовый пробег: %.1f км)", totalOdometerKm, profile.initialOdometerKm),
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactField("S (банки)", seriesStr, { seriesStr = it }, Modifier.weight(1f))
                    CompactField("Полный V", fullVStr, { fullVStr = it }, Modifier.weight(1f))
                    CompactField("Отсечка V", cutoffVStr, { cutoffVStr = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactField("Емкость Вт·ч", capWhStr, { capWhStr = it }, Modifier.weight(1f))
                    CompactField("Нач. пробег км", initOdoStr, { initOdoStr = it }, Modifier.weight(1f))
                }
                OledActionButton(
                    text = "Сохранить профиль",
                    onClick = {
                        onSaveBatteryProfile(
                            seriesStr.toIntOrNull() ?: profile.seriesCells,
                            fullVStr.replace(',', '.').toDoubleOrNull() ?: profile.fullVoltage,
                            cutoffVStr.replace(',', '.').toDoubleOrNull() ?: profile.cutoffVoltage,
                            capWhStr.replace(',', '.').toDoubleOrNull() ?: profile.capacityWh,
                            initOdoStr.replace(',', '.').toDoubleOrNull() ?: profile.initialOdometerKm
                        )
                        onShowMessage("Профиль самоката сохранён")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 40.dp
                )
                ToggleRow("Автопауза на светофорах (2 мин)", profile.autoPauseEnabled, onToggleAutoPause)

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                PermRow("Геолокация (Точная)", hasFine)
                PermRow("Геолокация (Всегда в фоне)", hasBg)
                PermRow("Физическая активность (стабильный GPS)", hasActivity)
                PermRow("Уведомления шторки", hasNotif)
                PermRow("Bluetooth (Mi Band / HR)", hasBt)
                PermRow("Без ограничений батареи", ignoringBattery)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasFine || !hasBg || !hasNotif || !hasActivity) {
                        OledActionButton(
                            text = "Выдать права",
                            onClick = onRequestPermissions,
                            modifier = Modifier.weight(1f),
                            minHeight = 38.dp
                        )
                    }
                    if (!ignoringBattery) {
                        OledActionButton(
                            text = "Батарея",
                            icon = Icons.Rounded.BatteryAlert,
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.warning,
                            borderColor = palette.warning.copy(alpha = 0.5f),
                            onClick = {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f),
                            minHeight = 38.dp
                        )
                    }
                }
            }
        }

        // 6. GitHub Updates & Telegram @gnomecore Feedback
        if (matches(SettingsSection.UPDATES_FEEDBACK)) {
            val updSub = availableUpdate?.let { "Доступна ${it.tagName}" } ?: "Flowride v${BuildConfig.VERSION_NAME} · @gnomecore"
            SettingsAccordionCard(
                icon = Icons.Rounded.SystemUpdate,
                title = "Обновления и обратная связь",
                subtitle = updSub,
                expanded = isOpen(SettingsSection.UPDATES_FEEDBACK),
                onToggle = { toggle(SettingsSection.UPDATES_FEEDBACK) }
            ) {
                Text("ОБНОВЛЕНИЯ С GITHUB", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Text(
                    text = "Текущая версия: Flowride v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textPrimary
                )
                ToggleRow("Проверять обновления раз в день", autoUpdateEnabled, onToggleAutoUpdate)
                if (updateDownloadProgress != null) {
                    TnumText(
                        text = "Скачивание обновления: $updateDownloadProgress%",
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                        color = palette.accent
                    )
                    LinearProgressIndicator(
                        progress = { updateDownloadProgress / 100f },
                        color = palette.accent,
                        trackColor = palette.background,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                updateStatusText?.let { msg ->
                    Text(msg, style = VoltTypography.labelMicro, color = if (availableUpdate != null) palette.accent else palette.textSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledActionButton(
                        text = if (isCheckingUpdate) "Проверка…" else "Проверить сейчас",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = onCheckUpdatesNow,
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                    if (availableUpdate != null && updateDownloadProgress == null) {
                        OledActionButton(
                            text = "Обновить ${availableUpdate.tagName}",
                            onClick = onDownloadAndInstallUpdate,
                            modifier = Modifier.weight(1f),
                            minHeight = 38.dp
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Text("ОБРАТНАЯ СВЯЗЬ (TELEGRAM)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Баг", "Идея", "Вопрос").forEach { kind ->
                        val active = feedbackKind == kind
                        OledActionButton(
                            text = kind,
                            containerColor = if (active) palette.accent else palette.surfaceElevated,
                            contentColor = if (active) palette.onAccent else palette.textPrimary,
                            borderColor = if (active) palette.accent else palette.border,
                            onClick = { feedbackKind = kind },
                            modifier = Modifier.weight(1f),
                            minHeight = 34.dp
                        )
                    }
                }
                OutlinedTextField(
                    value = feedbackText,
                    onValueChange = { feedbackText = it },
                    label = { Text("Коротко опишите $feedbackKind (необязательно)") },
                    minLines = 2,
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accent, unfocusedBorderColor = palette.border),
                    modifier = Modifier.fillMaxWidth()
                )
                OledActionButton(
                    text = "Написать в Telegram (@gnomecore)",
                    icon = Icons.AutoMirrored.Rounded.Send,
                    onClick = {
                        val trimmed = feedbackText.trim()
                        val msg = if (trimmed.isNotEmpty()) {
                            "[Flowride v${BuildConfig.VERSION_NAME} · $feedbackKind]\n$trimmed"
                        } else ""
                        if (msg.isNotEmpty()) {
                            clipboard.setText(AnnotatedString(msg))
                        }
                        val url = if (msg.isNotEmpty()) {
                            "https://t.me/gnomecore?text=${URLEncoder.encode(msg, "UTF-8")}"
                        } else {
                            "https://t.me/gnomecore"
                        }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            if (msg.isNotEmpty()) {
                                onShowMessage("Текст также скопирован в буфер обмена")
                            }
                        }.onFailure {
                            onShowMessage("Не удалось открыть Telegram — @gnomecore")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 40.dp
                )
            }
        }

        // 7. Advanced (GPX, Backup, Webhook, Debug, Buried Mi Band)
        if (matches(SettingsSection.ADVANCED)) {
            SettingsAccordionCard(
                icon = Icons.Rounded.Tune,
                title = "Дополнительно",
                subtitle = "GPX, бэкап, Webhook, Debug, Mi Band",
                expanded = isOpen(SettingsSection.ADVANCED),
                onToggle = { toggle(SettingsSection.ADVANCED) }
            ) {
                Text("МАРШРУТ GPX И РЕЗЕРВНОЕ КОПИРОВАНИЕ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledActionButton(
                        text = if (gpxGuideName.isNullOrBlank()) "Загрузить GPX" else "Заменить GPX",
                        icon = Icons.Rounded.Route,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = onImportGpxGuide,
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                    if (!gpxGuideName.isNullOrBlank()) {
                        OledActionButton(
                            text = "Сброс GPX",
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textSecondary,
                            borderColor = palette.border,
                            onClick = onClearGpxGuide,
                            minHeight = 38.dp
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OledActionButton(
                        text = "Экспорт бэкапа",
                        icon = Icons.Rounded.FileUpload,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = onExportBackup,
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                    OledActionButton(
                        text = "Импорт бэкапа",
                        icon = Icons.Rounded.FileDownload,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = onImportBackup,
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Text("WEBHOOK И TASKER / NFC", style = VoltTypography.labelMicro, color = palette.textSecondary)
                OutlinedTextField(
                    value = webhookUrlStr,
                    onValueChange = { webhookUrlStr = it },
                    label = { Text("Webhook URL (POST JSON)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accent, unfocusedBorderColor = palette.border),
                    modifier = Modifier.fillMaxWidth()
                )
                ToggleRow("Отправлять только по Wi-Fi", profile.webhookWifiOnly) { wifiOnly ->
                    onSaveWebhook(webhookUrlStr, wifiOnly)
                }
                OledActionButton(
                    text = "Сохранить Webhook",
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = {
                        onSaveWebhook(webhookUrlStr.trim(), profile.webhookWifiOnly)
                        onShowMessage("Webhook сохранён")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 38.dp
                )
                listOf(
                    RideControlReceiver.ACTION_START_RIDE,
                    RideControlReceiver.ACTION_STOP_RIDE,
                    RideControlReceiver.ACTION_TOGGLE_RIDE
                ).forEach { actionStr ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.background, RoundedCornerShape(8.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(actionStr.removePrefix("xyz.x91m0n.volttrack."), style = VoltTypography.compactMetric, color = palette.textPrimary)
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(actionStr))
                                onShowMessage("Скопирован: $actionStr")
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, "Копировать", tint = palette.accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Text("РЕЖИМ РАЗРАБОТЧИКА (DEBUG)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                ToggleRow("Debug Mode (тестовые заезды и фильтры)", profile.debugModeEnabled, onToggleDebugMode)
                if (profile.debugModeEnabled || isMockRideRunning) {
                    OledActionButton(
                        text = if (isMockRideRunning) "Остановить тест-заезд" else "Запустить тест-заезд",
                        icon = Icons.Rounded.PlayCircleOutline,
                        containerColor = if (isMockRideRunning) palette.danger else palette.surfaceElevated,
                        contentColor = if (isMockRideRunning) Color.White else palette.textPrimary,
                        borderColor = if (isMockRideRunning) palette.danger else palette.border,
                        onClick = onToggleMockRide,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 38.dp
                    )
                }

                // Buried, collapsed-by-default Wearables / Mi Band / BLE HR accordion
                HorizontalDivider(thickness = 1.dp, color = palette.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { watchSectionExpanded = !watchSectionExpanded }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Watch, null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                        Text(
                            "Часы и пульсометр (Mi Band / BLE)",
                            style = VoltMaterialTypography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        heartRateState.currentBpm?.let { bpm ->
                            Icon(Icons.Rounded.Favorite, null, tint = palette.heartRate, modifier = Modifier.size(14.dp))
                            TnumText("$bpm", VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold), color = palette.heartRate)
                        }
                        Icon(
                            imageVector = if (watchSectionExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (watchSectionExpanded) "Свернуть" else "Развернуть",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (watchSectionExpanded || (q.isNotEmpty() && (q.contains("mi") || q.contains("band") || q.contains("пульс") || q.contains("час") || q.contains("ble")))) {
                    PermRow("Mi Fitness установлен", isMiFitnessInstalled)
                    OledActionButton(
                        text = "Открыть тренировку в Mi Fitness",
                        icon = Icons.AutoMirrored.Rounded.DirectionsBike,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = onLaunchMiFitnessWorkout,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 38.dp
                    )
                    ToggleRow("Открывать Mi Fitness при старте поездки", profile.autoLaunchMiFitness, onToggleAutoLaunchMiFitness)
                    PermRow("Пульс из Health Connect", hasHealthConnectHrPermission)
                    if (isHealthConnectAvailable && !hasHealthConnectHrPermission) {
                        OledActionButton(
                            text = "Подключить Health Connect",
                            icon = Icons.Rounded.Sync,
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.accent,
                            borderColor = palette.accent.copy(alpha = 0.5f),
                            onClick = onRequestHealthConnectPermission,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 38.dp
                        )
                    }
                    heartRateState.statusMessage?.let { Text(it, style = VoltTypography.labelMicro, color = palette.accent) }
                    if (profile.hrSensorAddress.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.background, RoundedCornerShape(10.dp))
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.hrSensorName.ifBlank { "Сохранённый браслет" }, style = VoltMaterialTypography.bodyLarge, color = palette.textPrimary)
                                Text(
                                    text = when (heartRateState.connectionState) {
                                        HrConnectionState.CONNECTED -> "Подключено"
                                        HrConnectionState.CONNECTING -> "Подключение…"
                                        HrConnectionState.SCANNING -> "Поиск…"
                                        HrConnectionState.DISCONNECTED -> profile.hrSensorAddress
                                    },
                                    style = VoltTypography.labelMicro,
                                    color = if (heartRateState.connectionState == HrConnectionState.CONNECTED) palette.success else palette.textSecondary
                                )
                            }
                            if (heartRateState.connectionState == HrConnectionState.CONNECTED) {
                                OledActionButton(
                                    text = "Откл.",
                                    containerColor = palette.surfaceElevated,
                                    contentColor = palette.textPrimary,
                                    borderColor = palette.border,
                                    onClick = onDisconnectHrSensor,
                                    minHeight = 34.dp
                                )
                            } else {
                                OledActionButton(
                                    text = "Подкл.",
                                    onClick = {
                                        if (!hasBt) onRequestBluetoothPermissions()
                                        else onConnectHrSensor(profile.hrSensorAddress, profile.hrSensorName)
                                    },
                                    minHeight = 34.dp
                                )
                            }
                        }
                    }
                    OledActionButton(
                        text = if (heartRateState.connectionState == HrConnectionState.SCANNING) "Сканирование…" else "Найти браслет (BLE)",
                        icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = { if (!hasBt) onRequestBluetoothPermissions() else onScanHrSensors() },
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 38.dp
                    )
                    heartRateState.scannedDevices.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.background)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                .clickable { onConnectHrSensor(dev.address, dev.name) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, style = VoltMaterialTypography.bodyLarge, color = palette.textPrimary)
                                Text(dev.address, style = VoltTypography.labelMicro, color = palette.textSecondary)
                            }
                            Text("Выбрать", style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                        }
                    }
                }
            }
        }

        if (q.isNotEmpty() && SettingsSection.entries.none { matches(it) }) {
            Text(
                text = "Ничего не найдено по запросу «$searchQuery»",
                style = VoltMaterialTypography.bodyMedium,
                color = palette.textSecondary,
                modifier = Modifier.padding(vertical = 20.dp, horizontal = 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun NewBadge() {
    val palette = LocalVoltPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.accent)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = "NEW",
            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.ExtraBold),
            color = palette.onAccent
        )
    }
}

@Composable
private fun SectionLabelWithNew(text: String, showNew: Boolean) {
    val palette = LocalVoltPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text, style = VoltTypography.labelMicro, color = palette.textSecondary)
        if (showNew) NewBadge()
    }
}

@Composable
private fun SettingsAccordionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    hasNew: Boolean = false,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalVoltPalette.current
    OledCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (expanded) palette.accent.copy(alpha = 0.55f) else palette.border
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (expanded) palette.accent.copy(alpha = 0.16f) else palette.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = if (expanded) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = title,
                                style = VoltMaterialTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary
                            )
                            if (hasNew && !expanded) NewBadge()
                        }
                        Text(
                            text = subtitle,
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun CompactField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        textStyle = VoltTypography.compactMetric.copy(color = palette.textPrimary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border
        ),
        modifier = modifier
    )
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalVoltPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = VoltMaterialTypography.bodyLarge,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent
            )
        )
    }
}

@Composable
private fun PermRow(label: String, granted: Boolean) {
    val palette = LocalVoltPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = VoltMaterialTypography.bodyMedium, color = palette.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (granted) palette.success else palette.warning,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (granted) "ОК" else "Нет",
                style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                color = if (granted) palette.success else palette.warning
            )
        }
    }
}
