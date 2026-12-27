package xyz.x91m0n.volttrack.tracking

import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.TrackSpikeCleaner
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.domain.model.WeatherSnapshot
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class RideTelemetryEngine(
    private val maxAccuracyMeters: Float = 45f,
    private val driftThresholdKmh: Float = 1.8f,
    private val autoPauseResumeThresholdKmh: Float = 3.5f,
    private val maxPlausibleSpeedKmh: Float = 120f,
    private val smoothingWindowSize: Int = 4
) {
    private var status: TrackingStatus = TrackingStatus.IDLE
    private var isMockMode: Boolean = false
    private var autoPauseEnabled: Boolean = true
    private var autoPauseDelayMs: Long = 120_000L

    private var rideStartedAtMs: Long = 0L
    private var lastTickWallMs: Long = 0L
    private var lastMovingWallMs: Long = 0L
    private var lastValidPoint: LiveTrackPoint? = null
    private var pendingJumpAnchor: LiveTrackPoint? = null
    private var consecutiveJumpCount: Int = 0
    private var lastAcceptedRawTimestampMs: Long = 0L

    private var totalActiveDurationMs: Long = 0L
    private var movingDurationMs: Long = 0L
    private var distanceMeters: Double = 0.0
    private var currentAltitudeMeters: Double? = null
    private var elevationGainMeters: Double = 0.0
    private var elevationLossMeters: Double = 0.0
    private var currentGradePercent: Float = 0f
    private var currentAccelMs2: Float = 0f
    private var maxSpeedKmh: Float = 0f
    private var currentSpeedKmh: Float = 0f
    private var lastSmoothedSpeedKmh: Float = 0f
    private var currentAccuracyMeters: Float? = null
    private var currentHeartRateBpm: Int? = null
    private var hrSum: Long = 0L
    private var hrCount: Int = 0
    private var maxHeartRateBpm: Int? = null
    private var startVoltage: Double? = null
    private var weather: WeatherSnapshot? = null

    // Freeze zone, anti-spoof & IMU state
    private var isInFreezeZone: Boolean = false
    private var activeFreezeZoneName: String? = null
    private var wasFrozenLastTick: Boolean = false
    private var freezeExitSettleUntilMs: Long = 0L
    private var gpsSpoofSuspected: Boolean = false
    private var gpsSpoofJumpKm: Double? = null
    private var gnssSatellitesUsed: Int? = null
    private var latestImuSnapshot: ImuLiveSnapshot = ImuLiveSnapshot()
    private var roughnessSum: Double = 0.0
    private var roughnessCount: Int = 0
    private var rideMaxLeanAngleDeg: Float = 0f

    private val speedWindow = ArrayDeque<Float>(smoothingWindowSize)
    private val rawAltitudeWindow = ArrayDeque<Double>(5)
    private val trackPoints = mutableListOf<LiveTrackPoint>()
    private val speedHistory = mutableListOf<Float>()
    private val altitudeHistory = mutableListOf<Float>()
    private val heartRateHistory = mutableListOf<Int>()
    private var lastHistorySampleMs: Long = 0L

    fun configureAutoPause(enabled: Boolean, delaySeconds: Int) {
        autoPauseEnabled = enabled
        autoPauseDelayMs = (delaySeconds.coerceIn(5, 600)) * 1000L
    }

    fun startRide(
        nowMs: Long = System.currentTimeMillis(),
        mockMode: Boolean = false,
        startVoltage: Double? = null
    ): LiveTelemetryState {
        resetInternal()
        status = TrackingStatus.RECORDING
        isMockMode = mockMode
        this.startVoltage = startVoltage
        rideStartedAtMs = nowMs
        lastTickWallMs = nowMs
        lastMovingWallMs = nowMs
        return snapshot()
    }

    fun pauseRide(nowMs: Long = System.currentTimeMillis()): LiveTelemetryState {
        if (status == TrackingStatus.RECORDING || status == TrackingStatus.AUTO_PAUSED) {
            advanceClock(nowMs)
            status = TrackingStatus.PAUSED
            currentSpeedKmh = 0f
            currentAccelMs2 = 0f
        }
        return snapshot()
    }

    fun resumeRide(nowMs: Long = System.currentTimeMillis()): LiveTelemetryState {
        if (status == TrackingStatus.PAUSED || status == TrackingStatus.AUTO_PAUSED) {
            status = TrackingStatus.RECORDING
            lastTickWallMs = nowMs
            lastMovingWallMs = nowMs
            lastValidPoint = null // avoid bridging pause gap
            pendingJumpAnchor = null
            consecutiveJumpCount = 0
        }
        return snapshot()
    }

    fun stopRide(): LiveTelemetryState {
        status = TrackingStatus.IDLE
        currentSpeedKmh = 0f
        currentAccelMs2 = 0f
        return snapshot()
    }

    fun restoreRide(
        ride: RideEntity,
        savedPoints: List<LiveTrackPoint>,
        nowMs: Long = System.currentTimeMillis()
    ): LiveTelemetryState {
        resetInternal()
        status = TrackingStatus.RECORDING
        isMockMode = ride.isMock
        startVoltage = ride.startVoltage
        rideStartedAtMs = ride.startedAtMs
        lastTickWallMs = nowMs
        lastMovingWallMs = nowMs
        lastValidPoint = null // avoid bridging gap across process death

        distanceMeters = ride.distanceMeters
        totalActiveDurationMs = ride.totalDurationMs
        movingDurationMs = ride.movingDurationMs
        maxSpeedKmh = ride.maxSpeedKmh
        elevationGainMeters = ride.elevationGainMeters
        elevationLossMeters = ride.elevationLossMeters

        if (savedPoints.isNotEmpty()) {
            trackPoints.addAll(savedPoints)
            val lastAlt = savedPoints.last().altitudeMeters
            if (lastAlt != 0.0) currentAltitudeMeters = lastAlt
            val step = ((savedPoints.size - 1) / 159).coerceAtLeast(1)
            for (i in savedPoints.indices step step) {
                val p = savedPoints[i]
                speedHistory.add(p.smoothedSpeedKmh)
                altitudeHistory.add(p.altitudeMeters.toFloat())
                p.heartRateBpm?.let { bpm ->
                    heartRateHistory.add(bpm)
                    hrSum += bpm
                    hrCount++
                    if (maxHeartRateBpm == null || bpm > maxHeartRateBpm!!) {
                        maxHeartRateBpm = bpm
                    }
                }
            }
            if (ride.maxSpeedKmh == 0f) {
                maxSpeedKmh = savedPoints.maxOfOrNull { it.smoothedSpeedKmh } ?: 0f
            }
            if (distanceMeters == 0.0 && savedPoints.size >= 2) {
                var sum = 0.0
                for (i in 1 until savedPoints.size) {
                    val a = savedPoints[i - 1]
                    val b = savedPoints[i]
                    sum += SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                }
                distanceMeters = sum
            }
        }
        return snapshot(overridePosition = savedPoints.lastOrNull())
    }

    fun setStartVoltage(voltage: Double?) {
        startVoltage = voltage
    }

    fun setHeartRate(bpm: Int?) {
        currentHeartRateBpm = bpm
        if (bpm != null && status == TrackingStatus.RECORDING) {
            hrSum += bpm
            hrCount++
            val curMax = maxHeartRateBpm
            if (curMax == null || bpm > curMax) {
                maxHeartRateBpm = bpm
            }
        }
    }

    fun setWeather(snapshot: WeatherSnapshot) {
        weather = snapshot
    }

    fun setImuSnapshot(imu: ImuLiveSnapshot, satCount: Int? = gnssSatellitesUsed) {
        latestImuSnapshot = imu
        gnssSatellitesUsed = satCount
    }

    fun setSpoofAlert(suspected: Boolean, jumpKm: Double? = null, satCount: Int? = gnssSatellitesUsed) {
        gpsSpoofSuspected = suspected
        gpsSpoofJumpKm = if (suspected) jumpKm else null
        gnssSatellitesUsed = satCount
    }

    fun getRideSensorSummary(): RideSensorSummary = RideSensorSummary(
        avgRoughnessRms = if (roughnessCount > 0) (roughnessSum / roughnessCount).toFloat() else null,
        maxShockG = latestImuSnapshot.peakShockG.takeIf { it > 0.1f },
        impactCount = latestImuSnapshot.impactCount,
        maxLeanAngleDeg = rideMaxLeanAngleDeg.takeIf { it > 0.1f }
    )

    data class RideSensorSummary(
        val avgRoughnessRms: Float?,
        val maxShockG: Float?,
        val impactCount: Int,
        val maxLeanAngleDeg: Float?
    )

    fun advanceClock(nowMs: Long = System.currentTimeMillis()): LiveTelemetryState {
        val dt = (nowMs - lastTickWallMs).coerceAtLeast(0L)
        lastTickWallMs = nowMs
        if (status == TrackingStatus.RECORDING) {
            totalActiveDurationMs += dt
            if (currentSpeedKmh >= driftThresholdKmh) {
                movingDurationMs += dt
                lastMovingWallMs = nowMs
            } else if (autoPauseEnabled && (nowMs - lastMovingWallMs) >= autoPauseDelayMs) {
                status = TrackingStatus.AUTO_PAUSED
                currentSpeedKmh = 0f
                currentAccelMs2 = 0f
            }
        }
        return snapshot()
    }

    data class ProcessResult(
        val acceptedPoint: LiveTrackPoint?,
        val state: LiveTelemetryState
    )

    fun processLocation(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double,
        reportedSpeedMs: Float?,
        bearingDeg: Float?,
        accuracyMeters: Float,
        timestampMs: Long,
        heartRateBpm: Int? = currentHeartRateBpm,
        roughnessRms: Float? = null,
        leanAngleDeg: Float? = null,
        peakShockG: Float? = null,
        isFrozen: Boolean = false,
        freezeZoneName: String? = null,
        imuIsMoving: Boolean = false,
        gnssSatellitesUsed: Int? = null
    ): ProcessResult {
        currentAccuracyMeters = accuracyMeters
        if (gnssSatellitesUsed != null) {
            this.gnssSatellitesUsed = gnssSatellitesUsed
        }
        val filteredAltitude = if (altitudeMeters != 0.0) {
            if (rawAltitudeWindow.size >= 5) rawAltitudeWindow.removeFirst()
            rawAltitudeWindow.addLast(altitudeMeters)
            val sorted = rawAltitudeWindow.sorted()
            sorted[sorted.size / 2]
        } else {
            currentAltitudeMeters ?: 0.0
        }
        if (filteredAltitude != 0.0) {
            currentAltitudeMeters = filteredAltitude
        }
        if (heartRateBpm != null) {
            currentHeartRateBpm = heartRateBpm
        }

        isInFreezeZone = isFrozen
        activeFreezeZoneName = if (isFrozen) freezeZoneName else null

        // Freeze Zone suppression (e.g. bridge elevator / tunnel): pause distance & points cleanly
        if (isFrozen && (status == TrackingStatus.RECORDING || status == TrackingStatus.AUTO_PAUSED)) {
            wasFrozenLastTick = true
            currentSpeedKmh = 0f
            currentAccelMs2 = 0f
            advanceClock(timestampMs)
            return ProcessResult(null, snapshot())
        }
        if (wasFrozenLastTick && !isFrozen) {
            // Avoid bridging elevator / tunnel gap with a fake jump or bogus distance
            wasFrozenLastTick = false
            freezeExitSettleUntilMs = timestampMs + 4000L
            lastValidPoint = null
            pendingJumpAnchor = null
            consecutiveJumpCount = 0
            speedWindow.clear()
        }

        // Wait briefly after exiting a freeze zone until satellite lock settles (<= 22m)
        if (timestampMs < freezeExitSettleUntilMs && accuracyMeters > 22f &&
            (status == TrackingStatus.RECORDING || status == TrackingStatus.AUTO_PAUSED)
        ) {
            advanceClock(timestampMs)
            return ProcessResult(null, snapshot())
        }

        // Reject noisy GPS fixes from track/distance, but keep map marker responsive on coarse urban fixes (<= 85m)
        if (accuracyMeters > maxAccuracyMeters) {
            if (accuracyMeters <= 85f) {
                val coarseMarker = LiveTrackPoint(
                    timestampMs = timestampMs,
                    latitude = latitude,
                    longitude = longitude,
                    altitudeMeters = altitudeMeters,
                    speedKmh = currentSpeedKmh,
                    smoothedSpeedKmh = currentSpeedKmh,
                    bearingDeg = bearingDeg ?: lastValidPoint?.bearingDeg ?: 0f,
                    accuracyMeters = accuracyMeters,
                    heartRateBpm = heartRateBpm
                )
                return ProcessResult(null, snapshot(overridePosition = coarseMarker))
            }
            return ProcessResult(null, snapshot())
        }

        if (status == TrackingStatus.IDLE || status == TrackingStatus.PAUSED) {
            val previewBearing = bearingDeg ?: lastValidPoint?.bearingDeg ?: 0f
            val previewPoint = LiveTrackPoint(
                timestampMs = timestampMs,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters,
                speedKmh = 0f,
                smoothedSpeedKmh = 0f,
                bearingDeg = previewBearing,
                accuracyMeters = accuracyMeters,
                heartRateBpm = heartRateBpm
            )
            if (status == TrackingStatus.IDLE) {
                lastValidPoint = previewPoint
            }
            return ProcessResult(null, snapshot(overridePosition = previewPoint))
        }

        val prev = lastValidPoint
        val dtSec = if (prev != null && timestampMs > prev.timestampMs) {
            (timestampMs - prev.timestampMs) / 1000.0
        } else if (lastAcceptedRawTimestampMs > 0L && timestampMs > lastAcceptedRawTimestampMs) {
            (timestampMs - lastAcceptedRawTimestampMs) / 1000.0
        } else {
            1.0
        }

        val segmentDistMeters = if (prev != null) {
            SpeedGradientBuilder.haversineMeters(prev.latitude, prev.longitude, latitude, longitude)
        } else {
            0.0
        }

        val computedSpeedKmh = if (prev != null && dtSec > 0.05) {
            ((segmentDistMeters / dtSec) * 3.6).toFloat()
        } else {
            0f
        }

        val rawSpeedKmh = when {
            reportedSpeedMs != null && reportedSpeedMs >= 0f -> reportedSpeedMs * 3.6f
            else -> computedSpeedKmh
        }

        // Reject impossible GPS teleport spikes & single-step intersection jumps
        val plausibleMaxDist = if (prev != null && dtSec in 0.1..4.0) {
            maxOf(20.0, ((lastSmoothedSpeedKmh / 3.6) + 6.0) * dtSec + accuracyMeters * 0.5)
        } else {
            Double.MAX_VALUE
        }
        val isSingleStepJump = prev != null && dtSec in 0.1..4.0 &&
            segmentDistMeters > plausibleMaxDist &&
            computedSpeedKmh > maxOf(lastSmoothedSpeedKmh + 35f, 68f)

        if (prev != null && (computedSpeedKmh > maxPlausibleSpeedKmh || rawSpeedKmh > maxPlausibleSpeedKmh || isSingleStepJump)) {
            val allowReanchor = segmentDistMeters <= 1500.0 || (trackPoints.size <= 1 && !gpsSpoofSuspected)
            if (!allowReanchor) {
                return ProcessResult(null, snapshot())
            }
            val candidatePoint = LiveTrackPoint(
                timestampMs = timestampMs,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters,
                speedKmh = 0f,
                smoothedSpeedKmh = 0f,
                bearingDeg = bearingDeg ?: prev.bearingDeg,
                accuracyMeters = accuracyMeters,
                heartRateBpm = heartRateBpm,
                roughnessRms = roughnessRms,
                leanAngleDeg = leanAngleDeg,
                peakShockG = peakShockG
            )
            val anchor = pendingJumpAnchor
            if (anchor != null &&
                SpeedGradientBuilder.haversineMeters(anchor.latitude, anchor.longitude, latitude, longitude) <= 50.0
            ) {
                consecutiveJumpCount++
                pendingJumpAnchor = candidatePoint
            } else {
                consecutiveJumpCount = 1
                pendingJumpAnchor = candidatePoint
            }
            if (consecutiveJumpCount >= 3) {
                lastValidPoint = candidatePoint
                lastAcceptedRawTimestampMs = timestampMs
                pendingJumpAnchor = null
                consecutiveJumpCount = 0
                speedWindow.clear()
                return ProcessResult(null, snapshot(overridePosition = candidatePoint))
            }
            return ProcessResult(null, snapshot())
        }

        pendingJumpAnchor = null
        consecutiveJumpCount = 0
        lastAcceptedRawTimestampMs = timestampMs

        // Auto-resume check when auto-paused
        if (status == TrackingStatus.AUTO_PAUSED) {
            if (rawSpeedKmh >= autoPauseResumeThresholdKmh) {
                status = TrackingStatus.RECORDING
                lastTickWallMs = timestampMs
                lastMovingWallMs = timestampMs
            } else {
                currentSpeedKmh = 0f
                val stationaryPt = LiveTrackPoint(
                    timestampMs = timestampMs,
                    latitude = latitude,
                    longitude = longitude,
                    altitudeMeters = altitudeMeters,
                    speedKmh = 0f,
                    smoothedSpeedKmh = 0f,
                    bearingDeg = bearingDeg ?: prev?.bearingDeg ?: 0f,
                    accuracyMeters = accuracyMeters,
                    heartRateBpm = heartRateBpm
                )
                return ProcessResult(null, snapshot(overridePosition = stationaryPt))
            }
        }

        // Drift suppression at traffic lights (stronger lock when IMU shows no motion)
        val hasRealImu = latestImuSnapshot.roadRoughnessRms > 0f || imuIsMoving || latestImuSnapshot.hasBarometer
        val reportedSpeedKmh = reportedSpeedMs?.takeIf { it >= 0f }?.let { it * 3.6f }
        val isStationaryDrift = if (prev != null && (reportedSpeedKmh == null || reportedSpeedKmh < 4.5f) && rawSpeedKmh < 4.5f) {
            val imuLock = hasRealImu && !imuIsMoving && segmentDistMeters < maxOf(14.0, accuracyMeters * 1.1)
            val microJitter = segmentDistMeters < maxOf(2.2, accuracyMeters * 0.42)
            imuLock || microJitter
        } else {
            false
        }
        val effectiveSpeedKmh = if (rawSpeedKmh < driftThresholdKmh || isStationaryDrift) 0f else rawSpeedKmh
        if (speedWindow.size >= smoothingWindowSize) {
            speedWindow.removeFirst()
        }
        speedWindow.addLast(effectiveSpeedKmh)
        val smoothed = if (effectiveSpeedKmh == 0f && speedWindow.count { it == 0f } >= 2) {
            0f
        } else {
            speedWindow.sum() / speedWindow.size.toFloat()
        }

        if (dtSec in 0.2..10.0) {
            val dvMs = (smoothed - lastSmoothedSpeedKmh) / 3.6f
            currentAccelMs2 = (dvMs / dtSec.toFloat()).coerceIn(-6f, 6f)
        }
        lastSmoothedSpeedKmh = smoothed

        currentSpeedKmh = smoothed
        if (smoothed > maxSpeedKmh) {
            maxSpeedKmh = smoothed
        }

        advanceClock(timestampMs)

        // Accumulate distance & elevation gain/loss/grade
        val isMovingSample = effectiveSpeedKmh >= driftThresholdKmh
        if (prev != null && isMovingSample && segmentDistMeters >= 0.5) {
            distanceMeters += segmentDistMeters
            val altDelta = filteredAltitude - prev.altitudeMeters
            if (altDelta in 0.5..35.0) {
                elevationGainMeters += altDelta
            } else if (altDelta in -35.0..-0.5) {
                elevationLossMeters += -altDelta
            }
            if (segmentDistMeters >= 5.0 && kotlin.math.abs(altDelta) <= 25.0) {
                currentGradePercent = ((altDelta / segmentDistMeters) * 100.0).toFloat().coerceIn(-25f, 25f)
            }
        }

        val resolvedBearing = when {
            bearingDeg != null && bearingDeg > 0f && isMovingSample -> bearingDeg
            prev != null && segmentDistMeters > 1.5 -> computeBearing(
                prev.latitude, prev.longitude, latitude, longitude
            )
            else -> prev?.bearingDeg ?: 0f
        }

        val point = LiveTrackPoint(
            timestampMs = timestampMs,
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = filteredAltitude,
            speedKmh = effectiveSpeedKmh,
            smoothedSpeedKmh = smoothed,
            bearingDeg = resolvedBearing,
            accuracyMeters = accuracyMeters,
            heartRateBpm = heartRateBpm,
            roughnessRms = roughnessRms,
            leanAngleDeg = leanAngleDeg,
            peakShockG = peakShockG
        )

        if (isMovingSample && roughnessRms != null && roughnessRms > 0.01f) {
            roughnessSum += roughnessRms
            roughnessCount++
        }
        if (leanAngleDeg != null) {
            val absLean = kotlin.math.abs(leanAngleDeg)
            if (absLean > rideMaxLeanAngleDeg) rideMaxLeanAngleDeg = absLean
        }

        val shouldAppend = trackPoints.isEmpty() || (isMovingSample && segmentDistMeters >= 0.8)
        if (shouldAppend) {
            trackPoints.add(point)
            lastValidPoint = point
            // Online retroactive V-spike scrubber: immediately drop single-point lightning bolts
            if (trackPoints.size >= 3) {
                val n = trackPoints.size
                val a = trackPoints[n - 3]
                val b = trackPoints[n - 2]
                val c = trackPoints[n - 1]
                if (TrackSpikeCleaner.isSpikeVertex(a, b, c)) {
                    val dAB = SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                    val dBC = SpeedGradientBuilder.haversineMeters(b.latitude, b.longitude, c.latitude, c.longitude)
                    val dAC = SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, c.latitude, c.longitude)
                    distanceMeters = (distanceMeters - (dAB + dBC - dAC)).coerceAtLeast(0.0)
                    trackPoints.removeAt(n - 2)
                    maxSpeedKmh = trackPoints.maxOfOrNull { it.smoothedSpeedKmh } ?: 0f
                }
            }
            // Online multi-point needle scrubber: wipes closing 2..9 pt GPS spurs live
            TrackSpikeCleaner.findTrailingNeedleStart(trackPoints)?.let { startIdx ->
                val endIdx = trackPoints.lastIndex
                if (endIdx > startIdx + 1) {
                    var removedDist = 0.0
                    for (k in startIdx until endIdx) {
                        removedDist += SpeedGradientBuilder.haversineMeters(
                            trackPoints[k].latitude, trackPoints[k].longitude,
                            trackPoints[k + 1].latitude, trackPoints[k + 1].longitude
                        )
                    }
                    val shortcutDist = SpeedGradientBuilder.haversineMeters(
                        trackPoints[startIdx].latitude, trackPoints[startIdx].longitude,
                        trackPoints[endIdx].latitude, trackPoints[endIdx].longitude
                    )
                    repeat(endIdx - startIdx - 1) { trackPoints.removeAt(startIdx + 1) }
                    distanceMeters = (distanceMeters - (removedDist - shortcutDist)).coerceAtLeast(0.0)
                    maxSpeedKmh = trackPoints.maxOfOrNull { it.smoothedSpeedKmh } ?: 0f
                }
            }
        } else if (lastValidPoint == null) {
            lastValidPoint = point
        }

        if (timestampMs - lastHistorySampleMs >= 1500L || speedHistory.isEmpty()) {
            speedHistory.add(smoothed)
            if (speedHistory.size > 160) speedHistory.removeAt(0)
            altitudeHistory.add(altitudeMeters.toFloat())
            if (altitudeHistory.size > 160) altitudeHistory.removeAt(0)
            heartRateBpm?.let { bpm ->
                heartRateHistory.add(bpm)
                if (heartRateHistory.size > 160) heartRateHistory.removeAt(0)
            }
            lastHistorySampleMs = timestampMs
        }

        return ProcessResult(if (shouldAppend) point else null, snapshot(overridePosition = point))
    }

    fun snapshot(overridePosition: LiveTrackPoint? = null): LiveTelemetryState {
        val totalHours = totalActiveDurationMs / 3_600_000.0
        val movingHours = movingDurationMs / 3_600_000.0
        val distKm = distanceMeters / 1000.0
        val totalAvg = if (totalHours > 0.0005) (distKm / totalHours).toFloat() else 0f
        val movingAvg = if (movingHours > 0.0005) (distKm / movingHours).toFloat() else 0f
        val avgHr = if (hrCount > 0) (hrSum / hrCount).toInt() else null

        return LiveTelemetryState(
            status = status,
            isMockMode = isMockMode,
            currentSpeedKmh = currentSpeedKmh,
            maxSpeedKmh = maxSpeedKmh,
            totalAvgSpeedKmh = totalAvg,
            movingAvgSpeedKmh = movingAvg,
            distanceMeters = distanceMeters,
            currentAltitudeMeters = currentAltitudeMeters,
            elevationGainMeters = elevationGainMeters,
            elevationLossMeters = elevationLossMeters,
            currentGradePercent = currentGradePercent,
            currentAccelMs2 = currentAccelMs2,
            currentHeartRateBpm = currentHeartRateBpm,
            avgHeartRateBpm = avgHr,
            maxHeartRateBpm = maxHeartRateBpm,
            totalDurationMs = totalActiveDurationMs,
            movingDurationMs = movingDurationMs,
            currentAccuracyMeters = currentAccuracyMeters,
            currentPosition = overridePosition ?: trackPoints.lastOrNull() ?: lastValidPoint,
            trackPoints = trackPoints.toList(),
            speedHistory = speedHistory.toList(),
            altitudeHistory = altitudeHistory.toList(),
            heartRateHistory = heartRateHistory.toList(),
            startVoltage = startVoltage,
            weatherTempC = weather?.tempC,
            weatherWindKmh = weather?.windSpeedKmh,
            weatherWindDirDeg = weather?.windDirectionDeg,
            weatherCode = weather?.weatherCode,
            weatherLabel = weather?.label,
            weatherSnapshot = weather,
            forwardG = latestImuSnapshot.forwardG,
            lateralG = latestImuSnapshot.lateralG,
            leanAngleDeg = latestImuSnapshot.leanAngleDeg,
            roadRoughnessRms = latestImuSnapshot.roadRoughnessRms,
            roadQualityLabel = latestImuSnapshot.roadQualityLabel,
            peakShockG = latestImuSnapshot.peakShockG,
            impactCount = latestImuSnapshot.impactCount,
            hasBarometer = latestImuSnapshot.hasBarometer,
            baroPressureHpa = latestImuSnapshot.baroPressureHpa,
            phoneMountMode = latestImuSnapshot.phoneMountMode,
            isMountCalibrated = latestImuSnapshot.isMountCalibrated,
            isInFreezeZone = isInFreezeZone,
            activeFreezeZoneName = activeFreezeZoneName,
            gpsSpoofSuspected = gpsSpoofSuspected,
            gpsSpoofJumpKm = gpsSpoofJumpKm,
            gnssSatellitesUsed = gnssSatellitesUsed
        )
    }

    private fun resetInternal() {
        status = TrackingStatus.IDLE
        isMockMode = false
        rideStartedAtMs = 0L
        lastTickWallMs = 0L
        lastMovingWallMs = 0L
        lastValidPoint = null
        pendingJumpAnchor = null
        consecutiveJumpCount = 0
        lastAcceptedRawTimestampMs = 0L
        totalActiveDurationMs = 0L
        movingDurationMs = 0L
        distanceMeters = 0.0
        elevationGainMeters = 0.0
        elevationLossMeters = 0.0
        currentGradePercent = 0f
        currentAccelMs2 = 0f
        maxSpeedKmh = 0f
        currentSpeedKmh = 0f
        lastSmoothedSpeedKmh = 0f
        hrSum = 0L
        hrCount = 0
        maxHeartRateBpm = null
        speedWindow.clear()
        rawAltitudeWindow.clear()
        trackPoints.clear()
        speedHistory.clear()
        altitudeHistory.clear()
        heartRateHistory.clear()
        lastHistorySampleMs = 0L
        startVoltage = null
        isInFreezeZone = false
        activeFreezeZoneName = null
        wasFrozenLastTick = false
        freezeExitSettleUntilMs = 0L
        roughnessSum = 0.0
        roughnessCount = 0
        rideMaxLeanAngleDeg = 0f
    }

    companion object {
        fun computeBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
            val phi1 = Math.toRadians(lat1)
            val phi2 = Math.toRadians(lat2)
            val dLambda = Math.toRadians(lon2 - lon1)
            val y = sin(dLambda) * cos(phi2)
            val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
            val deg = Math.toDegrees(atan2(y, x))
            return ((deg + 360.0) % 360.0).toFloat()
        }
    }
}
