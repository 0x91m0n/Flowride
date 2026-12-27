package xyz.x91m0n.volttrack

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.x91m0n.volttrack.ble.HealthConnectHrSync
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.RideMusicStats
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.map.RiderMarkerBitmaps
import xyz.x91m0n.volttrack.map.ScooterMapView
import xyz.x91m0n.volttrack.map.YandexScooterMapView
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.UiCommand
import xyz.x91m0n.volttrack.ui.VoltTrackViewModel
import xyz.x91m0n.volttrack.ui.components.MarkdownReleaseNotes
import xyz.x91m0n.volttrack.ui.components.SnowfallOverlay
import xyz.x91m0n.volttrack.ui.screens.AddIncidentDialog
import xyz.x91m0n.volttrack.ui.screens.CrashAlertDialog
import xyz.x91m0n.volttrack.ui.screens.DashModeScreen
import xyz.x91m0n.volttrack.ui.screens.DragModeScreen
import xyz.x91m0n.volttrack.ui.screens.ExpandedChartsOverlay
import xyz.x91m0n.volttrack.ui.screens.ExpandedMusicPlayerOverlay
import xyz.x91m0n.volttrack.ui.screens.FreezeZonePickerOverlay
import xyz.x91m0n.volttrack.ui.screens.HistoryTabContent
import xyz.x91m0n.volttrack.ui.screens.MaintenanceTabContent
import xyz.x91m0n.volttrack.ui.screens.MapHudOverlay
import xyz.x91m0n.volttrack.ui.screens.NowPlayingBar
import xyz.x91m0n.volttrack.ui.screens.PrivacyZonePickerOverlay
import xyz.x91m0n.volttrack.ui.screens.RideDetailSheet
import xyz.x91m0n.volttrack.ui.screens.RideReplayBar
import xyz.x91m0n.volttrack.ui.screens.SettingsTabContent
import xyz.x91m0n.volttrack.ui.screens.SheetDetent
import xyz.x91m0n.volttrack.ui.screens.SuspensionCalibrationOverlay
import xyz.x91m0n.volttrack.ui.screens.TelemetrySheetContent
import xyz.x91m0n.volttrack.ui.screens.TrackEditorOverlay
import xyz.x91m0n.volttrack.ui.screens.VoltageModal
import xyz.x91m0n.volttrack.ui.screens.WeatherDetailOverlay
import xyz.x91m0n.volttrack.ui.screens.YearWrappedOverlay
import xyz.x91m0n.volttrack.ui.theme.AppThemePreset
import xyz.x91m0n.volttrack.ui.theme.VoltTrackTheme

class MainActivity : ComponentActivity() {
    private val viewModel: VoltTrackViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        viewModel.handleControlAction(intent?.action)

