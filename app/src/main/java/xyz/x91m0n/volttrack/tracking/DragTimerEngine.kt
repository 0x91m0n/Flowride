package xyz.x91m0n.volttrack.tracking

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class DragDiscipline(
    val id: String,
    val label: String,
    val shortLabel: String,
    val targetSpeedKmh: Float? = null,
    val targetDistanceMeters: Double? = null
) {
    ALL_SPLITS("all", "Всё сразу (0–60 + 200м)", "Всё сразу"),
    ZERO_20("0_20", "0–20 км/ч", "0–20", targetSpeedKmh = 20f),
    ZERO_30("0_30", "0–30 км/ч", "0–30", targetSpeedKmh = 30f),
    ZERO_40("0_40", "0–40 км/ч", "0–40", targetSpeedKmh = 40f),
    ZERO_50("0_50", "0–50 км/ч", "0–50", targetSpeedKmh = 50f),
    ZERO_60("0_60", "0–60 км/ч", "0–60", targetSpeedKmh = 60f),
    DIST_100("100m", "100 м", "100 м", targetDistanceMeters = 100.0),
    DIST_200("200m", "200 м", "200 м", targetDistanceMeters = 200.0),
    DIST_400("400m", "400 м", "400 м", targetDistanceMeters = 400.0)
}

enum class DragPhase {
    WAITING_STOP,
    ARMED,
    RUNNING,
    FINISHED
}

data class DragGpsQuality(
    val isIdeal: Boolean,
    val accuracyMeters: Float?,
    val satellitesUsed: Int?,
    val updateHz: Float,
    val warningText: String?
)

data class DragSplitResult(
    val id: String,
    val label: String,
    val elapsedSec: Double
)

data class DragRunState(
    val discipline: DragDiscipline = DragDiscipline.ALL_SPLITS,
    val phase: DragPhase = DragPhase.WAITING_STOP,
    val currentSpeedKmh: Float = 0f,
    val peakSpeedKmh: Float = 0f,
    val distanceMeters: Double = 0.0,
    val elapsedSec: Double = 0.0,
    val finalTimeSec: Double? = null,
    val splits: List<DragSplitResult> = emptyList(),
    val gpsQuality: DragGpsQuality = evaluateGpsQuality(null, null, 0f, isFresh = false),
    val runHadIdealGps: Boolean = true
)

private val SPEED_TARGETS_KMH = listOf(20f, 30f, 40f, 50f, 60f)
private val DIST_TARGETS_M = listOf(100.0, 200.0, 400.0)

fun evaluateGpsQuality(
    accuracyMeters: Float?,
    satellitesUsed: Int?,
    updateHz: Float,
    isFresh: Boolean
): DragGpsQuality {
    val satOk = satellitesUsed == null || satellitesUsed >= 8
    val accOk = accuracyMeters != null && accuracyMeters <= 5.0f
    val isIdeal = isFresh && accOk && satOk

    val warningText = when {
        isIdeal -> null
        !isFresh || accuracyMeters == null ->
            "Нет стабильного сигнала GPS — выйдите на открытую местность. Замер невозможен или будет необъективным."
        else -> {
            val satsPart = if (satellitesUsed != null) ", спутников: $satellitesUsed" else ""
            "Сигнал GPS неидеальный (±${accuracyMeters.toInt()} м$satsPart) — выйдите на открытую местность. Замер может быть необъективным."
        }
    }

    return DragGpsQuality(
        isIdeal = isIdeal,
        accuracyMeters = accuracyMeters,
        satellitesUsed = satellitesUsed,
        updateHz = updateHz,
        warningText = warningText
    )
}

class DragTimerEngine(initialDiscipline: DragDiscipline = DragDiscipline.ALL_SPLITS) {
    private var discipline: DragDiscipline = initialDiscipline
    private var phase: DragPhase = DragPhase.WAITING_STOP
    private var currentSpeedKmh: Float = 0f
    private var peakSpeedKmh: Float = 0f
    private var distanceMeters: Double = 0.0
    private var runStartMs: Double = 0.0
    private var elapsedSec: Double = 0.0
    private var finalTimeSec: Double? = null
    private var runHadIdealGps: Boolean = true
    private val splits = linkedMapOf<String, DragSplitResult>()

