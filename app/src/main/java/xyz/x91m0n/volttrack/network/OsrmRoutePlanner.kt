package xyz.x91m0n.volttrack.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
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
    val destinationLabel: String,
    val destLat: Double,
    val destLng: Double,
    val polyline: List<Pair<Double, Double>>,
    val totalDistanceMeters: Double,
    val estimatedDurationSec: Int,
    val steps: List<NavStep>
)

data class GeoSearchResult(
    val displayName: String,
    val lat: Double,
    val lng: Double
)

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
        val city: String? = null
    )

    @Serializable
    private data class NominatimItem(
        @SerialName("display_name") val displayName: String = "",
        val lat: String = "",
        val lon: String = ""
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

        // 1. Photon geocoder (fast, good OSM autocomplete with location bias)
        val photonUrl = String.format(
            Locale.US,
            "https://photon.komoot.io/api/?q=%s&lat=%.4f&lon=%.4f&limit=5",
            encoded,
            biasLat,
            biasLng
        )
        val photonResults = runCatching {
            val req = Request.Builder()
                .url(photonUrl)
                .header("User-Agent", "Flowride/1.3 (Android)")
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
                    val parts = buildList {
                        p?.name?.takeIf { it.isNotBlank() }?.let { add(it) }
                        val streetLine = listOfNotNull(p?.street, p?.housenumber).joinToString(" ").trim()
                        if (streetLine.isNotBlank() && streetLine != p?.name) add(streetLine)
                        p?.city?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                    if (parts.isEmpty()) return@mapNotNull null
                    GeoSearchResult(
                        displayName = parts.joinToString(", "),
                        lat = coords[1],
                        lng = coords[0]
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (photonResults.isNotEmpty()) return@withContext photonResults

        // 2. Fallback: Nominatim with Russian labels
        val nomUrl = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=5&accept-language=ru"
        runCatching {
            val req = Request.Builder()
                .url(nomUrl)
                .header("User-Agent", "Flowride/1.3 (Android)")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string() ?: return@runCatching emptyList()
                val list = json.decodeFromString<List<NominatimItem>>(body)
                list.mapNotNull { item ->
                    val lat = item.lat.toDoubleOrNull() ?: return@mapNotNull null
                    val lng = item.lon.toDoubleOrNull() ?: return@mapNotNull null
                    val shortName = item.displayName.split(",").take(3).joinToString(",").trim()
                    GeoSearchResult(displayName = shortName.ifBlank { item.displayName }, lat = lat, lng = lng)
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun buildRoute(
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double,
        destLabel: String
    ): Result<PlannedRoute> = withContext(Dispatchers.IO) {
        val coords = String.format(Locale.US, "%.6f,%.6f;%.6f,%.6f", fromLng, fromLat, toLng, toLat)
        val endpoints = listOf(
            "https://routing.openstreetmap.de/routed-bike/route/v1/driving/$coords?overview=full&geometries=geojson&steps=true",
            "https://router.project-osrm.org/route/v1/cycling/$coords?overview=full&geometries=geojson&steps=true"
        )

        var lastError = "Не удалось построить маршрут"
        for (url in endpoints) {
            val res = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Flowride/1.3 (Android)")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}")
                    }
                    val body = resp.body?.string() ?: error("Пустой ответ")
                    val parsed = json.decodeFromString(RouteResponse.serializer(), body)
                    if (parsed.code != "Ok" || parsed.routes.isEmpty()) {
                        error("Маршрут не найден")
                    }
                    val route = parsed.routes.first()
                    val poly = route.geometry?.coordinates.orEmpty().mapNotNull { pair ->
                        if (pair.size >= 2) pair[1] to pair[0] else null
                    }
                    if (poly.size < 2) error("Пустая геометрия маршрута")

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

                    PlannedRoute(
                        destinationLabel = destLabel,
                        destLat = toLat,
                        destLng = toLng,
                        polyline = poly,
                        totalDistanceMeters = route.distance,
                        estimatedDurationSec = route.duration.toInt(),
                        steps = steps
                    )
                }
            }
            if (res.isSuccess) return@withContext res
            lastError = res.exceptionOrNull()?.localizedMessage ?: lastError
        }

        Result.failure(Exception(lastError))
    }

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
