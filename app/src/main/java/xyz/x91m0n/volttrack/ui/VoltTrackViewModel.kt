package xyz.x91m0n.volttrack.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.toArgb
import xyz.x91m0n.volttrack.VoltTrackApp
import xyz.x91m0n.volttrack.ble.HealthConnectHrSync
import xyz.x91m0n.volttrack.ble.HeartRateBleState
import xyz.x91m0n.volttrack.ble.HeartRateTrackMerger
import xyz.x91m0n.volttrack.ble.MiFitnessCompanion
import xyz.x91m0n.volttrack.data.db.FreezeZoneEntity
import xyz.x91m0n.volttrack.data.db.MaintenanceItemEntity
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideIncidentEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.domain.BatteryCalculator
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.GpxParser
import xyz.x91m0n.volttrack.domain.GraphicsPreset
import xyz.x91m0n.volttrack.domain.PrivacyTrimmer
import xyz.x91m0n.volttrack.domain.ReplayFrame
import xyz.x91m0n.volttrack.domain.RideAnalytics
import xyz.x91m0n.volttrack.domain.RideAnalyticsSummary
import xyz.x91m0n.volttrack.domain.RideExporter
import xyz.x91m0n.volttrack.domain.RideReplayEngine
import xyz.x91m0n.volttrack.domain.RideShareCardGenerator
import xyz.x91m0n.volttrack.domain.SeasonalHelper
import xyz.x91m0n.volttrack.domain.SolarTimeHelper
import xyz.x91m0n.volttrack.domain.TrackEditTool
import xyz.x91m0n.volttrack.domain.TrackEditorEngine
import xyz.x91m0n.volttrack.domain.TrackSpikeCleaner
import xyz.x91m0n.volttrack.domain.VoltBackupManager
import xyz.x91m0n.volttrack.domain.YearWrappedCardGenerator
import xyz.x91m0n.volttrack.domain.model.AppTab
import xyz.x91m0n.volttrack.domain.model.CameraMode
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.map.MapMusicPin
import xyz.x91m0n.volttrack.map.MapPrivacyZoneCircle
import xyz.x91m0n.volttrack.map.MapStyleOption
import xyz.x91m0n.volttrack.map.OfflineMapUiState
import xyz.x91m0n.volttrack.map.RiderMarkerStyle
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import xyz.x91m0n.volttrack.BuildConfig
import xyz.x91m0n.volttrack.media.NowPlayingState
import xyz.x91m0n.volttrack.network.GeoSearchResult
import xyz.x91m0n.volttrack.network.GitHubReleaseInfo
import xyz.x91m0n.volttrack.network.GitHubUpdateChecker
import xyz.x91m0n.volttrack.network.InstallLaunchResult
import xyz.x91m0n.volttrack.network.OsrmMapMatcher
import xyz.x91m0n.volttrack.network.OsrmRoutePlanner
import xyz.x91m0n.volttrack.network.PlannedRoute
import xyz.x91m0n.volttrack.network.RecentNavDestinations
import xyz.x91m0n.volttrack.network.RoadMatchResult
import xyz.x91m0n.volttrack.network.UpdateCheckResult
import xyz.x91m0n.volttrack.network.WebhookWorker
import xyz.x91m0n.volttrack.tracking.SessionEvent
import xyz.x91m0n.volttrack.ui.components.DashStyle
import xyz.x91m0n.volttrack.ui.screens.AddIncidentDraft
import xyz.x91m0n.volttrack.ui.screens.CrashAlertRequest
import xyz.x91m0n.volttrack.ui.screens.ExpandedChartTab
import xyz.x91m0n.volttrack.ui.screens.FreezeZoneDraft
import xyz.x91m0n.volttrack.ui.screens.HudAction
import xyz.x91m0n.volttrack.ui.screens.IncidentLabels
import xyz.x91m0n.volttrack.ui.screens.PrivacyZoneDraft
import xyz.x91m0n.volttrack.ui.screens.SheetDetent
import xyz.x91m0n.volttrack.ui.screens.VoltageModalPurpose
import xyz.x91m0n.volttrack.ui.screens.VoltageModalRequest
import xyz.x91m0n.volttrack.ui.theme.AppThemePreset

data class VoltTrackUiState(
    val profile: ScooterProfileEntity = ScooterProfileEntity(),
    val mapStyle: MapStyleOption = MapStyleOption.OPENFREEMAP_DARK,
    val themePreset: AppThemePreset = AppThemePreset.SLATE,
    val dashStyle: DashStyle = DashStyle.ARC_SPORT,
    val cameraMode: CameraMode = CameraMode.FOLLOW,
    val recenterNonce: Int = 0,
    val isDashMode: Boolean = false,
    val isDragModeOpen: Boolean = false,
    val autoUpdateEnabled: Boolean = true,
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: GitHubReleaseInfo? = null,
    val updateDownloadProgress: Int? = null,
    val updateStatusText: String? = null,
    val sheetDetent: SheetDetent = SheetDetent.PEEK,
    val isMusicPlayerExpanded: Boolean = false,
    val selectedTab: AppTab = AppTab.TELEMETRY,
    val telemetry: LiveTelemetryState = LiveTelemetryState(),
    val rides: List<RideEntity> = emptyList(),
    val allTrackPlays: List<RideTrackPlayEntity> = emptyList(),
    val maintenanceItems: List<MaintenanceItemEntity> = emptyList(),
    val privacyZones: List<PrivacyZoneEntity> = emptyList(),
    val mapPrivacyZones: List<MapPrivacyZoneCircle> = emptyList(),
    val freezeZones: List<FreezeZoneEntity> = emptyList(),
    val mapFreezeZones: List<MapPrivacyZoneCircle> = emptyList(),
    val isPickingPrivacyZone: Boolean = false,
    val privacyZoneDraft: PrivacyZoneDraft = PrivacyZoneDraft(),
    val isPickingFreezeZone: Boolean = false,
    val freezeZoneDraft: FreezeZoneDraft = FreezeZoneDraft(),
    val zoneFocusTarget: Pair<Double, Double>? = null,
    val zoneFocusNonce: Int = 0,
    val isRefreshingWeather: Boolean = false,
    val showHeatmap: Boolean = false,
    val heatmapTracks: List<List<LiveTrackPoint>> = emptyList(),
    val pinnedHudActions: Set<HudAction> = emptySet(),
    val riderMarkerStyle: RiderMarkerStyle = RiderMarkerStyle.ARROW,
    val customMarkerNonce: Int = 0,
    val is3dTiltActive: Boolean = false,
    val tilt3dNonce: Int = 0,
    val yandexTrafficLevel: Int? = null,
    val solarStatusLabel: String = "",
    val isRouteSearchOpen: Boolean = false,
    val pendingLongPressTarget: Pair<Double, Double>? = null,
    val routeSearchQuery: String = "",
    val routeSearchResults: List<GeoSearchResult> = emptyList(),
    val recentSearchDestinations: List<GeoSearchResult> = emptyList(),
    val isSearchingPlaces: Boolean = false,
    val isBuildingRoute: Boolean = false,
    val navRouteOptions: List<PlannedRoute> = emptyList(),
    val selectedNavRouteIndex: Int = 0,
    val isSelectingNavRoute: Boolean = false,
    val navBoundsNonce: Int = 0,
    val activeNavRoute: PlannedRoute? = null,
    val activeNavStepIndex: Int = 0,
    val isWeatherDetailOpen: Boolean = false,
    val isYearWrappedOpen: Boolean = false,
    val wrappedYear: Int = SeasonalHelper.wrappedTargetYearNow(),
    val showSeasonalWrappedPill: Boolean = SeasonalHelper.isYearEndSeasonNow(),
    val gpxGuideName: String? = null,
    val gpxGuidePoints: List<Pair<Double, Double>> = emptyList(),
    val recoveryCandidateRide: RideEntity? = null,
    val recoveryCandidatePointsCount: Int = 0,
    val offlineMapState: OfflineMapUiState = OfflineMapUiState(),
    val nowPlaying: NowPlayingState = NowPlayingState(),
    val heartRateState: HeartRateBleState = HeartRateBleState(),
    val isMiFitnessInstalled: Boolean = false,
    val isHealthConnectAvailable: Boolean = false,
    val hasHealthConnectHrPermission: Boolean = false,
    val isSyncingHealthConnectHr: Boolean = false,
    val totalOdometerKm: Double = 0.0,
    val inspectedRide: RideEntity? = null,
    val inspectedRawPoints: List<LiveTrackPoint> = emptyList(),
    val inspectedMatchedPoints: List<LiveTrackPoint> = emptyList(),
    val useMatchedTrackForInspection: Boolean = false,
    val isSnappingToRoads: Boolean = false,
    val inspectedTrackPlays: List<RideTrackPlayEntity> = emptyList(),
    val inspectedIncidents: List<RideIncidentEntity> = emptyList(),
    val inspectedPrivacyTrimPreview: Boolean = false,
    val inspectedPrivacyTrimmedCount: Int = 0,
    val activeCrashAlert: CrashAlertRequest? = null,
    val addIncidentDraft: AddIncidentDraft? = null,
    val inspectedScrubFraction: Float? = null,
    val inspectedFocusPoint: LiveTrackPoint? = null,
    val focusCameraNonce: Int = 0,
    val isEditingTrack: Boolean = false,
    val editTrackDraftPoints: List<LiveTrackPoint> = emptyList(),
    val editAddedWaypoints: List<Pair<Double, Double>> = emptyList(),
    val editUndoStackSize: Int = 0,
    val editSelectedVertexIndex: Int? = null,
    val editCutStartIdx: Int? = null,
    val editCutEndIdx: Int? = null,
    val editToolMode: TrackEditTool = TrackEditTool.CUT_RANGE,
    val isExpandedChartsOpen: Boolean = false,
    val expandedChartsInitialTab: ExpandedChartTab = ExpandedChartTab.OVERVIEW,
    val isCalibratingSuspension: Boolean = false,
    val seenFeatureIds: Set<String> = emptySet(),
    val isReplayingRide: Boolean = false,
    val isReplayPlaying: Boolean = false,
    val replaySpeedMultiplier: Float = 5f,
    val replayProgress: Float = 0f,
    val replayFollowCamera: Boolean = true,
    val replayFrame: ReplayFrame? = null,
    val voltageModal: VoltageModalRequest? = null,
    val estimatedRangeKm: Double? = 48.0,
    val mapCenterLat: Double = 57.1522,
    val mapCenterLng: Double = 65.5272
) {
    val inspectedDisplayPoints: List<LiveTrackPoint>
        get() {
            val base = when {
                isEditingTrack -> editTrackDraftPoints
                useMatchedTrackForInspection && inspectedMatchedPoints.size >= 2 -> inspectedMatchedPoints
                else -> inspectedRawPoints
            }
            if (isEditingTrack) return base
            val shouldHidePrivacy = profile.hidePrivacyZonesOnMap || inspectedPrivacyTrimPreview
            return if (shouldHidePrivacy && privacyZones.any { it.enabled }) {
                val trimmed = PrivacyTrimmer.trimTrack(base, privacyZones)
                if (trimmed.size >= 2) trimmed else base
            } else {
                base
            }
        }

    val navAltRoutePolylines: List<List<Pair<Double, Double>>>
        get() = if (navRouteOptions.size <= 1) {
            emptyList()
        } else {
            navRouteOptions.mapIndexedNotNull { idx, route ->
                if (idx == selectedNavRouteIndex) null else route.polyline
            }
        }

    val inspectedMusicPins: List<MapMusicPin>
        get() = inspectedTrackPlays.mapNotNull { play ->
            val lat = play.latitude ?: return@mapNotNull null
            val lng = play.longitude ?: return@mapNotNull null
            MapMusicPin(play.id, play.title, lat, lng)
        }

    val draftPrivacyCircle: MapPrivacyZoneCircle?
        get() = if (isPickingPrivacyZone) {
            MapPrivacyZoneCircle(
                id = -1L,
                name = privacyZoneDraft.name,
                latitude = mapCenterLat,
                longitude = mapCenterLng,
                radiusMeters = privacyZoneDraft.radiusMeters
            )
        } else null

    val draftFreezeCircle: MapPrivacyZoneCircle?
        get() = if (isPickingFreezeZone) {
            MapPrivacyZoneCircle(
                id = -2L,
                name = freezeZoneDraft.name,
                latitude = mapCenterLat,
                longitude = mapCenterLng,
                radiusMeters = freezeZoneDraft.radiusMeters
            )
        } else null

    val inspectedImpactPins: List<Pair<Double, Double>>
        get() = buildList {
            inspectedIncidents.forEach { add(it.latitude to it.longitude) }
            inspectedRawPoints.forEach { pt ->
                val g = pt.peakShockG
                if (g != null && g >= 3.0f) add(pt.latitude to pt.longitude)
            }
        }

    val editSelectedPointCoord: Pair<Double, Double>?
        get() {
            val idx = when (editToolMode) {
                TrackEditTool.CUT_RANGE -> editCutStartIdx
                TrackEditTool.MOVE_VERTEX -> editSelectedVertexIndex
                else -> null
            } ?: return null
            val pt = editTrackDraftPoints.getOrNull(idx) ?: return null
            return pt.latitude to pt.longitude
        }

    val editCutPreviewCoords: List<Pair<Double, Double>>
        get() {
            val a = editCutStartIdx ?: return emptyList()
            val b = editCutEndIdx ?: return emptyList()
            val lo = minOf(a, b).coerceIn(0, (editTrackDraftPoints.size - 1).coerceAtLeast(0))
            val hi = maxOf(a, b).coerceIn(0, (editTrackDraftPoints.size - 1).coerceAtLeast(0))
            if (hi <= lo || editTrackDraftPoints.size < 2) return emptyList()
            return editTrackDraftPoints.subList(lo, hi + 1).map { it.latitude to it.longitude }
        }

    val editCutCount: Int
        get() {
            val a = editCutStartIdx ?: return 0
            val b = editCutEndIdx ?: return 0
            return (kotlin.math.abs(b - a) - 1).coerceAtLeast(0)
        }
}

