package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder

data class RideRoughnessSegment(
    val index: Int,
    val startKm: Float,
    val endKm: Float,
    val medianRms: Float,
    val maxRms: Float,
    val avgSpeedKmh: Float,
    val samplePoint: Pair<Double, Double>
)

data class SuspensionCalibrationResult(
    val scale: Float,
    val roughReferenceRms: Float,
    val smoothReferenceRms: Float,
    val markedCount: Int,
    val unmarkedCount: Int
)

/**
 * Pure personal suspension calibrator.
 * A rider takes one ride, marks the segments that clearly felt rough/bumpy, leaves smooth ones unmarked,
 * and Flowride computes a personal scale so future "Кочки / ямы" labels match THAT scooter's suspension.
 */
object SuspensionCalibrator {

    fun buildSegments(
        points: List<LiveTrackPoint>,
        targetSegmentCount: Int = 14,
        currentScale: Float = 1.0f
    ): List<RideRoughnessSegment> {
        if (points.size < 2) return emptyList()
        val safeScale = currentScale.coerceAtLeast(0.1f)

        val cumDistM = DoubleArray(points.size)
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            cumDistM[i] = cumDistM[i - 1] + SpeedGradientBuilder.haversineMeters(
                a.latitude, a.longitude, b.latitude, b.longitude
            )
        }
        val totalM = cumDistM.last()
        if (totalM < 80.0) return emptyList()

        val segLenM = (totalM / targetSegmentCount.coerceIn(4, 24)).coerceAtLeast(120.0)
        val segments = mutableListOf<RideRoughnessSegment>()
        var startIdx = 0
        var segBoundaryM = segLenM
        var segIndex = 0

        while (startIdx < points.lastIndex) {
            var endIdx = startIdx + 1
            while (endIdx < points.lastIndex && cumDistM[endIdx] < segBoundaryM) {
                endIdx++
            }
            val slice = points.subList(startIdx, endIdx + 1)
            val rawRmsValues = slice.mapNotNull { it.roughnessRms?.takeIf { r -> r > 0.02f }?.div(safeScale) }.sorted()
            if (rawRmsValues.isNotEmpty()) {
                val midPt = slice[slice.size / 2]
                val avgSpd = slice.map { it.smoothedSpeedKmh }.average().toFloat()
                segments.add(
                    RideRoughnessSegment(
                        index = segIndex++,
                        startKm = (cumDistM[startIdx] / 1000.0).toFloat(),
                        endKm = (cumDistM[endIdx] / 1000.0).toFloat(),
                        medianRms = percentile(rawRmsValues, 0.5),
                        maxRms = rawRmsValues.last(),
                        avgSpeedKmh = avgSpd,
                        samplePoint = midPt.latitude to midPt.longitude
                    )
                )
            }
            startIdx = endIdx
            segBoundaryM += segLenM
        }
        return segments
    }

    fun computeCalibration(
        segments: List<RideRoughnessSegment>,
        markedRoughIndices: Set<Int>
    ): SuspensionCalibrationResult? {
        if (segments.isEmpty() || markedRoughIndices.isEmpty()) return null

        val roughSegs = segments.filter { it.index in markedRoughIndices }
        if (roughSegs.isEmpty()) return null
        val smoothSegs = segments.filter { it.index !in markedRoughIndices }

        val roughSorted = roughSegs.map { it.medianRms }.sorted()
        val roughRef = percentile(roughSorted, 0.70)
        val smoothRef = if (smoothSegs.isNotEmpty()) {
            percentile(smoothSegs.map { it.medianRms }.sorted(), 0.50)
        } else {
            (roughRef * 0.45f)
        }

        // Map user's marked rough roads reliably to >= 2.75 m/s² ("Кочки / ямы" threshold is 2.6)
        val rawScale = 2.75f / roughRef.coerceAtLeast(0.35f)
        val clampedScale = rawScale.coerceIn(0.45f, 3.0f)

        return SuspensionCalibrationResult(
            scale = clampedScale,
            roughReferenceRms = roughRef,
            smoothReferenceRms = smoothRef,
            markedCount = roughSegs.size,
            unmarkedCount = smoothSegs.size
        )
    }

    private fun percentile(sorted: List<Float>, p: Double): Float {
        if (sorted.isEmpty()) return 0f
        if (sorted.size == 1) return sorted.first()
        val idx = (p * (sorted.size - 1)).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
