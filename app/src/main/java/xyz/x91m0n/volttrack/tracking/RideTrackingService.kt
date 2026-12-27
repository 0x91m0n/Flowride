package xyz.x91m0n.volttrack.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import xyz.x91m0n.volttrack.MainActivity
import xyz.x91m0n.volttrack.R
import xyz.x91m0n.volttrack.VoltTrackApp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.model.LiveTelemetryState
import xyz.x91m0n.volttrack.domain.model.TrackingStatus

class RideTrackingService : LifecycleService() {

    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var locationManager: LocationManager
    private lateinit var notificationManager: NotificationManager
    private var wakeLock: PowerManager.WakeLock? = null

    private var locationUpdatesActive = false
    private var hardwareGpsRegistered = false
    private var lastFusedElapsedMs = 0L
    private var lastFusedAccuracyM = Float.MAX_VALUE
    private var lastGpsElapsedMs = 0L
    private var lastGpsLat = Double.NaN
    private var lastGpsLng = Double.NaN
    private var lastDeliveredElapsedMs = 0L
    private var lastDeliveredFixNanos = 0L
    private var lastNotifElapsedMs = 0L
    private var lastNotifStatus: TrackingStatus? = null

    private val coordinator: RideSessionCoordinator
        get() = (application as VoltTrackApp).coordinator

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { loc ->
                handleLocationSample(loc, fromFused = true)
            }
        }
    }

    private val hardwareGpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocationSample(location, fromFused = false)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        locationManager = getSystemService(LocationManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        ensureChannel()

        lifecycleScope.launch {
            coordinator.telemetry.collect { state ->
                if (locationUpdatesActive && state.status != TrackingStatus.IDLE) {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val statusChanged = state.status != lastNotifStatus
                    if (statusChanged || nowElapsed - lastNotifElapsedMs >= 1000L) {
                        lastNotifElapsedMs = nowElapsed
                        lastNotifStatus = state.status
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(state))
                    }
                }
            }
        }

        // Watchdog: re-register both Fused and hardware GPS if OEM/GMS stalls updates
        lifecycleScope.launch {
            while (isActive) {
                delay(GPS_WATCHDOG_INTERVAL_MS)
                val nowElapsed = SystemClock.elapsedRealtime()
                if (locationUpdatesActive &&
                    coordinator.telemetry.value.status == TrackingStatus.RECORDING &&
                    lastDeliveredElapsedMs > 0L &&
                    nowElapsed - lastDeliveredElapsedMs > GPS_STALL_THRESHOLD_MS
                ) {
                    Log.w(TAG, "GPS stall detected (${nowElapsed - lastDeliveredElapsedMs}ms), restarting providers")
                    stopLocationProviders()
                    registerLocationProviders()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent == null && coordinator.telemetry.value.status == TrackingStatus.IDLE) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_START_SERVICE -> startForegroundTracking()
            ACTION_PAUSE_RESUME -> coordinator.togglePauseResume()
            ACTION_STOP_FROM_NOTIF -> {
                coordinator.finalizeStop(endVoltage = null)
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
        }
        return if (coordinator.telemetry.value.status != TrackingStatus.IDLE || locationUpdatesActive) {
            START_STICKY
        } else {
            START_NOT_STICKY
        }
    }

    private fun handleLocationSample(loc: Location, fromFused: Boolean) {
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        if (loc.elapsedRealtimeNanos > 0L) {
            val ageMs = (nowNanos - loc.elapsedRealtimeNanos) / 1_000_000L
            if (ageMs > MAX_FIX_AGE_MS) {
                return
            }
            // Monotonic fix guard: drop stale out-of-order fixes that pull the track backwards
            if (lastDeliveredFixNanos > 0L && loc.elapsedRealtimeNanos <= lastDeliveredFixNanos) {
                return
            }
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val locAcc = if (loc.hasAccuracy()) loc.accuracy else 15f
        if (!fromFused) {
            // Pure hardware GNSS (GPS_PROVIDER) is PRIMARY: zero Wi-Fi/cell-tower NLP router jumps
            lastGpsElapsedMs = nowElapsed
            lastGpsLat = loc.latitude
            lastGpsLng = loc.longitude
            if (nowElapsed - lastDeliveredElapsedMs >= 400L) {
                lastDeliveredElapsedMs = nowElapsed
                if (loc.elapsedRealtimeNanos > 0L) lastDeliveredFixNanos = loc.elapsedRealtimeNanos
                coordinator.onGpsLocation(loc)
            }
        } else {
            // Fused is ONLY a fallback when hardware GNSS has been silent >= 4s (e.g. deep urban canyon/tunnel)
            lastFusedElapsedMs = nowElapsed
            lastFusedAccuracyM = locAcc
            val gpsSilent = lastGpsElapsedMs == 0L || (nowElapsed - lastGpsElapsedMs >= 4_000L)
            if (!gpsSilent) return

            // Reject NLP Wi-Fi/cell glitches that teleport > 30m from recent GNSS fix with >10m uncertainty
            if (lastGpsElapsedMs > 0L &&
                nowElapsed - lastGpsElapsedMs <= 15_000L &&
                !lastGpsLat.isNaN() && !lastGpsLng.isNaN() &&
                locAcc > 10f
            ) {
                val jumpM = xyz.x91m0n.volttrack.map.SpeedGradientBuilder.haversineMeters(
                    lastGpsLat, lastGpsLng, loc.latitude, loc.longitude
                )
                if (jumpM > 30.0) return
            }

            if (nowElapsed - lastDeliveredElapsedMs >= 450L) {
                lastDeliveredElapsedMs = nowElapsed
                if (loc.elapsedRealtimeNanos > 0L) lastDeliveredFixNanos = loc.elapsedRealtimeNanos
                coordinator.onGpsLocation(loc)
            }
        }
    }

    private fun acquireWakeLock() {
        val existing = wakeLock
        if (existing != null && existing.isHeld) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Flowride:RideTrackingWakeLock"
        ).apply {
            setReferenceCounted(false)
            runCatching { acquire(WAKE_LOCK_TIMEOUT_MS) }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            runCatching {
                if (wl.isHeld) wl.release()
            }
        }
        wakeLock = null
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationProviders() {
        val hasFine = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return

        val nowElapsed = SystemClock.elapsedRealtime()
        lastDeliveredElapsedMs = nowElapsed
        lastFusedElapsedMs = 0L
        lastFusedAccuracyM = Float.MAX_VALUE
        lastGpsElapsedMs = 0L
        lastGpsLat = Double.NaN
        lastGpsLng = Double.NaN
        lastDeliveredFixNanos = 0L

        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
            .setMinUpdateIntervalMillis(250L)
            .setMinUpdateDistanceMeters(0f)
            .setGranularity(Granularity.GRANULARITY_FINE)
            .setMaxUpdateDelayMillis(0L)
            .setWaitForAccurateLocation(false)
            .build()
        runCatching {
            fusedClient.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
        }.onFailure { err ->
            Log.w(TAG, "Fused location request failed: ${err.message}")
        }

        if (hasFine && !hardwareGpsRegistered) {
            runCatching {
                if (locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        500L,
                        0f,
                        hardwareGpsListener,
                        Looper.getMainLooper()
                    )
                    hardwareGpsRegistered = true
                }
            }.onFailure { err ->
                Log.w(TAG, "Hardware GPS request failed: ${err.message}")
            }
        }

        locationUpdatesActive = true
    }

    private fun stopLocationProviders() {
        if (locationUpdatesActive) {
            runCatching { fusedClient.removeLocationUpdates(locationCallback) }
            locationUpdatesActive = false
        }
        if (hardwareGpsRegistered) {
            runCatching { locationManager.removeUpdates(hardwareGpsListener) }
            hardwareGpsRegistered = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun startForegroundTracking() {
        val hasFine = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            stopSelf()
            return
        }

        acquireWakeLock()

        val notification = buildNotification(coordinator.telemetry.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!locationUpdatesActive) {
            registerLocationProviders()
        }
    }

    private fun stopForegroundAndSelf() {
        stopLocationProviders()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopLocationProviders()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Трекер поездки",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Постоянное уведомление активной поездки на самокате"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(state: LiveTelemetryState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = Intent(this, RideTrackingService::class.java).apply {
            action = ACTION_PAUSE_RESUME
        }
        val pauseResumePending = PendingIntent.getService(
            this,
            101,
            pauseResumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, RideTrackingService::class.java).apply {
            action = ACTION_STOP_FROM_NOTIF
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isPaused = state.status == TrackingStatus.PAUSED || state.status == TrackingStatus.AUTO_PAUSED
        val statusLabel = when (state.status) {
            TrackingStatus.RECORDING -> "Запись GPS"
            TrackingStatus.PAUSED -> "Пауза"
            TrackingStatus.AUTO_PAUSED -> "Автопауза"
            TrackingStatus.IDLE -> "Готов"
        }

        val contentText = "${Formatters.speedKmh(state.currentSpeedKmh)} км/ч · " +
            "${Formatters.distanceKm(state.distanceMeters)} км · " +
            Formatters.durationHms(state.movingDurationMs)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shortcut_bolt)
            .setContentTitle("Flowride · $statusLabel")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(
                0,
                if (isPaused) "Продолжить" else "Пауза",
                pauseResumePending
            )
            .addAction(
                0,
                "Стоп",
                stopPending
            )
            .build()
    }

    companion object {
        private const val TAG = "FlowrideGPS"
        private const val MAX_FIX_AGE_MS = 6_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60L * 60L * 1000L
        private const val GPS_WATCHDOG_INTERVAL_MS = 15_000L
        private const val GPS_STALL_THRESHOLD_MS = 12_000L

        const val CHANNEL_ID = "volttrack_ride_channel"
        const val NOTIFICATION_ID = 4001

        const val ACTION_START_SERVICE = "xyz.x91m0n.volttrack.service.START"
        const val ACTION_STOP_SERVICE = "xyz.x91m0n.volttrack.service.STOP"
        const val ACTION_PAUSE_RESUME = "xyz.x91m0n.volttrack.service.PAUSE_RESUME"
        const val ACTION_STOP_FROM_NOTIF = "xyz.x91m0n.volttrack.service.STOP_NOTIF"
    }
}
