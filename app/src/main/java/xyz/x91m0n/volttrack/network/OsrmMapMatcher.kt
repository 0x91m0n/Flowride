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
     * Snaps a raw GPS track onto real OSM roads/cycleways trying multiple public mirrors
     * and falling back to route snapping if map-matching reports NoMatch.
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

            val matchEndpoints = listOf(
                "OSM Bike" to "https://routing.openstreetmap.de/routed-bike/match/v1/driving",
                "OSRM Cycling" to "https://router.project-osrm.org/match/v1/cycling"
            )

            val errors = mutableListOf<String>()

            for ((provider, baseUrl) in matchEndpoints) {
                val res = tryMatchEndpoint(baseUrl, cleaned)
                if (res.isSuccess) {
                    val coords = res.getOrThrow()
                    if (coords.size >= 2) {
                        val projected = reprojectTelemetry(coords, rawPoints)
                        return@withContext RoadMatchResult.Success(projected, provider)
                    }
                } else {
                    val msg = res.exceptionOrNull()?.message ?: "unknown"
                    Log.w(TAG, "$provider match failed: $msg")
                    errors.add("$provider: $msg")
                }
            }

            // Fallback: route snapping through up to 24 evenly distributed waypoints
            val routeWaypoints = subsamplePoints(cleaned, maxCount = 24)
            val routeEndpoints = listOf(
                "OSM Bike Route" to "https://routing.openstreetmap.de/routed-bike/route/v1/driving",
                "OSRM Route" to "https://router.project-osrm.org/route/v1/cycling"
            )

            for ((provider, baseUrl) in routeEndpoints) {
                val res = tryRouteEndpoint(baseUrl, routeWaypoints)
                if (res.isSuccess) {
                    val coords = res.getOrThrow()
                    if (coords.size >= 2) {
                        val projected = reprojectTelemetry(coords, rawPoints)
                        return@withContext RoadMatchResult.Success(projected, provider)
                    }
                } else {
                    val msg = res.exceptionOrNull()?.message ?: "unknown"
                    Log.w(TAG, "$provider route fallback failed: $msg")
                    errors.add("$provider: $msg")
                }
            }

            val summary = buildFriendlyError(errors)
            RoadMatchResult.Failure(summary)
        }

    private fun tryMatchEndpoint(
        baseUrl: String,
        cleanedPoints: List<LiveTrackPoint>
    ): Result<List<Pair<Double, Double>>> {
        val chunks = chunkPoints(cleanedPoints, maxChunkSize = 55, overlap = 3)
        val allMatchedCoords = mutableListOf<Pair<Double, Double>>()

        for (chunk in chunks) {
            if (chunk.size < 2) continue
            val coordsParam = chunk.joinToString(";") { pt ->
                String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
            }
            val radiuses = chunk.joinToString(";") { pt ->
                pt.accuracyMeters.coerceIn(25f, 50f).toInt().toString()
            }
            val url = "$baseUrl/$coordsParam?geometries=geojson&overview=full&tidy=true&gaps=ignore&radiuses=$radiuses"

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
            if (coords.isEmpty()) {
                return Result.failure(IOException("NoMatch"))
            }

            if (allMatchedCoords.isEmpty()) {
                allMatchedCoords.addAll(coords)
            } else {
                val last = allMatchedCoords.last()
                val filtered = coords.dropWhile { (lat, lng) ->
                    SpeedGradientBuilder.haversineMeters(last.first, last.second, lat, lng) < 3.0
                }
                allMatchedCoords.addAll(filtered)
            }
        }

        return Result.success(allMatchedCoords)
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
