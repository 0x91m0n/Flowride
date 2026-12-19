package xyz.x91m0n.volttrack.ble

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import java.time.Instant
import kotlin.math.abs

data class HrSample(
    val timestampMs: Long,
    val bpm: Int
)

data class HrMergeResult(
    val updatedPoints: List<LiveTrackPoint>,
    val matchedPointCount: Int,
    val avgBpm: Int?,
    val maxBpm: Int?
)

object HeartRateTrackMerger {
    fun merge(
        points: List<LiveTrackPoint>,
        samples: List<HrSample>,
        maxDeltaMs: Long = 30_000L
    ): HrMergeResult {
        val validSamples = samples
            .filter { it.bpm in 30..240 }
            .sortedBy { it.timestampMs }

        if (validSamples.isEmpty()) {
            val existing = points.mapNotNull { it.heartRateBpm }
            return HrMergeResult(
                updatedPoints = points,
                matchedPointCount = 0,
                avgBpm = if (existing.isNotEmpty()) existing.average().toInt() else null,
                maxBpm = existing.maxOrNull()
            )
        }

        var cursor = 0
        var matchedCount = 0
        val updated = points.map { point ->
            val targetMs = point.timestampMs
            while (cursor + 1 < validSamples.size &&
                validSamples[cursor + 1].timestampMs <= targetMs
            ) {
                cursor++
            }
            var best = validSamples[cursor]
            if (cursor + 1 < validSamples.size) {
                val next = validSamples[cursor + 1]
                if (abs(next.timestampMs - targetMs) < abs(best.timestampMs - targetMs)) {
                    best = next
                }
            }
            if (abs(best.timestampMs - targetMs) <= maxDeltaMs) {
                matchedCount++
                point.copy(heartRateBpm = best.bpm)
            } else {
                point
            }
        }

        val matchedValues = updated.mapNotNull { it.heartRateBpm }
        val statsSource = if (matchedValues.isNotEmpty()) matchedValues else validSamples.map { it.bpm }
        return HrMergeResult(
            updatedPoints = updated,
            matchedPointCount = matchedCount,
            avgBpm = statsSource.average().toInt(),
            maxBpm = statsSource.maxOrNull()
        )
    }
}

object HealthConnectHrSync {
    val READ_HR_PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class)
    )

    fun isAvailable(context: Context): Boolean {
        return HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }

    suspend fun hasHeartRatePermission(context: Context): Boolean {
        if (!isAvailable(context)) return false
        return runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(READ_HR_PERMISSIONS)
        }.getOrDefault(false)
    }

    suspend fun readHeartRateSamples(
        context: Context,
        startMs: Long,
        endMs: Long
    ): List<HrSample> {
        if (!isAvailable(context)) return emptyList()
        val client = HealthConnectClient.getOrCreate(context)
        val rangeStart = Instant.ofEpochMilli((startMs - 60_000L).coerceAtLeast(0L))
        val rangeEnd = Instant.ofEpochMilli(maxOf(endMs, startMs) + 60_000L)

        val samples = ArrayList<HrSample>()
        var pageToken: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(rangeStart, rangeEnd),
                    pageToken = pageToken
                )
            )
            for (record in response.records) {
                for (sample in record.samples) {
                    val bpm = sample.beatsPerMinute.toInt()
                    if (bpm in 30..240) {
                        samples.add(HrSample(sample.time.toEpochMilli(), bpm))
                    }
                }
            }
            pageToken = response.pageToken
        } while (!pageToken.isNullOrEmpty())

        return samples.sortedBy { it.timestampMs }
    }
}
