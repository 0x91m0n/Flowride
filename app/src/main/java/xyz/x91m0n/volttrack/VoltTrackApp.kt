package xyz.x91m0n.volttrack

import android.app.Application
import org.maplibre.android.MapLibre
import xyz.x91m0n.volttrack.ble.HeartRateBleManager
import xyz.x91m0n.volttrack.data.VoltTrackRepository
import xyz.x91m0n.volttrack.data.db.VoltTrackDatabase
import xyz.x91m0n.volttrack.map.OfflineMapManager
import xyz.x91m0n.volttrack.media.MediaPlaybackMonitor
import xyz.x91m0n.volttrack.tracking.RideSessionCoordinator
import xyz.x91m0n.volttrack.tracking.ScooterSensorManager

class VoltTrackApp : Application() {
    val database: VoltTrackDatabase by lazy { VoltTrackDatabase.getInstance(this) }
    val repository: VoltTrackRepository by lazy { VoltTrackRepository(database) }
    val mediaMonitor: MediaPlaybackMonitor by lazy { MediaPlaybackMonitor(this) }
    val heartRateManager: HeartRateBleManager by lazy { HeartRateBleManager(this) }
    val offlineMapManager: OfflineMapManager by lazy { OfflineMapManager(this) }
    val sensorManager: ScooterSensorManager by lazy { ScooterSensorManager(this) }
    val coordinator: RideSessionCoordinator by lazy {
        RideSessionCoordinator(this, repository, mediaMonitor, heartRateManager, sensorManager)
    }

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        // Media monitor attaches strictly on foreground UI or active ride to prevent idle background drain
    }
}
