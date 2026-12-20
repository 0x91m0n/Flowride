package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.network.GeoSearchResult
import xyz.x91m0n.volttrack.network.OsrmRoutePlanner
import xyz.x91m0n.volttrack.network.PlannedRoute

class OsrmRoutePlannerTest {

    @Test
    fun deduplicatesSimilarRoutesAndKeepsDistinctAlternatives() {
        val base = PlannedRoute(
            id = "bike_0",
            profileId = "bike",
            profileTag = "Вело · Быстрый",
            destinationLabel = "Центр",
            destLat = 57.16,
            destLng = 65.54,
            polyline = listOf(57.15 to 65.52, 57.155 to 65.53, 57.16 to 65.54),
            totalDistanceMeters = 2000.0,
            estimatedDurationSec = 420,
            steps = emptyList()
        )
        // Nearly identical route (within 4% length and <45m midpoint gap)
        val duplicate = base.copy(
            id = "car_0",
            profileId = "car",
            profileTag = "По дорогам",
            polyline = listOf(57.15 to 65.52, 57.1551 to 65.5301, 57.16 to 65.54),
            totalDistanceMeters = 2030.0
        )
        // Truly distinct path through park/sidewalk
        val distinct = base.copy(
            id = "foot_0",
            profileId = "foot",
            profileTag = "Тротуары / Парки",
            polyline = listOf(57.15 to 65.52, 57.1585 to 65.5250, 57.16 to 65.54),
            totalDistanceMeters = 2250.0
        )

        val deduped = OsrmRoutePlanner.deduplicateRouteAlternatives(listOf(base, duplicate, distinct))
        assertEquals(2, deduped.size)
        assertEquals("bike_0", deduped[0].id)
        assertEquals("foot_0", deduped[1].id)
    }

    @Test
    fun deduplicatesAndPrioritizesNearbySearchResults() {
        val biasLat = 57.1522
        val biasLng = 65.5272
        val items = listOf(
            GeoSearchResult("Далеко", "Москва", 55.7558, 37.6173),
            GeoSearchResult("ЦУМ", "Тюмень", 57.1530, 65.5290),
            GeoSearchResult("ЦУМ дубль", "Тюмень", 57.1531, 65.5291),
            GeoSearchResult("Цветной бульвар", "Тюмень", 57.1505, 65.5260)
        )
        val cleaned = OsrmRoutePlanner.deduplicateAndSortSearchResults(items, biasLat, biasLng, maxItems = 8)
        assertEquals(3, cleaned.size)
        assertEquals("ЦУМ", cleaned[0].displayName)
        assertTrue((cleaned[0].distanceMeters ?: 9999.0) < 500.0)
        assertEquals("Далеко", cleaned.last().displayName)
    }
}
