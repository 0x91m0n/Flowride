package xyz.x91m0n.volttrack.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import xyz.x91m0n.volttrack.domain.TrackSpikeCleaner
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface RoadMatchResult {
    data class Success(val points: List<LiveTrackPoint>, val provider: String) : RoadMatchResult
    data class Failure(val reason: String) : RoadMatchResult
}

object OsrmMapMatcher {
    private const val TAG = "VoltOsrm"

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class OsrmMatchResponse(
        val code: String = "",
        val message: String? = null,
        val matchings: List<OsrmGeometryHolder> = emptyList()
    )

    @Serializable
    private data class OsrmRouteResponse(
        val code: String = "",
        val message: String? = null,
        val routes: List<OsrmGeometryHolder> = emptyList()
    )

    @Serializable
    private data class OsrmDetailedRouteResponse(
        val code: String = "",
        val message: String? = null,
        val routes: List<OsrmDetailedRoute> = emptyList()
    )

    @Serializable
    private data class OsrmDetailedRoute(
        val legs: List<OsrmRouteLeg> = emptyList(),
        val geometry: OsrmLineString? = null
    )

    @Serializable
    private data class OsrmRouteLeg(
        val distance: Double = 0.0,
        val steps: List<OsrmRouteStep> = emptyList()
    )

    @Serializable
    private data class OsrmRouteStep(
        val geometry: OsrmLineString? = null
    )

    @Serializable
    private data class OsrmGeometryHolder(
        val geometry: OsrmLineString? = null
    )

    @Serializable
    private data class OsrmLineString(
        val coordinates: List<List<Double>> = emptyList()
    )

    fun encodeTrackPoints(points: List<LiveTrackPoint>): String =
        json.encodeToString(ListSerializer(LiveTrackPoint.serializer()), points)