    private var prevTimestampMs: Long? = null
    private var prevLat: Double? = null
    private var prevLng: Double? = null
    private var prevSpeedKmh: Float = 0f
    private var lastAccuracy: Float? = null
    private var lastSatellites: Int? = null
    private var lastFixMs: Long? = null
    private val sampleTimesMs = ArrayDeque<Long>()

    fun setDiscipline(next: DragDiscipline) {
        discipline = next
        arm()
    }

    fun arm() {
        splits.clear()
        distanceMeters = 0.0
        peakSpeedKmh = 0f
        elapsedSec = 0.0
        finalTimeSec = null
        runHadIdealGps = true
        phase = if (lastFixMs != null && currentSpeedKmh <= 1.5f) {
            DragPhase.ARMED
        } else {
            DragPhase.WAITING_STOP
        }
    }

    fun stopManual() {
        if (phase == DragPhase.RUNNING) {
            finalTimeSec = elapsedSec
            phase = DragPhase.FINISHED
        }
    }

    fun setSatellitesUsed(count: Int?) {
        lastSatellites = count
    }

    fun snapshot(nowMs: Long = System.currentTimeMillis()): DragRunState {
        val fresh = lastFixMs != null && (nowMs - (lastFixMs ?: 0L)) <= 3500L
        val quality = evaluateGpsQuality(lastAccuracy, lastSatellites, computeHz(), fresh)
        return DragRunState(
            discipline = discipline,
            phase = phase,
            currentSpeedKmh = currentSpeedKmh,
            peakSpeedKmh = peakSpeedKmh,
            distanceMeters = distanceMeters,
            elapsedSec = elapsedSec,
            finalTimeSec = finalTimeSec,
            splits = splits.values.toList(),
            gpsQuality = quality,
            runHadIdealGps = runHadIdealGps
        )
    }

    fun onSample(
        latitude: Double,
        longitude: Double,
        speedKmh: Float,
        accuracyMeters: Float,
        timestampMs: Long,
        satellitesUsed: Int? = lastSatellites
    ): DragRunState {
        val cleanSpeed = speedKmh.coerceAtLeast(0f)
        lastAccuracy = accuracyMeters
        lastSatellites = satellitesUsed
        lastFixMs = timestampMs

        sampleTimesMs.addLast(timestampMs)
        while (sampleTimesMs.size > 16 || (sampleTimesMs.isNotEmpty() && timestampMs - sampleTimesMs.first() > 4000L)) {
            sampleTimesMs.removeFirst()
        }

        val quality = evaluateGpsQuality(accuracyMeters, satellitesUsed, computeHz(), isFresh = true)
        val pTs = prevTimestampMs
        val pLat = prevLat
        val pLng = prevLng
        val pSpd = prevSpeedKmh

        currentSpeedKmh = cleanSpeed

        when (phase) {
            DragPhase.WAITING_STOP -> {
                if (cleanSpeed <= 1.5f) {
                    phase = DragPhase.ARMED
                }
            }
            DragPhase.ARMED -> {
                if (cleanSpeed >= 2.0f) {
                    splits.clear()
                    distanceMeters = 0.0
                    peakSpeedKmh = cleanSpeed
                    finalTimeSec = null
                    runHadIdealGps = quality.isIdeal

                    // Interpolate launch moment slightly back toward 0 km/h (capped at 250ms)
                    val estimatedStart = if (pTs != null && pSpd < cleanSpeed && timestampMs > pTs) {
                        val dt = (timestampMs - pTs).toDouble()
                        val fraction = (cleanSpeed / (cleanSpeed - pSpd)).coerceIn(0f, 1f).toDouble()
                        val backMs = (dt * fraction).coerceAtMost(250.0)
                        timestampMs - backMs
                    } else {
                        timestampMs.toDouble()
                    }
                    runStartMs = estimatedStart
                    elapsedSec = ((timestampMs - runStartMs) / 1000.0).coerceAtLeast(0.0)
                    phase = DragPhase.RUNNING
                    checkTargets(pSpd, cleanSpeed, 0.0, distanceMeters, if (pTs != null) (pTs - runStartMs) / 1000.0 else 0.0, elapsedSec)
                }
            }
            DragPhase.RUNNING -> {
                if (!quality.isIdeal) {
                    runHadIdealGps = false
                }
                val prevElapsed = elapsedSec
                val prevDist = distanceMeters
                elapsedSec = ((timestampMs - runStartMs) / 1000.0).coerceAtLeast(prevElapsed)
                peakSpeedKmh = maxOf(peakSpeedKmh, cleanSpeed)

                val dtSec = if (pTs != null && timestampMs > pTs) (timestampMs - pTs) / 1000.0 else 0.0
                val stepDist = if (pLat != null && pLng != null) {
                    val hav = haversineMeters(pLat, pLng, latitude, longitude)
                    val speedDist = ((pSpd + cleanSpeed) / 2.0 / 3.6) * dtSec
                    // Guard against stationary GPS coordinate jitter exceeding real speed distance
                    if (dtSec > 0.0 && hav > speedDist * 2.5 + 3.0) speedDist else hav
                } else {
                    ((pSpd + cleanSpeed) / 2.0 / 3.6) * dtSec
                }
                distanceMeters += stepDist.coerceAtLeast(0.0)

                checkTargets(pSpd, cleanSpeed, prevDist, distanceMeters, prevElapsed, elapsedSec)

                if (discipline == DragDiscipline.ALL_SPLITS && peakSpeedKmh >= 15f && cleanSpeed <= 3.0f) {
                    finalTimeSec = elapsedSec
                    phase = DragPhase.FINISHED
                }
            }
            DragPhase.FINISHED -> Unit
        }

        prevTimestampMs = timestampMs
        prevLat = latitude
        prevLng = longitude
        prevSpeedKmh = cleanSpeed

        return DragRunState(
            discipline = discipline,
            phase = phase,
            currentSpeedKmh = currentSpeedKmh,
            peakSpeedKmh = peakSpeedKmh,
            distanceMeters = distanceMeters,
            elapsedSec = elapsedSec,
            finalTimeSec = finalTimeSec,
            splits = splits.values.toList(),
            gpsQuality = quality,
            runHadIdealGps = runHadIdealGps
        )
    }

