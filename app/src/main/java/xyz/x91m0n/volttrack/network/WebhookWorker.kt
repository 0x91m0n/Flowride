package xyz.x91m0n.volttrack.network

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import xyz.x91m0n.volttrack.data.VoltTrackRepository
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.VoltTrackDatabase
import xyz.x91m0n.volttrack.domain.Formatters
import java.util.concurrent.TimeUnit

@Serializable
data class RideWebhookPayload(
    val rideId: Long,
    val startedAt: String,
    val endedAt: String?,
    val isMock: Boolean,
    val distanceKm: Double,
    val totalDurationSec: Long,
    val movingDurationSec: Long,
    val totalAvgSpeedKmh: Float,
    val movingAvgSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val elevationGainMeters: Double,
    val startVoltage: Double?,
    val endVoltage: Double?,
    val consumedWh: Double?,
    val whPerKm: Double?,
    val weatherTempC: Double?,
    val weatherWindKmh: Double?,
    val weatherLabel: String?
)

class WebhookWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val rideId = inputData.getLong(KEY_RIDE_ID, -1L)
        if (rideId <= 0L) return Result.failure()

        val repo = VoltTrackRepository(VoltTrackDatabase.getInstance(applicationContext))
        val profile = repo.getProfile()
        val url = profile.webhookUrl.trim()
        if (url.isEmpty()) return Result.success()

        val ride = repo.getRideById(rideId) ?: return Result.failure()
        val ok = postRideWebhook(url, ride)
        return if (ok) {
            repo.markWebhookSent(rideId)
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        private const val KEY_RIDE_ID = "ride_id"
        private val json = Json { encodeDefaults = true }
        private val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        fun enqueue(context: Context, rideId: Long, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<WebhookWorker>()
                .setConstraints(constraints)
                .setInputData(Data.Builder().putLong(KEY_RIDE_ID, rideId).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "webhook_ride_$rideId",
                ExistingWorkPolicy.REPLACE,
                req
            )
        }

        suspend fun postRideWebhook(url: String, ride: RideEntity): Boolean = withContext(Dispatchers.IO) {
            val payload = RideWebhookPayload(
                rideId = ride.id,
                startedAt = Formatters.isoTimestamp(ride.startedAtMs),
                endedAt = ride.endedAtMs?.let { Formatters.isoTimestamp(it) },
                isMock = ride.isMock,
                distanceKm = ride.distanceMeters / 1000.0,
                totalDurationSec = ride.totalDurationMs / 1000L,
                movingDurationSec = ride.movingDurationMs / 1000L,
                totalAvgSpeedKmh = ride.totalAvgSpeedKmh,
                movingAvgSpeedKmh = ride.movingAvgSpeedKmh,
                maxSpeedKmh = ride.maxSpeedKmh,
                elevationGainMeters = ride.elevationGainMeters,
                startVoltage = ride.startVoltage,
                endVoltage = ride.endVoltage,
                consumedWh = ride.consumedWh,
                whPerKm = ride.whPerKm,
                weatherTempC = ride.weatherTempC,
                weatherWindKmh = ride.weatherWindKmh,
                weatherLabel = ride.weatherLabel
            )
            val bodyStr = json.encodeToString(RideWebhookPayload.serializer(), payload)
            runCatching {
                val body = bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder().url(url).post(body).build()
                client.newCall(request).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }
    }
}
