package xyz.x91m0n.volttrack.tracking

import kotlin.math.atan
import kotlin.math.pow
import kotlin.math.sqrt

data class ImuLiveSnapshot(
    val forwardG: Float = 0f,
    val lateralG: Float = 0f,
    val leanAngleDeg: Float = 0f,
    val roadRoughnessRms: Float = 0f,
    val roadQualityLabel: String = "—",
    val peakShockG: Float = 0f,
    val impactCount: Int = 0,
    val hasBarometer: Boolean = false,
    val baroPressureHpa: Float? = null,
    val baroAltitudeDeltaM: Double? = null,
    val phoneMountMode: String = "pocket",
    val isMountCalibrated: Boolean = false,
    val imuIsMoving: Boolean = false
)

/**
 * Pure, orientation-independent scooter IMU fusion engine.
 * Works reliably both mounted on handlebars AND tumbled loose inside a winter jacket pocket.
 */
class ScooterImuEngine {
    private val gConst = 9.80665f

    private var mountMode: String = "pocket"
    private var calibrationScale: Float = 1.0f
    private var gx = 0f
    private var gy = 0f
    private var gz = 1f

    // Calibration reference for handlebar mount (transpose of 3x3 rotation matrix = inverse)
    private var mountRefInv: FloatArray? = null
    private var latestRotMat: FloatArray? = null

    private var forwardG: Float = 0f
    private var lateralG: Float = 0f
    private var leanAngleDeg: Float = 0f
    private var roughnessRms: Float = 0f
    private var currentSpeedKmh: Float = 0f

    // GPS-based centripetal fallback (completely immune to pocket orientation!)
    private var lastGpsBearingDeg: Float? = null
    private var lastGpsBearingMs: Long = 0L

    // Rolling windows
    private val vertSqWindow = ArrayDeque<Pair<Long, Float>>()   // 1s vertical vibration
    private val motionSqWindow = ArrayDeque<Pair<Long, Float>>() // 5s 3D motion energy

    // Impact / pothole & multi-stage crash detection
    val crashDetector = CrashDetector()
    private var lastWindowPeakShockG: Float = 0f
    private var rideMaxShockG: Float = 0f
    private var rideImpactCount: Int = 0
    private var lastImpactMs: Long = 0L
    private var pendingImpactG: Float? = null
    private var pendingCrashEvent: DetectedCrashEvent? = null

    // Barometer
    private var hasBarometer: Boolean = false
    private var basePressureHpa: Float? = null
    private var latestPressureHpa: Float? = null
    private var baroAltitudeDeltaM: Double? = null

    // Ride state
    private var isRecordingRide: Boolean = false

    fun setMountMode(mode: String) {
        mountMode = if (mode == "mount") "mount" else "pocket"
    }

    fun setCalibrationScale(scale: Float) {
        calibrationScale = scale.coerceIn(0.45f, 3.0f)
    }

    fun getCalibrationScale(): Float = calibrationScale

    fun getMountMode(): String = mountMode

    fun setRecording(recording: Boolean) {
        if (recording && !isRecordingRide) {
            rideMaxShockG = 0f
            rideImpactCount = 0
            lastWindowPeakShockG = 0f
            pendingImpactG = null
            pendingCrashEvent = null
            crashDetector.reset()
            basePressureHpa = latestPressureHpa
            baroAltitudeDeltaM = null
        }
        isRecordingRide = recording
    }

    fun resetRideMetrics() {
        rideMaxShockG = 0f
        rideImpactCount = 0
        lastWindowPeakShockG = 0f
        pendingImpactG = null
        pendingCrashEvent = null
        crashDetector.reset()
        basePressureHpa = latestPressureHpa
        baroAltitudeDeltaM = null
    }

    fun updateGravity(x: Float, y: Float, z: Float) {
        val norm = sqrt(x * x + y * y + z * z)
        if (norm > 0.5f) {
            gx = x / norm
            gy = y / norm
            gz = z / norm
        }
    }

