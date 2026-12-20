package xyz.x91m0n.volttrack.network

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class NavStep(
    val instructionRu: String,
    val distanceMeters: Double,
    val maneuverLat: Double,
    val maneuverLng: Double,
    val modifier: String
)

data class PlannedRoute(
    val id: String = "bike_0",
    val profileId: String = "bike",
    val profileTag: String = "Вело / Самокат",
    val destinationLabel: String,
    val destLat: Double,
    val destLng: Double,
    val polyline: List<Pair<Double, Double>>,
    val totalDistanceMeters: Double,
    val estimatedDurationSec: Int,
    val steps: List<NavStep>
)

@Serializable
data class GeoSearchResult(
    val displayName: String,
    val subtitle: String = "",
    val lat: Double,
    val lng: Double,
    val distanceMeters: Double? = null
)

object RecentNavDestinations {
    private const val PREFS = "flowride_nav_prefs"
    private const val KEY_RECENTS = "recent_destinations_json"
    private const val MAX_ITEMS = 6
    private val json = Json { ignoreUnknownKeys = true }

    fun load(context: Context): List<GeoSearchResult> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RECENTS, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(GeoSearchResult.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, item: GeoSearchResult): List<GeoSearchResult> {
        val existing = load(context).filterNot {
            SpeedGradientBuilder.haversineMeters(it.lat, it.lng, item.lat, item.lng) < 40.0
        }
        val updated = (listOf(item.copy(distanceMeters = null)) + existing).take(MAX_ITEMS)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENTS, json.encodeToString(ListSerializer(GeoSearchResult.serializer()), updated))
            .apply()
        return updated
    }
}

object OsrmRoutePlanner {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class PhotonResponse(
        val features: List<PhotonFeature> = emptyList()
    )

    @Serializable
    private data class PhotonFeature(
        val geometry: PhotonGeom? = null,
        val properties: PhotonProps? = null
    )

    @Serializable
    private data class PhotonGeom(
        val coordinates: List<Double> = emptyList()
    )

    @Serializable
    private data class PhotonProps(
        val name: String? = null,
        val street: String? = null,
        val housenumber: String? = null,
        val district: String? = null,
        val city: String? = null,
        val state: String? = null
    )

    @Serializable
    private data class NominatimAddress(
        val road: String? = null,
        @SerialName("house_number") val houseNumber: String? = null,
        val suburb: String? = null,
        val city: String? = null,
        val town: String? = null,
        val village: String? = null,
        val amenity: String? = null,
        val shop: String? = null
    )

    @Serializable
    private data class NominatimItem(
        @SerialName("display_name") val displayName: String = "",
        val name: String? = null,
        val lat: String = "",
        val lon: String = "",
        val address: NominatimAddress? = null
    )

    @Serializable
    private data class RouteResponse(
        val code: String = "",
        val routes: List<RouteItem> = emptyList()
    )

    @Serializable
    private data class RouteItem(
        val distance: Double = 0.0,
        val duration: Double = 0.0,
        val geometry: RouteGeometry? = null,
        val legs: List<RouteLeg> = emptyList()
    )

    @Serializable
    private data class RouteGeometry(
        val coordinates: List<List<Double>> = emptyList()
    )

    @Serializable
    private data class RouteLeg(
        val steps: List<RouteStepDto> = emptyList()
    )

    @Serializable
    private data class RouteStepDto(
        val distance: Double = 0.0,
        val name: String = "",
        val maneuver: RouteManeuverDto? = null
    )

    @Serializable
    private data class RouteManeuverDto(
        val type: String = "",
        val modifier: String? = null,
        val location: List<Double> = emptyList()
    )

    suspend fun searchPlaces(
        query: String,
        biasLat: Double,
        biasLng: Double
    ): List<GeoSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")

