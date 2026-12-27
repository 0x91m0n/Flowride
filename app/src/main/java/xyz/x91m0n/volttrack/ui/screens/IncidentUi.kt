package xyz.x91m0n.volttrack.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import xyz.x91m0n.volttrack.tracking.DetectedCrashEvent
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

data class CrashAlertRequest(
    val event: DetectedCrashEvent,
    val latitude: Double,
    val longitude: Double,
    val rideId: Long?
)

data class AddIncidentDraft(
    val rideId: Long?,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Float? = null,
    val initialType: String = "near_miss"
)

object IncidentLabels {
    val TYPES = listOf(
        "crash" to "Авария / ДТП",
        "fall" to "Падение",
        "near_miss" to "Опасная ситуация",
        "pothole" to "Яма / препятствие",
        "hard_brake" to "Экстр. торможение"
    )

    fun labelFor(type: String): String =
        TYPES.firstOrNull { it.first == type }?.second ?: type

    fun colorFor(type: String): Color = when (type) {
        "crash" -> Color(0xFFEF4444)
        "fall" -> Color(0xFFF97316)
        "near_miss" -> Color(0xFFF59E0B)
        "hard_brake" -> Color(0xFF38BDF8)
        else -> Color(0xFFA78BFA)
    }

    fun severityLabel(severity: Int): String = when (severity) {
        3 -> "Высокая"
        2 -> "Средняя"
        else -> "Низкая"
    }

    fun shareSosLocation(
        context: Context,
        latitude: Double,
        longitude: Double,
        type: String,
        peakG: Float?,
        speedBefore: Float?
    ) {
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lngStr = String.format(Locale.US, "%.6f", longitude)
        val text = buildString {
            append("SOS — Flowride: ${labelFor(type)}!\n")
            if (peakG != null || speedBefore != null) {
                append("Параметры: ")
                if (speedBefore != null) append("${speedBefore.toInt()} км/ч")
                if (peakG != null) {
                    if (speedBefore != null) append(" · ")
                    append(String.format(Locale.US, "%.1fG", peakG))
                }
                append("\n")
            }
            append("Координаты: $latStr, $lngStr\n")
            append("Яндекс Карты: https://yandex.ru/maps/?pt=$lngStr,$latStr&z=17&l=map\n")
            append("Google Maps: https://maps.google.com/?q=$latStr,$lngStr")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            this.type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Отправить координаты SOS").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }
}

@Composable
fun CrashAlertDialog(
    alert: CrashAlertRequest,
    onDismissFalseAlarm: () -> Unit,
    onSaveIncident: () -> Unit,
    onSosShare: () -> Unit
) {
    val palette = LocalVoltPalette.current
    val haptic = LocalHapticFeedback.current
    val dangerRed = Color(0xFFEF4444)
    var countdown by remember(alert) { mutableIntStateOf(15) }

    LaunchedEffect(alert) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        while (countdown > 0) {
            delay(1000L)
            countdown--
        }
    }

    Dialog(
        onDismissRequest = onDismissFalseAlarm,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        OledCard(
            shape = RoundedCornerShape(24.dp),
            borderColor = dangerRed
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(dangerRed.copy(alpha = 0.18f))
                        .border(1.5.dp, dangerRed, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = dangerRed, modifier = Modifier.size(32.dp))
                }

                Text(
                    text = if (alert.event.type == "fall") "Похоже на падение" else "Обнаружен сильный удар!",
                    style = VoltMaterialTypography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = dangerRed
                )

                Text(
                    text = "Вы в порядке? Если всё хорошо — нажмите «Всё ок».",
                    style = VoltMaterialTypography.bodyMedium,
                    color = palette.textPrimary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.background)
                        .border(1.dp, dangerRed.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("ПЕРЕГРУЗКА", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        TnumText(
                            String.format(Locale.US, "%.1f G", alert.event.peakG),
                            VoltTypography.compactMetric.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                            color = dangerRed
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("СКОРОСТЬ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        TnumText(
                            "${alert.event.speedBeforeKmh.toInt()} → ${alert.event.speedAfterKmh.toInt()} км/ч",
                            VoltTypography.compactMetric.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("ТАЙМЕР", style = VoltTypography.labelMicro, color = palette.textSecondary)
                        TnumText(
                            "${countdown}с",
                            VoltTypography.compactMetric.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                            color = if (countdown <= 5) dangerRed else palette.warning
                        )
                    }
                }

                OledActionButton(
                    text = "SOS · Поделиться GPS",
                    icon = Icons.Rounded.Share,
                    containerColor = dangerRed,
                    contentColor = Color.White,
                    borderColor = dangerRed,
                    onClick = onSosShare,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 46.dp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OledActionButton(
                        text = "Всё ок (ложное)",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textSecondary,
                        borderColor = palette.border,
                        onClick = onDismissFalseAlarm,
                        modifier = Modifier.weight(1f),
                        minHeight = 42.dp
                    )
                    OledActionButton(
                        text = "Сохранить",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.warning,
                        borderColor = palette.warning.copy(alpha = 0.6f),
                        onClick = onSaveIncident,
                        modifier = Modifier.weight(1f),
                        minHeight = 42.dp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddIncidentDialog(
    draft: AddIncidentDraft,
    onSave: (type: String, severity: Int, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    var selectedType by remember(draft) { mutableStateOf(draft.initialType) }
    var severity by remember(draft) {
        mutableIntStateOf(
            when (draft.initialType) {
                "crash", "fall" -> 3
                "pothole" -> 1
                else -> 2
            }
        )
    }
    var notes by remember(draft) { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        OledCard(shape = RoundedCornerShape(22.dp)) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Отметить инцидент", style = VoltMaterialTypography.titleLarge, color = palette.textPrimary)
                    TnumText(
                        text = String.format(Locale.US, "%.4f, %.4f", draft.latitude, draft.longitude),
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary
                    )
                }

                Text("ТИП СОБЫТИЯ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IncidentLabels.TYPES.forEach { (id, label) ->
                        val active = selectedType == id
                        val tint = IncidentLabels.colorFor(id)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) tint.copy(alpha = 0.2f) else palette.surfaceElevated)
                                .border(1.dp, if (active) tint else palette.border, RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedType = id
                                    severity = when (id) {
                                        "crash", "fall" -> 3
                                        "pothole" -> 1
                                        else -> 2
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                style = VoltTypography.labelMicro.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                                color = if (active) tint else palette.textPrimary
                            )
                        }
                    }
                }

                Text("ВАЖНОСТЬ", style = VoltTypography.labelMicro, color = palette.textSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3).forEach { sev ->
                        val active = severity == sev
                        val sevColor = when (sev) {
                            3 -> Color(0xFFEF4444)
                            2 -> Color(0xFFF59E0B)
                            else -> Color(0xFF38BDF8)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) sevColor.copy(alpha = 0.2f) else palette.surfaceElevated)
                                .border(1.dp, if (active) sevColor else palette.border, RoundedCornerShape(10.dp))
                                .clickable { severity = sev }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = IncidentLabels.severityLabel(sev),
                                style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) sevColor else palette.textSecondary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Заметка (необязательно)") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OledActionButton(
                        text = "Отмена",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textSecondary,
                        borderColor = palette.border,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    OledActionButton(
                        text = "Сохранить",
                        onClick = { onSave(selectedType, severity, notes.trim()) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