    fun updateRotationMatrix(rotMat9: FloatArray) {
        if (rotMat9.size >= 9) {
            latestRotMat = rotMat9.copyOf(9)
            val refInv = mountRefInv
            if (mountMode == "mount" && refInv != null) {
                // Relative rotation R_rel = R_ref^T * R_cur
                val rel = multiply3x3(refInv, rotMat9)
                // Roll angle from relative rotation matrix (y-z tilt)
                val sinRoll = (-rel[6]).coerceIn(-1f, 1f)
                val rawRoll = Math.toDegrees(kotlin.math.asin(sinRoll.toDouble())).toFloat()
                // Smooth exponential filter for steady lean indicator
                leanAngleDeg = (leanAngleDeg * 0.65f + rawRoll.coerceIn(-45f, 45f) * 0.35f)
            }
        }
    }

    /**
     * Locks current handlebar orientation as 0° reference for direct IMU G-meter & lean angle.
     */
    fun calibrateMount(rotMat9: FloatArray? = latestRotMat): Boolean {
        val mat = rotMat9 ?: return false
        if (mat.size < 9) return false
        // Transpose of orthogonal 3x3 rotation matrix is its exact inverse
        mountRefInv = floatArrayOf(
            mat[0], mat[3], mat[6],
            mat[1], mat[4], mat[7],
            mat[2], mat[5], mat[8]
        )
        mountMode = "mount"
        return true
    }

    fun clearMountCalibration() {
        mountRefInv = null
    }

    fun onLinearAcceleration(ax: Float, ay: Float, az: Float, nowMs: Long) {
        // 1. Orientation-independent projection onto live gravity vector (vertical bumpiness)
        val aVert = ax * gx + ay * gy + az * gz
        vertSqWindow.addLast(nowMs to (aVert * aVert))
        while (vertSqWindow.isNotEmpty() && nowMs - vertSqWindow.first().first > 1000L) {
            vertSqWindow.removeFirst()
        }
        val vertMean = if (vertSqWindow.isNotEmpty()) {
            var s = 0f
            for (p in vertSqWindow) s += p.second
            s / vertSqWindow.size
        } else 0f
        val pocketFactor = if (mountMode == "pocket") 1.25f else 1.0f
        roughnessRms = sqrt(vertMean) * pocketFactor * calibrationScale

        // 2. Orientation-independent 3D motion energy (5s rolling window for Anti-Spoof Guard)
        val magSq = ax * ax + ay * ay + az * az
        motionSqWindow.addLast(nowMs to magSq)
        while (motionSqWindow.isNotEmpty() && nowMs - motionSqWindow.first().first > 5000L) {
            motionSqWindow.removeFirst()
        }

        // 3. Orientation-independent Impact / Crash Detector
        val magG = sqrt(magSq) / gConst
        if (magG > lastWindowPeakShockG) {
            lastWindowPeakShockG = magG
        }
        if (isRecordingRide) {
            if (magG > rideMaxShockG) rideMaxShockG = magG
            val hitThreshold = (currentSpeedKmh >= 3f && magG >= 3.2f) || magG >= 4.0f
            if (hitThreshold && nowMs - lastImpactMs >= 4_000L) {
                lastImpactMs = nowMs
                rideImpactCount++
                pendingImpactG = magG
            }
            crashDetector.onSample(magG, gx, gy, gz, currentSpeedKmh, nowMs)?.let { crashEv ->
                pendingCrashEvent = crashEv
            }
        }

        // 4. Direct handlebar-mounted G-meter axes (only when mount mode is active & calibrated)
        val refInv = mountRefInv
        if (mountMode == "mount" && refInv != null) {
            val latMs2 = refInv[0] * ax + refInv[1] * ay + refInv[2] * az
            val fwdMs2 = refInv[3] * ax + refInv[4] * ay + refInv[5] * az
            val rawLatG = (latMs2 / gConst).coerceIn(-1.5f, 1.5f)
            val rawFwdG = (fwdMs2 / gConst).coerceIn(-1.5f, 1.5f)
            lateralG = lateralG * 0.72f + rawLatG * 0.28f
            forwardG = forwardG * 0.72f + rawFwdG * 0.28f
        }
    }

