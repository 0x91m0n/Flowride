package xyz.x91m0n.volttrack.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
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
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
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
     * Smart Hybrid Per-Segment Road-Snapping:
     * Splits track at stops/gaps/freeze-zones/U-turns, compares OSM Bike vs OSM Foot per 25-pt chunk
     * with strict geometric quality scoring, and seamlessly preserves raw GPS on courtyards,
     * underpasses, and bridges where road snapping would create detours or overpass jumps.
     */
    suspend fun matchTrackDetailed(rawPoints: List<LiveTrackPoint>): RoadMatchResult =
        withContext(Dispatchers.IO) {
            if (rawPoints.size < 2) {
                return@withContext RoadMatchResult.Failure("Недостаточно точек GPS (нужно минимум 2)")
            }

            val cleaned = deduplicateClosePoints(rawPoints, minGapMeters = 4.0)
            if (cleaned.size < 2) {
                return@withContext RoadMatchResult.Failure("Трек слишком короткий для привязки к дорогам")
            }

            val bikeUrl = "https://routing.openstreetmap.de/routed-bike/match/v1/driving"
            val footUrl = "https://routing.openstreetmap.de/routed-foot/match/v1/driving"
            val osrmFallbackUrl = "https://router.project-osrm.org/match/v1/cycling"

            val smartSegments = splitIntoSmartSegments(cleaned)
            val errors = mutableListOf<String>()
            val allMatchedCoords = mutableListOf<Pair<Double, Double>>()
            var snappedChunkCount = 0
            var rawChunkCount = 0
            var abortOffline = false

            for (segment in smartSegments) {
                if (segment.size < 2) continue
                val chunks = chunkPoints(segment, maxChunkSize = 25, overlap = 2)

                for (chunk in chunks) {
                    if (chunk.size < 2) continue
                    val bikeRes = tryMatchChunk(bikeUrl, chunk)
                    val footRes = tryMatchChunk(footUrl, chunk)

                    val bikeAvg = bikeRes.getOrNull()?.let { coords ->
                        evaluateMatchedSegment(chunk, coords)?.let { coords to it }
                    }
                    val footAvg = footRes.getOrNull()?.let { coords ->
                        evaluateMatchedSegment(chunk, coords)?.let { coords to it }
                    }

                    // Prefer Bike when within 2.0 m accuracy of Foot (natural street/bikeway flow)
                    var bestCoords: List<Pair<Double, Double>>? = when {
                        bikeAvg != null && footAvg != null -> {
                            if (bikeAvg.second <= footAvg.second + 2.0) bikeAvg.first else footAvg.first
                        }
                        bikeAvg != null -> bikeAvg.first
                        footAvg != null -> footAvg.first
                        else -> null
                    }

                    if (bestCoords == null && bikeRes.isFailure && footRes.isFailure) {
                        val bMsg = bikeRes.exceptionOrNull()?.message.orEmpty()
                        val fMsg = footRes.exceptionOrNull()?.message.orEmpty()
                        if (snappedChunkCount == 0 && bMsg.contains("Нет DNS") && fMsg.contains("Нет DNS")) {
                            errors.add("OSM Bike: $bMsg")
                            abortOffline = true
                            break
                        }
                        val fallbackRes = tryMatchChunk(osrmFallbackUrl, chunk)
                        bestCoords = fallbackRes.getOrNull()?.let { coords ->
                            if (evaluateMatchedSegment(chunk, coords) != null) coords else null
                        }
                        if (bestCoords == null) {
                            fallbackRes.exceptionOrNull()?.message?.let { errors.add("OSRM: $it") }
                        }
                    }

                    val chosen = if (bestCoords != null) {
                        snappedChunkCount++
                        bestCoords
                    } else {
                        rawChunkCount++
                        chunk.map { it.latitude to it.longitude }
                    }

                    if (allMatchedCoords.isEmpty()) {
                        allMatchedCoords.addAll(chosen)
                    } else {
                        val last = allMatchedCoords.last()
                        val filtered = chosen.dropWhile { (lat, lng) ->
                            SpeedGradientBuilder.haversineMeters(last.first, last.second, lat, lng) < 3.0
                        }
                        allMatchedCoords.addAll(filtered)
                    }
                }
                if (abortOffline) break
            }

            if (snappedChunkCount > 0 && allMatchedCoords.size >= 2) {
                val total = (snappedChunkCount + rawChunkCount).coerceAtLeast(1)
                val snappedPct = (snappedChunkCount * 100) / total
                val rawPct = 100 - snappedPct
                val label = if (rawChunkCount > 0) {
                    "Умная привязка ($snappedPct% дороги · $rawPct% GPS)"
                } else {
                    "Умная привязка (100% дороги)"
                }
                val projected = reprojectTelemetry(allMatchedCoords, rawPoints)
                return@withContext RoadMatchResult.Success(projected, label)
            }

            val summary = if (errors.isEmpty()) {
                "Участки вне дорог OSM — оставлен сырой GPS"
            } else {
                buildFriendlyError(errors)
            }
            RoadMatchResult.Failure(summary)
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

        if (matchedLen > rawLen * 1.28 + 30.0) return null
        if (rawLen > 35.0 && matchedLen < rawLen * 0.65) return null

        // Endpoints must stay close to actual raw start/end
        val startDev = SpeedGradientBuilder.haversineMeters(
            rawChunk.first().latitude, rawChunk.first().longitude,
            matchedCoords.first().first, matchedCoords.first().second
        )
        val endDev = SpeedGradientBuilder.haversineMeters(
            rawChunk.last().latitude, rawChunk.last().longitude,
            matchedCoords.last().first, matchedCoords.last().second
        )
        if (startDev > 28.0 || endDev > 28.0) return null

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
        if (maxDev > 38.0 || avgDev > 18.0) return null
        return avgDev
    }

    internal fun isMatchedChunkSane(
        rawChunk: List<LiveTrackPoint>,
        matchedCoords: List<Pair<Double, Double>>
    ): Boolean = evaluateMatchedSegment(rawChunk, matchedCoords) != null

    private fun tryMatchChunk(
        baseUrl: String,
        chunk: List<LiveTrackPoint>
    ): Result<List<Pair<Double, Double>>> {
        if (chunk.size < 2) return Result.failure(IOException("TooFewPoints"))
        val coordsParam = chunk.joinToString(";") { pt ->
            String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
        }
        val radiuses = chunk.joinToString(";") { pt ->
            pt.accuracyMeters.coerceIn(10f, 22f).toInt().toString()
        }
        val timestamps = buildStrictlyIncreasingTimestamps(chunk).joinToString(";")
        val url = "$baseUrl/$coordsParam?geometries=geojson&overview=full&tidy=true&gaps=split&radiuses=$radiuses&timestamps=$timestamps"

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
