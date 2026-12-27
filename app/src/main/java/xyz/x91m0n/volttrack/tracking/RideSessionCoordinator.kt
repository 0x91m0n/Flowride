package xyz.x91m0n.volttrack.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import xyz.x91m0n.volttrack.ble.HeartRateBleManager
import xyz.x91m0n.volttrack.ble.HrConnectionState
import xyz.x91m0n.volttrack.data.VoltTrackRepository
import xyz.x91m0n.volttrack.data.db.FreezeZoneEntity
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.BatteryCalculator
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.media.MediaPlaybackMonitor
import xyz.x91m0n.volttrack.media.TrackPlayRecordEvent
import xyz.x91m0n.volttrack.network.WeatherRepository
import xyz.x91m0n.volttrack.network.OsrmMapMatcher
import xyz.x91m0n.volttrack.network.RoadMatchResult
import xyz.x91m0n.volttrack.network.WebhookWorker

sealed interface SessionEvent {
    data object RequestLocationPermission : SessionEvent
    data class ShowFinishVoltageModal(
        val rideId: Long,
        val distanceMeters: Double,
        val startVoltage: Double?
    ) : SessionEvent
    data class ShowCrashAlert(
        val event: DetectedCrashEvent,
        val latitude: Double,
        val longitude: Double,
        val rideId: Long?
    ) : SessionEvent
    data class ShowToast(val message: String) : SessionEvent
}

