package xyz.x91m0n.volttrack.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import xyz.x91m0n.volttrack.data.db.MaintenanceItemEntity
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.domain.BatteryCalculator
import xyz.x91m0n.volttrack.domain.GpxParser
import xyz.x91m0n.volttrack.domain.RideAnalytics
import xyz.x91m0n.volttrack.domain.RideAnalyticsSummary
import xyz.x91m0n.volttrack.domain.RideExporter
import xyz.x91m0n.volttrack.domain.RideShareCardGenerator
import xyz.x91m0n.volttrack.domain.SeasonalHelper
import xyz.x91m0n.volttrack.domain.SolarTimeHelper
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
import xyz.x91m0n.volttrack.network.RoadMatchResult
import xyz.x91m0n.volttrack.network.UpdateCheckResult
import xyz.x91m0n.volttrack.network.WebhookWorker
import xyz.x91m0n.volttrack.tracking.SessionEvent
import xyz.x91m0n.volttrack.ui.components.DashStyle
import xyz.x91m0n.volttrack.ui.screens.HudAction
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
    val isPickingPrivacyZone: Boolean = false,
    val privacyZoneDraft: PrivacyZoneDraft = PrivacyZoneDraft(),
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
    val isSearchingPlaces: Boolean = false,
    val isBuildingRoute: Boolean = false,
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
    val useMatchedTrackForInspection: Boolean = true,
    val isSnappingToRoads: Boolean = false,
    val inspectedTrackPlays: List<RideTrackPlayEntity> = emptyList(),
    val inspectedScrubFraction: Float? = null,
    val inspectedFocusPoint: LiveTrackPoint? = null,
    val focusCameraNonce: Int = 0,
    val voltageModal: VoltageModalRequest? = null,
    val estimatedRangeKm: Double? = 48.0,
    val mapCenterLat: Double = 57.1522,
    val mapCenterLng: Double = 65.5272
) {
    val inspectedDisplayPoints: List<LiveTrackPoint>
        get() = if (useMatchedTrackForInspection && inspectedMatchedPoints.size >= 2) {
            inspectedMatchedPoints
        } else {
            inspectedRawPoints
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

    init {
        offlineMapManager.refreshRegions()
        refreshWatchIntegrations()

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
                    is SessionEvent.ShowToast -> _commands.tryEmit(UiCommand.ShowMessage(event.message))
                }
            }
        }
    }

    fun onForegroundStarted() {
        mediaMonitor.refreshPermissionState()
        coordinator.startForegroundLocationPreview()
        refreshWatchIntegrations()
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
        runCatching {
            RideShareCardGenerator.shareRideCard(
                context = app,
                ride = ride,
                points = st.inspectedDisplayPoints,
                trackPlays = st.inspectedTrackPlays,
                accentColorInt = accentInt
            )
        }.onFailure { err ->
            _commands.tryEmit(UiCommand.ShowMessage("Ошибка генерации PNG: ${err.localizedMessage ?: "неизвестно"}"))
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
        _uiState.update { it.copy(routeSearchQuery = query) }
    }

    fun searchPlaces() {
        val st = _uiState.value
        val q = st.routeSearchQuery.trim()
        if (q.length < 2) return
        val pos = st.telemetry.currentPosition
        val lat = pos?.latitude ?: st.mapCenterLat
        val lng = pos?.longitude ?: st.mapCenterLng
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingPlaces = true) }
            val results = OsrmRoutePlanner.searchPlaces(q, lat, lng)
            _uiState.update { it.copy(routeSearchResults = results, isSearchingPlaces = false) }
            if (results.isEmpty()) {
                _commands.tryEmit(UiCommand.ShowMessage("Ничего не найдено — попробуйте уточнить адрес"))
            }
        }
    }

    fun onMapLongClick(lat: Double, lng: Double) {
        if (_uiState.value.isPickingPrivacyZone) return
        _uiState.update { it.copy(pendingLongPressTarget = lat to lng) }
    }

    fun dismissLongPressTarget() {
        _uiState.update { it.copy(pendingLongPressTarget = null) }
    }

    fun buildRouteTo(destLat: Double, destLng: Double, label: String) {
        val st = _uiState.value
        val pos = st.telemetry.currentPosition
        val fromLat = pos?.latitude ?: st.mapCenterLat
        val fromLng = pos?.longitude ?: st.mapCenterLng
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBuildingRoute = true,
                    isRouteSearchOpen = false,
                    pendingLongPressTarget = null
                )
            }
            val result = OsrmRoutePlanner.buildRoute(fromLat, fromLng, destLat, destLng, label)
            result.onSuccess { route ->
                _uiState.update {
                    it.copy(
                        isBuildingRoute = false,
                        activeNavRoute = route,
                        activeNavStepIndex = 0
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBuildingRoute = false) }
                _commands.tryEmit(UiCommand.ShowMessage("Ошибка маршрута: ${err.localizedMessage ?: "нет связи"}"))
            }
        }
    }

    fun clearActiveRoute() {
        _uiState.update { it.copy(activeNavRoute = null, activeNavStepIndex = 0) }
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
        coordinator.refreshPreviewWeather(lat, lng)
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
            repo.addPrivacyZone(
                name = draft.name,
                lat = st.mapCenterLat,
                lng = st.mapCenterLng,
                radiusMeters = draft.radiusMeters,
                trimStart = draft.trimStart,
                trimEnd = draft.trimEnd
            )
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
            _uiState.update {
                it.copy(
                    inspectedRide = freshRide,
                    inspectedRawPoints = pts,
                    inspectedMatchedPoints = matched,
                    inspectedTrackPlays = plays,
                    inspectedScrubFraction = null,
                    inspectedFocusPoint = null,
                    useMatchedTrackForInspection = matched.size >= 2,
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
        _uiState.update {
            it.copy(
                inspectedRide = null,
                inspectedRawPoints = emptyList(),
                inspectedMatchedPoints = emptyList(),
                inspectedTrackPlays = emptyList(),
                inspectedScrubFraction = null,
                inspectedFocusPoint = null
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
        val pts = _uiState.value.inspectedDisplayPoints
        viewModelScope.launch {
            val zones = repo.getEnabledPrivacyZones()
            val gpx = RideExporter.buildGpx(ride, pts, zones)
            RideExporter.shareExportFile(app, "flowride_ride_${ride.id}.gpx", "application/gpx+xml", gpx)
        }
    }

    fun exportInspectedGeoJson() {
        val ride = _uiState.value.inspectedRide ?: return
        val pts = _uiState.value.inspectedDisplayPoints
        viewModelScope.launch {
            val zones = repo.getEnabledPrivacyZones()
            val geoJson = RideExporter.buildGeoJson(ride, pts, zones)
            RideExporter.shareExportFile(app, "flowride_ride_${ride.id}.geojson", "application/geo+json", geoJson)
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
