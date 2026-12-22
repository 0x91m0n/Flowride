package xyz.x91m0n.volttrack.tracking

import xyz.x91m0n.volttrack.map.SpeedGradientBuilder

sealed interface SpoofDecision {
    data object Trusted : SpoofDecision
    data class RejectedSpoof(val jumpKm: Double, val reason: String) : SpoofDecision
}

/**
 * Guards both IDLE map preview and active ride recording against indoor Wi-Fi / РЭБ GPS spoofing
 * (e.g., university walls reporting ±9–15 m accuracy while teleporting 30 km across the city).
 */
class GpsAntiSpoofFilter {
    private data class TrustedFix(
        val lat: Double,
        val lng: Double,
        val timestampMs: Long
    )

    private var lastTrustedFix: TrustedFix? = null

    fun evaluate(
        lat: Double,
        lng: Double,
        accuracyMeters: Float,
        timestampMs: Long,
        imuIsMoving: Boolean,
        gnssSatellitesUsed: Int?
    ): SpoofDecision {
        val prev = lastTrustedFix
        if (prev == null) {
            if (accuracyMeters <= 80f) {
                lastTrustedFix = TrustedFix(lat, lng, timestampMs)
            }
            return SpoofDecision.Trusted
        }

        val distMeters = SpeedGradientBuilder.haversineMeters(prev.lat, prev.lng, lat, lng)
        val dtSec = ((timestampMs - prev.timestampMs) / 1000.0).coerceAtLeast(0.5)
        val impliedSpeedKmh = (distMeters / dtSec) * 3.6

        // 1. Physically impossible jump even with fake high accuracy (±9–15m inside buildings)
        if (distMeters > 450.0 && impliedSpeedKmh > 135.0) {
            return SpoofDecision.RejectedSpoof(
                jumpKm = distMeters / 1000.0,
                reason = "Скачок ${String.format("%.1f", distMeters / 1000.0)} км (${impliedSpeedKmh.toInt()} км/ч)"
            )
        }

        // 2. Slow indoor drift / spoof while phone is stationary and satellite count is weak/absent
        if (distMeters > 1500.0 && !imuIsMoving && (gnssSatellitesUsed == null || gnssSatellitesUsed < 6)) {
            return SpoofDecision.RejectedSpoof(
                jumpKm = distMeters / 1000.0,
                reason = "Сдвиг ${String.format("%.1f", distMeters / 1000.0)} км без движения"
            )
        }

        // Accept and refresh trusted anchor when accuracy is reasonable
        if (accuracyMeters <= 60f) {
            lastTrustedFix = TrustedFix(lat, lng, timestampMs)
        }
        return SpoofDecision.Trusted
    }

    fun resetTrustAnchor() {
        lastTrustedFix = null
    }
}