sealed interface UiCommand {
    data object RequestPermissions : UiCommand
    data object RequestBluetoothPermissions : UiCommand
    data object RequestHealthConnectPermissions : UiCommand
    data class ShowMessage(val text: String) : UiCommand
}

class VoltTrackViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoltTrackApp
    private val repo = app.repository
    private val coordinator = app.coordinator
    private val mediaMonitor = app.mediaMonitor
    private val heartRateManager = app.heartRateManager
    private val offlineMapManager = app.offlineMapManager

    private val _uiState = MutableStateFlow(VoltTrackUiState())
    val uiState: StateFlow<VoltTrackUiState> = _uiState.asStateFlow()

    private val _commands = MutableSharedFlow<UiCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<UiCommand> = _commands.asSharedFlow()

    private val daylightTick = MutableStateFlow(System.currentTimeMillis())
    private var placeSearchJob: Job? = null
    private var replayJob: Job? = null
    private var replayElapsedMs: Long = 0L
    private var replayPrecomputedDists: DoubleArray? = null
    private val editUndoStack = ArrayDeque<Pair<List<LiveTrackPoint>, List<Pair<Double, Double>>>>()

    init {
        offlineMapManager.refreshRegions()
        refreshWatchIntegrations()
        _uiState.update {
            it.copy(
                recentSearchDestinations = RecentNavDestinations.load(app),
                seenFeatureIds = FeatureBadgeTracker.loadSeen(app)
            )
        }

        val autoCheck = GitHubUpdateChecker.isAutoCheckEnabled(app)
        _uiState.update { it.copy(autoUpdateEnabled = autoCheck) }
        if (GitHubUpdateChecker.shouldRunDailyAutoCheck(app)) {
            checkForUpdates(manual = false)
        }

        viewModelScope.launch {
            while (isActive) {
                delay(60_000L)
                daylightTick.value = System.currentTimeMillis()
            }
        }

        viewModelScope.launch {
            val pending = coordinator.findUnfinishedRide()
            if (pending != null) {
                _uiState.update {
                    it.copy(
                        recoveryCandidateRide = pending.first,
                        recoveryCandidatePointsCount = pending.second
                    )
                }
            }
        }

        viewModelScope.launch {
            repo.allTrackPlaysFlow.collect { plays ->
                _uiState.update { it.copy(allTrackPlays = plays) }
            }
        }

        viewModelScope.launch {
            repo.freezeZonesFlow.collect { zones ->
                _uiState.update {
                    it.copy(
                        freezeZones = zones,
                        mapFreezeZones = zones.filter { z -> z.enabled }.map { z ->
                            MapPrivacyZoneCircle(z.id, z.name, z.latitude, z.longitude, z.radiusMeters)
                        }
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                combine(
                    coordinator.telemetry,
                    repo.profileFlow,
                    repo.ridesFlow,
                    repo.maintenanceItemsFlow,
                    repo.privacyZonesFlow
                ) { telemetry, profile, rides, maintenance, zones ->
                    Triple(Pair(telemetry, profile), Pair(rides, maintenance), zones)
                },
                daylightTick
            ) { bundle, nowMs ->
                val telemetry = bundle.first.first
                val profile = bundle.first.second
                val rides = bundle.second.first
                val maintenance = bundle.second.second
                val zones = bundle.third

                val avgWhPerKm = BatteryCalculator.averageHistoricalWhPerKm(rides)
                val activeV = telemetry.startVoltage ?: profile.lastKnownVoltage
                val rangeKm = BatteryCalculator.estimateRemainingRangeKm(activeV, profile, avgWhPerKm)

                val pos = telemetry.currentPosition
                val lat = pos?.latitude ?: _uiState.value.mapCenterLat
                val lng = pos?.longitude ?: _uiState.value.mapCenterLng
                val solar = SolarTimeHelper.computeSolarInfo(lat, lng, nowMs)
                val effectiveMapStyle = if (profile.autoMapDayNight) {
                    MapStyleOption.fromId(if (solar.isDaylight) profile.dayMapStyleId else profile.nightMapStyleId)
                } else {
                    MapStyleOption.fromId(profile.mapStyleId)
                }
                val solarLabel = if (solar.isDaylight) {
                    "Сейчас: день · закат ${solar.sunsetLabel} (восход ${solar.sunriseLabel})"
                } else {
                    "Сейчас: ночь · восход ${solar.sunriseLabel} (закат ${solar.sunsetLabel})"
                }

                // Auto-advance lightweight navigator step when rider approaches next maneuver point
                var nextNavStep = _uiState.value.activeNavStepIndex
                val activeRoute = _uiState.value.activeNavRoute
                if (activeRoute != null && pos != null && nextNavStep < activeRoute.steps.lastIndex) {
                    val targetStep = activeRoute.steps[nextNavStep + 1]
                    val distToNext = SpeedGradientBuilder.haversineMeters(
                        pos.latitude, pos.longitude,
                        targetStep.maneuverLat, targetStep.maneuverLng
                    )
                    if (distToNext < 25.0) {
                        nextNavStep += 1
                    }
                }

                _uiState.value.copy(
                    telemetry = telemetry,
                    profile = profile,
                    mapStyle = effectiveMapStyle,
                    solarStatusLabel = solarLabel,
                    activeNavStepIndex = nextNavStep,
                    themePreset = AppThemePreset.fromId(profile.themeId),
                    dashStyle = DashStyle.fromId(profile.dashStyleId),
                    pinnedHudActions = HudAction.parsePinned(profile.pinnedHudActions),
                    riderMarkerStyle = RiderMarkerStyle.fromId(profile.riderMarkerStyleId),
                    rides = rides,
                    maintenanceItems = maintenance,
                    privacyZones = zones,
                    mapPrivacyZones = zones.filter { it.enabled }.map {
                        MapPrivacyZoneCircle(it.id, it.name, it.latitude, it.longitude, it.radiusMeters)
                    },
                    estimatedRangeKm = rangeKm
                )
            }.collect { next ->
                _uiState.value = next
            }
        }

        viewModelScope.launch {
            repo.totalOdometerKmFlow.collect { odo ->
                _uiState.update { it.copy(totalOdometerKm = odo) }
            }
        }

        viewModelScope.launch {
            offlineMapManager.uiState.collect { offline ->
                _uiState.update { it.copy(offlineMapState = offline) }
            }
        }

        viewModelScope.launch {
            mediaMonitor.nowPlaying.collect { np ->
                _uiState.update { it.copy(nowPlaying = np) }
            }
        }

        viewModelScope.launch {
            heartRateManager.state.collect { hr ->
                _uiState.update { it.copy(heartRateState = hr) }
            }
        }

        viewModelScope.launch {
            coordinator.events.collect { event ->
                when (event) {
                    SessionEvent.RequestLocationPermission -> _commands.tryEmit(UiCommand.RequestPermissions)
                    is SessionEvent.ShowFinishVoltageModal -> {
                        val lastV = _uiState.value.profile.lastKnownVoltage
                        _uiState.update {
                            it.copy(
                                voltageModal = VoltageModalRequest(
                                    purpose = VoltageModalPurpose.FINISH_RIDE,
                                    initialVoltage = lastV,
                                    startVoltageForFinish = event.startVoltage,
                                    distanceMetersForFinish = event.distanceMeters
                                )
                            )
                        }
                    }
                    is SessionEvent.ShowCrashAlert -> {
                        _uiState.update {
                            it.copy(
                                activeCrashAlert = CrashAlertRequest(
                                    event = event.event,
                                    latitude = event.latitude,
                                    longitude = event.longitude,
                                    rideId = event.rideId
                                )
                            )
                        }
                    }
                    is SessionEvent.ShowToast -> _commands.tryEmit(UiCommand.ShowMessage(event.message))
                }
            }
        }
    }

    fun onForegroundStarted() {
        mediaMonitor.refreshPermissionState()
        coordinator.startForegroundLocationPreview()
        refreshWatchIntegrations()
        val st = _uiState.value
        val pos = st.telemetry.currentPosition
        coordinator.refreshWeatherIfStale(pos?.latitude ?: st.mapCenterLat, pos?.longitude ?: st.mapCenterLng)
    }

    fun refreshWatchIntegrations() {
        val miInstalled = MiFitnessCompanion.isInstalled(app)
        val hcAvailable = HealthConnectHrSync.isAvailable(app)
        heartRateManager.refreshBondedDevices()
        _uiState.update {
            it.copy(
                isMiFitnessInstalled = miInstalled,
                isHealthConnectAvailable = hcAvailable
            )
        }
        viewModelScope.launch {
            val hasHrPerm = if (hcAvailable) HealthConnectHrSync.hasHeartRatePermission(app) else false
            _uiState.update { it.copy(hasHealthConnectHrPermission = hasHrPerm) }
        }
    }

    fun toggleAutoLaunchMiFitness(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(autoLaunchMiFitness = enabled) }
        }
    }

    fun launchMiFitnessWorkout() {
        val result = MiFitnessCompanion.launchWorkout(app)
        _commands.tryEmit(UiCommand.ShowMessage(result.message))
    }

    fun requestHealthConnectPermission() {
        if (!HealthConnectHrSync.isAvailable(app)) {
            _commands.tryEmit(UiCommand.ShowMessage("Health Connect недоступен на этом устройстве"))
            return
        }
        _commands.tryEmit(UiCommand.RequestHealthConnectPermissions)
    }

    fun onHealthConnectPermissionResult(granted: Set<String>) {
        val ok = granted.containsAll(HealthConnectHrSync.READ_HR_PERMISSIONS)
        _uiState.update { it.copy(hasHealthConnectHrPermission = ok) }
        _commands.tryEmit(
            UiCommand.ShowMessage(
                if (ok) "Health Connect подключён" else "Нет доступа к пульсу в Health Connect"
            )
        )
    }

    fun syncInspectedRideHeartRateFromHealthConnect() {
        val ride = _uiState.value.inspectedRide ?: return
        if (!HealthConnectHrSync.isAvailable(app)) {
            _commands.tryEmit(UiCommand.ShowMessage("Health Connect недоступен"))
            return
        }
        viewModelScope.launch {
            if (!HealthConnectHrSync.hasHeartRatePermission(app)) {
                _uiState.update { it.copy(hasHealthConnectHrPermission = false) }
                _commands.tryEmit(UiCommand.RequestHealthConnectPermissions)
                return@launch
            }
            _uiState.update { it.copy(isSyncingHealthConnectHr = true, hasHealthConnectHrPermission = true) }
            try {
                val endMs = ride.endedAtMs ?: System.currentTimeMillis()
                val samples = HealthConnectHrSync.readHeartRateSamples(app, ride.startedAtMs, endMs)
                if (samples.isEmpty()) {
                    _uiState.update { it.copy(isSyncingHealthConnectHr = false) }
                    _commands.tryEmit(
                        UiCommand.ShowMessage("За это время пульс не найден. Проверьте синхронизацию Mi Fitness → Health Connect.")
                    )
                    return@launch
                }
                val rawPoints = repo.getTrackPointsForRide(ride.id)
                val merge = HeartRateTrackMerger.merge(rawPoints, samples)
                repo.saveSyncedHeartRate(ride.id, merge.updatedPoints, merge.avgBpm, merge.maxBpm)
                _uiState.update { state ->
                    if (state.inspectedRide?.id == ride.id) {
                        state.copy(
                            inspectedRide = state.inspectedRide.copy(
                                avgHeartRateBpm = merge.avgBpm,
                                maxHeartRateBpm = merge.maxBpm
                            ),
                            inspectedRawPoints = merge.updatedPoints,
                            isSyncingHealthConnectHr = false
                        )
                    } else {
                        state.copy(isSyncingHealthConnectHr = false)
                    }
                }
                _commands.tryEmit(
                    UiCommand.ShowMessage(
                        "Пульс подтянут: ср ${merge.avgBpm ?: "—"} / макс ${merge.maxBpm ?: "—"} bpm (${samples.size} зам.)"
                    )
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(isSyncingHealthConnectHr = false) }
                _commands.tryEmit(UiCommand.ShowMessage("Ошибка Health Connect: ${e.localizedMessage ?: "неизвестно"}"))
            }
        }
    }

    fun onForegroundStopped() {
        coordinator.stopForegroundLocationPreview()
    }

    fun mediaPrev() = mediaMonitor.skipPrevious()
    fun mediaPlayPause() = mediaMonitor.togglePlayPause()
    fun mediaNext() = mediaMonitor.skipNext()
    fun mediaSeekTo(positionMs: Long) = mediaMonitor.seekTo(positionMs)
    fun mediaSeekByDelta(deltaMs: Long) = mediaMonitor.seekByDelta(deltaMs)
    fun mediaSetVolume(level: Int) = mediaMonitor.setMediaVolume(level)
    fun mediaAdjustVolume(delta: Int) = mediaMonitor.adjustMediaVolume(delta)
    fun mediaToggleMute() = mediaMonitor.toggleMute()
    fun mediaSelectSession(pkg: String) = mediaMonitor.selectSessionPackage(pkg)
    fun openMusicApp() = mediaMonitor.openSourcePlayerApp(app)
    fun setMusicPlayerExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isMusicPlayerExpanded = expanded) }
    }

    fun setMapStyle(option: MapStyleOption) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(mapStyleId = option.id) }
        }
    }

    fun setThemePreset(preset: AppThemePreset) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(themeId = preset.id, accentId = preset.id) }
        }
    }

    fun setDashStyle(style: DashStyle) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(dashStyleId = style.id) }
        }
    }

    fun cycleDashStyle() {
        setDashStyle(_uiState.value.dashStyle.next())
    }

    fun setDashMaxSpeedKmh(maxSpeedKmh: Float) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(dashMaxSpeedKmh = maxSpeedKmh.coerceIn(25f, 120f)) }
        }
    }

    fun setSpeedWarningKmh(warningKmh: Float) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(speedWarningKmh = warningKmh.coerceIn(0f, 120f)) }
        }
    }

    fun toggleHeatmap() {
        val next = !_uiState.value.showHeatmap
        _uiState.update { it.copy(showHeatmap = next) }
        if (next) {
            viewModelScope.launch {
                val tracks = repo.getHeatmapTracks()
                _uiState.update { it.copy(heatmapTracks = tracks) }
                if (tracks.isEmpty()) {
                    _commands.tryEmit(UiCommand.ShowMessage("Нет завершённых реальных поездок для теплокарты"))
                }
            }
        }
    }

    fun importGpxGuideXml(name: String, xml: String) {
        val points = GpxParser.parse(xml)
        if (points.size < 2) {
            _commands.tryEmit(UiCommand.ShowMessage("GPX не содержит достаточно точек трека"))
            return
        }
        _uiState.update {
            it.copy(
                gpxGuideName = name.removeSuffix(".gpx"),
                gpxGuidePoints = points
            )
        }
        _commands.tryEmit(UiCommand.ShowMessage("GPX загружен (${points.size} тчк)"))
    }

    fun clearGpxGuide() {
        _uiState.update { it.copy(gpxGuideName = null, gpxGuidePoints = emptyList()) }
    }

    suspend fun buildFullBackupJson(): String = VoltBackupManager.exportToJson(repo)

    fun importFullBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                VoltBackupManager.importFromJson(repo, rawJson)
            }.onSuccess { summary ->
                _commands.tryEmit(UiCommand.ShowMessage(summary))
            }.onFailure { err ->
                _commands.tryEmit(UiCommand.ShowMessage("Ошибка импорта: ${err.localizedMessage ?: "неверный JSON"}"))
            }
        }
    }

    fun resumeRecoveredRide() {
        val ride = _uiState.value.recoveryCandidateRide ?: return
        _uiState.update { it.copy(recoveryCandidateRide = null, recoveryCandidatePointsCount = 0) }
        coordinator.resumeRecoveredRide(ride)
    }

    fun finalizeRecoveredRide() {
        val ride = _uiState.value.recoveryCandidateRide ?: return
        _uiState.update { it.copy(recoveryCandidateRide = null, recoveryCandidatePointsCount = 0) }
        coordinator.finalizeRecoveredRide(ride)
    }

    fun discardRecoveredRide() {
        val ride = _uiState.value.recoveryCandidateRide ?: return
        _uiState.update { it.copy(recoveryCandidateRide = null, recoveryCandidatePointsCount = 0) }
        coordinator.discardRecoveredRide(ride.id)
    }

    fun onScrubFractionChange(fraction: Float?) {
        val pts = _uiState.value.inspectedDisplayPoints
        val focusPt = if (fraction != null && pts.isNotEmpty()) {
            val idx = (fraction * (pts.size - 1)).toInt().coerceIn(0, pts.size - 1)
            pts[idx]
        } else null
        _uiState.update {
            it.copy(
                inspectedScrubFraction = fraction,
                inspectedFocusPoint = focusPt
            )
        }
    }

    fun focusTrackPlayOnMap(play: RideTrackPlayEntity) {
        val lat = play.latitude ?: return
        val lng = play.longitude ?: return
        val focus = LiveTrackPoint(
            timestampMs = play.startedAtMs,
            latitude = lat,
            longitude = lng,
            altitudeMeters = 0.0,
            speedKmh = 0f,
            smoothedSpeedKmh = 0f,
            bearingDeg = 0f,
            accuracyMeters = 5f
        )
        _uiState.update {
            it.copy(
                inspectedFocusPoint = focus,
                focusCameraNonce = it.focusCameraNonce + 1
            )
        }
    }

    fun updateInspectedRideMeta(title: String, notes: String) {
        val ride = _uiState.value.inspectedRide ?: return
        viewModelScope.launch {
            repo.updateRideMeta(ride.id, title, notes)
            _uiState.update { st ->
                if (st.inspectedRide?.id == ride.id) {
                    st.copy(inspectedRide = st.inspectedRide.copy(title = title.trim(), notes = notes.trim()))
                } else st
            }
            _commands.tryEmit(UiCommand.ShowMessage("Поездка обновлена"))
        }
    }

    fun shareInspectedPngCard() {
        val st = _uiState.value
        val ride = st.inspectedRide ?: return
        val accentInt = st.themePreset.palette.accent.toArgb()
        viewModelScope.launch {
            val basePts = if (st.useMatchedTrackForInspection && st.inspectedMatchedPoints.size >= 2) {
                st.inspectedMatchedPoints
            } else {
                st.inspectedRawPoints
            }
            val zones = repo.getEnabledPrivacyZones()
            val trim = PrivacyTrimmer.trimTrackWithStats(basePts, zones)
            val trimmedTotal = trim.trimmedStartCount + trim.trimmedEndCount
            val cardPts = if (trim.points.size >= 2) trim.points else basePts
            runCatching {
                RideShareCardGenerator.shareRideCard(
                    context = app,
                    ride = ride,
                    points = cardPts,
                    trackPlays = st.inspectedTrackPlays,
                    accentColorInt = accentInt
                )
                if (trimmedTotal > 0) {
                    _commands.tryEmit(UiCommand.ShowMessage("Карточка PNG: скрыто $trimmedTotal тчк в приватной зоне"))
                }
            }.onFailure { err ->
                _commands.tryEmit(UiCommand.ShowMessage("Ошибка генерации PNG: ${err.localizedMessage ?: "неизвестно"}"))
            }
        }
    }

    fun toggleShowBatteryMetrics(show: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(showBatteryMetrics = show) }
        }
    }

    fun toggle3dBuildings(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(enable3dBuildings = enabled) }
        }
        _uiState.update { it.copy(is3dTiltActive = enabled, tilt3dNonce = it.tilt3dNonce + 1) }
    }

    fun toggle3dTilt() {
        _uiState.update { st ->
            val next = !st.is3dTiltActive
            st.copy(is3dTiltActive = next, tilt3dNonce = st.tilt3dNonce + 1)
        }
    }

    fun onTiltChangedFromMap(tilted: Boolean) {
        _uiState.update { st ->
            if (st.is3dTiltActive != tilted) st.copy(is3dTiltActive = tilted) else st
        }
    }

    fun toggleAutoMapDayNight(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(autoMapDayNight = enabled) }
        }
        daylightTick.value = System.currentTimeMillis()
    }

    fun setDayMapStyle(option: MapStyleOption) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(dayMapStyleId = option.id) }
        }
    }

    fun setNightMapStyle(option: MapStyleOption) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(nightMapStyleId = option.id) }
        }
    }

    fun toggleCompactPinnedHud(compact: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(compactPinnedHud = compact) }
        }
    }

    fun toggleTrafficLayer(enabled: Boolean) {
        val profile = _uiState.value.profile
        if (enabled && profile.mapEngineId == "maplibre" && profile.yandexMapKitApiKey.isNotBlank()) {
            viewModelScope.launch {
                repo.updateProfile { it.copy(mapEngineId = "yandex", showTrafficLayer = true) }
            }
            _commands.tryEmit(UiCommand.ShowMessage("Включены Яндекс Карты с живыми пробками"))
            return
        }
        viewModelScope.launch {
            repo.updateProfile { it.copy(showTrafficLayer = enabled) }
        }
        if (enabled && profile.mapEngineId == "maplibre") {
            _commands.tryEmit(
                UiCommand.ShowMessage("Показаны магистрали OSM. Для живых пробок РФ включите «Яндекс Карты» в Настройках.")
            )
        }
    }

    fun setMapEngine(engineId: String) {
        val profile = _uiState.value.profile
        if (engineId == "yandex" && profile.yandexMapKitApiKey.isBlank()) {
            _commands.tryEmit(UiCommand.ShowMessage("Вставьте бесплатный ключ Yandex MapKit API в Настройках"))
            return
        }
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    mapEngineId = engineId,
                    showTrafficLayer = if (engineId == "yandex") true else it.showTrafficLayer
                )
            }
        }
        if (engineId == "maplibre") {
            _uiState.update { it.copy(yandexTrafficLevel = null) }
        }
    }

    fun saveYandexMapKitApiKey(key: String) {
        val clean = key.trim()
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    yandexMapKitApiKey = clean,
                    mapEngineId = if (clean.isNotEmpty()) "yandex" else "maplibre",
                    showTrafficLayer = if (clean.isNotEmpty()) true else it.showTrafficLayer
                )
            }
        }
        if (clean.isEmpty()) {
            _uiState.update { it.copy(yandexTrafficLevel = null) }
        }
    }

    fun onYandexTrafficLevelChanged(level: Int?) {
        _uiState.update { st ->
            if (st.yandexTrafficLevel != level) st.copy(yandexTrafficLevel = level) else st
        }
    }

    fun fallbackToMapLibre(reason: String) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(mapEngineId = "maplibre") }
        }
        _uiState.update { it.copy(yandexTrafficLevel = null) }
        _commands.tryEmit(UiCommand.ShowMessage(reason))
    }

    fun saveYandexWeatherApiKey(key: String) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(yandexWeatherApiKey = key.trim()) }
        }
        refreshWeatherNow()
    }

    fun setRouteSearchOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isRouteSearchOpen = open,
                pendingLongPressTarget = if (open) null else it.pendingLongPressTarget
            )
        }
    }

    fun updateRouteSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                routeSearchQuery = query,
                routeSearchResults = if (query.isBlank()) emptyList() else it.routeSearchResults
            )
        }
        placeSearchJob?.cancel()
        if (query.trim().length >= 3) {
            placeSearchJob = viewModelScope.launch {
                delay(350L)
                searchPlaces(silentIfEmpty = true)
            }
        }
    }

    fun searchPlaces(silentIfEmpty: Boolean = false) {
        val st = _uiState.value
        val q = st.routeSearchQuery.trim()
        if (q.length < 2) return
        val pos = st.telemetry.currentPosition
        val lat = pos?.latitude ?: st.mapCenterLat
        val lng = pos?.longitude ?: st.mapCenterLng
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingPlaces = true) }
            val results = OsrmRoutePlanner.searchPlaces(q, lat, lng)
            if (_uiState.value.routeSearchQuery.trim() == q) {
                _uiState.update { it.copy(routeSearchResults = results, isSearchingPlaces = false) }
            } else {
                _uiState.update { it.copy(isSearchingPlaces = false) }
            }
            if (!silentIfEmpty && results.isEmpty()) {
                _commands.tryEmit(UiCommand.ShowMessage("Ничего не найдено — попробуйте уточнить адрес"))
            }
        }
    }

    fun onMapLongClick(lat: Double, lng: Double) {
        if (_uiState.value.isPickingPrivacyZone || _uiState.value.isPickingFreezeZone || _uiState.value.isEditingTrack || _uiState.value.isReplayingRide) return
        _uiState.update { it.copy(pendingLongPressTarget = lat to lng) }
    }

    fun onMapTap(lat: Double, lng: Double) {
        val st = _uiState.value
        when {
            st.isEditingTrack -> onTrackEditMapTap(lat, lng)
            st.isPickingPrivacyZone || st.isPickingFreezeZone -> {
                _uiState.update {
                    it.copy(
                        zoneFocusTarget = lat to lng,
                        zoneFocusNonce = it.zoneFocusNonce + 1,
                        mapCenterLat = lat,
                        mapCenterLng = lng
                    )
                }
            }
        }
    }

    fun dismissLongPressTarget() {
        _uiState.update { it.copy(pendingLongPressTarget = null) }
    }

    fun buildRouteTo(destLat: Double, destLng: Double, label: String, subtitle: String = "") {
        val st = _uiState.value
        val pos = st.telemetry.currentPosition
        val fromLat = pos?.latitude ?: st.mapCenterLat
        val fromLng = pos?.longitude ?: st.mapCenterLng
        if (label != "Точка на карте") {
            val saved = RecentNavDestinations.save(
                app,
                GeoSearchResult(displayName = label, subtitle = subtitle, lat = destLat, lng = destLng)
            )
            _uiState.update { it.copy(recentSearchDestinations = saved) }
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBuildingRoute = true,
                    isRouteSearchOpen = false,
                    pendingLongPressTarget = null
                )
            }
            val result = OsrmRoutePlanner.buildRouteAlternatives(fromLat, fromLng, destLat, destLng, label)
            result.onSuccess { options ->
                _uiState.update {
                    it.copy(
                        isBuildingRoute = false,
                        navRouteOptions = options,
                        selectedNavRouteIndex = 0,
                        isSelectingNavRoute = options.size > 1,
                        activeNavRoute = options.first(),
                        activeNavStepIndex = 0,
                        navBoundsNonce = it.navBoundsNonce + 1
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBuildingRoute = false) }
                _commands.tryEmit(UiCommand.ShowMessage("Ошибка маршрута: ${err.localizedMessage ?: "нет связи"}"))
            }
        }
    }

    fun selectNavRouteOption(index: Int) {
        _uiState.update { st ->
            val opt = st.navRouteOptions.getOrNull(index) ?: return@update st
            st.copy(
                selectedNavRouteIndex = index,
                activeNavRoute = opt,
                activeNavStepIndex = 0
            )
        }
    }

    fun confirmSelectedNavRoute() {
        _uiState.update { it.copy(isSelectingNavRoute = false) }
    }

    fun openNavRouteSelector() {
        _uiState.update { it.copy(isSelectingNavRoute = true, navBoundsNonce = it.navBoundsNonce + 1) }
    }

    fun clearActiveRoute() {
        _uiState.update {
            it.copy(
                navRouteOptions = emptyList(),
                selectedNavRouteIndex = 0,
                isSelectingNavRoute = false,
                activeNavRoute = null,
                activeNavStepIndex = 0
            )
        }
    }

    // --- Expanded Charts Inspector ---
    fun openExpandedCharts(initialTab: ExpandedChartTab = ExpandedChartTab.OVERVIEW) {
        _uiState.update { it.copy(isExpandedChartsOpen = true, expandedChartsInitialTab = initialTab) }
    }

    fun closeExpandedCharts() {
        _uiState.update { it.copy(isExpandedChartsOpen = false) }
    }

    // --- Track Waypoint Editor ---
    fun startTrackEditing() {
        val st = _uiState.value
        if (st.inspectedRide == null || st.inspectedRawPoints.isEmpty()) return
        closeRideReplay()
        editUndoStack.clear()
        _uiState.update {
            it.copy(
                isEditingTrack = true,
                useMatchedTrackForInspection = false,
                editTrackDraftPoints = st.inspectedRawPoints,
                editAddedWaypoints = emptyList(),
                editUndoStackSize = 0,
                editSelectedVertexIndex = null,
                editCutStartIdx = null,
                editCutEndIdx = null,
                editToolMode = TrackEditTool.CUT_RANGE
            )
        }
    }

    fun setTrackEditTool(tool: TrackEditTool) {
        _uiState.update {
            it.copy(
                editToolMode = tool,
                editSelectedVertexIndex = null,
                editCutStartIdx = null,
                editCutEndIdx = null
            )
        }
    }

    fun onTrackEditMapTap(lat: Double, lng: Double) {
        val st = _uiState.value
        if (!st.isEditingTrack) return
        val current = st.editTrackDraftPoints
        val added = st.editAddedWaypoints

        when (st.editToolMode) {
            TrackEditTool.CUT_RANGE -> {
                val hit = TrackEditorEngine.findNearestVertexIndex(current, lat, lng, maxRadiusMeters = 45.0)
                if (hit == null) {
                    _commands.tryEmit(UiCommand.ShowMessage("Приблизьте карту и нажмите ближе к линии трека"))
                    return
                }
                val startIdx = st.editCutStartIdx
                val endIdx = st.editCutEndIdx
                when {
                    startIdx == null || endIdx != null -> {
                        _uiState.update { it.copy(editCutStartIdx = hit, editCutEndIdx = null) }
                    }
                    kotlin.math.abs(hit - startIdx) <= 1 -> {
                        _commands.tryEmit(UiCommand.ShowMessage("Выберите точку дальше по треку (через выброс)"))
                    }
                    else -> {
                        _uiState.update { it.copy(editCutEndIdx = hit) }
                    }
                }
            }
            TrackEditTool.MOVE_VERTEX -> {
                val selected = st.editSelectedVertexIndex
                if (selected == null) {
                    val hit = TrackEditorEngine.findNearestVertexIndex(current, lat, lng, maxRadiusMeters = 45.0)
                    if (hit != null) {
                        _uiState.update { it.copy(editSelectedVertexIndex = hit) }
                    } else {
                        _commands.tryEmit(UiCommand.ShowMessage("Нажмите ближе к точке трека"))
                    }
                } else {
                    pushEditUndo(current, added)
                    val updated = TrackEditorEngine.moveVertex(current, selected, lat, lng)
                    _uiState.update {
                        it.copy(
                            editTrackDraftPoints = updated,
                            editUndoStackSize = editUndoStack.size,
                            editSelectedVertexIndex = null
                        )
                    }
                }
            }
            TrackEditTool.ADD_AUTO -> {
                pushEditUndo(current, added)
                val (updated, insertedIdx) = TrackEditorEngine.insertWaypointAtBestSegment(current, lat, lng)
                _uiState.update {
                    it.copy(
                        editTrackDraftPoints = updated,
                        editAddedWaypoints = added + (lat to lng),
                        editUndoStackSize = editUndoStack.size,
                        editSelectedVertexIndex = insertedIdx
                    )
                }
            }
            TrackEditTool.DELETE_NEAREST -> {
                val (updated, removed) = TrackEditorEngine.removeNearestPoint(current, lat, lng, maxRadiusMeters = 28.0)
                if (removed) {
                    pushEditUndo(current, added)
                    val remainingAdded = added.filterNot { (aLat, aLng) ->
                        SpeedGradientBuilder.haversineMeters(aLat, aLng, lat, lng) <= 28.0
                    }
                    _uiState.update {
                        it.copy(
                            editTrackDraftPoints = updated,
                            editAddedWaypoints = remainingAdded,
                            editUndoStackSize = editUndoStack.size,
                            editSelectedVertexIndex = null
                        )
                    }
                } else {
                    _commands.tryEmit(UiCommand.ShowMessage("Нет точки рядом (28 м) — приблизьте карту"))
                }
            }
        }
    }

    fun confirmCutRange() {
        val st = _uiState.value
        val a = st.editCutStartIdx ?: return
        val b = st.editCutEndIdx ?: return
        val (updated, removed) = TrackEditorEngine.cutRange(st.editTrackDraftPoints, a, b)
        if (removed <= 0) {
            _commands.tryEmit(UiCommand.ShowMessage("Нечего вырезать — выберите диапазон шире"))
            return
        }
        pushEditUndo(st.editTrackDraftPoints, st.editAddedWaypoints)
        _uiState.update {
            it.copy(
                editTrackDraftPoints = updated,
                editUndoStackSize = editUndoStack.size,
                editCutStartIdx = null,
                editCutEndIdx = null
            )
        }
        _commands.tryEmit(UiCommand.ShowMessage("Вырезано $removed тчк"))
    }

    fun autoCleanEditorArtifacts() {
        val st = _uiState.value
        if (!st.isEditingTrack) return
        val (cleaned, removed) = TrackSpikeCleaner.cleanSpikes(st.editTrackDraftPoints)
        if (removed <= 0) {
            _commands.tryEmit(UiCommand.ShowMessage("Явных игл и выбросов не найдено"))
            return
        }
        pushEditUndo(st.editTrackDraftPoints, st.editAddedWaypoints)
        _uiState.update {
            it.copy(
                editTrackDraftPoints = cleaned,
                editUndoStackSize = editUndoStack.size,
                editCutStartIdx = null,
                editCutEndIdx = null,
                editSelectedVertexIndex = null
            )
        }
        _commands.tryEmit(UiCommand.ShowMessage("Авто-очистка: убрано $removed тчк (можно «Назад»)"))
    }

    fun cleanInspectedRideArtifactsOffline() {
        val st = _uiState.value
        val ride = st.inspectedRide ?: return
        val raw = st.inspectedRawPoints
        if (raw.size < 3) {
            _commands.tryEmit(UiCommand.ShowMessage("Слишком короткий трек для очистки"))
            return
        }
        val (cleaned, removed) = TrackSpikeCleaner.cleanSpikes(raw)
        if (removed <= 0) {
            _commands.tryEmit(UiCommand.ShowMessage("Явных GPS-артефактов не найдено"))
            return
        }
        viewModelScope.launch {
            val updatedRide = TrackEditorEngine.recomputeRideStats(ride, cleaned)
            repo.replaceRideTrackPoints(updatedRide, cleaned)
            _uiState.update { cur ->
                if (cur.inspectedRide?.id == ride.id) {
                    cur.copy(
                        inspectedRide = updatedRide,
                        inspectedRawPoints = cleaned,
                        inspectedMatchedPoints = emptyList(),
                        useMatchedTrackForInspection = false
                    )
                } else cur
            }
            _commands.tryEmit(
                UiCommand.ShowMessage(
                    "Убрано $removed сбойных тчк (${Formatters.distanceKm(updatedRide.distanceMeters)} км · макс ${Formatters.speedKmh(updatedRide.maxSpeedKmh)} км/ч)"
                )
            )
        }
    }

    fun addWaypointAtMapCenter() {
        val st = _uiState.value
        onTrackEditMapTap(st.mapCenterLat, st.mapCenterLng)
    }

    private fun pushEditUndo(points: List<LiveTrackPoint>, added: List<Pair<Double, Double>>) {
        if (editUndoStack.size >= 30) {
            editUndoStack.removeFirst()
        }
        editUndoStack.addLast(points to added)
    }

    fun undoTrackEdit() {
        if (editUndoStack.isEmpty()) return
        val (prevPts, prevAdded) = editUndoStack.removeLast()
        _uiState.update {
            it.copy(
                editTrackDraftPoints = prevPts,
                editAddedWaypoints = prevAdded,
                editUndoStackSize = editUndoStack.size,
                editSelectedVertexIndex = null,
                editCutStartIdx = null,
                editCutEndIdx = null
            )
        }
    }

    fun cancelTrackEditing() {
        editUndoStack.clear()
        _uiState.update {
            it.copy(
                isEditingTrack = false,
                editTrackDraftPoints = emptyList(),
                editAddedWaypoints = emptyList(),
                editUndoStackSize = 0,
                editSelectedVertexIndex = null,
                editCutStartIdx = null,
                editCutEndIdx = null
            )
        }
    }

    fun saveTrackEdits() {
        val st = _uiState.value
        val ride = st.inspectedRide ?: return
        val draft = st.editTrackDraftPoints
        if (draft.size < 2) {
            _commands.tryEmit(UiCommand.ShowMessage("Нужно минимум 2 точки в треке"))
            return
        }
        viewModelScope.launch {
            val smoothed = TrackEditorEngine.subdivideLongSegments(draft, maxSegmentMeters = 35.0)
            val updatedRide = TrackEditorEngine.recomputeRideStats(ride, smoothed)
            repo.replaceRideTrackPoints(updatedRide, smoothed)
            editUndoStack.clear()
            _uiState.update { cur ->
                if (cur.inspectedRide?.id == ride.id) {
                    cur.copy(
                        inspectedRide = updatedRide,
                        inspectedRawPoints = smoothed,
                        inspectedMatchedPoints = emptyList(),
                        useMatchedTrackForInspection = false,
                        isEditingTrack = false,
                        editTrackDraftPoints = emptyList(),
                        editAddedWaypoints = emptyList(),
                        editUndoStackSize = 0,
                        editSelectedVertexIndex = null,
                        editCutStartIdx = null,
                        editCutEndIdx = null
                    )
                } else cur
            }
            _commands.tryEmit(UiCommand.ShowMessage("Трек сохранён (${smoothed.size} тчк)"))
        }
    }

    // --- Animated Ride Replay ---
    fun openRideReplay() {
        val st = _uiState.value
        val pts = st.inspectedDisplayPoints
        if (pts.size < 2) {
            _commands.tryEmit(UiCommand.ShowMessage("Недостаточно точек для реплея"))
            return
        }
        replayJob?.cancel()
        replayElapsedMs = 0L
        replayPrecomputedDists = RideReplayEngine.cumulativeDistances(pts)
        val firstFrame = RideReplayEngine.sampleAtElapsed(pts, 0L, replayPrecomputedDists)
        _uiState.update {
            it.copy(
                isReplayingRide = true,
                isReplayPlaying = true,
                replayProgress = 0f,
                replayFollowCamera = true,
                replayFrame = firstFrame,
                inspectedScrubFraction = 0f,
                inspectedFocusPoint = firstFrame.point
            )
        }
        startReplayLoop()
    }

    fun toggleReplayPlayPause() {
        val st = _uiState.value
        if (!st.isReplayingRide) return
        if (st.isReplayPlaying) {
            replayJob?.cancel()
            replayJob = null
            _uiState.update { it.copy(isReplayPlaying = false) }
        } else {
            val pts = st.inspectedDisplayPoints
            val totalDur = RideReplayEngine.totalDurationMs(pts)
            if (replayElapsedMs >= totalDur) {
                replayElapsedMs = 0L
            }
            _uiState.update { it.copy(isReplayPlaying = true) }
            startReplayLoop()
        }
    }

    fun restartRideReplay() {
        val pts = _uiState.value.inspectedDisplayPoints
        if (pts.size < 2) return
        replayElapsedMs = 0L
        val frame = RideReplayEngine.sampleAtElapsed(pts, 0L, replayPrecomputedDists)
        _uiState.update {
            it.copy(
                replayProgress = 0f,
                replayFrame = frame,
                inspectedScrubFraction = 0f,
                inspectedFocusPoint = frame.point,
                isReplayPlaying = true
            )
        }
        startReplayLoop()
    }

    fun setReplaySpeed(multiplier: Float) {
        _uiState.update { it.copy(replaySpeedMultiplier = multiplier.coerceIn(0.5f, 100f)) }
    }

    fun seekRideReplay(fraction: Float) {
        val pts = _uiState.value.inspectedDisplayPoints
        if (pts.size < 2) return
        val totalDur = RideReplayEngine.totalDurationMs(pts).coerceAtLeast(1L)
        val clamped = fraction.coerceIn(0f, 1f)
        replayElapsedMs = (clamped * totalDur).toLong()
        val frame = RideReplayEngine.sampleAtElapsed(pts, replayElapsedMs, replayPrecomputedDists)
        _uiState.update {
            it.copy(
                replayProgress = frame.fraction,
                replayFrame = frame,
                inspectedScrubFraction = frame.fraction,
                inspectedFocusPoint = frame.point
            )
        }
    }

    fun toggleReplayFollowCamera(follow: Boolean) {
        _uiState.update { it.copy(replayFollowCamera = follow) }
    }

    fun closeRideReplay() {
        replayJob?.cancel()
        replayJob = null
        replayElapsedMs = 0L
        replayPrecomputedDists = null
        _uiState.update {
            it.copy(
                isReplayingRide = false,
                isReplayPlaying = false,
                replayProgress = 0f,
                replayFrame = null,
                inspectedFocusPoint = null
            )
        }
    }

    private fun startReplayLoop() {
        replayJob?.cancel()
        replayJob = viewModelScope.launch {
            var lastTickMs = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(33L)
                val st = _uiState.value
                if (!st.isReplayingRide || !st.isReplayPlaying) break
                val pts = st.inspectedDisplayPoints
                if (pts.size < 2) break
                val now = SystemClock.elapsedRealtime()
                val realDt = (now - lastTickMs).coerceIn(1L, 200L)
                lastTickMs = now
                val totalDur = RideReplayEngine.totalDurationMs(pts).coerceAtLeast(1L)
                replayElapsedMs = (replayElapsedMs + (realDt * st.replaySpeedMultiplier).toLong()).coerceAtMost(totalDur)
                val frame = RideReplayEngine.sampleAtElapsed(pts, replayElapsedMs, replayPrecomputedDists)
                val reachedEnd = replayElapsedMs >= totalDur
                _uiState.update {
                    it.copy(
                        replayProgress = frame.fraction,
                        replayFrame = frame,
                        inspectedScrubFraction = frame.fraction,
                        inspectedFocusPoint = frame.point,
                        isReplayPlaying = if (reachedEnd) false else it.isReplayPlaying
                    )
                }
                if (reachedEnd) break
            }
        }
    }

    fun toggleFestiveSnow(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(enableFestiveSnow = enabled) }
        }
    }

    fun togglePinnedHudAction(action: HudAction) {
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(pinnedHudActions = HudAction.togglePinned(it.pinnedHudActions, action))
            }
        }
    }

    fun setRiderMarkerStyle(style: RiderMarkerStyle) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(riderMarkerStyleId = style.id) }
        }
    }

    fun toggleRiderMarkerPulse(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(riderMarkerPulse = enabled) }
        }
    }

    fun toggleMotionEffects(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(enableMotionEffects = enabled) }
        }
    }

    fun setCustomMarkerPath(path: String) {
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(customMarkerPath = path, riderMarkerStyleId = RiderMarkerStyle.CUSTOM.id)
            }
            _uiState.update { it.copy(customMarkerNonce = it.customMarkerNonce + 1) }
        }
    }

    fun toggleDebugMode(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(debugModeEnabled = enabled, showDevMockButton = enabled) }
        }
    }

    fun setWeatherDetailOpen(open: Boolean) {
        _uiState.update { it.copy(isWeatherDetailOpen = open) }
        if (open) {
            refreshWeatherNow()
        }
    }

    fun refreshWeatherNow() {
        val st = _uiState.value
        val pos = st.telemetry.currentPosition
        val lat = pos?.latitude ?: st.mapCenterLat
        val lng = pos?.longitude ?: st.mapCenterLng
        _uiState.update { it.copy(isRefreshingWeather = true) }
        coordinator.refreshPreviewWeather(lat, lng, manual = true) {
            _uiState.update { it.copy(isRefreshingWeather = false) }
        }
    }

    fun resetGpsAntiSpoof() {
        coordinator.resetGpsAntiSpoofAnchor()
    }

    fun setPhoneMountMode(mode: String) {
        val clean = if (mode == "mount") "mount" else "pocket"
        viewModelScope.launch {
            repo.updateProfile { it.copy(phoneMountMode = clean) }
        }
        coordinator.sensorManager.setMountMode(clean)
    }

    fun calibratePhoneMount() {
        val ok = coordinator.sensorManager.calibrateMountNow()
        if (ok) {
            viewModelScope.launch {
                repo.updateProfile { it.copy(phoneMountMode = "mount") }
            }
            _commands.tryEmit(UiCommand.ShowMessage("0° откалиброван для крепления на руле"))
        } else {
            _commands.tryEmit(UiCommand.ShowMessage("Датчик ориентации ещё не готов — подождите пару секунд"))
        }
    }

    fun openFreezeZonePicker() {
        _uiState.update {
            it.copy(
                isPickingFreezeZone = true,
                sheetDetent = SheetDetent.PEEK,
                freezeZoneDraft = FreezeZoneDraft(),
                cameraMode = CameraMode.FREE
            )
        }
    }

    fun editFreezeZone(zone: FreezeZoneEntity) {
        _uiState.update {
            it.copy(
                isPickingFreezeZone = true,
                sheetDetent = SheetDetent.PEEK,
                freezeZoneDraft = FreezeZoneDraft(
                    editingZoneId = zone.id,
                    name = zone.name,
                    radiusMeters = zone.radiusMeters
                ),
                zoneFocusTarget = zone.latitude to zone.longitude,
                zoneFocusNonce = it.zoneFocusNonce + 1,
                mapCenterLat = zone.latitude,
                mapCenterLng = zone.longitude,
                cameraMode = CameraMode.FREE
            )
        }
    }

    fun updateFreezeZoneDraft(draft: FreezeZoneDraft) {
        _uiState.update { it.copy(freezeZoneDraft = draft) }
    }

    fun cancelFreezeZonePicker() {
        _uiState.update { it.copy(isPickingFreezeZone = false, selectedTab = AppTab.SETTINGS, sheetDetent = SheetDetent.FULL) }
    }

    fun savePickedFreezeZone() {
        val st = _uiState.value
        val draft = st.freezeZoneDraft
        viewModelScope.launch {
            if (draft.editingZoneId != null) {
                repo.updateFreezeZone(
                    FreezeZoneEntity(
                        id = draft.editingZoneId,
                        name = draft.name.trim().ifEmpty { "Лифт / Мост" },
                        latitude = st.mapCenterLat,
                        longitude = st.mapCenterLng,
                        radiusMeters = draft.radiusMeters.coerceIn(20.0, 150.0),
                        enabled = true
                    )
                )
            } else {
                repo.addFreezeZone(
                    name = draft.name,
                    lat = st.mapCenterLat,
                    lng = st.mapCenterLng,
                    radiusMeters = draft.radiusMeters
                )
            }
            _uiState.update {
                it.copy(
                    isPickingFreezeZone = false,
                    selectedTab = AppTab.SETTINGS,
                    sheetDetent = SheetDetent.FULL
                )
            }
            _commands.tryEmit(UiCommand.ShowMessage("Точка заморозки «${draft.name}» сохранена"))
        }
    }

    fun toggleFreezeZone(zone: FreezeZoneEntity) {
        viewModelScope.launch { repo.toggleFreezeZone(zone) }
    }

    fun deleteFreezeZone(zone: FreezeZoneEntity) {
        viewModelScope.launch { repo.deleteFreezeZone(zone) }
    }

    fun markFeatureSeen(featureId: String) {
        if (featureId in _uiState.value.seenFeatureIds) return
        val updated = FeatureBadgeTracker.markSeen(app, featureId)
        _uiState.update { it.copy(seenFeatureIds = updated) }
    }

    fun setCurrentTotalOdometerKm(targetTotalKm: Double) {
        val st = _uiState.value
        val recordedKm = (st.totalOdometerKm - st.profile.initialOdometerKm).coerceAtLeast(0.0)
        val newInitialKm = (targetTotalKm - recordedKm).coerceAtLeast(0.0)
        markFeatureSeen(FeatureBadgeTracker.ODOMETER_SYNC)
        viewModelScope.launch {
            repo.updateProfile { it.copy(initialOdometerKm = newInitialKm) }
        }
        _commands.tryEmit(UiCommand.ShowMessage("Одометр синхронизирован: ${String.format(java.util.Locale.US, "%.1f", targetTotalKm)} км"))
    }

    fun applyGraphicsPreset(preset: GraphicsPreset) {
        markFeatureSeen(FeatureBadgeTracker.GRAPHICS_PRESETS)
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    graphicsPresetId = preset.id,
                    enable3dBuildings = preset.enable3d,
                    buildings3dMinZoom = preset.minZoom3d,
                    enableMotionEffects = preset.motionEffects,
                    showHouseNumbers = preset.houseNumbers,
                    enableFestiveSnow = preset.festiveSnow
                )
            }
        }
        _commands.tryEmit(UiCommand.ShowMessage("Графика: ${preset.label}"))
    }

    fun setBuildings3dMinZoom(minZoom: Float) {
        markFeatureSeen(FeatureBadgeTracker.GRAPHICS_PRESETS)
        val clamped = minZoom.coerceIn(11.0f, 16.0f)
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    buildings3dMinZoom = clamped,
                    graphicsPresetId = GraphicsPreset.CUSTOM.id
                )
            }
        }
    }

    fun toggleShowHouseNumbers(show: Boolean) {
        markFeatureSeen(FeatureBadgeTracker.GRAPHICS_PRESETS)
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    showHouseNumbers = show,
                    graphicsPresetId = GraphicsPreset.CUSTOM.id
                )
            }
        }
    }

    fun setHeatmapStyleMode(mode: String) {
        val clean = if (mode == "classic") "classic" else "thermal"
        markFeatureSeen(FeatureBadgeTracker.HEATMAP_THERMAL)
        viewModelScope.launch {
            repo.updateProfile { it.copy(heatmapStyleMode = clean) }
        }
    }

    fun openSuspensionCalibration() {
        markFeatureSeen(FeatureBadgeTracker.SUSPENSION_CALIBRATION)
        _uiState.update { it.copy(isCalibratingSuspension = true) }
    }

    fun closeSuspensionCalibration() {
        _uiState.update { it.copy(isCalibratingSuspension = false) }
    }

    fun saveSuspensionCalibration(scale: Float) {
        val clamped = scale.coerceIn(0.45f, 3.0f)
        markFeatureSeen(FeatureBadgeTracker.SUSPENSION_CALIBRATION)
        coordinator.sensorManager.imuEngine.setCalibrationScale(clamped)
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    roughnessCalibrationScale = clamped,
                    roughnessCalibrated = true
                )
            }
        }
        _uiState.update { it.copy(isCalibratingSuspension = false) }
        _commands.tryEmit(UiCommand.ShowMessage("Подвеска откалибрована (${String.format(java.util.Locale.US, "%.2fx", clamped)})"))
    }

    fun resetSuspensionCalibration() {
        coordinator.sensorManager.imuEngine.setCalibrationScale(1.0f)
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    roughnessCalibrationScale = 1.0f,
                    roughnessCalibrated = false
                )
            }
        }
        _uiState.update { it.copy(isCalibratingSuspension = false) }
        _commands.tryEmit(UiCommand.ShowMessage("Калибровка подвески сброшена (1.0x)"))
    }

    fun setYearWrappedOpen(open: Boolean) {
        _uiState.update { it.copy(isYearWrappedOpen = open) }
    }

    fun computeYearWrappedSummary(): RideAnalyticsSummary {
        val st = _uiState.value
        return RideAnalytics.computeForYear(st.rides, st.allTrackPlays, st.wrappedYear)
    }

    fun shareYearWrappedPng() {
        val st = _uiState.value
        val summary = computeYearWrappedSummary()
        runCatching {
            YearWrappedCardGenerator.shareWrappedCard(app, st.wrappedYear, summary)
        }.onFailure { err ->
            _commands.tryEmit(UiCommand.ShowMessage("Ошибка PNG итогов: ${err.localizedMessage ?: "неизвестно"}"))
        }
    }

    fun toggleShowDevMockButton(show: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(showDevMockButton = show) }
        }
    }

    fun setMinTrackListenSec(seconds: Int) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(minTrackListenSec = seconds.coerceIn(5, 30)) }
        }
    }

    fun scanHrSensors() = heartRateManager.startScan()

    fun connectHrSensor(address: String, name: String) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(hrSensorAddress = address, hrSensorName = name) }
        }
        heartRateManager.connect(address, name)
    }

    fun disconnectHrSensor() = heartRateManager.disconnect()

    fun downloadOfflineRegion(name: String, radiusKm: Double, pixelRatio: Float) {
        val state = _uiState.value
        val pos = state.telemetry.currentPosition
        val lat = pos?.latitude ?: state.mapCenterLat
        val lng = pos?.longitude ?: state.mapCenterLng
        offlineMapManager.downloadAround(
            name = name,
            centerLat = lat,
            centerLng = lng,
            radiusKm = radiusKm,
            styleUrl = state.mapStyle.styleUrl,
            pixelRatio = pixelRatio
        )
    }

    fun deleteOfflineRegion(regionId: Long) {
        offlineMapManager.deleteRegion(regionId)
    }

    fun cycleCameraMode() {
        _uiState.update { state ->
            val next = when (state.cameraMode) {
                CameraMode.FREE -> CameraMode.FOLLOW
                CameraMode.FOLLOW -> CameraMode.COURSE_UP
                CameraMode.COURSE_UP -> CameraMode.FOLLOW
            }
            state.copy(cameraMode = next, recenterNonce = state.recenterNonce + 1)
        }
    }

    fun onUserGestureInterruptFollow() {
        _uiState.update { state ->
            if (state.cameraMode != CameraMode.FREE) state.copy(cameraMode = CameraMode.FREE) else state
        }
    }

    fun recenterCamera() {
        _uiState.update { state ->
            val mode = if (state.cameraMode == CameraMode.FREE) CameraMode.FOLLOW else state.cameraMode
            state.copy(cameraMode = mode, recenterNonce = state.recenterNonce + 1)
        }
    }

    fun onMapCenterChanged(lat: Double, lng: Double) {
        _uiState.update { it.copy(mapCenterLat = lat, mapCenterLng = lng) }
    }

    fun setDashMode(enabled: Boolean) {
        _uiState.update { it.copy(isDashMode = enabled) }
    }

    fun setDragModeOpen(open: Boolean) {
        _uiState.update { it.copy(isDragModeOpen = open) }
    }

    fun toggleAutoUpdate(enabled: Boolean) {
        GitHubUpdateChecker.setAutoCheckEnabled(app, enabled)
        _uiState.update { it.copy(autoUpdateEnabled = enabled) }
    }

    fun dismissAvailableUpdate() {
        _uiState.update { it.copy(availableUpdate = null) }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateStatusText = if (manual) "Проверяем релизы на GitHub…" else it.updateStatusText
                )
            }
            when (val res = GitHubUpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    GitHubUpdateChecker.markCheckedNow(app)
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = res.info,
                            updateStatusText = "Доступна новая версия ${res.info.tagName}"
                        )
                    }
                    if (manual) {
                        _commands.tryEmit(UiCommand.ShowMessage("Найдено обновление ${res.info.tagName}"))
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    GitHubUpdateChecker.markCheckedNow(app)
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            updateStatusText = "Установлена актуальная версия v${res.currentVersion}"
                        )
                    }
                    if (manual) {
                        _commands.tryEmit(UiCommand.ShowMessage("У вас последняя версия"))
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusText = if (manual) "Ошибка проверки: ${res.message}" else it.updateStatusText
                        )
                    }
                    if (manual) {
                        _commands.tryEmit(UiCommand.ShowMessage("Не удалось проверить обновления: ${res.message}"))
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _uiState.value.availableUpdate ?: return
        if (_uiState.value.updateDownloadProgress != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(updateDownloadProgress = 0, updateStatusText = "Скачиваем ${info.tagName}…") }
            val result = GitHubUpdateChecker.downloadApk(app, info.apkDownloadUrl) { pct ->
                _uiState.update { it.copy(updateDownloadProgress = pct) }
            }
            result.onSuccess { file ->
                _uiState.update { it.copy(updateDownloadProgress = null, updateStatusText = "Готово к установке ${info.tagName}") }
                when (val installRes = GitHubUpdateChecker.installApk(app, file)) {
                    InstallLaunchResult.Launched -> Unit
                    InstallLaunchResult.NeedsUnknownSourcesPermission ->
                        _commands.tryEmit(UiCommand.ShowMessage("Разрешите установку для Flowride и нажмите «Обновить» снова"))
                    is InstallLaunchResult.Error ->
                        _commands.tryEmit(UiCommand.ShowMessage(installRes.message))
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updateDownloadProgress = null,
                        updateStatusText = "Ошибка загрузки: ${err.localizedMessage ?: "неизвестно"}"
                    )
                }
                _commands.tryEmit(UiCommand.ShowMessage("Ошибка скачивания обновления"))
            }
        }
    }

    fun setSheetDetent(detent: SheetDetent) {
        _uiState.update { it.copy(sheetDetent = detent) }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update {
            val nextDetent = when {
                tab == AppTab.SETTINGS -> SheetDetent.FULL
                it.sheetDetent == SheetDetent.PEEK -> SheetDetent.HALF
                else -> it.sheetDetent
            }
            it.copy(selectedTab = tab, sheetDetent = nextDetent)
        }
    }

    fun openSettings() {
        _uiState.update {
            it.copy(selectedTab = AppTab.SETTINGS, sheetDetent = SheetDetent.FULL)
        }
    }

    fun toggleHidePrivacyZonesOnMap(hide: Boolean) {
        markFeatureSeen(FeatureBadgeTracker.PRIVACY_MAP_HIDE)
        viewModelScope.launch {
            repo.updateProfile { it.copy(hidePrivacyZonesOnMap = hide) }
        }
    }

    fun toggleInspectedPrivacyTrimPreview() {
        _uiState.update { it.copy(inspectedPrivacyTrimPreview = !it.inspectedPrivacyTrimPreview) }
    }

    fun toggleCrashDetection(enabled: Boolean) {
        markFeatureSeen(FeatureBadgeTracker.CRASH_DETECTION)
        viewModelScope.launch {
            repo.updateProfile { it.copy(crashDetectionEnabled = enabled) }
        }
    }

    fun setCrashDetectionSensitivity(sensitivity: String) {
        markFeatureSeen(FeatureBadgeTracker.CRASH_DETECTION)
        val clean = when (sensitivity) {
            "low", "high" -> sensitivity
            else -> "medium"
        }
        viewModelScope.launch {
            repo.updateProfile { it.copy(crashDetectionSensitivity = clean) }
        }
    }

    fun dismissCrashAlert() {
        _uiState.update { it.copy(activeCrashAlert = null) }
    }

    fun saveCrashAlertIncident(shareSos: Boolean) {
        val alert = _uiState.value.activeCrashAlert ?: return
        _uiState.update { it.copy(activeCrashAlert = null) }
        viewModelScope.launch {
            val entity = RideIncidentEntity(
                rideId = alert.rideId,
                timestampMs = alert.event.timestampMs,
                latitude = alert.latitude,
                longitude = alert.longitude,
                type = alert.event.type,
                severity = 3,
                peakG = alert.event.peakG,
                speedBeforeKmh = alert.event.speedBeforeKmh,
                speedAfterKmh = alert.event.speedAfterKmh,
                isAutoDetected = true,
                confirmed = true,
                notes = if (shareSos) "SOS отправлен" else ""
            )
            repo.addIncident(entity)
            alert.rideId?.let { rid ->
                if (_uiState.value.inspectedRide?.id == rid) {
                    val fresh = repo.getIncidentsForRide(rid)
                    _uiState.update { it.copy(inspectedIncidents = fresh) }
                }
            }
            if (shareSos) {
                IncidentLabels.shareSosLocation(
                    context = app,
                    latitude = alert.latitude,
                    longitude = alert.longitude,
                    type = alert.event.type,
                    peakG = alert.event.peakG,
                    speedBefore = alert.event.speedBeforeKmh
                )
            } else {
                _commands.tryEmit(UiCommand.ShowMessage("Инцидент сохранён"))
            }
        }
    }

    fun openAddIncidentLive() {
        val st = _uiState.value
        val pos = st.telemetry.currentPosition
        val lat = pos?.latitude ?: st.mapCenterLat
        val lng = pos?.longitude ?: st.mapCenterLng
        _uiState.update {
            it.copy(
                addIncidentDraft = AddIncidentDraft(
                    rideId = st.inspectedRide?.id,
                    timestampMs = System.currentTimeMillis(),
                    latitude = lat,
                    longitude = lng,
                    speedKmh = st.telemetry.currentSpeedKmh.takeIf { s -> s > 0.5f },
                    initialType = "near_miss"
                )
            )
        }
    }

    fun openAddIncidentAtPoint(lat: Double, lng: Double, rideId: Long? = null, timestampMs: Long = System.currentTimeMillis(), speedKmh: Float? = null) {
        _uiState.update {
            it.copy(
                pendingLongPressTarget = null,
                addIncidentDraft = AddIncidentDraft(
                    rideId = rideId,
                    timestampMs = timestampMs,
                    latitude = lat,
                    longitude = lng,
                    speedKmh = speedKmh,
                    initialType = "near_miss"
                )
            )
        }
    }

    fun openAddIncidentForInspectedRide() {
        val st = _uiState.value
        val ride = st.inspectedRide ?: return
        val pts = st.inspectedRawPoints
        val targetPt = st.inspectedFocusPoint ?: pts.getOrNull(pts.size / 2) ?: pts.firstOrNull()
        val lat = targetPt?.latitude ?: st.mapCenterLat
        val lng = targetPt?.longitude ?: st.mapCenterLng
        val ts = targetPt?.timestampMs ?: ride.startedAtMs
        _uiState.update {
            it.copy(
                addIncidentDraft = AddIncidentDraft(
                    rideId = ride.id,
                    timestampMs = ts,
                    latitude = lat,
                    longitude = lng,
                    speedKmh = targetPt?.smoothedSpeedKmh,
                    initialType = "pothole"
                )
            )
        }
    }

    fun dismissAddIncidentDialog() {
        _uiState.update { it.copy(addIncidentDraft = null) }
    }

    fun saveManualIncident(type: String, severity: Int, notes: String) {
        val draft = _uiState.value.addIncidentDraft ?: return
        _uiState.update { it.copy(addIncidentDraft = null) }
        viewModelScope.launch {
            repo.addIncident(
                RideIncidentEntity(
                    rideId = draft.rideId,
                    timestampMs = draft.timestampMs,
                    latitude = draft.latitude,
                    longitude = draft.longitude,
                    type = type,
                    severity = severity,
                    speedBeforeKmh = draft.speedKmh,
                    isAutoDetected = false,
                    confirmed = true,
                    notes = notes
                )
            )
            draft.rideId?.let { rid ->
                if (_uiState.value.inspectedRide?.id == rid) {
                    val fresh = repo.getIncidentsForRide(rid)
                    _uiState.update { it.copy(inspectedIncidents = fresh) }
                }
            }
            _commands.tryEmit(UiCommand.ShowMessage("Отмечено: ${IncidentLabels.labelFor(type)}"))
        }
    }

    fun focusIncidentOnMap(incident: RideIncidentEntity) {
        val focus = LiveTrackPoint(
            timestampMs = incident.timestampMs,
            latitude = incident.latitude,
            longitude = incident.longitude,
            altitudeMeters = 0.0,
            speedKmh = incident.speedBeforeKmh ?: 0f,
            smoothedSpeedKmh = incident.speedBeforeKmh ?: 0f,
            bearingDeg = 0f,
            accuracyMeters = 5f
        )
        _uiState.update {
            it.copy(
                inspectedFocusPoint = focus,
                focusCameraNonce = it.focusCameraNonce + 1
            )
        }
    }

    fun deleteIncident(incident: RideIncidentEntity) {
        viewModelScope.launch {
            repo.deleteIncident(incident.id)
            incident.rideId?.let { rid ->
                if (_uiState.value.inspectedRide?.id == rid) {
                    val fresh = repo.getIncidentsForRide(rid)
                    _uiState.update { it.copy(inspectedIncidents = fresh) }
                }
            }
            _commands.tryEmit(UiCommand.ShowMessage("Инцидент удалён"))
        }
    }

    fun openPrivacyZonePicker() {
        _uiState.update {
            it.copy(
                isPickingPrivacyZone = true,
                sheetDetent = SheetDetent.PEEK,
                privacyZoneDraft = PrivacyZoneDraft(),
                cameraMode = CameraMode.FREE
            )
        }
    }

    fun editPrivacyZone(zone: PrivacyZoneEntity) {
        _uiState.update {
            it.copy(
                isPickingPrivacyZone = true,
                sheetDetent = SheetDetent.PEEK,
                privacyZoneDraft = PrivacyZoneDraft(
                    editingZoneId = zone.id,
                    name = zone.name,
                    radiusMeters = zone.radiusMeters,
                    trimStart = zone.trimStart,
                    trimEnd = zone.trimEnd
                ),
                zoneFocusTarget = zone.latitude to zone.longitude,
                zoneFocusNonce = it.zoneFocusNonce + 1,
                mapCenterLat = zone.latitude,
                mapCenterLng = zone.longitude,
                cameraMode = CameraMode.FREE
            )
        }
    }

    fun updatePrivacyZoneDraft(draft: PrivacyZoneDraft) {
        _uiState.update { it.copy(privacyZoneDraft = draft) }
    }

    fun cancelPrivacyZonePicker() {
        _uiState.update { it.copy(isPickingPrivacyZone = false, selectedTab = AppTab.SETTINGS, sheetDetent = SheetDetent.HALF) }
    }

    fun savePickedPrivacyZone() {
        val st = _uiState.value
        val draft = st.privacyZoneDraft
        viewModelScope.launch {
            if (draft.editingZoneId != null) {
                repo.updatePrivacyZone(
                    PrivacyZoneEntity(
                        id = draft.editingZoneId,
                        name = draft.name.trim().ifEmpty { "Зона" },
                        latitude = st.mapCenterLat,
                        longitude = st.mapCenterLng,
                        radiusMeters = draft.radiusMeters.coerceIn(50.0, 2000.0),
                        trimStart = draft.trimStart,
                        trimEnd = draft.trimEnd,
                        enabled = true
                    )
                )
            } else {
                repo.addPrivacyZone(
                    name = draft.name,
                    lat = st.mapCenterLat,
                    lng = st.mapCenterLng,
                    radiusMeters = draft.radiusMeters,
                    trimStart = draft.trimStart,
                    trimEnd = draft.trimEnd
                )
            }
            _uiState.update {
                it.copy(
                    isPickingPrivacyZone = false,
                    selectedTab = AppTab.SETTINGS,
                    sheetDetent = SheetDetent.HALF
                )
            }
            _commands.tryEmit(UiCommand.ShowMessage("Приватная зона «${draft.name}» сохранена"))
        }
    }

    fun startOrResumeRide() {
        val state = _uiState.value
        when (state.telemetry.status) {
            TrackingStatus.IDLE -> {
                if (!coordinator.hasFineLocationPermission()) {
                    _commands.tryEmit(UiCommand.RequestPermissions)
                    return
                }
                if (state.profile.showBatteryMetrics) {
                    _uiState.update {
                        it.copy(
                            voltageModal = VoltageModalRequest(
                                purpose = VoltageModalPurpose.START_REAL,
                                initialVoltage = it.profile.lastKnownVoltage
                            )
                        )
                    }
                } else {
                    if (coordinator.startRealRide(null)) {
                        _uiState.update {
                            it.copy(
                                inspectedRide = null,
                                inspectedRawPoints = emptyList(),
                                inspectedMatchedPoints = emptyList(),
                                inspectedTrackPlays = emptyList(),
                                cameraMode = CameraMode.COURSE_UP,
                                recenterNonce = it.recenterNonce + 1
                            )
                        }
                        if (state.profile.autoLaunchMiFitness) {
                            launchMiFitnessWorkout()
                        }
                    }
                }
            }
            TrackingStatus.PAUSED, TrackingStatus.AUTO_PAUSED -> coordinator.resumeRide()
            TrackingStatus.RECORDING -> Unit
        }
    }

    fun pauseRide() = coordinator.pauseRide()

    fun stopRide() = coordinator.requestStopAndPromptVoltage()

    fun toggleMockRide() {
        val state = _uiState.value
        val mockRunning = state.telemetry.isMockMode && state.telemetry.status != TrackingStatus.IDLE
        if (mockRunning) {
            coordinator.requestStopAndPromptVoltage()
            return
        }
        coordinator.startMockRide(
            startVoltage = if (state.profile.showBatteryMetrics) state.profile.lastKnownVoltage else null,
            fallbackLat = state.mapCenterLat,
            fallbackLng = state.mapCenterLng
        )
        _uiState.update {
            it.copy(
                inspectedRide = null,
                inspectedRawPoints = emptyList(),
                inspectedMatchedPoints = emptyList(),
                inspectedTrackPlays = emptyList(),
                sheetDetent = SheetDetent.PEEK,
                cameraMode = CameraMode.COURSE_UP,
                recenterNonce = it.recenterNonce + 1
            )
        }
    }

    fun openCurrentVoltageModal() {
        val state = _uiState.value
        if (!state.profile.showBatteryMetrics) return
        _uiState.update {
            it.copy(
                voltageModal = VoltageModalRequest(
                    purpose = VoltageModalPurpose.EDIT_CURRENT,
                    initialVoltage = state.telemetry.startVoltage ?: state.profile.lastKnownVoltage
                )
            )
        }
    }

    fun confirmVoltageModal(voltage: Double?) {
        val req = _uiState.value.voltageModal ?: return
        _uiState.update { it.copy(voltageModal = null) }
        when (req.purpose) {
            VoltageModalPurpose.START_REAL -> {
                val shouldLaunchMi = _uiState.value.profile.autoLaunchMiFitness
                if (coordinator.startRealRide(voltage)) {
                    _uiState.update {
                        it.copy(
                            inspectedRide = null,
                            inspectedRawPoints = emptyList(),
                            inspectedMatchedPoints = emptyList(),
                            inspectedTrackPlays = emptyList(),
                            cameraMode = CameraMode.COURSE_UP,
                            recenterNonce = it.recenterNonce + 1
                        )
                    }
                    if (shouldLaunchMi) {
                        launchMiFitnessWorkout()
                    }
                }
            }
            VoltageModalPurpose.START_MOCK -> {
                val st = _uiState.value
                coordinator.startMockRide(voltage, st.mapCenterLat, st.mapCenterLng)
                _uiState.update {
                    it.copy(
                        inspectedRide = null,
                        inspectedRawPoints = emptyList(),
                        inspectedMatchedPoints = emptyList(),
                        inspectedTrackPlays = emptyList(),
                        cameraMode = CameraMode.COURSE_UP,
                        recenterNonce = it.recenterNonce + 1
                    )
                }
            }
            VoltageModalPurpose.EDIT_CURRENT -> {
                if (voltage != null) {
                    viewModelScope.launch {
                        repo.updateProfile { it.copy(lastKnownVoltage = voltage) }
                    }
                    if (_uiState.value.telemetry.status != TrackingStatus.IDLE) {
                        coordinator.updateActiveStartVoltage(voltage)
                    }
                }
            }
            VoltageModalPurpose.FINISH_RIDE -> {
                coordinator.finalizeStop(voltage)
            }
        }
    }

    fun dismissVoltageModal() {
        val req = _uiState.value.voltageModal
        _uiState.update { it.copy(voltageModal = null) }
        if (req?.purpose == VoltageModalPurpose.FINISH_RIDE) {
            coordinator.finalizeStop(null)
        }
    }

    fun inspectRide(ride: RideEntity) {
        viewModelScope.launch {
            val freshRide = repo.getRideById(ride.id) ?: ride
            val pts = repo.getTrackPointsForRide(ride.id)
            val matched = OsrmMapMatcher.decodeTrackPoints(freshRide.matchedTrackJson).orEmpty()
            val plays = repo.getTrackPlaysForRide(ride.id)
            val incidents = repo.getIncidentsForRide(ride.id)
            val enabledZones = repo.getEnabledPrivacyZones()
            val trimStats = PrivacyTrimmer.trimTrackWithStats(pts, enabledZones)
            val trimmedCount = trimStats.trimmedStartCount + trimStats.trimmedEndCount
            _uiState.update {
                it.copy(
                    inspectedRide = freshRide,
                    inspectedRawPoints = pts,
                    inspectedMatchedPoints = matched,
                    inspectedTrackPlays = plays,
                    inspectedIncidents = incidents,
                    inspectedPrivacyTrimPreview = false,
                    inspectedPrivacyTrimmedCount = trimmedCount,
                    inspectedScrubFraction = null,
                    inspectedFocusPoint = null,
                    useMatchedTrackForInspection = false,
                    sheetDetent = SheetDetent.PEEK
                )
            }
        }
    }

    fun toggleInspectedMatchedTrack(useMatched: Boolean) {
        _uiState.update { it.copy(useMatchedTrackForInspection = useMatched) }
    }

    fun snapInspectedRideToRoads() {
        val ride = _uiState.value.inspectedRide ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSnappingToRoads = true) }
            when (val res = coordinator.snapRideToRoadsDetailed(ride.id)) {
                is RoadMatchResult.Success -> {
                    _uiState.update { state ->
                        if (state.inspectedRide?.id == ride.id) {
                            state.copy(
                                inspectedMatchedPoints = res.points,
                                useMatchedTrackForInspection = true,
                                isSnappingToRoads = false
                            )
                        } else {
                            state.copy(isSnappingToRoads = false)
                        }
                    }
                    _commands.tryEmit(
                        UiCommand.ShowMessage("Привязано через ${res.provider} (${res.points.size} тчк)")
                    )
                }
                is RoadMatchResult.Failure -> {
                    _uiState.update { it.copy(isSnappingToRoads = false) }
                    _commands.tryEmit(UiCommand.ShowMessage(res.reason))
                }
            }
        }
    }

    fun exitRideInspection() {
        closeRideReplay()
        cancelTrackEditing()
        _uiState.update {
            it.copy(
                inspectedRide = null,
                inspectedRawPoints = emptyList(),
                inspectedMatchedPoints = emptyList(),
                inspectedTrackPlays = emptyList(),
                inspectedIncidents = emptyList(),
                inspectedPrivacyTrimPreview = false,
                inspectedPrivacyTrimmedCount = 0,
                inspectedScrubFraction = null,
                inspectedFocusPoint = null,
                isExpandedChartsOpen = false
            )
        }
    }

    fun deleteInspectedRide() {
        val ride = _uiState.value.inspectedRide ?: return
        viewModelScope.launch {
            repo.deleteRide(ride.id)
            exitRideInspection()
            _commands.tryEmit(UiCommand.ShowMessage("Поездка удалена"))
        }
    }

    fun exportInspectedGpx() {
        val ride = _uiState.value.inspectedRide ?: return
        val pts = _uiState.value.inspectedRawPoints
        viewModelScope.launch {
            val zones = repo.getEnabledPrivacyZones()
            val trim = PrivacyTrimmer.trimTrackWithStats(pts, zones)
            val trimmedTotal = trim.trimmedStartCount + trim.trimmedEndCount
            val gpx = RideExporter.buildGpx(ride, pts, zones)
            RideExporter.shareExportFile(app, "flowride_ride_${ride.id}.gpx", "application/gpx+xml", gpx)
            if (trimmedTotal > 0) {
                _commands.tryEmit(UiCommand.ShowMessage("GPX: обрезано $trimmedTotal тчк в приватной зоне"))
            }
        }
    }

    fun exportInspectedGeoJson() {
        val ride = _uiState.value.inspectedRide ?: return
        val pts = _uiState.value.inspectedRawPoints
        viewModelScope.launch {
            val zones = repo.getEnabledPrivacyZones()
            val trim = PrivacyTrimmer.trimTrackWithStats(pts, zones)
            val trimmedTotal = trim.trimmedStartCount + trim.trimmedEndCount
            val geoJson = RideExporter.buildGeoJson(ride, pts, zones)
            RideExporter.shareExportFile(app, "flowride_ride_${ride.id}.geojson", "application/geo+json", geoJson)
            if (trimmedTotal > 0) {
                _commands.tryEmit(UiCommand.ShowMessage("GeoJSON: обрезано $trimmedTotal тчк в приватной зоне"))
            }
        }
    }

    fun sendInspectedWebhook() {
        val ride = _uiState.value.inspectedRide ?: return
        val url = _uiState.value.profile.webhookUrl.trim()
        if (url.isEmpty()) {
            _commands.tryEmit(UiCommand.ShowMessage("Укажите Webhook URL в настройках"))
            return
        }
        viewModelScope.launch {
            val ok = WebhookWorker.postRideWebhook(url, ride)
            if (ok) {
                repo.markWebhookSent(ride.id)
                _uiState.update { state ->
                    state.copy(inspectedRide = state.inspectedRide?.copy(webhookSent = true))
                }
                _commands.tryEmit(UiCommand.ShowMessage("Webhook отправлен"))
            } else {
                _commands.tryEmit(UiCommand.ShowMessage("Ошибка отправки Webhook"))
            }
        }
    }

    fun markMaintenanceDone(item: MaintenanceItemEntity) {
        viewModelScope.launch {
            repo.resetMaintenanceService(item, _uiState.value.totalOdometerKm)
            _commands.tryEmit(UiCommand.ShowMessage("${item.name}: отметка ТО обновлена"))
        }
    }

    fun addMaintenanceItem(name: String, intervalKm: Double) {
        viewModelScope.launch {
            repo.addMaintenanceItem(name, intervalKm, _uiState.value.totalOdometerKm)
        }
    }

    fun deleteMaintenanceItem(item: MaintenanceItemEntity) {
        viewModelScope.launch {
            repo.deleteMaintenanceItem(item)
        }
    }

    fun saveBatteryProfile(series: Int, fullV: Double, cutoffV: Double, capacityWh: Double, initOdoKm: Double) {
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    seriesCells = series.coerceIn(6, 30),
                    fullVoltage = fullV.coerceIn(20.0, 150.0),
                    cutoffVoltage = cutoffV.coerceIn(15.0, fullV - 2.0),
                    capacityWh = capacityWh.coerceIn(100.0, 10000.0),
                    initialOdometerKm = initOdoKm.coerceAtLeast(0.0)
                )
            }
        }
    }

    fun toggleAutoPause(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(autoPauseEnabled = enabled) }
        }
    }

    fun toggleKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(keepScreenOn = enabled) }
        }
    }

    fun saveWebhook(url: String, wifiOnly: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(webhookUrl = url.trim(), webhookWifiOnly = wifiOnly) }
        }
    }

    fun togglePrivacyZone(zone: PrivacyZoneEntity) {
        viewModelScope.launch {
            repo.togglePrivacyZone(zone)
        }
    }

    fun deletePrivacyZone(zone: PrivacyZoneEntity) {
        viewModelScope.launch {
            repo.deletePrivacyZone(zone)
        }
    }

    fun showMessage(text: String) {
        _commands.tryEmit(UiCommand.ShowMessage(text))
    }

    fun handleControlAction(action: String?) {
        when (action) {
            "xyz.x91m0n.volttrack.ACTION_START_RIDE" -> {
                if (_uiState.value.telemetry.status == TrackingStatus.IDLE) {
                    coordinator.startRealRide(
                        if (_uiState.value.profile.showBatteryMetrics) _uiState.value.profile.lastKnownVoltage else null
                    )
                } else {
                    coordinator.resumeRide()
                }
            }
            "xyz.x91m0n.volttrack.ACTION_STOP_RIDE" -> coordinator.requestStopAndPromptVoltage()
            "xyz.x91m0n.volttrack.ACTION_PAUSE_RIDE" -> coordinator.pauseRide()
            "xyz.x91m0n.volttrack.ACTION_TOGGLE_RIDE" -> {
                if (_uiState.value.telemetry.status == TrackingStatus.IDLE) {
                    coordinator.startRealRide(
                        if (_uiState.value.profile.showBatteryMetrics) _uiState.value.profile.lastKnownVoltage else null
                    )
                } else {
                    coordinator.requestStopAndPromptVoltage()
                }
            }
        }
    }
}
