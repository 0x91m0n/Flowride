package xyz.x91m0n.volttrack.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

class ScooterSensorManager(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    val imuEngine = ScooterImuEngine()

    private val _imuState = MutableStateFlow(ImuLiveSnapshot())
    val imuState: StateFlow<ImuLiveSnapshot> = _imuState.asStateFlow()

    @Volatile
    var gnssSatellitesUsed: Int? = null
        private set

    private var sensorsRegistered = false
    private var gnssRegistered = false
    private var hasLinearSensor = false
    private var lastEmitElapsedMs = 0L

    // Fallback high-pass filter when hardware lacks TYPE_LINEAR_ACCELERATION
    private val rawGrav = floatArrayOf(0f, 0f, 9.80665f)
    private val rotMat = FloatArray(9)

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            for (i in 0 until status.satelliteCount) {
                if (status.usedInFix(i)) used++
            }
            gnssSatellitesUsed = used
        }
    }

    fun start() {
        if (!sensorsRegistered) {
            val linear = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            hasLinearSensor = linear != null
            if (linear != null) {
                sensorManager.registerListener(this, linear, SensorManager.SENSOR_DELAY_GAME)
            } else {
                sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { accel ->
                    sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
                }
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { grav ->
                sensorManager.registerListener(this, grav, SensorManager.SENSOR_DELAY_GAME)
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { rv ->
                sensorManager.registerListener(this, rv, SensorManager.SENSOR_DELAY_GAME)
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let { baro ->
                sensorManager.registerListener(this, baro, SensorManager.SENSOR_DELAY_NORMAL)
            }
            sensorsRegistered = true
        }

        if (!gnssRegistered && hasFinePermission()) {
            runCatching {
                @SuppressLint("MissingPermission")
                locationManager.registerGnssStatusCallback(gnssCallback, mainHandler)
                gnssRegistered = true
            }
        }
    }

    fun stop() {
        if (sensorsRegistered) {
            runCatching { sensorManager.unregisterListener(this) }
            sensorsRegistered = false
        }
        if (gnssRegistered) {
            runCatching { locationManager.unregisterGnssStatusCallback(gnssCallback) }
            gnssRegistered = false
        }
    }

    fun setMountMode(mode: String) {
        imuEngine.setMountMode(mode)
        _imuState.value = imuEngine.snapshot()
    }

    fun calibrateMountNow(): Boolean {
        val ok = imuEngine.calibrateMount()
        if (ok) {
            _imuState.value = imuEngine.snapshot()
        }
        return ok
    }

    fun updateFromGpsKinematics(speedKmh: Float, bearingDeg: Float, accelMs2: Float, nowMs: Long) {
        imuEngine.updateFromGpsKinematics(speedKmh, bearingDeg, accelMs2, nowMs)
        emitThrottled(SystemClock.elapsedRealtime())
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val nowWall = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                imuEngine.onLinearAcceleration(event.values[0], event.values[1], event.values[2], nowWall)
                emitThrottled(SystemClock.elapsedRealtime())
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (!hasLinearSensor) {
                    val alpha = 0.8f
                    rawGrav[0] = alpha * rawGrav[0] + (1f - alpha) * event.values[0]
                    rawGrav[1] = alpha * rawGrav[1] + (1f - alpha) * event.values[1]
                    rawGrav[2] = alpha * rawGrav[2] + (1f - alpha) * event.values[2]
                    val norm = sqrt(rawGrav[0] * rawGrav[0] + rawGrav[1] * rawGrav[1] + rawGrav[2] * rawGrav[2])
                    if (norm > 0.5f) {
                        imuEngine.updateGravity(rawGrav[0], rawGrav[1], rawGrav[2])
                    }
                    imuEngine.onLinearAcceleration(
                        event.values[0] - rawGrav[0],
                        event.values[1] - rawGrav[1],
                        event.values[2] - rawGrav[2],
                        nowWall
                    )
                    emitThrottled(SystemClock.elapsedRealtime())
                }
            }
            Sensor.TYPE_GRAVITY -> {
                imuEngine.updateGravity(event.values[0], event.values[1], event.values[2])
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMat, event.values)
                imuEngine.updateRotationMatrix(rotMat)
            }
            Sensor.TYPE_PRESSURE -> {
                imuEngine.onBarometerPressure(event.values[0])
                emitThrottled(SystemClock.elapsedRealtime())
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun emitThrottled(nowElapsedMs: Long) {
        if (nowElapsedMs - lastEmitElapsedMs >= 100L) {
            lastEmitElapsedMs = nowElapsedMs
            _imuState.value = imuEngine.snapshot()
        }
    }

    private fun hasFinePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
}
