package xyz.x91m0n.volttrack.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import xyz.x91m0n.volttrack.VoltTrackApp
import xyz.x91m0n.volttrack.domain.model.TrackingStatus

/**
 * Supports Tasker / NFC tag / automation broadcast intents:
 * - xyz.x91m0n.volttrack.ACTION_START_RIDE
 * - xyz.x91m0n.volttrack.ACTION_STOP_RIDE
 * - xyz.x91m0n.volttrack.ACTION_PAUSE_RIDE
 * - xyz.x91m0n.volttrack.ACTION_TOGGLE_RIDE
 */
class RideControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? VoltTrackApp ?: return
        val coordinator = app.coordinator
        val currentStatus = coordinator.telemetry.value.status

        when (intent.action) {
            ACTION_START_RIDE -> {
                if (currentStatus == TrackingStatus.IDLE) {
                    coordinator.startRealRide(startVoltage = null)
                } else if (currentStatus == TrackingStatus.PAUSED || currentStatus == TrackingStatus.AUTO_PAUSED) {
                    coordinator.resumeRide()
                }
            }
            ACTION_STOP_RIDE -> {
                if (currentStatus != TrackingStatus.IDLE) {
                    coordinator.finalizeStop(endVoltage = null)
                }
            }
            ACTION_PAUSE_RIDE -> {
                if (currentStatus == TrackingStatus.RECORDING) {
                    coordinator.pauseRide()
                }
            }
            ACTION_TOGGLE_RIDE -> {
                if (currentStatus == TrackingStatus.IDLE) {
                    coordinator.startRealRide(startVoltage = null)
                } else {
                    coordinator.finalizeStop(endVoltage = null)
                }
            }
        }
    }

    companion object {
        const val ACTION_START_RIDE = "xyz.x91m0n.volttrack.ACTION_START_RIDE"
        const val ACTION_STOP_RIDE = "xyz.x91m0n.volttrack.ACTION_STOP_RIDE"
        const val ACTION_PAUSE_RIDE = "xyz.x91m0n.volttrack.ACTION_PAUSE_RIDE"
        const val ACTION_TOGGLE_RIDE = "xyz.x91m0n.volttrack.ACTION_TOGGLE_RIDE"
    }
}
