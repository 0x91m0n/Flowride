package xyz.x91m0n.volttrack.tracking

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import xyz.x91m0n.volttrack.network.OsrmMapMatcher

/**
 * Generates realistic street-following GPS samples around the user's actual coordinates
 * using an OSRM cycling route loop when online (or a local urban loop fallback offline).
 */
class MockRideSimulator {

    data class MockWaypoint(
        val lat: Double,
        val lng: Double,
        val targetSpeedKmh: Float,
        val altMeters: Double,
        val stopSeconds: Int = 0
    )

    data class MockSample(
        val latitude: Double,
        val longitude: Double,
        val altitudeMeters: Double,
        val speedMs: Float,
        val bearingDeg: Float,
        val accuracyMeters: Float,
        val timestampMs: Long
    )

    // Fallback Tyumen loop if OSRM is unreachable offline
    private val fallbackLoop = listOf(
        MockWaypoint(57.15220, 65.52720, 12f, 82.0),
        MockWaypoint(57.15345, 65.53050, 26f, 83.2),
        MockWaypoint(57.15485, 65.53420, 36f, 84.5),
        MockWaypoint(57.15610, 65.53780, 42f, 85.0),
        MockWaypoint(57.15730, 65.54110, 20f, 84.2, stopSeconds = 3),
        MockWaypoint(57.15920, 65.53910, 30f, 81.5),
        MockWaypoint(57.16090, 65.53640, 38f, 76.0),
        MockWaypoint(57.16160, 65.53180, 44f, 72.5),
        MockWaypoint(57.16020, 65.52760, 28f, 74.0),
        MockWaypoint(57.15830, 65.52450, 18f, 78.5, stopSeconds = 2),
        MockWaypoint(57.15620, 65.52290, 32f, 81.0),
        MockWaypoint(57.15410, 65.52480, 25f, 82.5),
        MockWaypoint(57.15220, 65.52720, 15f, 82.0)
    )

    private var job: Job? = null

    fun start(
        scope: CoroutineScope,
        centerLat: Double = 57.1522,
        centerLng: Double = 65.5272,
        tickIntervalMs: Long = 500L,
        onSample: suspend (MockSample) -> Unit
    ) {
        stop()
        job = scope.launch {
            val osrmCoords = OsrmMapMatcher.fetchRoadLoop(centerLat, centerLng)
            val route = if (osrmCoords != null && osrmCoords.size >= 4) {
                osrmCoords.mapIndexed { idx, (lat, lng) ->
                    val frac = idx.toFloat() / osrmCoords.size
                    val speed = when {
                        idx == 0 -> 14f
                        frac in 0.28f..0.32f -> 10f
                        frac in 0.65f..0.75f -> 40f
                        else -> 26f + (idx % 5) * 3f
                    }
                    val stop = if (idx == (osrmCoords.size / 3)) 3 else 0
                    MockWaypoint(lat, lng, speed, 82.0 + kotlin.math.sin(frac * 6.28) * 3.0, stop)
                }
            } else {
                val dLat = centerLat - fallbackLoop.first().lat
                val dLng = centerLng - fallbackLoop.first().lng
                fallbackLoop.map { it.copy(lat = it.lat + dLat, lng = it.lng + dLng) }
            }

            var segIndex = 0
            var segProgressMeters = 0.0
            var currentSpeedKmh = 10f
            var pauseTicksRemaining = 0

            val startWp = route[0]
            val nextWp = route[1]
            onSample(
                MockSample(
                    latitude = startWp.lat,
                    longitude = startWp.lng,
                    altitudeMeters = startWp.altMeters,
                    speedMs = currentSpeedKmh / 3.6f,
                    bearingDeg = RideTelemetryEngine.computeBearing(
                        startWp.lat, startWp.lng, nextWp.lat, nextWp.lng
                    ),
                    accuracyMeters = 4.2f,
                    timestampMs = System.currentTimeMillis()
                )
            )

            while (isActive) {
                delay(tickIntervalMs)
                val now = System.currentTimeMillis()
                val a = route[segIndex]
                val b = route[(segIndex + 1) % route.size]
                val segLen = SpeedGradientBuilder.haversineMeters(a.lat, a.lng, b.lat, b.lng).coerceAtLeast(1.0)
                val bearing = RideTelemetryEngine.computeBearing(a.lat, a.lng, b.lat, b.lng)

                if (pauseTicksRemaining > 0) {
                    pauseTicksRemaining--
                    currentSpeedKmh = 0f
                    onSample(
                        MockSample(
                            latitude = a.lat,
                            longitude = a.lng,
                            altitudeMeters = a.altMeters,
                            speedMs = 0f,
                            bearingDeg = bearing,
                            accuracyMeters = 4.8f,
                            timestampMs = now
                        )
                    )
                    continue
                }

                val dtSec = tickIntervalMs / 1000.0
                val frac = (segProgressMeters / segLen).coerceIn(0.0, 1.0)
                val targetSpeed = a.targetSpeedKmh + (b.targetSpeedKmh - a.targetSpeedKmh) * frac.toFloat()
                currentSpeedKmh += (targetSpeed - currentSpeedKmh) * 0.25f

                val stepMeters = (currentSpeedKmh / 3.6) * dtSec
                segProgressMeters += stepMeters

                while (segProgressMeters >= segLen) {
                    segProgressMeters -= segLen
                    segIndex = (segIndex + 1) % route.size
                    val arrived = route[segIndex]
                    if (arrived.stopSeconds > 0) {
                        pauseTicksRemaining = ((arrived.stopSeconds * 1000L) / tickIntervalMs).toInt()
                    }
                    if (segProgressMeters < segLen) break
                }

                val curA = route[segIndex]
                val curB = route[(segIndex + 1) % route.size]
                val curLen = SpeedGradientBuilder.haversineMeters(curA.lat, curA.lng, curB.lat, curB.lng).coerceAtLeast(1.0)
                val t = (segProgressMeters / curLen).coerceIn(0.0, 1.0)

                val lat = curA.lat + (curB.lat - curA.lat) * t
                val lng = curA.lng + (curB.lng - curA.lng) * t
                val alt = curA.altMeters + (curB.altMeters - curA.altMeters) * t
                val curBearing = RideTelemetryEngine.computeBearing(curA.lat, curA.lng, curB.lat, curB.lng)

                onSample(
                    MockSample(
                        latitude = lat,
                        longitude = lng,
                        altitudeMeters = alt,
                        speedMs = (currentSpeedKmh / 3.6f).coerceAtLeast(0f),
                        bearingDeg = curBearing,
                        accuracyMeters = 4.0f,
                        timestampMs = now
                    )
                )
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
