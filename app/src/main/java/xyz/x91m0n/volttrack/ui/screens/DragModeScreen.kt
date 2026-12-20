package xyz.x91m0n.volttrack.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import xyz.x91m0n.volttrack.tracking.DragDiscipline
import xyz.x91m0n.volttrack.tracking.DragPhase
import xyz.x91m0n.volttrack.tracking.DragRunState
import xyz.x91m0n.volttrack.tracking.DragTimerEngine
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCapsule
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@SuppressLint("MissingPermission")
@Composable
fun DragModeScreen(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalVoltPalette.current
    val prefs = remember { context.getSharedPreferences("flowride_drag_records", Context.MODE_PRIVATE) }

    val engine = remember { DragTimerEngine(DragDiscipline.ALL_SPLITS) }
    var runState by remember { mutableStateOf(engine.snapshot()) }
    var bestRecords by remember {
        mutableStateOf(loadBestRecords(prefs))
    }

    fun persistIfBetter(state: DragRunState) {
        if (state.splits.isEmpty()) return
        val updated = bestRecords.toMutableMap()
        var changed = false
        val editor = prefs.edit()
        state.splits.forEach { split ->
            val prev = updated[split.id]
            if (prev == null || split.elapsedSec < prev) {
                updated[split.id] = split.elapsedSec
                editor.putFloat("best_${split.id}", split.elapsedSec.toFloat())
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            bestRecords = updated
        }
    }

    DisposableEffect(context) {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        val gnssCallback = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                var used = 0
                for (i in 0 until status.satelliteCount) {
                    if (status.usedInFix(i)) used++
                }
                engine.setSatellitesUsed(used)
                runState = engine.snapshot()
            }
        }

        val locCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { loc ->
                    val speedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
                    val acc = if (loc.hasAccuracy()) loc.accuracy else 99f
                    val next = engine.onSample(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        speedKmh = speedKmh,
                        accuracyMeters = acc,
                        timestampMs = System.currentTimeMillis()
                    )
                    runState = next
                    if (next.splits.isNotEmpty() && (next.phase == DragPhase.FINISHED || next.phase == DragPhase.RUNNING)) {
                        persistIfBetter(next)
                    }
                }
            }
        }

        if (hasFine) {
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 100L)
                .setMinUpdateIntervalMillis(50L)
                .setMinUpdateDistanceMeters(0f)
                .setGranularity(Granularity.GRANULARITY_FINE)
                .build()
            runCatching {
                fusedClient.requestLocationUpdates(req, locCallback, Looper.getMainLooper())
            }
            if (locationManager != null) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        locationManager.registerGnssStatusCallback(
                            ContextCompat.getMainExecutor(context),
                            gnssCallback
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        locationManager.registerGnssStatusCallback(gnssCallback, Handler(Looper.getMainLooper()))
                    }
                }
            }
        }

        onDispose {
            runCatching { fusedClient.removeLocationUpdates(locCallback) }
            if (locationManager != null) {
                runCatching { locationManager.unregisterGnssStatusCallback(gnssCallback) }
            }
        }
    }

    val phaseColor = when (runState.phase) {
        DragPhase.WAITING_STOP -> palette.warning
        DragPhase.ARMED -> palette.success
        DragPhase.RUNNING -> palette.accent
        DragPhase.FINISHED -> palette.elevation
    }
    val phaseLabel = when (runState.phase) {
        DragPhase.WAITING_STOP -> "ОСТАНОВИТЕСЬ (< 1.5 КМ/Ч)"
        DragPhase.ARMED -> "ГОТОВ — ГАЗ В ПОЛ!"
        DragPhase.RUNNING -> "РАЗГОН…"
        DragPhase.FINISHED -> if (runState.runHadIdealGps) "ФИНИШ" else "ФИНИШ (НЕИДЕАЛЬНЫЙ GPS)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06090F))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Timer, null, tint = palette.accent, modifier = Modifier.size(22.dp))
                Text(
                    "ДРАГ-ЗАМЕР",
                    style = VoltMaterialTypography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OledCapsule {
                    TnumText(
                        text = String.format(Locale.US, "~%.1f Hz", runState.gpsQuality.updateHz),
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                        color = if (runState.gpsQuality.updateHz >= 1.5f) palette.success else palette.textSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, "Закрыть", tint = palette.textSecondary)
                }
            }
        }

        // Strict GPS quality warning (hidden ONLY when GPS is ideal!)
        val quality = runState.gpsQuality
        if (!quality.isIdeal) {
            OledCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = palette.warning.copy(alpha = 0.14f),
                borderColor = palette.warning.copy(alpha = 0.75f)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.GpsNotFixed, null, tint = palette.warning, modifier = Modifier.size(20.dp))
                    Text(
                        text = quality.warningText ?: "Сигнал GPS неидеальный — выйдите на открытую местность.",
                        style = VoltTypography.compactMetric,
                        color = Color.White
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.success.copy(alpha = 0.14f))
                    .border(1.dp, palette.success.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.GpsFixed, null, tint = palette.success, modifier = Modifier.size(16.dp))
                TnumText(
                    text = buildString {
                        append("GPS идеальный (±${quality.accuracyMeters?.toInt() ?: 0} м")
                        quality.satellitesUsed?.let { append(" · $it спутн.") }
                        append(")")
                    },
                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                    color = palette.success
                )
            }
        }

        // Discipline selector strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DragDiscipline.entries.forEach { d ->
                val active = runState.discipline == d
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) palette.accent else palette.surfaceElevated)
                        .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(12.dp))
                        .clickable {
                            engine.setDiscipline(d)
                            runState = engine.snapshot()
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = d.shortLabel,
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                        color = if (active) palette.onAccent else palette.textPrimary
                    )
                }
            }
        }

        // Scrollable center cockpit + splits grid
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(phaseColor.copy(alpha = 0.16f))
                    .border(1.dp, phaseColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(phaseLabel, style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.ExtraBold), color = phaseColor)
            }

            // Hero chronometer
            val shownTime = runState.finalTimeSec ?: runState.elapsedSec
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TnumText(
                    text = String.format(Locale.US, "%.2f", shownTime),
                    style = VoltTypography.heroMetric.copy(fontSize = 68.sp, fontWeight = FontWeight.ExtraBold),
                    color = if (runState.phase == DragPhase.FINISHED) palette.elevation else Color.White
                )
                Text(
                    "сек",
                    style = VoltMaterialTypography.titleMedium,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            // Live speed, peak & distance row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DragStatCard("Скорость", String.format(Locale.US, "%.1f", runState.currentSpeedKmh), "км/ч", palette.accent, Modifier.weight(1f))
                DragStatCard("Пик", String.format(Locale.US, "%.1f", runState.peakSpeedKmh), "км/ч", Color.White, Modifier.weight(1f))
                DragStatCard("Дистанция", String.format(Locale.US, "%.0f", runState.distanceMeters), "м", palette.elevation, Modifier.weight(1f))
            }

            // Splits & Personal Bests
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ОТСЕЧКИ И РЕКОРДЫ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                if (bestRecords.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clickable {
                                prefs.edit().clear().apply()
                                bestRecords = emptyMap()
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, "Сброс рекордов", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                        Text("Сбросить рекорды", style = VoltTypography.labelMicro, color = palette.textSecondary)
                    }
                }
            }

            val splitDefs = listOf(
                "0_20" to "0–20 км/ч",
                "0_30" to "0–30 км/ч",
                "0_40" to "0–40 км/ч",
                "0_50" to "0–50 км/ч",
                "0_60" to "0–60 км/ч",
                "100m" to "100 м",
                "200m" to "200 м",
                "400m" to "400 м"
            )
            val currentMap = runState.splits.associateBy { it.id }
            splitDefs.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (id, label) ->
                        val cur = currentMap[id]?.elapsedSec
                        val best = bestRecords[id]
                        OledCard(
                            modifier = Modifier.weight(1f),
                            borderColor = if (cur != null) palette.accent.copy(alpha = 0.6f) else palette.border
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(label, style = VoltTypography.labelMicro, color = palette.textSecondary)
                                TnumText(
                                    text = cur?.let { String.format(Locale.US, "%.2f с", it) } ?: "—",
                                    style = VoltTypography.cardMetric.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                    color = if (cur != null) palette.accent else palette.textPrimary
                                )
                                Text(
                                    text = best?.let { String.format(Locale.US, "рекорд %.2f с", it) } ?: "нет рекорда",
                                    style = VoltTypography.labelMicro.copy(fontSize = 10.sp),
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom control buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (runState.phase == DragPhase.RUNNING && runState.discipline == DragDiscipline.ALL_SPLITS) {
                OledActionButton(
                    text = "Стоп заезд",
                    icon = Icons.Rounded.Stop,
                    containerColor = palette.danger,
                    contentColor = Color.White,
                    borderColor = palette.danger,
                    onClick = {
                        engine.stopManual()
                        val finished = engine.snapshot()
                        runState = finished
                        persistIfBetter(finished)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            OledActionButton(
                text = if (runState.phase == DragPhase.RUNNING) "Сброс" else "Новый заезд",
                icon = Icons.Rounded.Refresh,
                containerColor = palette.surfaceElevated,
                contentColor = palette.accent,
                borderColor = palette.accent.copy(alpha = 0.6f),
                onClick = {
                    engine.arm()
                    runState = engine.snapshot()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DragStatCard(
    label: String,
    value: String,
    unit: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    OledCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = VoltTypography.labelMicro, color = palette.textSecondary)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TnumText(value, VoltTypography.cardMetric.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold), color = valueColor)
                Text(unit, style = VoltTypography.labelMicro.copy(fontSize = 10.sp), color = palette.textSecondary, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
    }
}

private fun loadBestRecords(prefs: android.content.SharedPreferences): Map<String, Double> {
    val ids = listOf("0_20", "0_30", "0_40", "0_50", "0_60", "100m", "200m", "400m")
    val map = mutableMapOf<String, Double>()
    ids.forEach { id ->
        if (prefs.contains("best_$id")) {
            val v = prefs.getFloat("best_$id", -1f)
            if (v > 0f) map[id] = v.toDouble()
        }
    }
    return map
}
