package xyz.x91m0n.volttrack.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import xyz.x91m0n.volttrack.MainActivity
import xyz.x91m0n.volttrack.R
import xyz.x91m0n.volttrack.VoltTrackApp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.TrackingStatus

class VoltRideTileService : TileService() {

    private var scope: CoroutineScope? = null
    private var collectJob: Job? = null

    private val coordinator: RideSessionCoordinator?
        get() = (applicationContext as? VoltTrackApp)?.coordinator

    override fun onStartListening() {
        super.onStartListening()
        val coord = coordinator ?: return
        updateTile(coord.telemetry.value)

        val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = tileScope
        collectJob = tileScope.launch {
            coord.telemetry.collect { state ->
                updateTile(state)
            }
        }
    }

    override fun onStopListening() {
        collectJob?.cancel()
        collectJob = null
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val coord = coordinator ?: return
        val status = coord.telemetry.value.status

        if (status != TrackingStatus.IDLE) {
            runCatching {
                coord.finalizeStop(endVoltage = null)
            }
            updateTile(coord.telemetry.value)
            return
        }

        val hasFine = coord.hasFineLocationPermission()
        val hasBg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (hasFine && hasBg) {
            val started = runCatching {
                coord.startRealRide(startVoltage = null)
            }.getOrDefault(false)
            if (started) {
                updateTile(coord.telemetry.value)
                return
            }
        }

        // Safe fallback for lock screen / Android 14+ foreground-service launch rules
        unlockAndRun {
            launchAppWithStartAction()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchAppWithStartAction() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = RideControlReceiver.ACTION_START_RIDE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                701,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            runCatching { startActivityAndCollapse(pi) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { startActivityAndCollapse(intent) }
        }
    }

    private fun updateTile(state: LiveTelemetryState) {
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.ic_shortcut_bolt)
        when (state.status) {
            TrackingStatus.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "VoltTrack"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Старт поездки"
                }
            }
            TrackingStatus.RECORDING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Стоп · ${Formatters.speedInt(state.currentSpeedKmh)} км/ч"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${Formatters.distanceKm(state.distanceMeters)} км"
                }
            }
            TrackingStatus.PAUSED, TrackingStatus.AUTO_PAUSED -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Пауза · Стоп"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${Formatters.distanceKm(state.distanceMeters)} км"
                }
            }
        }
        runCatching { tile.updateTile() }
    }
}
