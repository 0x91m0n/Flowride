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
    data class ShowToast(val message: String) : SessionEvent
}

class RideSessionCoordinator(
    private val context: Context,
    val repository: VoltTrackRepository,
    val mediaMonitor: MediaPlaybackMonitor,
    val heartRateManager: HeartRateBleManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = RideTelemetryEngine()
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
    private var previewWeatherFetched: Boolean = false
    private var lastRealFix: Location? = null
    private var previewUpdatesActive = false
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
        if (previewUpdatesActive) {
            previewFusedClient.removeLocationUpdates(previewCallback)
            previewUpdatesActive = false
        }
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
        lastRealFix = location
        if (_telemetry.value.isMockMode && _telemetry.value.status != TrackingStatus.IDLE) return

        handleIncomingCoordinate(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else 0.0,
            reportedSpeedMs = if (location.hasSpeed()) location.speed else null,
            bearingDeg = if (location.hasBearing()) location.bearing else null,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 10f,
            timestampMs = System.currentTimeMillis()
        )

        if (!previewWeatherFetched && _telemetry.value.status == TrackingStatus.IDLE) {
            previewWeatherFetched = true
            refreshPreviewWeather(location.latitude, location.longitude)
        }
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
        val result = engine.processLocation(
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = altitudeMeters,
            reportedSpeedMs = reportedSpeedMs,
            bearingDeg = bearingDeg,
            accuracyMeters = accuracyMeters,
            timestampMs = timestampMs,
            heartRateBpm = bpm
        )
        _telemetry.value = result.state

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
        val rideId = activeRideId
        stopSimulationOnly()
        stopServiceOnly()
        tickerJob?.cancel()

        val pointsToFlush = pendingPointBuffer.toList()
        pendingPointBuffer.clear()
        _telemetry.value = engine.stopRide()
        activeRideId = null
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
                    whPerKm = batteryRes?.whPerKm
                )
                repository.updateRide(updated)

                if (profile.webhookUrl.isNotBlank()) {
                    WebhookWorker.enqueue(context, rideId, profile.webhookWifiOnly)
                }

                launch {
                    snapRideToRoadsDetailed(rideId)
                }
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

    fun refreshPreviewWeather(lat: Double, lng: Double) {
        scope.launch {
            val yandexKey = repository.getProfile().yandexWeatherApiKey
            val snap = WeatherRepository.fetchWeather(lat, lng, yandexKey) ?: return@launch
            engine.setWeather(snap)
            _telemetry.value = engine.snapshot()
        }
    }

    private fun flushTrackBuffer() {
        val rideId = activeRideId ?: return
        val batch = pendingPointBuffer.toList()
        pendingPointBuffer.clear()
        val snap = engine.snapshot()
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
                        maxHeartRateBpm = snap.maxHeartRateBpm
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
}