        setContent {
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            var hudMenuExpanded by remember { mutableStateOf(false) }
            var lastBackPressMs by remember { mutableLongStateOf(0L) }

            BackHandler(enabled = true) {
                when {
                    state.activeCrashAlert != null -> viewModel.dismissCrashAlert()
                    state.addIncidentDraft != null -> viewModel.dismissAddIncidentDialog()
                    state.voltageModal != null -> viewModel.dismissVoltageModal()
                    state.isCalibratingSuspension -> viewModel.closeSuspensionCalibration()
                    state.isExpandedChartsOpen -> viewModel.closeExpandedCharts()
                    state.isEditingTrack -> viewModel.cancelTrackEditing()
                    state.isReplayingRide -> viewModel.closeRideReplay()
                    state.isWeatherDetailOpen -> viewModel.setWeatherDetailOpen(false)
                    state.isYearWrappedOpen -> viewModel.setYearWrappedOpen(false)
                    state.isMusicPlayerExpanded -> viewModel.setMusicPlayerExpanded(false)
                    state.isDragModeOpen -> viewModel.setDragModeOpen(false)
                    state.isDashMode -> viewModel.setDashMode(false)
                    state.isPickingPrivacyZone -> viewModel.cancelPrivacyZonePicker()
                    state.isPickingFreezeZone -> viewModel.cancelFreezeZonePicker()
                    state.isRouteSearchOpen -> viewModel.setRouteSearchOpen(false)
                    state.isSelectingNavRoute -> viewModel.clearActiveRoute()
                    state.pendingLongPressTarget != null -> viewModel.dismissLongPressTarget()
                    hudMenuExpanded -> hudMenuExpanded = false
                    state.inspectedRide != null -> viewModel.exitRideInspection()
                    state.sheetDetent != SheetDetent.PEEK -> viewModel.setSheetDetent(SheetDetent.PEEK)
                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMs < 2000L) {
                            if (state.telemetry.status != TrackingStatus.IDLE) {
                                moveTaskToBack(true)
                            } else {
                                finish()
                            }
                        } else {
                            lastBackPressMs = now
                            val msg = if (state.telemetry.status != TrackingStatus.IDLE) {
                                "Поездка пишется — нажмите «Назад» ещё раз для сворачивания"
                            } else {
                                "Нажмите «Назад» ещё раз для выхода"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            val bgPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (!granted) {
                    viewModel.showMessage("Для стабильной записи в фоне разрешите «Всегда» в настройках")
                }
            }

            val fgPermissionsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { grants ->
                val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
                if (fineGranted || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
                    viewModel.onForegroundStarted()
                }
                if (fineGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val hasBg = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_BACKGROUND_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasBg) {
                        bgPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                }
            }

            val btPermissionsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { grants ->
                val scanOk = grants[Manifest.permission.BLUETOOTH_SCAN] == true
                val connOk = grants[Manifest.permission.BLUETOOTH_CONNECT] == true
                if (scanOk && connOk) {
                    viewModel.scanHrSensors()
                } else {
                    viewModel.showMessage("Нужны права Bluetooth для подключения Mi Band")
                }
            }

            val healthConnectLauncher = rememberLauncherForActivityResult(
                PermissionController.createRequestPermissionResultContract()
            ) { granted ->
                viewModel.onHealthConnectPermissionResult(granted)
            }

            val uiScope = rememberCoroutineScope()
            val importGpxLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    uiScope.launch {
                        val content = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            }.getOrNull()
                        }
                        if (content != null) {
                            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "route.gpx"
                            viewModel.importGpxGuideXml(name, content)
                        } else {
                            viewModel.showMessage("Не удалось прочитать GPX файл")
                        }
                    }
                }
            }
            val exportBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    uiScope.launch {
                        val ok = runCatching {
                            val json = viewModel.buildFullBackupJson()
                            withContext(Dispatchers.IO) {
                                context.contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(json.toByteArray(Charsets.UTF_8))
                                }
                            }
                        }.isSuccess
                        viewModel.showMessage(if (ok) "Резервная копия сохранена" else "Ошибка сохранения бэкапа")
                    }
                }
            }
            val importBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    uiScope.launch {
                        val content = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            }.getOrNull()
                        }
                        if (content != null) {
                            viewModel.importFullBackupJson(content)
                        } else {
                            viewModel.showMessage("Не удалось прочитать файл бэкапа")
                        }
                    }
                }
            }
            val customMarkerImageLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri ->
                if (uri != null) {
                    uiScope.launch {
                        val savedPath = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                RiderMarkerBitmaps.saveCustomMarkerFromStream(context, stream)
                            }
                        }
                        if (savedPath != null) {
                            viewModel.setCustomMarkerPath(savedPath)
                            viewModel.showMessage("Указатель обновлён!")
                        } else {
                            viewModel.showMessage("Не удалось загрузить картинку")
                        }
                    }
                }
            }

            fun requestAllTrackingPermissions() {
                val list = buildList {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        add(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                fgPermissionsLauncher.launch(list.toTypedArray())
            }

            fun requestBluetoothPermissions() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    btPermissionsLauncher.launch(
                        arrayOf(
                            Manifest.permission.BLUETOOTH_SCAN,
                            Manifest.permission.BLUETOOTH_CONNECT
                        )
                    )
                } else {
                    viewModel.scanHrSensors()
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> viewModel.onForegroundStarted()
                        Lifecycle.Event.ON_STOP -> viewModel.onForegroundStopped()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    viewModel.onForegroundStarted()
                }
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.commands.collect { cmd ->
                    when (cmd) {
                        UiCommand.RequestPermissions -> requestAllTrackingPermissions()
                        UiCommand.RequestBluetoothPermissions -> requestBluetoothPermissions()
                        UiCommand.RequestHealthConnectPermissions -> {
                            runCatching {
                                healthConnectLauncher.launch(HealthConnectHrSync.READ_HR_PERMISSIONS)
                            }.onFailure {
                                viewModel.showMessage("Не удалось открыть запрос прав Health Connect")
                            }
                        }
                        is UiCommand.ShowMessage -> Toast.makeText(context, cmd.text, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            LaunchedEffect(state.isDashMode, state.isDragModeOpen, state.telemetry.status, state.profile.keepScreenOn) {
                val keepOn = state.isDashMode ||
                    state.isDragModeOpen ||
                    (state.profile.keepScreenOn && state.telemetry.status == TrackingStatus.RECORDING)
                if (keepOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            VoltTrackTheme(themePreset = state.themePreset) {
                val density = LocalDensity.current
                val inspected = state.inspectedRide
                val isMockRunning = state.telemetry.isMockMode && state.telemetry.status != TrackingStatus.IDLE

                Box(modifier = Modifier.fillMaxSize()) {
                    val useYandexEngine = state.profile.mapEngineId == "yandex" && state.profile.yandexMapKitApiKey.isNotBlank()
                    if (useYandexEngine) {
                        YandexScooterMapView(
                            isLightStyle = state.mapStyle.isLight,
                            cameraMode = state.cameraMode,
                            riderPosition = state.telemetry.currentPosition,
                            activeTrackPoints = state.telemetry.trackPoints,
                            inspectedRideId = inspected?.id,
                            inspectedRidePoints = state.inspectedDisplayPoints,
                            privacyZones = state.mapPrivacyZones,
                            draftPrivacyZone = state.draftPrivacyCircle,
                            freezeZones = state.mapFreezeZones,
                            draftFreezeZone = state.draftFreezeCircle,
                            isPickingZone = state.isPickingPrivacyZone || state.isPickingFreezeZone || state.isEditingTrack,
                            zoneFocusTarget = state.zoneFocusTarget,
                            zoneFocusNonce = state.zoneFocusNonce,
                            impactPins = state.inspectedImpactPins,
                            showHeatmap = state.showHeatmap,
                            heatmapStyleMode = state.profile.heatmapStyleMode,
                            heatmapTracks = state.heatmapTracks,
                            gpxGuidePoints = state.gpxGuidePoints,
                            navRoutePoints = state.activeNavRoute?.polyline.orEmpty(),
                            navAltRoutePolylines = state.navAltRoutePolylines,
                            navBoundsNonce = state.navBoundsNonce,
                            navDestPoint = state.activeNavRoute?.let { it.destLat to it.destLng }
                                ?: state.pendingLongPressTarget,
                            isEditingTrack = state.isEditingTrack,
                            editAddedVertices = state.editAddedWaypoints,
                            isReplayingRide = state.isReplayingRide,
                            replayPosition = state.replayFrame?.point,
                            replayFollowCamera = state.replayFollowCamera,
                            onReplayUserPan = { viewModel.toggleReplayFollowCamera(false) },
                            enable3dBuildings = state.profile.enable3dBuildings,
                            is3dTiltActive = state.is3dTiltActive,
                            showTrafficLayer = state.profile.showTrafficLayer,
                            yandexApiKey = state.profile.yandexMapKitApiKey,
                            tilt3dNonce = state.tilt3dNonce,
                            riderMarkerStyle = state.riderMarkerStyle,
                            customMarkerPath = state.profile.customMarkerPath,
                            customMarkerNonce = state.customMarkerNonce,
                            onMapTap = viewModel::onMapTap,
                            onMapLongClick = viewModel::onMapLongClick,
                            onTiltChangedFromMap = viewModel::onTiltChangedFromMap,
                            onTrafficLevelChanged = viewModel::onYandexTrafficLevelChanged,
                            onFallbackToMapLibre = viewModel::fallbackToMapLibre,
                            recenterNonce = state.recenterNonce,
                            onUserGestureInterruptFollow = viewModel::onUserGestureInterruptFollow,
                            onMapCenterChanged = viewModel::onMapCenterChanged,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        ScooterMapView(
                            mapStyleOption = state.mapStyle,
                            cameraMode = state.cameraMode,
                            riderPosition = state.telemetry.currentPosition,
                            activeTrackPoints = state.telemetry.trackPoints,
                            inspectedRideId = inspected?.id,
                            inspectedRidePoints = state.inspectedDisplayPoints,
                            privacyZones = state.mapPrivacyZones,
                            draftPrivacyZone = state.draftPrivacyCircle,
                            freezeZones = state.mapFreezeZones,
                            draftFreezeZone = state.draftFreezeCircle,
                            isPickingZone = state.isPickingPrivacyZone || state.isPickingFreezeZone || state.isEditingTrack,
                            zoneFocusTarget = state.zoneFocusTarget,
                            zoneFocusNonce = state.zoneFocusNonce,
                            impactPins = state.inspectedImpactPins,
                            showHeatmap = state.showHeatmap,
                            heatmapStyleMode = state.profile.heatmapStyleMode,
                            heatmapTracks = state.heatmapTracks,
                            gpxGuidePoints = state.gpxGuidePoints,
                            navRoutePoints = state.activeNavRoute?.polyline.orEmpty(),
                            navAltRoutePolylines = state.navAltRoutePolylines,
                            navBoundsNonce = state.navBoundsNonce,
                            navDestPoint = state.activeNavRoute?.let { it.destLat to it.destLng }
                                ?: state.pendingLongPressTarget,
                            isEditingTrack = state.isEditingTrack,
                            editVertices = remember(state.editTrackDraftPoints) {
                                state.editTrackDraftPoints.map { it.latitude to it.longitude }
                            },
                            editAddedVertices = state.editAddedWaypoints,
                            editSelectedPoint = state.editSelectedPointCoord,
                            editCutPreviewCoords = state.editCutPreviewCoords,
                            isReplayingRide = state.isReplayingRide,
                            replayPosition = state.replayFrame?.point,
                            replaySpeedKmh = state.replayFrame?.point?.smoothedSpeedKmh ?: 0f,
                            replayAccelMs2 = state.replayFrame?.accelMs2 ?: 0f,
                            replayFollowCamera = state.replayFollowCamera,
                            onReplayUserPan = { viewModel.toggleReplayFollowCamera(false) },
                            musicPins = state.inspectedMusicPins,
                            inspectedFocusPoint = state.inspectedFocusPoint,
                            focusCameraNonce = state.focusCameraNonce,
                            enable3dBuildings = state.profile.enable3dBuildings,
                            buildings3dMinZoom = state.profile.buildings3dMinZoom,
                            showHouseNumbers = state.profile.showHouseNumbers,
                            is3dTiltActive = state.is3dTiltActive,
                            showTrafficLayer = state.profile.showTrafficLayer,
                            tilt3dNonce = state.tilt3dNonce,
                            riderMarkerStyle = state.riderMarkerStyle,
                            riderMarkerPulse = state.profile.riderMarkerPulse,
                            customMarkerPath = state.profile.customMarkerPath,
                            customMarkerNonce = state.customMarkerNonce,
                            currentSpeedKmh = state.telemetry.currentSpeedKmh,
                            currentAccelMs2 = state.telemetry.currentAccelMs2,
                            enableMotionEffects = state.profile.enableMotionEffects,
                            onMapTap = viewModel::onMapTap,
                            onMapLongClick = viewModel::onMapLongClick,
                            onTiltChangedFromMap = viewModel::onTiltChangedFromMap,
                            recenterNonce = state.recenterNonce,
                            inspectedSheetBottomPaddingPx = with(density) { 430.dp.roundToPx() },
                            onUserGestureInterruptFollow = viewModel::onUserGestureInterruptFollow,
                            onMapCenterChanged = viewModel::onMapCenterChanged,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (state.isPickingPrivacyZone) {
                        PrivacyZonePickerOverlay(
                            draft = state.privacyZoneDraft,
                            mapCenterLat = state.mapCenterLat,
                            mapCenterLng = state.mapCenterLng,
                            onUpdateDraft = viewModel::updatePrivacyZoneDraft,
                            onSnapToGps = viewModel::recenterCamera,
                            onCancel = viewModel::cancelPrivacyZonePicker,
                            onSave = viewModel::savePickedPrivacyZone
                        )
                    } else if (state.isPickingFreezeZone) {
                        FreezeZonePickerOverlay(
                            draft = state.freezeZoneDraft,
                            mapCenterLat = state.mapCenterLat,
                            mapCenterLng = state.mapCenterLng,
                            onUpdateDraft = viewModel::updateFreezeZoneDraft,
                            onSnapToGps = viewModel::recenterCamera,
                            onCancel = viewModel::cancelFreezeZonePicker,
                            onSave = viewModel::savePickedFreezeZone
                        )
                    } else if (state.isEditingTrack) {
                        TrackEditorOverlay(
                            toolMode = state.editToolMode,
                            totalPointsCount = state.editTrackDraftPoints.size,
                            addedWaypointsCount = state.editAddedWaypoints.size,
                            undoStackSize = state.editUndoStackSize,
                            cutPreviewCount = state.editCutCount,
                            hasCutStartSelected = state.editCutStartIdx != null,
                            hasMoveVertexSelected = state.editSelectedVertexIndex != null,
                            onSelectTool = viewModel::setTrackEditTool,
                            onAddAtCenter = viewModel::addWaypointAtMapCenter,
                            onConfirmCutRange = viewModel::confirmCutRange,
                            onAutoCleanArtifacts = viewModel::autoCleanEditorArtifacts,
                            onUndo = viewModel::undoTrackEdit,
                            onCancel = viewModel::cancelTrackEditing,
                            onSave = viewModel::saveTrackEdits
                        )
                    } else {
                        MapHudOverlay(
                            telemetry = state.telemetry,
                            cameraMode = state.cameraMode,
                            currentVoltage = state.telemetry.startVoltage ?: state.profile.lastKnownVoltage,
                            estimatedRangeKm = state.estimatedRangeKm,
                            showBatteryMetrics = state.profile.showBatteryMetrics,
                            debugModeEnabled = state.profile.debugModeEnabled,
                            pinnedHudActions = state.pinnedHudActions,
                            compactPinnedHud = state.profile.compactPinnedHud,
                            menuExpanded = hudMenuExpanded,
                            showHeatmap = state.showHeatmap,
                            heatmapStyleMode = state.profile.heatmapStyleMode,
                            enable3dBuildings = state.profile.enable3dBuildings,
                            is3dTiltActive = state.is3dTiltActive,
                            showTrafficLayer = state.profile.showTrafficLayer,
                            mapEngineId = state.profile.mapEngineId,
                            hasYandexMapKitKey = state.profile.yandexMapKitApiKey.isNotBlank(),
                            yandexTrafficLevel = state.yandexTrafficLevel,
                            showSeasonalWrappedPill = state.showSeasonalWrappedPill,
                            wrappedYear = state.wrappedYear,
                            gpxGuideName = state.gpxGuideName,
                            isInspectingRide = inspected != null,
                            activeNavRoute = state.activeNavRoute,
                            activeNavStepIndex = state.activeNavStepIndex,
                            navRouteOptions = state.navRouteOptions,
                            selectedNavRouteIndex = state.selectedNavRouteIndex,
                            isSelectingNavRoute = state.isSelectingNavRoute,
                            recentSearchDestinations = state.recentSearchDestinations,
                            isRouteSearchOpen = state.isRouteSearchOpen,
                            routeSearchQuery = state.routeSearchQuery,
                            routeSearchResults = state.routeSearchResults,
                            isSearchingPlaces = state.isSearchingPlaces,
                            isBuildingRoute = state.isBuildingRoute,
                            onMenuExpandedChange = { hudMenuExpanded = it },
                            onCycleCameraMode = viewModel::cycleCameraMode,
                            onRecenter = viewModel::recenterCamera,
                            onToggleHeatmap = viewModel::toggleHeatmap,
                            onToggleHeatmapStyleMode = {
                                val next = if (state.profile.heatmapStyleMode == "classic") "thermal" else "classic"
                                viewModel.setHeatmapStyleMode(next)
                            },
                            onToggle3dBuildings = { viewModel.toggle3dBuildings(!state.profile.enable3dBuildings) },
                            onToggle3dTilt = viewModel::toggle3dTilt,
                            onToggleTrafficLayer = { viewModel.toggleTrafficLayer(!state.profile.showTrafficLayer) },
                            onToggleMapEngine = {
                                val next = if (state.profile.mapEngineId == "yandex") "maplibre" else "yandex"
                                viewModel.setMapEngine(next)
                            },
                            onToggleCompactPinnedHud = viewModel::toggleCompactPinnedHud,
                            onTogglePinHudAction = viewModel::togglePinnedHudAction,
                            onOpenNavigator = { viewModel.setRouteSearchOpen(true) },
                            onCloseNavigator = { viewModel.setRouteSearchOpen(false) },
                            onRouteSearchQueryChange = viewModel::updateRouteSearchQuery,
                            onSearchPlaces = { viewModel.searchPlaces(silentIfEmpty = false) },
                            onSelectSearchResult = { res ->
                                viewModel.buildRouteTo(res.lat, res.lng, res.displayName, res.subtitle)
                            },
                            onSelectNavRouteOption = viewModel::selectNavRouteOption,
                            onConfirmSelectedNavRoute = viewModel::confirmSelectedNavRoute,
                            onOpenNavRouteSelector = viewModel::openNavRouteSelector,
                            onClearActiveRoute = viewModel::clearActiveRoute,
                            onOpenWeatherDetail = { viewModel.setWeatherDetailOpen(true) },
                            onResetGpsAntiSpoof = viewModel::resetGpsAntiSpoof,
                            onOpenYearWrapped = { viewModel.setYearWrappedOpen(true) },
                            onClearGpxGuide = viewModel::clearGpxGuide,
                            onOpenDashMode = { viewModel.setDashMode(true) },
                            onOpenDragMode = { viewModel.setDragModeOpen(true) },
                            onToggleMockRide = viewModel::toggleMockRide,
                            onOpenBatteryModal = viewModel::openCurrentVoltageModal,
                            onOpenSettings = viewModel::openSettings,
                            onExitRideInspection = viewModel::exitRideInspection,
                            modifier = Modifier.fillMaxSize()
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.pendingLongPressTarget?.let { (tLat, tLng) ->
                                val palette = LocalVoltPalette.current
                                OledCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    borderColor = palette.elevation.copy(alpha = 0.7f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Route, null, tint = palette.elevation)
                                        Text(
                                            text = "Маршрут сюда?",
                                            style = VoltMaterialTypography.titleMedium,
                                            color = palette.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OledActionButton(
                                            text = "",
                                            icon = Icons.Rounded.WarningAmber,
                                            containerColor = palette.surfaceElevated,
                                            contentColor = palette.warning,
                                            borderColor = palette.warning.copy(alpha = 0.6f),
                                            onClick = {
                                                viewModel.openAddIncidentAtPoint(
                                                    lat = tLat,
                                                    lng = tLng,
                                                    rideId = state.inspectedRide?.id
                                                )
                                            },
                                            minHeight = 36.dp
                                        )
                                        OledActionButton(
                                            text = "Поехали",
                                            onClick = { viewModel.buildRouteTo(tLat, tLng, "Точка на карте") },
                                            minHeight = 36.dp
                                        )
                                        IconButton(onClick = viewModel::dismissLongPressTarget) {
                                            Icon(Icons.Rounded.Close, "Отмена", tint = palette.textSecondary)
                                        }
                                    }
                                }
                            }

                            if (inspected == null && state.sheetDetent == SheetDetent.PEEK && state.nowPlaying.hasTrack) {
                                NowPlayingBar(
                                    nowPlaying = state.nowPlaying,
                                    onPrev = viewModel::mediaPrev,
                                    onPlayPause = viewModel::mediaPlayPause,
                                    onNext = viewModel::mediaNext,
                                    onExpand = { viewModel.setMusicPlayerExpanded(true) },
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }

                            if (inspected != null && state.isReplayingRide) {
                                val replayTrack = state.replayFrame?.point?.timestampMs?.let { ts ->
                                    RideMusicStats.findTrackAtTimestamp(state.inspectedTrackPlays, ts)
                                }
                                RideReplayBar(
                                    frame = state.replayFrame,
                                    currentTrackPlay = replayTrack,
                                    isPlaying = state.isReplayPlaying,
                                    speedMultiplier = state.replaySpeedMultiplier,
                                    followCamera = state.replayFollowCamera,
                                    onPlayPause = viewModel::toggleReplayPlayPause,
                                    onRestart = viewModel::restartRideReplay,
                                    onSeek = viewModel::seekRideReplay,
                                    onSelectSpeed = viewModel::setReplaySpeed,
                                    onToggleFollowCamera = { viewModel.toggleReplayFollowCamera(!state.replayFollowCamera) },
                                    onClose = viewModel::closeRideReplay
                                )
                            } else if (inspected != null) {
                                Box(modifier = Modifier.heightIn(max = 460.dp)) {
                                    RideDetailSheet(
                                        ride = inspected,
                                        points = state.inspectedDisplayPoints,
                                        trackPlays = state.inspectedTrackPlays,
                                        incidents = state.inspectedIncidents,
                                        showBatteryMetrics = state.profile.showBatteryMetrics,
                                        hasMatchedTrack = state.inspectedMatchedPoints.size >= 2,
                                        useMatchedTrack = state.useMatchedTrackForInspection,
                                        isSnappingToRoads = state.isSnappingToRoads,
                                        isSyncingHealthConnectHr = state.isSyncingHealthConnectHr,
                                        privacyTrimmedCount = state.inspectedPrivacyTrimmedCount,
                                        privacyTrimActive = state.profile.hidePrivacyZonesOnMap || state.inspectedPrivacyTrimPreview,
                                        onTogglePrivacyTrimPreview = viewModel::toggleInspectedPrivacyTrimPreview,
                                        scrubFraction = state.inspectedScrubFraction,
                                        webhookConfigured = state.profile.webhookUrl.isNotBlank(),
                                        onToggleMatchedTrack = viewModel::toggleInspectedMatchedTrack,
                                        onSnapToRoads = viewModel::snapInspectedRideToRoads,
                                        onCleanArtifactsOffline = viewModel::cleanInspectedRideArtifactsOffline,
                                        onSyncHeartRateFromHealthConnect = viewModel::syncInspectedRideHeartRateFromHealthConnect,
                                        onScrubFractionChange = viewModel::onScrubFractionChange,
                                        onFocusTrackPlay = viewModel::focusTrackPlayOnMap,
                                        onAddIncident = viewModel::openAddIncidentForInspectedRide,
                                        onFocusIncident = viewModel::focusIncidentOnMap,
                                        onDeleteIncident = viewModel::deleteIncident,
                                        onUpdateRideMeta = viewModel::updateInspectedRideMeta,
                                        onSharePngCard = viewModel::shareInspectedPngCard,
                                        onStartReplay = viewModel::openRideReplay,
                                        onStartTrackEdit = viewModel::startTrackEditing,
                                        onOpenSuspensionCalibration = viewModel::openSuspensionCalibration,
                                        onOpenExpandedCharts = viewModel::openExpandedCharts,
                                        onClose = viewModel::exitRideInspection,
                                        onExportGpx = viewModel::exportInspectedGpx,
                                        onExportGeoJson = viewModel::exportInspectedGeoJson,
                                        onSendWebhook = viewModel::sendInspectedWebhook,
                                        onDelete = viewModel::deleteInspectedRide
                                    )
                                }
                            } else {
                                TelemetrySheetContent(
                                    telemetry = state.telemetry,
                                    selectedTab = state.selectedTab,
                                    detent = state.sheetDetent,
                                    showBatteryMetrics = state.profile.showBatteryMetrics,
                                    estimatedRangeKm = state.estimatedRangeKm,
                                    onSelectTab = viewModel::selectTab,
                                    onSetDetent = viewModel::setSheetDetent,
                                    onStartOrResume = viewModel::startOrResumeRide,
                                    onPause = viewModel::pauseRide,
                                    onStop = viewModel::stopRide,
                                    onShortTapStopHint = { viewModel.showMessage("Удерживайте кнопку «Стоп» для завершения") },
                                    onToggleMountMode = viewModel::setPhoneMountMode,
                                    onCalibrateMount = viewModel::calibratePhoneMount,
                                    onAddIncident = viewModel::openAddIncidentLive,
                                    historyContent = {
                                        HistoryTabContent(
                                            rides = state.rides,
                                            allTrackPlays = state.allTrackPlays,
                                            showBatteryMetrics = state.profile.showBatteryMetrics,
                                            debugModeEnabled = state.profile.debugModeEnabled,
                                            wrappedYear = state.wrappedYear,
                                            onOpenYearWrapped = { viewModel.setYearWrappedOpen(true) },
                                            onSelectRide = viewModel::inspectRide
                                        )
                                    },
                                    maintenanceContent = {
                                        MaintenanceTabContent(
                                            totalOdometerKm = state.totalOdometerKm,
                                            initialOdometerKm = state.profile.initialOdometerKm,
                                            items = state.maintenanceItems,
                                            onUpdateTotalOdometerKm = viewModel::setCurrentTotalOdometerKm,
                                            onMarkDone = viewModel::markMaintenanceDone,
                                            onAddItem = viewModel::addMaintenanceItem,
                                            onDeleteItem = viewModel::deleteMaintenanceItem
                                        )
                                    },
                                    settingsContent = {
                                        SettingsTabContent(
                                            profile = state.profile,
                                            privacyZones = state.privacyZones,
                                            freezeZones = state.freezeZones,
                                            offlineMapState = state.offlineMapState,
                                            heartRateState = state.heartRateState,
                                            isMiFitnessInstalled = state.isMiFitnessInstalled,
                                            isHealthConnectAvailable = state.isHealthConnectAvailable,
                                            hasHealthConnectHrPermission = state.hasHealthConnectHrPermission,
                                            hasMusicListenerAccess = state.nowPlaying.hasListenerAccess,
                                            isMockRideRunning = isMockRunning,
                                            gpxGuideName = state.gpxGuideName,
                                            mapCenterLat = state.mapCenterLat,
                                            mapCenterLng = state.mapCenterLng,
                                            solarStatusLabel = state.solarStatusLabel,
                                            autoUpdateEnabled = state.autoUpdateEnabled,
                                            isCheckingUpdate = state.isCheckingUpdate,
                                            availableUpdate = state.availableUpdate,
                                            updateDownloadProgress = state.updateDownloadProgress,
                                            updateStatusText = state.updateStatusText,
                                            seenFeatureIds = state.seenFeatureIds,
                                            totalOdometerKm = state.totalOdometerKm,
                                            onSelectMapStyle = viewModel::setMapStyle,
                                            onToggleAutoMapDayNight = viewModel::toggleAutoMapDayNight,
                                            onSelectDayMapStyle = viewModel::setDayMapStyle,
                                            onSelectNightMapStyle = viewModel::setNightMapStyle,
                                            onToggleCompactPinnedHud = viewModel::toggleCompactPinnedHud,
                                            onSelectTheme = viewModel::setThemePreset,
                                            onSelectDashStyle = viewModel::setDashStyle,
                                            onSetDashMaxSpeedKmh = viewModel::setDashMaxSpeedKmh,
                                            onSetSpeedWarningKmh = viewModel::setSpeedWarningKmh,
                                            onOpenDragMode = { viewModel.setDragModeOpen(true) },
                                            onImportGpxGuide = { importGpxLauncher.launch(arrayOf("*/*")) },
                                            onClearGpxGuide = viewModel::clearGpxGuide,
                                            onExportBackup = {
                                                exportBackupLauncher.launch("flowride_backup_${System.currentTimeMillis()}.json")
                                            },
                                            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                            onToggle3dBuildings = viewModel::toggle3dBuildings,
                                            onToggleTrafficLayer = viewModel::toggleTrafficLayer,
                                            onSelectMapEngine = viewModel::setMapEngine,
                                            onSaveYandexMapKitApiKey = viewModel::saveYandexMapKitApiKey,
                                            onSaveYandexWeatherApiKey = viewModel::saveYandexWeatherApiKey,
                                            onToggleFestiveSnow = viewModel::toggleFestiveSnow,
                                            onSelectRiderMarkerStyle = viewModel::setRiderMarkerStyle,
                                            onPickCustomMarkerImage = { customMarkerImageLauncher.launch("image/*") },
                                            onToggleRiderMarkerPulse = viewModel::toggleRiderMarkerPulse,
                                            onToggleMotionEffects = viewModel::toggleMotionEffects,
                                            onToggleShowBattery = viewModel::toggleShowBatteryMetrics,
                                            onToggleDebugMode = viewModel::toggleDebugMode,
                                            onToggleMockRide = viewModel::toggleMockRide,
                                            onSetMinTrackListenSec = viewModel::setMinTrackListenSec,
                                            onScanHrSensors = viewModel::scanHrSensors,
                                            onConnectHrSensor = viewModel::connectHrSensor,
                                            onDisconnectHrSensor = viewModel::disconnectHrSensor,
                                            onToggleAutoLaunchMiFitness = viewModel::toggleAutoLaunchMiFitness,
                                            onLaunchMiFitnessWorkout = viewModel::launchMiFitnessWorkout,
                                            onRequestHealthConnectPermission = viewModel::requestHealthConnectPermission,
                                            onDownloadOfflineRegion = viewModel::downloadOfflineRegion,
                                            onDeleteOfflineRegion = viewModel::deleteOfflineRegion,
                                            onSaveBatteryProfile = viewModel::saveBatteryProfile,
                                            onToggleAutoPause = viewModel::toggleAutoPause,
                                            onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
                                            onSaveWebhook = viewModel::saveWebhook,
                                            onOpenPrivacyZonePicker = viewModel::openPrivacyZonePicker,
                                            onEditPrivacyZone = viewModel::editPrivacyZone,
                                            onTogglePrivacyZone = viewModel::togglePrivacyZone,
                                            onDeletePrivacyZone = viewModel::deletePrivacyZone,
                                            onToggleHidePrivacyZonesOnMap = viewModel::toggleHidePrivacyZonesOnMap,
                                            onOpenFreezeZonePicker = viewModel::openFreezeZonePicker,
                                            onEditFreezeZone = viewModel::editFreezeZone,
                                            onToggleFreezeZone = viewModel::toggleFreezeZone,
                                            onDeleteFreezeZone = viewModel::deleteFreezeZone,
                                            onToggleCrashDetection = viewModel::toggleCrashDetection,
                                            onSetCrashDetectionSensitivity = viewModel::setCrashDetectionSensitivity,
                                            onSetPhoneMountMode = viewModel::setPhoneMountMode,
                                            onCalibratePhoneMount = viewModel::calibratePhoneMount,
                                            onApplyGraphicsPreset = viewModel::applyGraphicsPreset,
                                            onSetBuildings3dMinZoom = viewModel::setBuildings3dMinZoom,
                                            onToggleShowHouseNumbers = viewModel::toggleShowHouseNumbers,
                                            onSetHeatmapStyleMode = viewModel::setHeatmapStyleMode,
                                            onResetSuspensionCalibration = viewModel::resetSuspensionCalibration,
                                            onSetCurrentTotalOdometerKm = viewModel::setCurrentTotalOdometerKm,
                                            onMarkFeatureSeen = viewModel::markFeatureSeen,
                                            onToggleAutoUpdate = viewModel::toggleAutoUpdate,
                                            onCheckUpdatesNow = { viewModel.checkForUpdates(manual = true) },
                                            onDownloadAndInstallUpdate = viewModel::downloadAndInstallUpdate,
                                            onRequestPermissions = ::requestAllTrackingPermissions,
                                            onRequestBluetoothPermissions = ::requestBluetoothPermissions,
                                            onShowMessage = viewModel::showMessage
                                        )
                                    }
                                )
                            }
                        }

                        if (state.isDashMode) {
                            DashModeScreen(
                                telemetry = state.telemetry,
                                estimatedRangeKm = state.estimatedRangeKm,
                                showBatteryMetrics = state.profile.showBatteryMetrics,
                                dashStyle = state.dashStyle,
                                maxSpeedKmh = state.profile.dashMaxSpeedKmh,
                                speedWarningKmh = state.profile.speedWarningKmh,
                                enableMotionEffects = state.profile.enableMotionEffects,
                                nowPlaying = state.nowPlaying,
                                onCycleDashStyle = viewModel::cycleDashStyle,
                                onMediaPrev = viewModel::mediaPrev,
                                onMediaPlayPause = viewModel::mediaPlayPause,
                                onMediaNext = viewModel::mediaNext,
                                onMediaExpand = { viewModel.setMusicPlayerExpanded(true) },
                                onStartOrResume = viewModel::startOrResumeRide,
                                onPause = viewModel::pauseRide,
                                onStop = viewModel::stopRide,
                                onShortTapStopHint = { viewModel.showMessage("Удерживайте кнопку «Стоп» для завершения") },
                                onExitDash = { viewModel.setDashMode(false) }
                            )
                        }

                        if (state.isDragModeOpen) {
                            DragModeScreen(
                                onDismiss = { viewModel.setDragModeOpen(false) }
                            )
                        }

                        if (state.isMusicPlayerExpanded && state.nowPlaying.hasTrack) {
                            ExpandedMusicPlayerOverlay(
                                nowPlaying = state.nowPlaying,
                                isRecordingRide = state.telemetry.status == TrackingStatus.RECORDING,
                                onPrev = viewModel::mediaPrev,
                                onPlayPause = viewModel::mediaPlayPause,
                                onNext = viewModel::mediaNext,
                                onSeekTo = viewModel::mediaSeekTo,
                                onSeekByDelta = viewModel::mediaSeekByDelta,
                                onSetVolume = viewModel::mediaSetVolume,
                                onAdjustVolume = viewModel::mediaAdjustVolume,
                                onToggleMute = viewModel::mediaToggleMute,
                                onSelectSession = viewModel::mediaSelectSession,
                                onOpenPlayerApp = viewModel::openMusicApp,
                                onDismiss = { viewModel.setMusicPlayerExpanded(false) }
                            )
                        }
                    }

                    val showFestiveSnow = state.themePreset == AppThemePreset.NEW_YEAR ||
                        (state.showSeasonalWrappedPill && state.profile.enableFestiveSnow)
                    if (showFestiveSnow && !state.isYearWrappedOpen) {
                        SnowfallOverlay(
                            count = if (state.themePreset == AppThemePreset.NEW_YEAR) 36 else 22
                        )
                    }

                    if (state.isWeatherDetailOpen) {
                        state.telemetry.weatherSnapshot?.let { snap ->
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                                WeatherDetailOverlay(
                                    snapshot = snap,
                                    isRefreshing = state.isRefreshingWeather,
                                    onRefresh = viewModel::refreshWeatherNow,
                                    onDismiss = { viewModel.setWeatherDetailOpen(false) }
                                )
                            }
                        }
                    }

                    if (state.isCalibratingSuspension && state.inspectedRide != null) {
                        SuspensionCalibrationOverlay(
                            points = state.inspectedRawPoints,
                            currentScale = state.profile.roughnessCalibrationScale,
                            onSaveCalibration = viewModel::saveSuspensionCalibration,
                            onResetCalibration = viewModel::resetSuspensionCalibration,
                            onDismiss = viewModel::closeSuspensionCalibration
                        )
                    }

                    if (state.isExpandedChartsOpen && state.inspectedRide != null) {
                        ExpandedChartsOverlay(
                            ride = state.inspectedRide!!,
                            points = state.inspectedDisplayPoints,
                            scrubFraction = state.inspectedScrubFraction,
                            initialTab = state.expandedChartsInitialTab,
                            onScrubFractionChange = viewModel::onScrubFractionChange,
                            onDismiss = viewModel::closeExpandedCharts
                        )
                    }

                    if (state.isYearWrappedOpen) {
                        val summary = viewModel.computeYearWrappedSummary()
                        YearWrappedOverlay(
                            year = state.wrappedYear,
                            summary = summary,
                            onSharePng = viewModel::shareYearWrappedPng,
                            onDismiss = { viewModel.setYearWrappedOpen(false) }
                        )
                    }

                    state.voltageModal?.let { modalReq ->
                        VoltageModal(
                            request = modalReq,
                            profile = state.profile,
                            onConfirm = viewModel::confirmVoltageModal,
                            onDismiss = viewModel::dismissVoltageModal
                        )
                    }

                    state.activeCrashAlert?.let { alert ->
                        CrashAlertDialog(
                            alert = alert,
                            onDismissFalseAlarm = viewModel::dismissCrashAlert,
                            onSaveIncident = { viewModel.saveCrashAlertIncident(shareSos = false) },
                            onSosShare = { viewModel.saveCrashAlertIncident(shareSos = true) }
                        )
                    }

                    state.addIncidentDraft?.let { draft ->
                        AddIncidentDialog(
                            draft = draft,
                            onSave = viewModel::saveManualIncident,
                            onDismiss = viewModel::dismissAddIncidentDialog
                        )
                    }

                    state.availableUpdate?.let { rel ->
                        val palette = LocalVoltPalette.current
                        val sizeMb = rel.apkSizeBytes / (1024.0 * 1024.0)
                        Dialog(onDismissRequest = viewModel::dismissAvailableUpdate) {
                            OledCard(shape = RoundedCornerShape(20.dp)) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Доступно обновление ${rel.tagName}",
                                        style = VoltMaterialTypography.titleLarge,
                                        color = palette.textPrimary
                                    )
                                    if (sizeMb > 0.1) {
                                        Text(
                                            text = String.format(java.util.Locale.US, "Размер APK: %.1f МБ", sizeMb),
                                            style = VoltMaterialTypography.bodyMedium,
                                            color = palette.accent
                                        )
                                    }
                                    if (rel.releaseNotes.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 260.dp)
                                                .verticalScroll(rememberScrollState())
                                        ) {
                                            MarkdownReleaseNotes(markdown = rel.releaseNotes)
                                        }
                                    }
                                    val prog = state.updateDownloadProgress
                                    if (prog != null) {
                                        LinearProgressIndicator(
                                            progress = { prog / 100f },
                                            color = palette.accent,
                                            trackColor = palette.background,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text("Скачивание: $prog%", style = VoltMaterialTypography.bodyMedium, color = palette.accent)
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OledActionButton(
                                                text = "Позже",
                                                containerColor = palette.surfaceElevated,
                                                contentColor = palette.textPrimary,
                                                borderColor = palette.border,
                                                onClick = viewModel::dismissAvailableUpdate,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OledActionButton(
                                                text = "Обновить",
                                                onClick = viewModel::downloadAndInstallUpdate,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    state.recoveryCandidateRide?.let { recovered ->
                        val palette = LocalVoltPalette.current
                        Dialog(onDismissRequest = {}) {
                            OledCard(shape = RoundedCornerShape(20.dp)) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        "Незавершённая поездка",
                                        style = VoltMaterialTypography.titleLarge,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "Найдена прерванная запись от ${Formatters.dateTimeShort(recovered.startedAtMs)} (${Formatters.distanceKm(recovered.distanceMeters)} км, ${state.recoveryCandidatePointsCount} тчк). Что сделать?",
                                        style = VoltMaterialTypography.bodyMedium,
                                        color = palette.textSecondary
                                    )
                                    OledActionButton(
                                        text = "Продолжить запись",
                                        onClick = viewModel::resumeRecoveredRide,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OledActionButton(
                                            text = "Сохранить",
                                            containerColor = palette.surfaceElevated,
                                            contentColor = palette.textPrimary,
                                            borderColor = palette.border,
                                            onClick = viewModel::finalizeRecoveredRide,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OledActionButton(
                                            text = "Удалить",
                                            containerColor = palette.surfaceElevated,
                                            contentColor = palette.danger,
                                            borderColor = palette.danger.copy(alpha = 0.5f),
                                            onClick = viewModel::discardRecoveredRide,
                                            modifier = Modifier.weight(1f)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.handleControlAction(intent.action)
    }
}