class RideSessionCoordinator(
    private val context: Context,
    val repository: VoltTrackRepository,
    val mediaMonitor: MediaPlaybackMonitor,
    val heartRateManager: HeartRateBleManager,
    val sensorManager: ScooterSensorManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = RideTelemetryEngine()
    private val antiSpoofFilter = GpsAntiSpoofFilter()
    private val mockSimulator = MockRideSimulator()
    private val previewFusedClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    private val _telemetry = MutableStateFlow(LiveTelemetryState())
    val telemetry: StateFlow<LiveTelemetryState> = _telemetry.asStateFlow()

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    private var activeRideId: Long? = null
    private var weatherFetchedForRide: Boolean = false
    private var lastWeatherFetchMs: Long = 0L
    private var lastWeatherCoords: Pair<Double, Double>? = null
    private var weatherFetchInFlight: Boolean = false
    private var enabledFreezeZones: List<FreezeZoneEntity> = emptyList()
    private var activeFreezeZoneId: Long? = null
    private var lastRealFix: Location? = null
    private var previewUpdatesActive = false
    private var isForegroundUiActive = false
    private val pendingPointBuffer = mutableListOf<LiveTrackPoint>()
    private val committedTrackRowIds = mutableMapOf<String, Long>()
    private var tickerJob: Job? = null
    private var flushCounter = 0

    private val previewCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            lastRealFix = loc
            val st = _telemetry.value
            if (st.status == TrackingStatus.IDLE && !st.isMockMode) {
                onGpsLocation(loc)
            }
        }
    }

    init {
        scope.launch {
            repository.ensureSeeded()
            repository.profileFlow.collect { profile ->
                engine.configureAutoPause(profile.autoPauseEnabled, profile.autoPauseDelaySec)
                mediaMonitor.setMinListenSeconds(profile.minTrackListenSec)
                sensorManager.setMountMode(profile.phoneMountMode)
                sensorManager.imuEngine.setCalibrationScale(profile.roughnessCalibrationScale)
                sensorManager.imuEngine.crashDetector.configure(
                    enabled = profile.crashDetectionEnabled,
                    sensitivity = profile.crashDetectionSensitivity
                )
            }
        }

        scope.launch {
            repository.freezeZonesFlow.collect { zones ->
                enabledFreezeZones = zones.filter { it.enabled }
            }
        }

        // Observe live pocket-aware IMU telemetry & impact / crash events
        scope.launch {
            sensorManager.imuState.collect { imu ->
                engine.setImuSnapshot(imu, sensorManager.gnssSatellitesUsed)
                val crashEv = sensorManager.imuEngine.consumeCrashEvent()
                if (crashEv != null && _telemetry.value.status == TrackingStatus.RECORDING) {
                    val pos = _telemetry.value.currentPosition
                    _events.tryEmit(
                        SessionEvent.ShowCrashAlert(
                            event = crashEv,
                            latitude = pos?.latitude ?: lastRealFix?.latitude ?: 0.0,
                            longitude = pos?.longitude ?: lastRealFix?.longitude ?: 0.0,
                            rideId = activeRideId
                        )
                    )
                }
                val impactG = sensorManager.imuEngine.consumeImpactEvent()
                if (impactG != null && crashEv == null && _telemetry.value.status == TrackingStatus.RECORDING) {
                    _events.tryEmit(
                        SessionEvent.ShowToast(
                            "Зафиксирован удар (${String.format(java.util.Locale.US, "%.1f", impactG)}G)"
                        )
                    )
                }
                _telemetry.value = engine.snapshot()
            }
        }

        // Observe BLE heart rate updates (e.g. Mi Smart Band 9 HR Broadcast)
        scope.launch {
            heartRateManager.state.collect { hrState ->
                engine.setHeartRate(hrState.currentBpm)
                _telemetry.value = engine.snapshot()
            }
        }

        // Persist tracks ONLY after the configurable skip filter (default 15s) commits them,
        // and update exact listened seconds as playback continues.
        scope.launch {
            mediaMonitor.trackEvents.collect { event ->
                val rideId = activeRideId ?: return@collect
                when (event) {
                    is TrackPlayRecordEvent.CommitTrack -> {
                        if (_telemetry.value.status != TrackingStatus.RECORDING &&
                            _telemetry.value.status != TrackingStatus.AUTO_PAUSED
                        ) return@collect
                        val pos = _telemetry.value.currentPosition
                        val rowId = repository.addTrackPlay(
                            rideId = rideId,
                            title = event.title,
                            artist = event.artist,
                            album = event.album,
                            packageName = event.packageName,
                            startedAtMs = event.startedAtMs,
                            listenedSeconds = event.listenedSeconds,
                            latitude = pos?.latitude,
                            longitude = pos?.longitude
                        )
                        committedTrackRowIds[event.key] = rowId
                    }
                    is TrackPlayRecordEvent.UpdateDuration -> {
                        val rowId = committedTrackRowIds[event.key] ?: return@collect
                        repository.updateTrackPlayDuration(rowId, event.listenedSeconds)
                    }
                }
            }
        }
    }

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAnyLocationPermission(): Boolean {
        return hasFineLocationPermission() || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startForegroundLocationPreview() {
        isForegroundUiActive = true
        mediaMonitor.setActiveMonitoring(true)
        sensorManager.start()
        if (!hasAnyLocationPermission()) return
        if (previewUpdatesActive) return

        previewFusedClient.lastLocation.addOnSuccessListener { loc ->
            if (loc != null && _telemetry.value.status == TrackingStatus.IDLE) {
                lastRealFix = loc
                onGpsLocation(loc)
            }
        }
        previewFusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { loc ->
                if (loc != null && _telemetry.value.status == TrackingStatus.IDLE) {
                    lastRealFix = loc
                    onGpsLocation(loc)
                }
            }

        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
            .setMinUpdateIntervalMillis(800L)
            .setMinUpdateDistanceMeters(0f)
            .build()
        previewFusedClient.requestLocationUpdates(req, previewCallback, Looper.getMainLooper())
        previewUpdatesActive = true
    }

    fun stopForegroundLocationPreview() {
        isForegroundUiActive = false
        if (previewUpdatesActive) {
            previewFusedClient.removeLocationUpdates(previewCallback)
            previewUpdatesActive = false
        }
        if (_telemetry.value.status == TrackingStatus.IDLE) {
            sensorManager.stop()
            mediaMonitor.setActiveMonitoring(false)
        }
    }

    fun resetGpsAntiSpoofAnchor() {
        antiSpoofFilter.resetTrustAnchor()
        engine.setSpoofAlert(false, null, sensorManager.gnssSatellitesUsed)
        _telemetry.value = engine.snapshot()
        _events.tryEmit(SessionEvent.ShowToast("Фильтр GPS сброшен — ожидание свежей точки"))
    }

    private fun checkActiveFreezeZone(lat: Double, lng: Double): FreezeZoneEntity? {
        val zones = enabledFreezeZones
        if (zones.isEmpty()) {
            activeFreezeZoneId = null
            return null
        }
        val currentId = activeFreezeZoneId
        for (z in zones) {
            val dist = xyz.x91m0n.volttrack.map.SpeedGradientBuilder.haversineMeters(lat, lng, z.latitude, z.longitude)
            // 12 m exit hysteresis prevents flickering right on the circle boundary
            val effectiveRadius = if (z.id == currentId) z.radiusMeters + 12.0 else z.radiusMeters
            if (dist <= effectiveRadius) {
                activeFreezeZoneId = z.id
                return z
            }
        }
        activeFreezeZoneId = null
        return null
    }

    private suspend fun tryAutoConnectSavedHrSensor() {
        val profile = repository.getProfile()
        if (profile.hrSensorAddress.isNotBlank() &&
            heartRateManager.state.value.connectionState == HrConnectionState.DISCONNECTED
        ) {
            heartRateManager.connect(profile.hrSensorAddress, profile.hrSensorName)
        }
    }

    fun startRealRide(startVoltage: Double?): Boolean {
        if (!hasFineLocationPermission()) {
            _events.tryEmit(SessionEvent.RequestLocationPermission)
            return false
        }
        stopSimulationOnly()
        stopForegroundLocationPreview()
        val now = System.currentTimeMillis()
        weatherFetchedForRide = false
        pendingPointBuffer.clear()
        committedTrackRowIds.clear()
        activeFreezeZoneId = null
        mediaMonitor.setActiveMonitoring(true)
        sensorManager.start()
        sensorManager.imuEngine.resetRideMetrics()
        sensorManager.imuEngine.setRecording(true)
        mediaMonitor.resetRideFilterKeepingCurrent()

        val initial = engine.startRide(nowMs = now, mockMode = false, startVoltage = startVoltage)
        _telemetry.value = initial

        val serviceIntent = Intent(context, RideTrackingService::class.java).apply {
            action = RideTrackingService.ACTION_START_SERVICE
        }
        val started = runCatching { ContextCompat.startForegroundService(context, serviceIntent) }
        if (started.isFailure) {
            _events.tryEmit(SessionEvent.ShowToast("Откройте Flowride для запуска GPS-сервиса"))
        }

        scope.launch {
            if (startVoltage != null) {
                repository.updateProfile { it.copy(lastKnownVoltage = startVoltage) }
            }
            val rideId = repository.createRide(
                RideEntity(
                    startedAtMs = now,
                    isMock = false,
                    startVoltage = startVoltage
                )
            )
            activeRideId = rideId
            tryAutoConnectSavedHrSensor()
        }
        startClockTicker()
        return true
    }

    suspend fun findUnfinishedRide(): Pair<RideEntity, Int>? {
        if (activeRideId != null || _telemetry.value.status != TrackingStatus.IDLE) return null
        val ride = repository.getLatestUnfinishedRide() ?: return null
        val count = repository.getTrackPointsForRide(ride.id).size
        return ride to count
    }

    fun resumeRecoveredRide(ride: RideEntity): Boolean {
        if (!ride.isMock && !hasFineLocationPermission()) {
            _events.tryEmit(SessionEvent.RequestLocationPermission)
            return false
        }
        stopSimulationOnly()
        weatherFetchedForRide = ride.weatherTempC != null
        pendingPointBuffer.clear()
        committedTrackRowIds.clear()
        activeRideId = ride.id
        mediaMonitor.resetRideFilterKeepingCurrent()

        scope.launch {
            val savedPoints = repository.getTrackPointsForRide(ride.id)
            _telemetry.value = engine.restoreRide(ride, savedPoints)
            tryAutoConnectSavedHrSensor()
            if (!ride.isMock) {
                val serviceIntent = Intent(context, RideTrackingService::class.java).apply {
                    action = RideTrackingService.ACTION_START_SERVICE
                }
                runCatching { ContextCompat.startForegroundService(context, serviceIntent) }
            }
            startClockTicker()
            _events.tryEmit(SessionEvent.ShowToast("Поездка восстановлена (${savedPoints.size} тчк)"))
        }
        return true
    }

    fun finalizeRecoveredRide(ride: RideEntity) {
        scope.launch {
            val savedPoints = repository.getTrackPointsForRide(ride.id)
            var dist = ride.distanceMeters
            if (dist == 0.0 && savedPoints.size >= 2) {
                for (i in 1 until savedPoints.size) {
                    val a = savedPoints[i - 1]
                    val b = savedPoints[i]
                    dist += xyz.x91m0n.volttrack.map.SpeedGradientBuilder.haversineMeters(
                        a.latitude, a.longitude, b.latitude, b.longitude
                    )
                }
            }
            val endMs = savedPoints.lastOrNull()?.timestampMs ?: System.currentTimeMillis()
            val totalDur = ride.totalDurationMs.takeIf { it > 0L } ?: (endMs - ride.startedAtMs).coerceAtLeast(0L)
            val movingDur = ride.movingDurationMs.takeIf { it > 0L } ?: totalDur
            val maxSpd = ride.maxSpeedKmh.takeIf { it > 0f } ?: (savedPoints.maxOfOrNull { it.smoothedSpeedKmh } ?: 0f)
            val totalAvg = if (totalDur > 1000L) ((dist / 1000.0) / (totalDur / 3_600_000.0)).toFloat() else 0f
            val movAvg = if (movingDur > 1000L) ((dist / 1000.0) / (movingDur / 3_600_000.0)).toFloat() else 0f
            repository.updateRide(
                ride.copy(
                    endedAtMs = endMs,
                    distanceMeters = dist,
                    totalDurationMs = totalDur,
                    movingDurationMs = movingDur,
                    maxSpeedKmh = maxSpd,
                    totalAvgSpeedKmh = totalAvg,
                    movingAvgSpeedKmh = movAvg
                )
            )
            _events.tryEmit(SessionEvent.ShowToast("Прерванная поездка сохранена"))
        }
    }

    fun discardRecoveredRide(rideId: Long) {
        scope.launch {
            repository.deleteRide(rideId)
            _events.tryEmit(SessionEvent.ShowToast("Прерванная запись удалена"))
        }
    }

    fun startMockRide(startVoltage: Double?, fallbackLat: Double, fallbackLng: Double) {
        stopServiceOnly()
        val now = System.currentTimeMillis()
        weatherFetchedForRide = false
        pendingPointBuffer.clear()
        committedTrackRowIds.clear()
        activeFreezeZoneId = null
        mediaMonitor.setActiveMonitoring(true)
        sensorManager.start()
        sensorManager.imuEngine.resetRideMetrics()
        sensorManager.imuEngine.setRecording(true)
        mediaMonitor.resetRideFilterKeepingCurrent()

        val startLat = lastRealFix?.latitude ?: fallbackLat
        val startLng = lastRealFix?.longitude ?: fallbackLng

        val initial = engine.startRide(nowMs = now, mockMode = true, startVoltage = startVoltage)
        _telemetry.value = initial

        scope.launch {
            if (startVoltage != null) {
                repository.updateProfile { it.copy(lastKnownVoltage = startVoltage) }
            }
            val rideId = repository.createRide(
                RideEntity(
                    startedAtMs = now,
                    isMock = true,
                    startVoltage = startVoltage
                )
            )
            activeRideId = rideId
            tryAutoConnectSavedHrSensor()
        }

        startClockTicker()
        mockSimulator.start(
            scope = scope,
            centerLat = startLat,
            centerLng = startLng
        ) { sample ->
            handleIncomingCoordinate(
                latitude = sample.latitude,
                longitude = sample.longitude,
                altitudeMeters = sample.altitudeMeters,
                reportedSpeedMs = sample.speedMs,
                bearingDeg = sample.bearingDeg,
                accuracyMeters = sample.accuracyMeters,
                timestampMs = sample.timestampMs
            )
        }
    }

    fun onGpsLocation(location: Location) {
        if (_telemetry.value.isMockMode && _telemetry.value.status != TrackingStatus.IDLE) return

        val nowMs = System.currentTimeMillis()
        val acc = if (location.hasAccuracy()) location.accuracy else 10f
        val imuNow = sensorManager.imuEngine.snapshot(nowMs)
        val satCount = sensorManager.gnssSatellitesUsed

        // Anti-spoof guard catches indoor 30 km university/РЭБ teleports even with fake ±9–15m accuracy!
        when (val decision = antiSpoofFilter.evaluate(
            lat = location.latitude,
            lng = location.longitude,
            accuracyMeters = acc,
            timestampMs = nowMs,
            imuIsMoving = imuNow.imuIsMoving,
            gnssSatellitesUsed = satCount
        )) {
            is SpoofDecision.RejectedSpoof -> {
                engine.setSpoofAlert(true, decision.jumpKm, satCount)
                _telemetry.value = engine.snapshot()
                return
            }
            SpoofDecision.Trusted -> {
                engine.setSpoofAlert(false, null, satCount)
            }
        }

        lastRealFix = location

        handleIncomingCoordinate(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else 0.0,
            reportedSpeedMs = if (location.hasSpeed()) location.speed else null,
            bearingDeg = if (location.hasBearing()) location.bearing else null,
            accuracyMeters = acc,
            timestampMs = nowMs
        )

        // Smart weather refresh only on trusted fixes (>15 min old OR moved >5 km)
        if (_telemetry.value.status == TrackingStatus.IDLE && shouldAutoRefreshWeather(location.latitude, location.longitude, nowMs)) {
            refreshPreviewWeather(location.latitude, location.longitude)
        }
    }

    private fun shouldAutoRefreshWeather(lat: Double, lng: Double, nowMs: Long): Boolean {
        if (weatherFetchInFlight) return false
        val ageMs = nowMs - lastWeatherFetchMs
        if (lastWeatherFetchMs == 0L || ageMs >= WEATHER_TTL_MS) return true
        val prev = lastWeatherCoords ?: return true
        val movedM = xyz.x91m0n.volttrack.map.SpeedGradientBuilder.haversineMeters(prev.first, prev.second, lat, lng)
        return movedM >= WEATHER_MOVE_METERS
    }

    private fun handleIncomingCoordinate(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double,
        reportedSpeedMs: Float?,
        bearingDeg: Float?,
        accuracyMeters: Float,
        timestampMs: Long
    ) {
        val bpm = heartRateManager.state.value.currentBpm
        val freezeZone = checkActiveFreezeZone(latitude, longitude)
        val imuNow = sensorManager.imuEngine.snapshot(timestampMs)
        val windowShock = sensorManager.imuEngine.consumeWindowPeakShockG().takeIf { it > 0.1f }

        val result = engine.processLocation(
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = altitudeMeters,
            reportedSpeedMs = reportedSpeedMs,
            bearingDeg = bearingDeg,
            accuracyMeters = accuracyMeters,
            timestampMs = timestampMs,
            heartRateBpm = bpm,
            roughnessRms = imuNow.roadRoughnessRms.takeIf { it > 0.01f },
            leanAngleDeg = imuNow.leanAngleDeg,
            peakShockG = windowShock,
            isFrozen = freezeZone != null,
            freezeZoneName = freezeZone?.name,
            imuIsMoving = imuNow.imuIsMoving,
            gnssSatellitesUsed = sensorManager.gnssSatellitesUsed
        )
        _telemetry.value = result.state

        if (freezeZone == null && result.state.status == TrackingStatus.RECORDING) {
            sensorManager.updateFromGpsKinematics(
                speedKmh = result.state.currentSpeedKmh,
                bearingDeg = result.state.currentPosition?.bearingDeg ?: 0f,
                accelMs2 = result.state.currentAccelMs2,
                nowMs = timestampMs
            )
        }

        if (!weatherFetchedForRide && result.state.status == TrackingStatus.RECORDING) {
            weatherFetchedForRide = true
            fetchWeatherForRide(latitude, longitude)
        }

        val accepted = result.acceptedPoint
        if (accepted != null && activeRideId != null) {
            pendingPointBuffer.add(accepted)
            flushCounter++
            if (pendingPointBuffer.size >= 8 || flushCounter % 10 == 0) {
                flushTrackBuffer()
            }
        }
    }

    private fun fetchWeatherForRide(lat: Double, lng: Double) {
        scope.launch {
            val yandexKey = repository.getProfile().yandexWeatherApiKey
            val snap = WeatherRepository.fetchWeather(lat, lng, yandexKey) ?: return@launch
            engine.setWeather(snap)
            _telemetry.value = engine.snapshot()
            val rideId = activeRideId ?: return@launch
            val existing = repository.getRideById(rideId) ?: return@launch
            repository.updateRide(
                existing.copy(
                    weatherTempC = snap.tempC,
                    weatherWindKmh = snap.windSpeedKmh,
                    weatherWindDirDeg = snap.windDirectionDeg,
                    weatherCode = snap.weatherCode,
                    weatherLabel = snap.label
                )
            )
        }
    }

    fun pauseRide() {
        _telemetry.value = engine.pauseRide()
        flushTrackBuffer()
    }

    fun resumeRide() {
        _telemetry.value = engine.resumeRide()
    }

    fun togglePauseResume() {
        when (_telemetry.value.status) {
            TrackingStatus.RECORDING -> pauseRide()
            TrackingStatus.PAUSED, TrackingStatus.AUTO_PAUSED -> resumeRide()
            TrackingStatus.IDLE -> startRealRide(_telemetry.value.startVoltage)
        }
    }

    fun requestStopAndPromptVoltage() {
        val snap = _telemetry.value
        val rideId = activeRideId
        if (snap.status == TrackingStatus.IDLE) return

        _telemetry.value = engine.pauseRide()
        flushTrackBuffer()

        scope.launch {
            val profile = repository.getProfile()
            if (profile.showBatteryMetrics && rideId != null && snap.distanceMeters >= 20.0) {
                _events.tryEmit(
                    SessionEvent.ShowFinishVoltageModal(
                        rideId = rideId,
                        distanceMeters = snap.distanceMeters,
                        startVoltage = snap.startVoltage
                    )
                )
            } else {
                finalizeStop(endVoltage = null)
            }
        }
    }

    fun finalizeStop(endVoltage: Double?) {
        val finalState = engine.snapshot()
        val sensorSummary = engine.getRideSensorSummary()
        val rideId = activeRideId
        sensorManager.imuEngine.setRecording(false)
        stopSimulationOnly()
        stopServiceOnly()
        tickerJob?.cancel()
        if (!isForegroundUiActive) {
            sensorManager.stop()
            mediaMonitor.setActiveMonitoring(false)
        }

        val pointsToFlush = pendingPointBuffer.toList()
        pendingPointBuffer.clear()
        _telemetry.value = engine.stopRide()
        activeRideId = null
        activeFreezeZoneId = null
        committedTrackRowIds.clear()

        if (rideId == null) return

        scope.launch {
            if (pointsToFlush.isNotEmpty()) {
                repository.appendTrackPoints(rideId, pointsToFlush)
            }

            if (finalState.distanceMeters < 15.0 && finalState.trackPoints.size < 2) {
                repository.deleteRide(rideId)
                _events.tryEmit(SessionEvent.ShowToast("Короткая запись не сохранена"))
                return@launch
            }

            val profile = repository.getProfile()
            val startV = finalState.startVoltage
            val batteryRes = if (startV != null && endVoltage != null) {
                BatteryCalculator.calculateConsumption(
                    startVoltage = startV,
                    endVoltage = endVoltage,
                    distanceMeters = finalState.distanceMeters,
                    profile = profile
                )
            } else {
                null
            }

            if (endVoltage != null) {
                repository.updateProfile { it.copy(lastKnownVoltage = endVoltage) }
            }

            val existing = repository.getRideById(rideId)
            if (existing != null) {
                val updated = existing.copy(
                    endedAtMs = System.currentTimeMillis(),
                    distanceMeters = finalState.distanceMeters,
                    totalDurationMs = finalState.totalDurationMs,
                    movingDurationMs = finalState.movingDurationMs,
                    totalAvgSpeedKmh = finalState.totalAvgSpeedKmh,
                    movingAvgSpeedKmh = finalState.movingAvgSpeedKmh,
                    maxSpeedKmh = finalState.maxSpeedKmh,
                    elevationGainMeters = finalState.elevationGainMeters,
                    elevationLossMeters = finalState.elevationLossMeters,
                    avgHeartRateBpm = finalState.avgHeartRateBpm,
                    maxHeartRateBpm = finalState.maxHeartRateBpm,
                    endVoltage = endVoltage,
                    consumedWh = batteryRes?.consumedWh,
                    whPerKm = batteryRes?.whPerKm,
                    avgRoughnessRms = sensorSummary.avgRoughnessRms,
                    maxShockG = sensorSummary.maxShockG,
                    impactCount = sensorSummary.impactCount,
                    maxLeanAngleDeg = sensorSummary.maxLeanAngleDeg
                )
                repository.updateRide(updated)

                if (profile.webhookUrl.isNotBlank()) {
                    WebhookWorker.enqueue(context, rideId, profile.webhookWifiOnly)
                }
                // Raw GPS is default — smart hybrid road-snapping runs strictly on user request!
            }

            _events.tryEmit(SessionEvent.ShowToast("Поездка сохранена"))
        }
    }

    suspend fun snapRideToRoadsDetailed(rideId: Long): RoadMatchResult {
        val raw = repository.getTrackPointsForRide(rideId)
        val result = OsrmMapMatcher.matchTrackDetailed(raw)
        if (result is RoadMatchResult.Success) {
            repository.saveMatchedTrackJson(rideId, OsrmMapMatcher.encodeTrackPoints(result.points))
        }
        return result
    }

    fun updateActiveStartVoltage(voltage: Double?) {
        engine.setStartVoltage(voltage)
        _telemetry.value = engine.snapshot()
        val rideId = activeRideId ?: return
        scope.launch {
            if (voltage != null) {
                repository.updateProfile { it.copy(lastKnownVoltage = voltage) }
            }
            val ride = repository.getRideById(rideId) ?: return@launch
            repository.updateRide(ride.copy(startVoltage = voltage))
        }
    }

    fun refreshPreviewWeather(
        lat: Double,
        lng: Double,
        manual: Boolean = false,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        if (weatherFetchInFlight) {
            onComplete?.invoke(false)
            return
        }
        weatherFetchInFlight = true
        scope.launch {
            try {
                val yandexKey = repository.getProfile().yandexWeatherApiKey
                val snap = WeatherRepository.fetchWeather(lat, lng, yandexKey)
                if (snap != null) {
                    lastWeatherFetchMs = System.currentTimeMillis()
                    lastWeatherCoords = lat to lng
                    engine.setWeather(snap)
                    _telemetry.value = engine.snapshot()
                    onComplete?.invoke(true)
                } else {
                    if (manual) {
                        _events.tryEmit(SessionEvent.ShowToast("Не удалось обновить погоду — проверьте интернет"))
                    }
                    onComplete?.invoke(false)
                }
            } finally {
                weatherFetchInFlight = false
            }
        }
    }

    fun refreshWeatherIfStale(lat: Double, lng: Double) {
        val now = System.currentTimeMillis()
        if (lastWeatherFetchMs == 0L || (now - lastWeatherFetchMs) >= WEATHER_RESUME_TTL_MS) {
            refreshPreviewWeather(lat, lng)
        }
    }

    private fun flushTrackBuffer() {
        val rideId = activeRideId ?: return
        val batch = pendingPointBuffer.toList()
        pendingPointBuffer.clear()
        val snap = engine.snapshot()
        val sensorSummary = engine.getRideSensorSummary()
        scope.launch {
            if (batch.isNotEmpty()) {
                repository.appendTrackPoints(rideId, batch)
            }
            val existing = repository.getRideById(rideId) ?: return@launch
            if (existing.endedAtMs == null) {
                repository.updateRide(
                    existing.copy(
                        distanceMeters = snap.distanceMeters,
                        totalDurationMs = snap.totalDurationMs,
                        movingDurationMs = snap.movingDurationMs,
                        totalAvgSpeedKmh = snap.totalAvgSpeedKmh,
                        movingAvgSpeedKmh = snap.movingAvgSpeedKmh,
                        maxSpeedKmh = snap.maxSpeedKmh,
                        elevationGainMeters = snap.elevationGainMeters,
                        elevationLossMeters = snap.elevationLossMeters,
                        avgHeartRateBpm = snap.avgHeartRateBpm,
                        maxHeartRateBpm = snap.maxHeartRateBpm,
                        avgRoughnessRms = sensorSummary.avgRoughnessRms,
                        maxShockG = sensorSummary.maxShockG,
                        impactCount = sensorSummary.impactCount,
                        maxLeanAngleDeg = sensorSummary.maxLeanAngleDeg
                    )
                )
            }
        }
    }

    private fun startClockTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _telemetry.value = engine.advanceClock()
            }
        }
    }

    private fun stopSimulationOnly() {
        mockSimulator.stop()
    }

    private fun stopServiceOnly() {
        val stopIntent = Intent(context, RideTrackingService::class.java).apply {
            action = RideTrackingService.ACTION_STOP_SERVICE
        }
        context.startService(stopIntent)
    }

    companion object {
        private const val WEATHER_TTL_MS = 15L * 60L * 1000L
        private const val WEATHER_RESUME_TTL_MS = 10L * 60L * 1000L
        private const val WEATHER_MOVE_METERS = 5_000.0
    }
}
