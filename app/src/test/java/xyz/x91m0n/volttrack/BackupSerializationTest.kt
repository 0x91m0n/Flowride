package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.x91m0n.volttrack.domain.BackupMaintenanceItem
import xyz.x91m0n.volttrack.domain.BackupPrivacyZone
import xyz.x91m0n.volttrack.domain.BackupProfile
import xyz.x91m0n.volttrack.domain.BackupRide
import xyz.x91m0n.volttrack.domain.VoltBackupManager
import xyz.x91m0n.volttrack.domain.VoltBackupPayload

class BackupSerializationTest {

    @Test
    fun roundTripsBackupJsonCleanly() {
        val original = VoltBackupPayload(
            version = 1,
            exportedAtMs = 1_700_000_000_000L,
            profile = BackupProfile(dashStyleId = "neon_prism", dashMaxSpeedKmh = 65f, speedWarningKmh = 45f),
            rides = listOf(
                BackupRide(id = 42, startedAtMs = 1000L, endedAtMs = 2000L, title = "Ночной прохват", distanceMeters = 8400.0)
            ),
            maintenanceItems = listOf(
                BackupMaintenanceItem(name = "Колодки", intervalKm = 800.0, lastServiceOdometerKm = 120.0)
            ),
            privacyZones = listOf(
                BackupPrivacyZone(name = "Дом", latitude = 57.15, longitude = 65.52, radiusMeters = 250.0)
            )
        )

        val encoded = VoltBackupManager.encodeBackup(original)
        val decoded = VoltBackupManager.decodeBackup(encoded)

        assertEquals("neon_prism", decoded.profile?.dashStyleId)
        assertEquals(65f, decoded.profile?.dashMaxSpeedKmh ?: 0f, 1e-3f)
        assertEquals("Ночной прохват", decoded.rides.first().title)
        assertEquals(8400.0, decoded.rides.first().distanceMeters, 1e-4)
        assertEquals("Колодки", decoded.maintenanceItems.first().name)
        assertEquals("Дом", decoded.privacyZones.first().name)
    }
}