        coroutineScope {
            val photonDeferred = async { fetchPhoton(encoded, biasLat, biasLng) }
            val nominatimDeferred = async { fetchNominatim(encoded, biasLat, biasLng) }

            val merged = nominatimDeferred.await() + photonDeferred.await()
            deduplicateAndSortSearchResults(merged, biasLat, biasLng, maxItems = 8)
        }
    }

    private fun fetchPhoton(encodedQuery: String, biasLat: Double, biasLng: Double): List<GeoSearchResult> {
        val photonUrl = String.format(
            Locale.US,
            "https://photon.komoot.io/api/?q=%s&lat=%.4f&lon=%.4f&location_bias_scale=0.35&limit=8",
            encodedQuery,
            biasLat,
            biasLng
        )
        return runCatching {
            val req = Request.Builder()
                .url(photonUrl)
                .header("User-Agent", "Flowride/1.6 (Android)")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string() ?: return@runCatching emptyList()
                val parsed = json.decodeFromString(PhotonResponse.serializer(), body)
                parsed.features.mapNotNull { feat ->
                    val coords = feat.geometry?.coordinates ?: return@mapNotNull null
                    if (coords.size < 2) return@mapNotNull null
                    val p = feat.properties
                    val streetLine = listOfNotNull(p?.street, p?.housenumber).joinToString(" ").trim()
                    val title = p?.name?.takeIf { it.isNotBlank() } ?: streetLine.ifBlank { return@mapNotNull null }
                    val subtitleParts = buildList {
                        if (streetLine.isNotBlank() && streetLine != title) add(streetLine)
                        p?.district?.takeIf { it.isNotBlank() && it != title }?.let { add(it) }
                        p?.city?.takeIf { it.isNotBlank() && it != title }?.let { add(it) }
                    }
                    val lat = coords[1]
                    val lng = coords[0]
                    GeoSearchResult(
                        displayName = title,
                        subtitle = subtitleParts.joinToString(", "),
                        lat = lat,
                        lng = lng,
                        distanceMeters = SpeedGradientBuilder.haversineMeters(biasLat, biasLng, lat, lng)
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchNominatim(encodedQuery: String, biasLat: Double, biasLng: Double): List<GeoSearchResult> {
        val left = biasLng - 0.35
        val right = biasLng + 0.35
        val top = biasLat + 0.35
        val bottom = biasLat - 0.35
        val nomUrl = String.format(
            Locale.US,
            "https://nominatim.openstreetmap.org/search?q=%s&format=json&limit=8&addressdetails=1&accept-language=ru&bounded=0&viewbox=%.4f,%.4f,%.4f,%.4f",
            encodedQuery,
            left,
            top,
            right,
            bottom
        )
        return runCatching {
            val req = Request.Builder()
                .url(nomUrl)
                .header("User-Agent", "Flowride/1.6 (Android)")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string() ?: return@runCatching emptyList()
                val list = json.decodeFromString<List<NominatimItem>>(body)
                list.mapNotNull { item ->
                    val lat = item.lat.toDoubleOrNull() ?: return@mapNotNull null
                    val lng = item.lon.toDoubleOrNull() ?: return@mapNotNull null
                    val addr = item.address
                    val streetLine = listOfNotNull(addr?.road, addr?.houseNumber).joinToString(" ").trim()
                    val cityName = addr?.city ?: addr?.town ?: addr?.village
                    val title = item.name?.takeIf { it.isNotBlank() }
                        ?: addr?.amenity?.takeIf { it.isNotBlank() }
                        ?: addr?.shop?.takeIf { it.isNotBlank() }
                        ?: streetLine.takeIf { it.isNotBlank() }
                        ?: item.displayName.substringBefore(",").trim()
                    val subtitleParts = buildList {
                        if (streetLine.isNotBlank() && streetLine != title) add(streetLine)
                        addr?.suburb?.takeIf { it.isNotBlank() && it != title }?.let { add(it) }
                        cityName?.takeIf { it.isNotBlank() && it != title }?.let { add(it) }
                    }
                    val fallbackSub = item.displayName.split(",").drop(1).take(2).joinToString(",").trim()
                    GeoSearchResult(
                        displayName = title,
                        subtitle = subtitleParts.joinToString(", ").ifBlank { fallbackSub },
                        lat = lat,
                        lng = lng,
                        distanceMeters = SpeedGradientBuilder.haversineMeters(biasLat, biasLng, lat, lng)
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun deduplicateAndSortSearchResults(
        results: List<GeoSearchResult>,
        biasLat: Double,
        biasLng: Double,
        maxItems: Int = 8
    ): List<GeoSearchResult> {
        val withDist = results.map { item ->
            val d = item.distanceMeters ?: SpeedGradientBuilder.haversineMeters(biasLat, biasLng, item.lat, item.lng)
            item.copy(distanceMeters = d)
        }
        val sorted = withDist.sortedWith(
            compareBy<GeoSearchResult> { (it.distanceMeters ?: Double.MAX_VALUE) > 50_000.0 }
                .thenBy { it.distanceMeters ?: Double.MAX_VALUE }
        )
        val kept = mutableListOf<GeoSearchResult>()
        for (item in sorted) {
            val isDup = kept.any { existing ->
                SpeedGradientBuilder.haversineMeters(existing.lat, existing.lng, item.lat, item.lng) < 60.0
            }
            if (!isDup) {
                kept.add(item)
                if (kept.size >= maxItems) break
            }
        }
        return kept
    }

    suspend fun buildRouteAlternatives(
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double,
        destLabel: String
    ): Result<List<PlannedRoute>> = withContext(Dispatchers.IO) {
        val coords = String.format(Locale.US, "%.6f,%.6f;%.6f,%.6f", fromLng, fromLat, toLng, toLat)

        coroutineScope {
            val bikeDeferred = async {
                fetchRouteOptions(
                    urls = listOf(
                        "https://routing.openstreetmap.de/routed-bike/route/v1/driving/$coords?overview=full&geometries=geojson&steps=true&alternatives=true",
                        "https://router.project-osrm.org/route/v1/cycling/$coords?overview=full&geometries=geojson&steps=true&alternatives=true"
                    ),
                    profileId = "bike",
                    primaryTag = "Вело · Быстрый",
                    altTag = "Вело · Альтернатива",
                    destLabel = destLabel,
                    destLat = toLat,
                    destLng = toLng,
                    overrideSpeedMs = null
                )
            }
            val footDeferred = async {
                fetchRouteOptions(
                    urls = listOf(
                        "https://routing.openstreetmap.de/routed-foot/route/v1/driving/$coords?overview=full&geometries=geojson&steps=true&alternatives=true"
                    ),
                    profileId = "foot",
                    primaryTag = "Тротуары / Парки",
                    altTag = "Тротуары · Вариант",
                    destLabel = destLabel,
                    destLat = toLat,
                    destLng = toLng,
                    overrideSpeedMs = 4.7 // ~17 km/h realistic scooter pace on sidewalks
                )
            }
            val carDeferred = async {
                fetchRouteOptions(
                    urls = listOf(
                        "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coords?overview=full&geometries=geojson&steps=true"
                    ),
                    profileId = "car",
                    primaryTag = "По дорогам",
                    altTag = "По дорогам · Вариант",
                    destLabel = destLabel,
                    destLat = toLat,
                    destLng = toLng,
                    overrideSpeedMs = 6.1 // ~22 km/h realistic scooter pace on road shoulders
                )
            }

            val combined = bikeDeferred.await() + footDeferred.await() + carDeferred.await()
            val deduped = deduplicateRouteAlternatives(combined, maxRoutes = 4)
            if (deduped.isEmpty()) {
                Result.failure(Exception("Не удалось построить маршрут — проверьте соединение"))
            } else {
                Result.success(deduped)
            }
        }
    }

    internal fun deduplicateRouteAlternatives(
        routes: List<PlannedRoute>,
        maxRoutes: Int = 4
    ): List<PlannedRoute> {
        val kept = mutableListOf<PlannedRoute>()
        for (candidate in routes) {
            if (candidate.polyline.size < 2) continue
            val candMid = candidate.polyline[candidate.polyline.size / 2]
            val isDuplicate = kept.any { existing ->
                val existMid = existing.polyline[existing.polyline.size / 2]
                val distDiff = kotlin.math.abs(candidate.totalDistanceMeters - existing.totalDistanceMeters)
                val maxDist = maxOf(candidate.totalDistanceMeters, existing.totalDistanceMeters, 1.0)
                val similarLength = (distDiff / maxDist) < 0.04
                val midGap = SpeedGradientBuilder.haversineMeters(
                    candMid.first, candMid.second, existMid.first, existMid.second
                )
                similarLength && midGap < 45.0
            }
            if (!isDuplicate) {
                kept.add(candidate)
                if (kept.size >= maxRoutes) break
            }
        }
        return kept
    }

    private fun fetchRouteOptions(
        urls: List<String>,
        profileId: String,
        primaryTag: String,
        altTag: String,
        destLabel: String,
        destLat: Double,
        destLng: Double,
        overrideSpeedMs: Double?
    ): List<PlannedRoute> {
        for (url in urls) {
            val res = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Flowride/1.6 (Android)")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching emptyList()
                    val body = resp.body?.string() ?: return@runCatching emptyList()
                    val parsed = json.decodeFromString(RouteResponse.serializer(), body)
                    if (parsed.code != "Ok" || parsed.routes.isEmpty()) {
                        return@runCatching emptyList()
                    }
                    parsed.routes.mapIndexedNotNull { idx, route ->
                        val poly = route.geometry?.coordinates.orEmpty().mapNotNull { pair ->
                            if (pair.size >= 2) pair[1] to pair[0] else null
                        }
                        if (poly.size < 2) return@mapIndexedNotNull null
                        val steps = route.legs.flatMap { it.steps }.mapNotNull { step ->
                            val man = step.maneuver ?: return@mapNotNull null
                            if (man.location.size < 2) return@mapNotNull null
                            NavStep(
                                instructionRu = formatRussianInstruction(man.type, man.modifier, step.name),
                                distanceMeters = step.distance,
                                maneuverLat = man.location[1],
                                maneuverLng = man.location[0],
                                modifier = man.modifier ?: man.type
                            )
                        }
                        val etaSec = if (overrideSpeedMs != null) {
                            (route.distance / overrideSpeedMs).toInt().coerceAtLeast(60)
                        } else {
                            route.duration.toInt().coerceAtLeast(60)
                        }
                        PlannedRoute(
                            id = "${profileId}_$idx",
                            profileId = profileId,
                            profileTag = if (idx == 0) primaryTag else altTag,
                            destinationLabel = destLabel,
                            destLat = destLat,
                            destLng = destLng,
                            polyline = poly,
                            totalDistanceMeters = route.distance,
                            estimatedDurationSec = etaSec,
                            steps = steps
                        )
                    }
                }
            }.getOrDefault(emptyList())
            if (res.isNotEmpty()) return res
        }
        return emptyList()
    }

    suspend fun buildRoute(
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double,
        destLabel: String
    ): Result<PlannedRoute> =
        buildRouteAlternatives(fromLat, fromLng, toLat, toLng, destLabel).map { it.first() }

    private fun formatRussianInstruction(type: String, modifier: String?, streetName: String): String {
        val mod = modifier?.lowercase(Locale.US).orEmpty()
        val street = streetName.trim()
        val onStreet = if (street.isNotBlank()) " на $street" else ""
        return when (type.lowercase(Locale.US)) {
            "depart" -> if (street.isNotBlank()) "Начните движение по $street" else "Начните движение"
            "arrive" -> "Вы прибыли в точку назначения"
            "roundabout", "rotary" -> "Круговое движение$onStreet"
            "fork" -> when {
                mod.contains("left") -> "Держитесь левее$onStreet"
                mod.contains("right") -> "Держитесь правее$onStreet"
                else -> "Прямо на развилке$onStreet"
            }
            "continue" -> "Прямо$onStreet"
            else -> when {
                mod == "uturn" -> "Развернитесь$onStreet"
                mod == "sharp left" -> "Резкий поворот налево$onStreet"
                mod == "sharp right" -> "Резкий поворот направо$onStreet"
                mod == "slight left" -> "Держитесь левее$onStreet"
                mod == "slight right" -> "Держитесь правее$onStreet"
                mod == "left" -> "Поверните налево$onStreet"
                mod == "right" -> "Поверните направо$onStreet"
                else -> if (street.isNotBlank()) "Прямо по $street" else "Двигайтесь прямо"
            }
        }
    }
}
