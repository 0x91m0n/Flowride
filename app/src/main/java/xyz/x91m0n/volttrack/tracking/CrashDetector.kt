package xyz.x91m0n.volttrack.tracking

import kotlin.math.acos

data class DetectedCrashEvent(
    val type: String, // "crash" or "fall"
    val peakG: Float,
    val speedBeforeKmh: Float,
    val speedAfterKmh: Float,
    val timestampMs: Long
)

/**
 * Multi-stage pure Kotlin crash & fall detector designed to ignore potholes,
 * curbs, and jacket-pocket slaps while catching real impacts followed by
 * sudden stops or rider/scooter tumbles.
 */
class CrashDetector(
    private var enabled: Boolean = true,
    private var sensitivity: String = "medium"
) {
    private var lastTriggerMs: Long = -60_000L

    // Stage 1: Sustained spike tracking
    private val recentHighSamples = ArrayDeque<Pair<Long, Float>>()

    // Stage 2: Post-impact confirmation window
    private var pendingImpactMs: Long = 0L
    private var pendingPeakG: Float = 0f
    private var pendingPreSpeedKmh: Float = 0f
    private var pendingPreGx: Float = 0f
    private var pendingPreGy: Float = 0f
    private var pendingPreGz: Float = 1f
    private var hasPendingImpact: Boolean = false

    fun configure(enabled: Boolean, sensitivity: String) {
        this.enabled = enabled
        this.sensitivity = when (sensitivity) {
            "low", "high" -> sensitivity
            else -> "medium"
        }
    }

    fun reset() {
        recentHighSamples.clear()
        hasPendingImpact = false
        pendingImpactMs = 0L
        pendingPeakG = 0f
    }

    private fun impactThresholdG(): Float = when (sensitivity) {
        "low" -> 4.6f
        "high" -> 3.2f
        else -> 3.8f
    }

    /**
     * Feeds a linear acceleration magnitude sample (in G) with normalized gravity vector
     * and live speed (km/h). Returns a [DetectedCrashEvent] ONLY after multi-stage verification.
     */
    fun onSample(
        magG: Float,
        gx: Float,
        gy: Float,
        gz: Float,
        speedKmh: Float,
        nowMs: Long
    ): DetectedCrashEvent? {
        if (!enabled) {
            hasPendingImpact = false
            return null
        }

        // Handle Stage 2 confirmation window if an impact already occurred
        if (hasPendingImpact) {
            if (magG > pendingPeakG) pendingPeakG = magG
            val elapsed = nowMs - pendingImpactMs

            if (elapsed > CONFIRM_MAX_MS) {
                hasPendingImpact = false
            } else if (elapsed >= CONFIRM_MIN_MS) {
                // Cancel as pothole/bump if scooter keeps riding smoothly!
                if (speedKmh >= maxOf(8.0f, pendingPreSpeedKmh * 0.55f)) {
                    hasPendingImpact = false
                    recentHighSamples.clear()
                    return null
                }

                val tiltDeg = gravityAngleDeg(pendingPreGx, pendingPreGy, pendingPreGz, gx, gy, gz)
                val suddenStop = speedKmh <= 3.5f && (pendingPreSpeedKmh - speedKmh) >= 8.0f
                val tumbledFall = tiltDeg >= 55.0f && speedKmh < 5.0f

                if (suddenStop || tumbledFall) {
                    val event = DetectedCrashEvent(
                        type = if (tumbledFall && !suddenStop) "fall" else "crash",
                        peakG = pendingPeakG,
                        speedBeforeKmh = pendingPreSpeedKmh,
                        speedAfterKmh = speedKmh,
                        timestampMs = pendingImpactMs
                    )
                    hasPendingImpact = false
                    recentHighSamples.clear()
                    lastTriggerMs = nowMs
                    return event
                }
            }
            return null
        }

        // Cooldown guard after previous confirmed alert
        if (nowMs - lastTriggerMs < COOLDOWN_MS) return null

        val thresh = impactThresholdG()
        val preHitFloor = thresh * 0.75f

        while (recentHighSamples.isNotEmpty() && nowMs - recentHighSamples.first().first > SUSTAINED_WINDOW_MS) {
            recentHighSamples.removeFirst()
        }
        if (magG >= preHitFloor) {
            recentHighSamples.addLast(nowMs to magG)
        }

        val maxInWindow = recentHighSamples.maxOfOrNull { it.second } ?: 0f
        val sustainedHit = recentHighSamples.size >= 2 && maxInWindow >= thresh
        val extremeHit = magG >= thresh + 1.8f

        val ridingFastEnough = speedKmh >= 6.0f || magG >= 5.5f
        if ((sustainedHit || extremeHit) && ridingFastEnough) {
            hasPendingImpact = true
            pendingImpactMs = nowMs
            pendingPeakG = maxOf(magG, maxInWindow)
            pendingPreSpeedKmh = speedKmh
            pendingPreGx = gx
            pendingPreGy = gy
            pendingPreGz = gz
            recentHighSamples.clear()
        }
        return null
    }

    companion object {
        private const val SUSTAINED_WINDOW_MS = 120L
        private const val CONFIRM_MIN_MS = 2_500L
        private const val CONFIRM_MAX_MS = 7_000L
        private const val COOLDOWN_MS = 30_000L

        fun gravityAngleDeg(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float): Float {
            val dot = (x1 * x2 + y1 * y2 + z1 * z2).coerceIn(-1f, 1f)
            return Math.toDegrees(acos(dot.toDouble())).toFloat()
        }
    }
}
