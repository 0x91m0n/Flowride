package xyz.x91m0n.volttrack.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import xyz.x91m0n.volttrack.ble.HeartRateBleState
import xyz.x91m0n.volttrack.ble.HrConnectionState
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.map.MapStyleOption
import xyz.x91m0n.volttrack.map.OfflineMapUiState
import xyz.x91m0n.volttrack.map.RiderMarkerStyle
import xyz.x91m0n.volttrack.tracking.RideControlReceiver
import xyz.x91m0n.volttrack.ui.components.DashStyle
import xyz.x91m0n.volttrack.ui.theme.AppThemePreset
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@Composable
fun SettingsTabContent(
    profile: ScooterProfileEntity,
    privacyZones: List<PrivacyZoneEntity>,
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
    onSelectMapStyle: (MapStyleOption) -> Unit,
    onSelectTheme: (AppThemePreset) -> Unit,
    onSelectDashStyle: (DashStyle) -> Unit,
    onSetDashMaxSpeedKmh: (Float) -> Unit,
    onSetSpeedWarningKmh: (Float) -> Unit,
    onImportGpxGuide: () -> Unit,
    onClearGpxGuide: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onToggle3dBuildings: (Boolean) -> Unit,
    onToggleTrafficLayer: (Boolean) -> Unit,
    onSaveTomTomApiKey: (String) -> Unit,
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
    onTogglePrivacyZone: (PrivacyZoneEntity) -> Unit,
    onDeletePrivacyZone: (PrivacyZoneEntity) -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestBluetoothPermissions: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val palette = LocalVoltPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current

    var seriesStr by remember(profile.seriesCells) { mutableStateOf(profile.seriesCells.toString()) }
    var fullVStr by remember(profile.fullVoltage) { mutableStateOf(String.format(Locale.US, "%.1f", profile.fullVoltage)) }
    var cutoffVStr by remember(profile.cutoffVoltage) { mutableStateOf(String.format(Locale.US, "%.1f", profile.cutoffVoltage)) }
    var capWhStr by remember(profile.capacityWh) { mutableStateOf(profile.capacityWh.toInt().toString()) }
    var initOdoStr by remember(profile.initialOdometerKm) { mutableStateOf(String.format(Locale.US, "%.1f", profile.initialOdometerKm)) }
    var webhookUrlStr by remember(profile.webhookUrl) { mutableStateOf(profile.webhookUrl) }
    var tomtomKeyStr by remember(profile.tomtomApiKey) { mutableStateOf(profile.tomtomApiKey) }

    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasBg = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasNotif = if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
    val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else true
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val ignoringBattery = pm.isIgnoringBatteryOptimizations(context.packageName)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Themes (curated palettes — no forced neon lime!)
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ТЕМА ОФОРМЛЕНИЯ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                val activeTheme = AppThemePreset.fromId(profile.themeId)
                AppThemePreset.entries.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                        if (rowPresets.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 2. Map style & display toggles (including hide battery!)
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("КАРТА И ОТОБРАЖЕНИЕ", style = VoltTypography.labelMicro, color = palette.textSecondary)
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
                                minHeight = 40.dp
                            )
                        }
                    }
                }
                ToggleRow("3D-здания на карте", profile.enable3dBuildings, onToggle3dBuildings)
                ToggleRow("Слой пробок (при наличии сети)", profile.showTrafficLayer, onToggleTrafficLayer)
                OutlinedTextField(
                    value = tomtomKeyStr,
                    onValueChange = { tomtomKeyStr = it },
                    label = { Text("TomTom API Key (живые пробки, опц.)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accent, unfocusedBorderColor = palette.border),
                    modifier = Modifier.fillMaxWidth()
                )
                OledActionButton(
                    text = "Сохранить ключ пробок",
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = {
                        onSaveTomTomApiKey(tomtomKeyStr.trim())
                        onShowMessage(
                            if (tomtomKeyStr.isBlank()) "Ключ очищен (показываются магистрали OSM)"
                            else "Ключ TomTom сохранён"
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 38.dp
                )
                Text(
                    text = "Без ключа подсвечиваются главные магистрали OSM; для живых пробок вставьте бесплатный ключ developer.tomtom.com.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                ToggleRow("Новогодний снег на фоне (зимой / с темой)", profile.enableFestiveSnow, onToggleFestiveSnow)
                ToggleRow("Показывать заряд и вольтаж батареи", profile.showBatteryMetrics, onToggleShowBattery)
                ToggleRow("Автопауза на светофорах (2 мин)", profile.autoPauseEnabled, onToggleAutoPause)
                ToggleRow("Не гасить экран во время поездки", profile.keepScreenOn, onToggleKeepScreenOn)
            }
        }

        // 2a. Custom rider marker (Scooter / Bike / Arrow / Dot / Custom Photo)
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("УКАЗАТЕЛЬ ПОЗИЦИИ НА КАРТЕ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                val activeMarker = RiderMarkerStyle.fromId(profile.riderMarkerStyleId)
                RiderMarkerStyle.entries.chunked(3).forEach { rowStyles ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowStyles.forEach { st ->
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
                        if (rowStyles.size < 3) {
                            repeat(3 - rowStyles.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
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
                    minHeight = 40.dp
                )
                ToggleRow("Эффекты скорости, фары и стоп-сигнала", profile.enableMotionEffects, onToggleMotionEffects)
                ToggleRow("Пульсация (мигание) указателя", profile.riderMarkerPulse, onToggleRiderMarkerPulse)
                Text(
                    text = "Нужные кнопки карты можно закрепить на главном экране через выпадающее меню (иконка под шестерёнкой → 📌).",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
            }
        }

        // 2b. Dashboard speedometer style, scale (65+ km/h) & speed limiter warning
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Speed, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Text("ПРИБОРКА И СПИДОМЕТР", style = VoltTypography.labelMicro, color = palette.textSecondary)
                }
                val activeDash = DashStyle.fromId(profile.dashStyleId)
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
                                minHeight = 40.dp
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
            }
        }

        // 3. Mi Smart Band 9 / Mi Fitness / Health Connect / BLE Heart Rate
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("MI SMART BAND 9 / MI FITNESS", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    heartRateState.currentBpm?.let { bpm ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Favorite, null, tint = palette.heartRate, modifier = Modifier.size(14.dp))
                            TnumText("$bpm bpm", VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = palette.heartRate)
                        }
                    }
                }
                PermRow("Mi Fitness установлен", isMiFitnessInstalled)
                OledActionButton(
                    text = "Открыть тренировку в Mi Fitness",
                    icon = Icons.AutoMirrored.Rounded.DirectionsBike,
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.accent,
                    borderColor = palette.accent.copy(alpha = 0.5f),
                    onClick = onLaunchMiFitnessWorkout,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 40.dp
                )
                ToggleRow(
                    "Открывать Mi Fitness при старте поездки",
                    profile.autoLaunchMiFitness,
                    onToggleAutoLaunchMiFitness
                )

                Spacer(modifier = Modifier.height(2.dp))
                PermRow("Пульс из Health Connect", hasHealthConnectHrPermission)
                Text(
                    text = "В Mi Fitness: Профиль → Сторонние данные → Health Connect. После поездки пульс подтянется в детали маршрута.",
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textSecondary
                )
                if (isHealthConnectAvailable && !hasHealthConnectHrPermission) {
                    OledActionButton(
                        text = "Подключить Health Connect",
                        icon = Icons.Rounded.Sync,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = onRequestHealthConnectPermission,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 40.dp
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "BLE-пульсометр (опционально): на браслете включите «Трансляция пульса» (HR Broadcast).",
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textSecondary
                )
                heartRateState.statusMessage?.let { msg ->
                    Text(msg, style = VoltTypography.labelMicro, color = palette.accent)
                }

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
                                minHeight = 36.dp
                            )
                        } else {
                            OledActionButton(
                                text = "Подкл.",
                                onClick = {
                                    if (!hasBt) onRequestBluetoothPermissions()
                                    else onConnectHrSensor(profile.hrSensorAddress, profile.hrSensorName)
                                },
                                minHeight = 36.dp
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
                    onClick = {
                        if (!hasBt) onRequestBluetoothPermissions() else onScanHrSensors()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 40.dp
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
                            val subtitle = buildString {
                                append(dev.address)
                                if (dev.isBonded) append(" · Сопряжено")
                                else if (dev.rssi != 0) append(" · ${dev.rssi} dBm")
                                if (dev.advertisesHeartRate) append(" · HR")
                            }
                            Text(
                                subtitle,
                                style = VoltTypography.labelMicro,
                                color = palette.textSecondary
                            )
                        }
                        Text("Выбрать", style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                    }
                }
            }
        }

        // 4. Local Music Player skip filter
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        minHeight = 40.dp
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
            }
        }

        // 5. Privacy zones with interactive map picker
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ПРИВАТНЫЕ ЗОНЫ (ОБРЕЗКА GPX/GEOJSON)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Text(
                    text = "Настройте радиус и выберите на карте, где скрывать старт и/или финиш поездки при экспорте.",
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textSecondary
                )
                OledActionButton(
                    text = "Выбрать зону на карте",
                    icon = Icons.Rounded.AddLocationAlt,
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.accent,
                    borderColor = palette.accent.copy(alpha = 0.5f),
                    onClick = onOpenPrivacyZonePicker,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 42.dp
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
                            TnumText(
                                text = "${zone.radiusMeters.toInt()} м · $trimLabel",
                                style = VoltTypography.labelMicro,
                                color = palette.textSecondary
                            )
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
            }
        }

        // 6. Offline vector maps
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ОФЛАЙН-КАРТЫ (ВЕКТОР)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Text(
                    text = "Тайлы вокруг (${String.format(Locale.US, "%.3f, %.3f", mapCenterLat, mapCenterLng)}) для работы без интернета.",
                    style = VoltMaterialTypography.bodyMedium,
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
                            minHeight = 40.dp
                        )
                        OledActionButton(
                            text = "Город 15 км",
                            icon = Icons.Rounded.CloudDownload,
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textPrimary,
                            borderColor = palette.border,
                            onClick = { onDownloadOfflineRegion("Город 15 км", 15.0, density.density) },
                            modifier = Modifier.weight(1f),
                            minHeight = 40.dp
                        )
                    }
                }
                offlineMapState.lastError?.let { err ->
                    Text(err, style = VoltTypography.labelMicro, color = palette.danger)
                }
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

        // 7. Battery & odometer profile
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ПАРАМЕТРЫ БАТАРЕИ И ОДОМЕТРА", style = VoltTypography.labelMicro, color = palette.textSecondary)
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
                    minHeight = 42.dp
                )
            }
        }

        // 8. Permissions & Background
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("РАЗРЕШЕНИЯ И ФОН", style = VoltTypography.labelMicro, color = palette.textSecondary)
                PermRow("Геолокация (Точная)", hasFine)
                PermRow("Геолокация (Всегда в фоне)", hasBg)
                PermRow("Уведомления шторки", hasNotif)
                PermRow("Bluetooth (Mi Band / HR)", hasBt)
                PermRow("Без ограничений батареи", ignoringBattery)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasFine || !hasBg || !hasNotif) {
                        OledActionButton(
                            text = "Выдать права",
                            onClick = onRequestPermissions,
                            modifier = Modifier.weight(1f),
                            minHeight = 40.dp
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
                            minHeight = 40.dp
                        )
                    }
                }
            }
        }

        // 9. Webhook & Tasker/NFC Intents
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("WEBHOOK И АВТОМАТИЗАЦИЯ (TASKER / NFC)", style = VoltTypography.labelMicro, color = palette.textSecondary)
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
                    minHeight = 40.dp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text("Intent-триггеры:", style = VoltTypography.labelMicro, color = palette.textSecondary)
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
                        Text(
                            text = actionStr.removePrefix("xyz.x91m0n.volttrack."),
                            style = VoltTypography.compactMetric,
                            color = palette.textPrimary
                        )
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
            }
        }

        // 10. Developer / Debug Mode (hides mock rides and test filters from regular users)
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("РЕЖИМ РАЗРАБОТЧИКА (DEBUG MODE)", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Text(
                    text = "По умолчанию отображаются только реальные поездки. Включите Debug Mode, чтобы видеть фильтры тестовых заездов и запускать симуляцию (Mock Ride).",
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textSecondary
                )
                ToggleRow("Debug Mode (тестовые заезды и фильтры)", profile.debugModeEnabled, onToggleDebugMode)
                if (profile.debugModeEnabled || isMockRideRunning) {
                    OledActionButton(
                        text = if (isMockRideRunning) "Остановить тест-заезд" else "Запустить тест-заезд",
                        icon = Icons.Rounded.PlayCircleOutline,
                        containerColor = if (isMockRideRunning) palette.danger else palette.surfaceElevated,
                        contentColor = if (isMockRideRunning) androidx.compose.ui.graphics.Color.White else palette.textPrimary,
                        borderColor = if (isMockRideRunning) palette.danger else palette.border,
                        onClick = onToggleMockRide,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 40.dp
                    )
                }
            }
        }

        // 11. GPX Route Guide overlay & Full JSON Backup
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        minHeight = 40.dp
                    )
                    if (!gpxGuideName.isNullOrBlank()) {
                        OledActionButton(
                            text = "Сброс GPX",
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textSecondary,
                            borderColor = palette.border,
                            onClick = onClearGpxGuide,
                            minHeight = 40.dp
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
                        minHeight = 40.dp
                    )
                    OledActionButton(
                        text = "Импорт бэкапа",
                        icon = Icons.Rounded.FileDownload,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = onImportBackup,
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp
                    )
                }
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