    /**
     * Feeds GPS kinematics for pocket-proof centripetal lateral G, lean angle & longitudinal G.
     * Completely unaffected by how the phone tumbles inside a jacket pocket!
     */
    fun updateFromGpsKinematics(
        speedKmh: Float,
        bearingDeg: Float,
        gpsAccelMs2: Float,
        nowMs: Long
    ) {
        currentSpeedKmh = speedKmh
        val usePocketPhysics = mountMode != "mount" || mountRefInv == null

        val prevBrg = lastGpsBearingDeg
        val prevMs = lastGpsBearingMs
        lastGpsBearingDeg = bearingDeg
        lastGpsBearingMs = nowMs

        if (usePocketPhysics) {
            val rawFwdG = (gpsAccelMs2 / gConst).coerceIn(-1.5f, 1.5f)
            forwardG = forwardG * 0.55f + rawFwdG * 0.45f

            if (prevBrg != null && prevMs > 0L && nowMs > prevMs && speedKmh >= 4.0f) {
                val dtSec = ((nowMs - prevMs) / 1000.0).coerceIn(0.2, 5.0)
                val dBrgDeg = shortestAngleDiff(prevBrg, bearingDeg).toDouble()
                val omegaRadSec = Math.toRadians(dBrgDeg) / dtSec
                val vMs = speedKmh / 3.6
                val centripG = ((vMs * omegaRadSec) / gConst).coerceIn(-1.2, 1.2)
                val lean = Math.toDegrees(atan(centripG)).coerceIn(-45.0, 45.0).toFloat()
                lateralG = (lateralG * 0.55f + centripG.toFloat() * 0.45f)
                leanAngleDeg = (leanAngleDeg * 0.55f + lean * 0.45f)
            } else if (speedKmh < 2.5f) {
                lateralG *= 0.6f
                leanAngleDeg *= 0.6f
            }
        }
    }

    fun onBarometerPressure(hpa: Float) {
        if (hpa <= 300f || hpa >= 1200f) return
        hasBarometer = true
        latestPressureHpa = hpa
        val base = basePressureHpa ?: hpa.also { basePressureHpa = it }
        baroAltitudeDeltaM = 44330.0 * (1.0 - (hpa.toDouble() / base.toDouble()).pow(1.0 / 5.255))
    }

    fun isImuMoving(nowMs: Long): Boolean {
        while (motionSqWindow.isNotEmpty() && nowMs - motionSqWindow.first().first > 5000L) {
            motionSqWindow.removeFirst()
        }
        if (motionSqWindow.isEmpty()) return false
        var sum = 0f
        for (p in motionSqWindow) sum += p.second
        val rms = sqrt(sum / motionSqWindow.size)
        return rms > 0.25f
    }

    fun consumeWindowPeakShockG(): Float {
        val peak = lastWindowPeakShockG
        lastWindowPeakShockG = 0f
        return peak
    }

    fun consumeImpactEvent(): Float? {
        val g = pendingImpactG
        pendingImpactG = null
        return g
    }

    fun consumeCrashEvent(): DetectedCrashEvent? {
        val ev = pendingCrashEvent
        pendingCrashEvent = null
        return ev
    }

    fun snapshot(nowMs: Long = System.currentTimeMillis()): ImuLiveSnapshot {
        return ImuLiveSnapshot(
            forwardG = forwardG,
            lateralG = lateralG,
            leanAngleDeg = leanAngleDeg,
            roadRoughnessRms = roughnessRms,
            roadQualityLabel = classifyRoadQuality(roughnessRms),
            peakShockG = rideMaxShockG,
            impactCount = rideImpactCount,
            hasBarometer = hasBarometer,
            baroPressureHpa = latestPressureHpa,
            baroAltitudeDeltaM = baroAltitudeDeltaM,
            phoneMountMode = mountMode,
            isMountCalibrated = mountRefInv != null,
            imuIsMoving = isImuMoving(nowMs)
        )
    }

    private fun multiply3x3(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(9)
        for (r in 0..2) {
            for (c in 0..2) {
                out[r * 3 + c] =
                    a[r * 3] * b[c] +
                    a[r * 3 + 1] * b[3 + c] +
                    a[r * 3 + 2] * b[6 + c]
            }
        }
        return out
    }

    private fun shortestAngleDiff(fromDeg: Float, toDeg: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    companion object {
        fun classifyRoadQuality(rms: Float): String = when {
            rms <= 0.01f -> "—"
            rms < 0.6f -> "Идеально"
            rms < 1.4f -> "Хорошо"
            rms < 2.6f -> "Шершаво"
            else -> "Кочки / ямы"
        }
    }
}