    private fun checkTargets(
        prevSpeed: Float,
        currSpeed: Float,
        prevDist: Double,
        currDist: Double,
        prevTimeSec: Double,
        currTimeSec: Double
    ) {
        val safePrevTime = prevTimeSec.coerceAtLeast(0.0)
        SPEED_TARGETS_KMH.forEach { target ->
            val id = "0_${target.toInt()}"
            if (id !in splits && currSpeed >= target) {
                val frac = if (currSpeed > prevSpeed) {
                    ((target - prevSpeed) / (currSpeed - prevSpeed)).toDouble().coerceIn(0.0, 1.0)
                } else 1.0
                val hitTime = safePrevTime + (currTimeSec - safePrevTime) * frac
                splits[id] = DragSplitResult(id, "0–${target.toInt()} км/ч", hitTime)
                if (discipline.targetSpeedKmh == target && phase == DragPhase.RUNNING) {
                    finalTimeSec = hitTime
                    phase = DragPhase.FINISHED
                }
            }
        }
        DIST_TARGETS_M.forEach { target ->
            val id = "${target.toInt()}m"
            if (id !in splits && currDist >= target) {
                val frac = if (currDist > prevDist) {
                    ((target - prevDist) / (currDist - prevDist)).coerceIn(0.0, 1.0)
                } else 1.0
                val hitTime = safePrevTime + (currTimeSec - safePrevTime) * frac
                splits[id] = DragSplitResult(id, "${target.toInt()} м", hitTime)
                if (discipline.targetDistanceMeters == target && phase == DragPhase.RUNNING) {
                    finalTimeSec = hitTime
                    phase = DragPhase.FINISHED
                }
            }
        }
    }

    private fun computeHz(): Float {
        if (sampleTimesMs.size < 2) return 0f
        val spanMs = sampleTimesMs.last() - sampleTimesMs.first()
        if (spanMs <= 0L) return 0f
        return ((sampleTimesMs.size - 1) * 1000f / spanMs).coerceIn(0f, 20f)
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