    fun decodeTrackPoints(rawJson: String?): List<LiveTrackPoint>? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(ListSerializer(LiveTrackPoint.serializer()), rawJson)
        }.getOrNull()
    }

    /**
     * Backward-compatible nullable helper used by background auto-snap.
     */
    suspend fun matchTrackToRoads(rawPoints: List<LiveTrackPoint>): List<LiveTrackPoint>? {
        return when (val res = matchTrackDetailed(rawPoints)) {
            is RoadMatchResult.Success -> res.points
            is RoadMatchResult.Failure -> {
                Log.w(TAG, "Auto match failed: ${res.reason}")
                null
            }
        }
    }

    /**
     * Fast single-shot per-leg hybrid road snapping using `/route/v1/` instead of
     * rate-limited `/match/v1/` (which hard-caps traces at 10 points and returns TooBig/429).
     * Extracts corridor anchors from despiked GPS, fetches snapped geometry per leg in 1 request,
     * validates each leg independently against raw GPS, preserves raw GPS on courtyards/bridges/
     * detours, and reprojects telemetry strictly monotonically with zero backward overlap jumps.
     */
    suspend fun matchTrackDetailed(rawPoints: List<LiveTrackPoint>): RoadMatchResult =
        withContext(Dispatchers.IO) {
            if (rawPoints.size < 2) {
                return@withContext RoadMatchResult.Failure("Недостаточно точек GPS (нужно минимум 2)")
            }

            val (despiked, removedSpikes) = TrackSpikeCleaner.cleanSpikes(rawPoints)
            if (despiked.size < 2) {
                return@withContext if (removedSpikes > 0) {
                    RoadMatchResult.Success(despiked, "Оффлайн-очистка GPS (-$removedSpikes выбр.)")
                } else {
                    RoadMatchResult.Failure("Трек слишком короткий для привязки к дорогам")
                }
            }

            val bikeRouteUrl = "https://routing.openstreetmap.de/routed-bike/route/v1/driving"
            val footRouteUrl = "https://routing.openstreetmap.de/routed-foot/route/v1/driving"
            val osrmFallbackUrl = "https://router.project-osrm.org/route/v1/driving"

            // Split only on real discontinuities (freeze zones, long pauses), NOT red lights
            val smartSegments = splitIntoSmartSegments(
                points = despiked,
                maxTimeGapMs = 45_000L,
                maxSpatialGapMeters = 110.0
            ).ifEmpty { listOf(despiked) }

            val allResultPoints = mutableListOf<LiveTrackPoint>()
            val errors = mutableListOf<String>()
            var totalSnappedLegs = 0
            var totalRawLegs = 0
            val maxAnchorsPerCall = 70

            for (segment in smartSegments) {
                if (segment.size < 2) {
                    allResultPoints.addAll(segment)
                    continue
                }

                val fullAnchors = extractCorridorAnchors(
                    segment = segment,
                    maxAnchors = maxAnchorsPerCall * 4,
                    epsilonMeters = 14.0,
                    minSpacingMeters = 50.0
                )
                if (fullAnchors.size < 2) {
                    appendWithoutDuplicate(allResultPoints, segment)
                    totalRawLegs++
                    continue
                }

                // Partition into sequential non-overlapping anchor windows sharing exact boundary index
                val windowStep = maxAnchorsPerCall - 1
                var startIdx = 0
                while (startIdx < fullAnchors.lastIndex) {
                    val endIdx = (startIdx + windowStep).coerceAtMost(fullAnchors.lastIndex)
                    val windowAnchors = fullAnchors.subList(startIdx, endIdx + 1)
                    val anchorPoints = windowAnchors.map { segment[it] }

                    var snappedLegs: List<List<Pair<Double, Double>>>? = null
                    val bikeRes = tryDetailedRoute(bikeRouteUrl, anchorPoints)
                    if (bikeRes.isSuccess) {
                        snappedLegs = bikeRes.getOrNull()
                    } else {
                        val bMsg = bikeRes.exceptionOrNull()?.message.orEmpty()
                        errors.add("OSM Bike: $bMsg")
                        if (!bMsg.contains("Нет DNS")) {
                            val footRes = tryDetailedRoute(footRouteUrl, anchorPoints)
                            if (footRes.isSuccess) {
                                snappedLegs = footRes.getOrNull()
                            } else {
                                errors.add("OSM Foot: ${footRes.exceptionOrNull()?.message.orEmpty()}")
                                val osrmRes = tryDetailedRoute(osrmFallbackUrl, anchorPoints)
                                if (osrmRes.isSuccess) {
                                    snappedLegs = osrmRes.getOrNull()
                                } else {
                                    errors.add("OSRM: ${osrmRes.exceptionOrNull()?.message.orEmpty()}")
                                }
                            }
                        }
                    }

                    val (stitched, counts) = stitchHybridLegs(
                        segment = segment,
                        anchorIndices = windowAnchors,
                        snappedLegs = snappedLegs
                    )
                    totalSnappedLegs += counts.first
                    totalRawLegs += counts.second
                    appendWithoutDuplicate(allResultPoints, stitched)

                    startIdx = endIdx
                }
            }

            if (totalSnappedLegs > 0 && allResultPoints.size >= 2) {
                val total = (totalSnappedLegs + totalRawLegs).coerceAtLeast(1)
                val snappedPct = (totalSnappedLegs * 100) / total
                if (snappedPct < 20 && removedSpikes == 0) {
                    return@withContext RoadMatchResult.Failure(
                        "Удалось привязать только $snappedPct% — попробуйте «Очистить артефакты» или «Править трек»"
                    )
                }
                val spikeSuffix = if (removedSpikes > 0) " · -$removedSpikes артеф." else ""
                val label = "Дороги: $snappedPct%$spikeSuffix"
                return@withContext RoadMatchResult.Success(allResultPoints, label)
            }

            if (removedSpikes > 0) {
                return@withContext RoadMatchResult.Success(
                    despiked,
                    "Оффлайн-очистка GPS (-$removedSpikes выбр.)"
                )
            }

            val summary = if (errors.isEmpty()) {
                "Участки вне дорог OSM — оставлен сырой GPS"
            } else {
                buildFriendlyError(errors)
            }
            RoadMatchResult.Failure(summary)
        }

    /**
     * Selects strictly increasing corridor anchor indices into [segment], always including
     * `0` and `segment.lastIndex`, preserving Douglas-Peucker shape & >=25° turns while
     * staying under [maxAnchors].
     */
    internal fun extractCorridorAnchors(
        segment: List<LiveTrackPoint>,
        maxAnchors: Int = 70,
        epsilonMeters: Double = 9.0,
        minSpacingMeters: Double = 32.0
    ): List<Int> {
        if (segment.size <= 2) return segment.indices.toList()

        val dpPoints = TrackSpikeCleaner.simplifyDouglasPeucker(segment, epsilonMeters = epsilonMeters)
        val dpTimestamps = dpPoints.mapTo(HashSet()) { it.timestampMs }

        val selected = mutableListOf(0)
        var lastAnchorIdx = 0

        for (i in 1 until segment.lastIndex) {
            val prev = segment[lastAnchorIdx]
            val cur = segment[i]
            val distFromLast = SpeedGradientBuilder.haversineMeters(
                prev.latitude, prev.longitude, cur.latitude, cur.longitude
            )
            val isDp = cur.timestampMs in dpTimestamps
            val isTurn = TrackSpikeCleaner.turnAngleDeg(segment[i - 1], cur, segment[i + 1]) >= 25f
            if ((isDp || isTurn || distFromLast >= 180.0) && distFromLast >= minSpacingMeters) {
                selected.add(i)
                lastAnchorIdx = i
            }
        }
        val lastIdx = segment.lastIndex
        if (selected.last() != lastIdx) {
            val tailDist = SpeedGradientBuilder.haversineMeters(
                segment[selected.last()].latitude, segment[selected.last()].longitude,
                segment[lastIdx].latitude, segment[lastIdx].longitude
            )
            if (selected.size >= 2 && tailDist < 12.0) {
                selected[selected.lastIndex] = lastIdx
            } else {
                selected.add(lastIdx)
            }
        }

        if (selected.size <= maxAnchors) return selected

        // Uniformly thin interior indices to respect maxAnchors while keeping endpoints
        val thinned = mutableListOf(selected.first())
        val innerLimit = (maxAnchors - 2).coerceAtLeast(0)
        if (innerLimit > 0) {
            val step = (selected.size - 1).toDouble() / (innerLimit + 1)
            for (k in 1..innerLimit) {
                val idx = selected[(k * step).toInt().coerceIn(1, selected.lastIndex - 1)]
                if (idx != thinned.last()) thinned.add(idx)
            }
        }
        if (thinned.last() != selected.last()) thinned.add(selected.last())
        return thinned
    }

    /**
     * Parses per-leg geometries from an OSRM `/route/v1/...?overview=false&steps=true&geometries=geojson` response.
     */
    internal fun parseRouteLegsGeometry(jsonBody: String): List<List<Pair<Double, Double>>> {
        val resp = runCatching {
            json.decodeFromString(OsrmDetailedRouteResponse.serializer(), jsonBody)
        }.getOrNull() ?: return emptyList()
        if (resp.code != "Ok") return emptyList()
        val route = resp.routes.firstOrNull() ?: return emptyList()

        return route.legs.map { leg ->
            val coords = mutableListOf<Pair<Double, Double>>()
            for (step in leg.steps) {
                val rawPairs = step.geometry?.coordinates.orEmpty()
                for (pair in rawPairs) {
                    if (pair.size < 2) continue
                    val pt = pair[1] to pair[0]
                    if (coords.isEmpty() ||
                        SpeedGradientBuilder.haversineMeters(
                            coords.last().first, coords.last().second, pt.first, pt.second
                        ) >= 0.5
                    ) {
                        coords.add(pt)
                    }
                }
            }
            coords
        }
    }

    /**
     * Validates each snapped leg strictly against its corresponding raw GPS leg.
     * Clean road legs get monotonic telemetry projection; courtyards/bridges/detours keep raw GPS.
     * Returns Pair(stitchedPoints, Pair(snappedLegsCount, rawLegsCount)).
     */
    internal fun stitchHybridLegs(
        segment: List<LiveTrackPoint>,
        anchorIndices: List<Int>,
        snappedLegs: List<List<Pair<Double, Double>>>?
    ): Pair<List<LiveTrackPoint>, Pair<Int, Int>> {
        val out = mutableListOf<LiveTrackPoint>()
        var snappedCount = 0
        var rawCount = 0

        for (i in 0 until anchorIndices.lastIndex) {
            val from = anchorIndices[i]
            val to = anchorIndices[i + 1]
            if (to <= from) continue
            val rawLeg = segment.subList(from, to + 1)
            val candidate = snappedLegs?.getOrNull(i)

            val chosenLeg = if (candidate != null && isLegMatchSane(rawLeg, candidate)) {
                snappedCount++
                reprojectTelemetryMonotonic(candidate, rawLeg)
            } else {
                rawCount++
                rawLeg
            }
            appendWithoutDuplicate(out, chosenLeg)
        }
        return out to (snappedCount to rawCount)
    }

    private fun isLegMatchSane(
        rawLeg: List<LiveTrackPoint>,
        snappedCoords: List<Pair<Double, Double>>
    ): Boolean {
        if (rawLeg.size < 2 || snappedCoords.size < 2) return false

        var rawLen = 0.0
        for (i in 1 until rawLeg.size) {
            rawLen += SpeedGradientBuilder.haversineMeters(
                rawLeg[i - 1].latitude, rawLeg[i - 1].longitude,
                rawLeg[i].latitude, rawLeg[i].longitude
            )
        }
        var snappedLen = 0.0
        for (i in 1 until snappedCoords.size) {
            snappedLen += SpeedGradientBuilder.haversineMeters(
                snappedCoords[i - 1].first, snappedCoords[i - 1].second,
                snappedCoords[i].first, snappedCoords[i].second
            )
        }

        if (snappedLen > rawLen * 1.24 + 30.0) return false
        if (rawLen > 40.0 && snappedLen < rawLen * 0.50) return false

        val startDev = SpeedGradientBuilder.haversineMeters(
            rawLeg.first().latitude, rawLeg.first().longitude,
            snappedCoords.first().first, snappedCoords.first().second
        )
        val endDev = SpeedGradientBuilder.haversineMeters(
            rawLeg.last().latitude, rawLeg.last().longitude,
            snappedCoords.last().first, snappedCoords.last().second
        )
        if (startDev > 38.0 || endDev > 38.0) return false

        if (rawLen >= 15.0) {
            val rDx = rawLeg.last().longitude - rawLeg.first().longitude
            val rDy = rawLeg.last().latitude - rawLeg.first().latitude
            val sDx = snappedCoords.last().second - snappedCoords.first().second
            val sDy = snappedCoords.last().first - snappedCoords.first().first
            val rNorm = kotlin.math.sqrt(rDx * rDx + rDy * rDy)
            val sNorm = kotlin.math.sqrt(sDx * sDx + sDy * sDy)
            if (rNorm > 1e-6 && sNorm > 1e-6) {
                val dot = (rDx * sDx + rDy * sDy) / (rNorm * sNorm)
                if (dot < 0.0) return false
            }
        }

        var sumDev = 0.0
        var maxDev = 0.0
        for ((sLat, sLng) in snappedCoords) {
            var minDist = Double.MAX_VALUE
            for (j in 0 until rawLeg.lastIndex) {
                val d = pointToSegmentMeters(
                    sLat, sLng,
                    rawLeg[j].latitude, rawLeg[j].longitude,
                    rawLeg[j + 1].latitude, rawLeg[j + 1].longitude
                )
                if (d < minDist) minDist = d
            }
            sumDev += minDist
            if (minDist > maxDev) maxDev = minDist
        }
        val avgDev = sumDev / snappedCoords.size
        return maxDev <= 45.0 && avgDev <= 24.0
    }

    private fun reprojectTelemetryMonotonic(
        matchedCoords: List<Pair<Double, Double>>,
        rawLeg: List<LiveTrackPoint>
    ): List<LiveTrackPoint> {
        if (matchedCoords.isEmpty() || rawLeg.isEmpty()) return emptyList()
        val cumMatch = DoubleArray(matchedCoords.size)
        for (i in 1 until matchedCoords.size) {
            cumMatch[i] = cumMatch[i - 1] + SpeedGradientBuilder.haversineMeters(
                matchedCoords[i - 1].first, matchedCoords[i - 1].second,
                matchedCoords[i].first, matchedCoords[i].second
            )
        }
        val totalMatch = cumMatch.last().coerceAtLeast(1e-6)

        val cumRaw = DoubleArray(rawLeg.size)
        for (i in 1 until rawLeg.size) {
            cumRaw[i] = cumRaw[i - 1] + SpeedGradientBuilder.haversineMeters(
                rawLeg[i - 1].latitude, rawLeg[i - 1].longitude,
                rawLeg[i].latitude, rawLeg[i].longitude
            )
        }
        val totalRaw = cumRaw.last().coerceAtLeast(1e-6)

        var rawCursor = 0
        var lastTs = rawLeg.first().timestampMs
        return matchedCoords.mapIndexed { idx, (lat, lng) ->
            val targetRawDist = (cumMatch[idx] / totalMatch) * totalRaw
            while (rawCursor < rawLeg.lastIndex && cumRaw[rawCursor + 1] < targetRawDist) {
                rawCursor++
            }
            val src = rawLeg[rawCursor]
            val monoTs = if (idx == 0) {
                rawLeg.first().timestampMs
            } else if (idx == matchedCoords.lastIndex) {
                maxOf(lastTs, rawLeg.last().timestampMs)
            } else {
                val frac = (cumMatch[idx] / totalMatch).coerceIn(0.0, 1.0)
                val interp = rawLeg.first().timestampMs +
                    ((rawLeg.last().timestampMs - rawLeg.first().timestampMs) * frac).toLong()
                maxOf(lastTs, interp)
            }
            lastTs = monoTs
            src.copy(
                timestampMs = monoTs,
                latitude = lat,
                longitude = lng
            )
        }
    }

    private fun appendWithoutDuplicate(
        target: MutableList<LiveTrackPoint>,
        incoming: List<LiveTrackPoint>
    ) {
        for (pt in incoming) {
            if (target.isEmpty()) {
                target.add(pt)
                continue
            }
            val prev = target.last()
            val d = SpeedGradientBuilder.haversineMeters(
                prev.latitude, prev.longitude, pt.latitude, pt.longitude
            )
            if (d >= 1.5) {
                target.add(pt)
            }
        }
    }

    private fun pointToSegmentMeters(
        pLat: Double, pLng: Double,
        aLat: Double, aLng: Double,
        bLat: Double, bLng: Double
    ): Double {
        val midLatRad = Math.toRadians((aLat + bLat) * 0.5)
        val mPerLat = 111_320.0
        val mPerLng = 111_320.0 * kotlin.math.cos(midLatRad).coerceAtLeast(0.1)
        val bx = (bLng - aLng) * mPerLng
        val by = (bLat - aLat) * mPerLat
        val px = (pLng - aLng) * mPerLng
        val py = (pLat - aLat) * mPerLat
        val lenSq = bx * bx + by * by
        if (lenSq < 1e-6) return kotlin.math.sqrt(px * px + py * py)
        val t = ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0)
        val dx = px - t * bx
        val dy = py - t * by
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun tryDetailedRoute(
        baseUrl: String,
        anchors: List<LiveTrackPoint>
    ): Result<List<List<Pair<Double, Double>>>> {
        if (anchors.size < 2) return Result.failure(IOException("TooFewPoints"))
        val coordsParam = anchors.joinToString(";") { pt ->
            String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
        }
        val radiuses = anchors.joinToString(";") { "35" }
        val url = "$baseUrl/$coordsParam?overview=false&steps=true&geometries=geojson&radiuses=$radiuses"

        val bodyResult = executeGet(url)
        if (bodyResult.isFailure) return Result.failure(bodyResult.exceptionOrNull()!!)

        val legs = parseRouteLegsGeometry(bodyResult.getOrThrow())
        return if (legs.isNotEmpty()) {
            Result.success(legs)
        } else {
            Result.failure(IOException("NoRoute"))
        }
    }

    /**
     * Splits a cleaned track into coherent sub-segments at time gaps (>15 s),
     * spatial jumps (>90 m, e.g. Freeze Zones / elevators), or sharp U-turns (>140°).
     */
    internal fun splitIntoSmartSegments(
        points: List<LiveTrackPoint>,
        maxTimeGapMs: Long = 15_000L,
        maxSpatialGapMeters: Double = 90.0
    ): List<List<LiveTrackPoint>> {
        if (points.size < 2) return if (points.isEmpty()) emptyList() else listOf(points)
        val segments = mutableListOf<List<LiveTrackPoint>>()
        var current = mutableListOf(points.first())

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val dt = cur.timestampMs - prev.timestampMs
            val dist = SpeedGradientBuilder.haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            val isReversal = if (current.size >= 2 && cur.smoothedSpeedKmh < 12f) {
                val prevPrev = current[current.size - 2]
                val b1 = xyz.x91m0n.volttrack.tracking.RideTelemetryEngine.computeBearing(
                    prevPrev.latitude, prevPrev.longitude, prev.latitude, prev.longitude
                )
                val b2 = xyz.x91m0n.volttrack.tracking.RideTelemetryEngine.computeBearing(
                    prev.latitude, prev.longitude, cur.latitude, cur.longitude
                )
                var diff = kotlin.math.abs(b2 - b1) % 360f
                if (diff > 180f) diff = 360f - diff
                diff > 140f
            } else false

            if (dt > maxTimeGapMs || dist > maxSpatialGapMeters || isReversal) {
                if (current.size >= 2) segments.add(current)
                current = mutableListOf(cur)
            } else {
                current.add(cur)
            }
        }
        if (current.size >= 2) segments.add(current)
        return segments
    }

    internal fun buildStrictlyIncreasingTimestamps(chunk: List<LiveTrackPoint>): List<Long> {
        var lastTs = -1L
        return chunk.map { pt ->
            val rawSec = (pt.timestampMs / 1000L).coerceAtLeast(0L)
            val ts = if (lastTs < 0L) rawSec else maxOf(lastTs + 1L, rawSec)
            lastTs = ts
            ts
        }
    }

    /**
     * Strict geometric quality check for a matched chunk.
     * Returns average deviation (meters) if clean, or null if it should be rejected in favor of raw GPS.
     */
    internal fun evaluateMatchedSegment(
        rawChunk: List<LiveTrackPoint>,
        matchedCoords: List<Pair<Double, Double>>
    ): Double? {
        if (rawChunk.size < 2 || matchedCoords.size < 2) return null

        var rawLen = 0.0
        for (i in 1 until rawChunk.size) {
            val a = rawChunk[i - 1]
            val b = rawChunk[i]
            rawLen += SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
        }

        var matchedLen = 0.0
        for (i in 1 until matchedCoords.size) {
            val a = matchedCoords[i - 1]
            val b = matchedCoords[i]
            matchedLen += SpeedGradientBuilder.haversineMeters(a.first, a.second, b.first, b.second)
        }

        if (matchedLen > rawLen * 1.32 + 35.0) return null
        if (rawLen > 45.0 && matchedLen < rawLen * 0.45) return null

        // Endpoints must stay close to actual raw start/end
        val startDev = SpeedGradientBuilder.haversineMeters(
            rawChunk.first().latitude, rawChunk.first().longitude,
            matchedCoords.first().first, matchedCoords.first().second
        )
        val endDev = SpeedGradientBuilder.haversineMeters(
            rawChunk.last().latitude, rawChunk.last().longitude,
            matchedCoords.last().first, matchedCoords.last().second
        )
        if (startDev > 38.0 || endDev > 38.0) return null

        // Chord direction guard prevents reversed/looped matches
        val rDx = rawChunk.last().longitude - rawChunk.first().longitude
        val rDy = rawChunk.last().latitude - rawChunk.first().latitude
        val mDx = matchedCoords.last().second - matchedCoords.first().second
        val mDy = matchedCoords.last().first - matchedCoords.first().first
        val rNorm = kotlin.math.sqrt(rDx * rDx + rDy * rDy)
        val mNorm = kotlin.math.sqrt(mDx * mDx + mDy * mDy)
        if (rNorm > 1e-5 && mNorm > 1e-5) {
            val dot = (rDx * mDx + rDy * mDy) / (rNorm * mNorm)
            if (dot < -0.2) return null
        }

        var sumDev = 0.0
        var maxDev = 0.0
        for ((mLat, mLng) in matchedCoords) {
            var minDist = Double.MAX_VALUE
            for (raw in rawChunk) {
                val d = SpeedGradientBuilder.haversineMeters(mLat, mLng, raw.latitude, raw.longitude)
                if (d < minDist) minDist = d
            }
            sumDev += minDist
            if (minDist > maxDev) maxDev = minDist
        }
        val avgDev = sumDev / matchedCoords.size
        if (maxDev > 45.0 || avgDev > 22.0) return null
        return avgDev
    }

    internal fun isMatchedChunkSane(
        rawChunk: List<LiveTrackPoint>,
        matchedCoords: List<Pair<Double, Double>>
    ): Boolean = evaluateMatchedSegment(rawChunk, matchedCoords) != null

    private fun tryMatchChunk(
        baseUrl: String,
        chunk: List<LiveTrackPoint>,
        includeTimestamps: Boolean = true
    ): Result<List<Pair<Double, Double>>> {
        if (chunk.size < 2) return Result.failure(IOException("TooFewPoints"))
        val coordsParam = chunk.joinToString(";") { pt ->
            String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
        }
        val radiuses = chunk.joinToString(";") { pt ->
            pt.accuracyMeters.coerceIn(18f, 42f).toInt().toString()
        }
        val tsPart = if (includeTimestamps) {
            "&timestamps=${buildStrictlyIncreasingTimestamps(chunk).joinToString(";")}"
        } else ""
        val url = "$baseUrl/$coordsParam?geometries=geojson&overview=full&tidy=true&gaps=split&radiuses=$radiuses$tsPart"

        val bodyResult = executeGet(url)
        if (bodyResult.isFailure) return Result.failure(bodyResult.exceptionOrNull()!!)

        val body = bodyResult.getOrThrow()
        val parsedResp = runCatching {
            json.decodeFromString(OsrmMatchResponse.serializer(), body)
        }.getOrElse { return Result.failure(IOException("Некорректный ответ сервера")) }

        if (parsedResp.code != "Ok") {
            return Result.failure(IOException(parsedResp.message ?: parsedResp.code))
        }

        val coords = parsedResp.matchings.flatMap { matching ->
            matching.geometry?.coordinates.orEmpty().mapNotNull { pair ->
                if (pair.size >= 2) pair[1] to pair[0] else null
            }
        }
        return if (coords.size >= 2) {
            Result.success(coords)
        } else {
            Result.failure(IOException("NoMatch"))
        }
    }

    private fun tryRouteEndpoint(
        baseUrl: String,
        waypoints: List<LiveTrackPoint>
    ): Result<List<Pair<Double, Double>>> {
        if (waypoints.size < 2) return Result.failure(IOException("TooFewWaypoints"))
        val coordsParam = waypoints.joinToString(";") { pt ->
            String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
        }
        val url = "$baseUrl/$coordsParam?overview=full&geometries=geojson"
        val bodyResult = executeGet(url)
        if (bodyResult.isFailure) return Result.failure(bodyResult.exceptionOrNull()!!)

        val coords = parseRouteGeometry(bodyResult.getOrThrow())
        return if (coords.size >= 2) {
            Result.success(coords)
        } else {
            Result.failure(IOException("NoRoute"))
        }
    }

    private fun executeGet(url: String): Result<String> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "VoltTrack/1.0 (Android; E-Scooter Tracker)")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    Result.success(text)
                } else {
                    val detail = runCatching {
                        json.decodeFromString(OsrmMatchResponse.serializer(), text).let {
                            it.message ?: it.code
                        }
                    }.getOrNull().orEmpty()
                    Result.failure(IOException("HTTP ${resp.code}${if (detail.isNotBlank()) " ($detail)" else ""}"))
                }
            }
        } catch (e: UnknownHostException) {
            Result.failure(IOException("Нет DNS/доступа к серверу"))
        } catch (e: SocketTimeoutException) {
            Result.failure(IOException("Таймаут ответа сервера"))
        } catch (e: IOException) {
            Result.failure(IOException(e.message ?: "Ошибка сети"))
        }
    }

    internal fun buildFriendlyError(errors: List<String>): String {
        val joined = errors.joinToString(" | ")
        return when {
            joined.contains("Нет DNS") -> "Нет доступа к серверам маршрутизации (проверьте DNS/VPN)"
            joined.contains("Таймаут") -> "Сервер маршрутизации не ответил вовремя"
            joined.contains("NoMatch") || joined.contains("NoRoute") ->
                "Точки вне дорог OSM — оставлен сырой GPS"
            joined.contains("HTTP 429") -> "Слишком много запросов к OSRM, попробуйте позже"
            else -> "Ошибка привязки: ${errors.firstOrNull() ?: "неизвестно"}"
        }
    }

    /**
     * Fetches a real street-following cycling loop (~2.4 km) around [centerLat, centerLng]
     * for Mock Ride so the simulated scooter rides strictly on real streets.
     */
    suspend fun fetchRoadLoop(centerLat: Double, centerLng: Double): List<Pair<Double, Double>>? =
        withContext(Dispatchers.IO) {
            val dLat = 0.0052
            val dLng = 0.0085
            val waypoints = listOf(
                centerLng to centerLat,
                (centerLng + dLng) to (centerLat + dLat * 0.45),
                (centerLng + dLng * 0.35) to (centerLat + dLat),
                (centerLng - dLng * 0.55) to (centerLat + dLat * 0.55),
                centerLng to centerLat
            )
            val coordsParam = waypoints.joinToString(";") { (lng, lat) ->
                String.format(Locale.US, "%.6f,%.6f", lng, lat)
            }
            val urls = listOf(
                "https://routing.openstreetmap.de/routed-bike/route/v1/driving/$coordsParam?overview=full&geometries=geojson",
                "https://router.project-osrm.org/route/v1/cycling/$coordsParam?overview=full&geometries=geojson"
            )
            for (url in urls) {
                val res = executeGet(url)
                if (res.isSuccess) {
                    val parsed = parseRouteGeometry(res.getOrThrow())
                    if (parsed.size >= 4) return@withContext parsed
                }
            }
            null
        }

    internal fun deduplicateClosePoints(
        points: List<LiveTrackPoint>,
        minGapMeters: Double = 4.0
    ): List<LiveTrackPoint> {
        if (points.size <= 2) return points
        val result = mutableListOf(points.first())
        for (i in 1 until points.lastIndex) {
            val prev = result.last()
            val cur = points[i]
            val d = SpeedGradientBuilder.haversineMeters(
                prev.latitude, prev.longitude, cur.latitude, cur.longitude
            )
            if (d >= minGapMeters) {
                result.add(cur)
            }
        }
        val last = points.last()
        val tailDist = SpeedGradientBuilder.haversineMeters(
            result.last().latitude, result.last().longitude, last.latitude, last.longitude
        )
        if (tailDist >= 1.0) {
            result.add(last)
        }
        return result
    }

    internal fun subsamplePoints(points: List<LiveTrackPoint>, maxCount: Int): List<LiveTrackPoint> {
        if (points.size <= maxCount) return points
        val result = mutableListOf<LiveTrackPoint>()
        val step = (points.size - 1).toDouble() / (maxCount - 1)
        for (i in 0 until maxCount) {
            result.add(points[(i * step).toInt().coerceIn(0, points.lastIndex)])
        }
        return result
    }

    internal fun parseMatchGeometry(jsonBody: String): List<Pair<Double, Double>> {
        val resp = runCatching {
            json.decodeFromString(OsrmMatchResponse.serializer(), jsonBody)
        }.getOrNull() ?: return emptyList()
        if (resp.code != "Ok") return emptyList()
        return resp.matchings.flatMap { matching ->
            matching.geometry?.coordinates.orEmpty().mapNotNull { pair ->
                if (pair.size >= 2) pair[1] to pair[0] else null
            }
        }
    }

    internal fun parseRouteGeometry(jsonBody: String): List<Pair<Double, Double>> {
        val resp = runCatching {
            json.decodeFromString(OsrmRouteResponse.serializer(), jsonBody)
        }.getOrNull() ?: return emptyList()
        if (resp.code != "Ok") return emptyList()
        return resp.routes.firstOrNull()?.geometry?.coordinates.orEmpty().mapNotNull { pair ->
            if (pair.size >= 2) pair[1] to pair[0] else null
        }
    }

    internal fun chunkPoints(
        points: List<LiveTrackPoint>,
        maxChunkSize: Int = 55,
        overlap: Int = 3
    ): List<List<LiveTrackPoint>> {
        if (points.size <= maxChunkSize) return listOf(points)
        val result = mutableListOf<List<LiveTrackPoint>>()
        var start = 0
        val step = (maxChunkSize - overlap).coerceAtLeast(1)
        while (start < points.size) {
            val end = (start + maxChunkSize).coerceAtMost(points.size)
            result.add(points.subList(start, end))
            if (end == points.size) break
            start += step
        }
        return result
    }

    internal fun reprojectTelemetry(
        matchedCoords: List<Pair<Double, Double>>,
        rawPoints: List<LiveTrackPoint>
    ): List<LiveTrackPoint> {
        return matchedCoords.map { (lat, lng) ->
            var bestPoint = rawPoints.first()
            var bestDist = Double.MAX_VALUE
            for (raw in rawPoints) {
                val d = SpeedGradientBuilder.haversineMeters(lat, lng, raw.latitude, raw.longitude)
                if (d < bestDist) {
                    bestDist = d
                    bestPoint = raw
                }
            }
            bestPoint.copy(
                latitude = lat,
                longitude = lng
            )
        }
    }
}
