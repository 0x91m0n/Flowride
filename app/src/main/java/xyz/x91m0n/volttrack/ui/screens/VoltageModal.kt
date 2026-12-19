package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.domain.BatteryCalculator
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.ui.theme.LocalAccentColor
import xyz.x91m0n.volttrack.ui.theme.MetricColumn
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltColors
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

enum class VoltageModalPurpose {
    START_REAL,
    START_MOCK,
    EDIT_CURRENT,
    FINISH_RIDE
}

data class VoltageModalRequest(
    val purpose: VoltageModalPurpose,
    val initialVoltage: Double,
    val startVoltageForFinish: Double? = null,
    val distanceMetersForFinish: Double = 0.0
)

@Composable
fun VoltageModal(
    request: VoltageModalRequest,
    profile: ScooterProfileEntity,
    onConfirm: (Double?) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentColor.current
    var textValue by remember(request) {
        mutableStateOf(String.format(Locale.US, "%.1f", request.initialVoltage))
    }

    val parsedVoltage = textValue.replace(',', '.').toDoubleOrNull()
    val socPercent = parsedVoltage?.let { BatteryCalculator.voltageToSocPercent(it, profile) }

    val finishPreview = if (
        request.purpose == VoltageModalPurpose.FINISH_RIDE &&
        request.startVoltageForFinish != null &&
        parsedVoltage != null
    ) {
        BatteryCalculator.calculateConsumption(
            startVoltage = request.startVoltageForFinish,
            endVoltage = parsedVoltage,
            distanceMeters = request.distanceMetersForFinish,
            profile = profile
        )
    } else null

    fun adjustVoltage(delta: Double) {
        val base = parsedVoltage ?: request.initialVoltage
        val next = (base + delta).coerceIn(profile.cutoffVoltage - 2.0, profile.fullVoltage + 1.0)
        textValue = String.format(Locale.US, "%.1f", next)
    }

    Dialog(onDismissRequest = onDismiss) {
        OledCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            containerColor = VoltColors.SurfaceDark,
            borderColor = VoltColors.BorderHairline
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = when (request.purpose) {
                        VoltageModalPurpose.START_REAL -> "Напряжение на старте"
                        VoltageModalPurpose.START_MOCK -> "Mock Ride · Напряжение"
                        VoltageModalPurpose.EDIT_CURRENT -> "Текущий заряд батареи"
                        VoltageModalPurpose.FINISH_RIDE -> "Напряжение на финише"
                    },
                    style = VoltMaterialTypography.titleLarge
                )
                Text(
                    text = "${profile.seriesCells}S · ${profile.capacityWh.toInt()} Вт·ч (${Formatters.voltage(profile.cutoffVoltage)} – ${Formatters.voltage(profile.fullVoltage)})",
                    style = VoltMaterialTypography.bodyMedium,
                    color = VoltColors.TextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        singleLine = true,
                        label = { Text("Вольтаж (V)") },
                        textStyle = VoltTypography.heroMetric.copy(
                            color = accent,
                            fontFeatureSettings = "tnum"
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = VoltColors.BorderHairline,
                            focusedLabelColor = accent,
                            unfocusedLabelColor = VoltColors.TextSecondary,
                            cursorColor = accent,
                            focusedContainerColor = VoltColors.PureBlack,
                            unfocusedContainerColor = VoltColors.PureBlack
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    Column(horizontalAlignment = Alignment.End) {
                        Text("ЗАРЯД", style = VoltTypography.labelMicro, color = VoltColors.TextSecondary)
                        TnumText(
                            text = socPercent?.let { "${it.toInt()}%" } ?: "—",
                            style = VoltTypography.heroMetric,
                            color = VoltColors.TextPrimary
                        )
                    }
                }

                // Quick ± steppers for gloved or one-handed entry
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(-0.5, -0.1, +0.1, +0.5).forEach { delta ->
                        val label = if (delta > 0) "+$delta" else "$delta"
                        androidx.compose.material3.Surface(
                            onClick = { adjustVoltage(delta) },
                            shape = RoundedCornerShape(10.dp),
                            color = VoltColors.SurfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, VoltColors.BorderHairline),
                            modifier = Modifier.weight(1f)
                        ) {
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TnumText(
                                    text = label,
                                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                                    color = VoltColors.TextPrimary
                                )
                            }
                        }
                    }
                }

                if (finishPreview != null && request.startVoltageForFinish != null && parsedVoltage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VoltColors.PureBlack, RoundedCornerShape(12.dp))
                            .border(1.dp, VoltColors.BorderHairline, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricColumn(
                            label = "Просадка",
                            value = String.format(Locale.US, "%.1f", (request.startVoltageForFinish - parsedVoltage)),
                            unit = "V"
                        )
                        MetricColumn(
                            label = "Потрачено",
                            value = String.format(Locale.US, "%.0f", finishPreview.consumedWh),
                            unit = "Вт·ч"
                        )
                        MetricColumn(
                            label = "Расход",
                            value = finishPreview.whPerKm?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                            unit = if (finishPreview.whPerKm != null) "Вт·ч/км" else null,
                            valueColor = accent,
                            alignment = Alignment.End
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OledActionButton(
                        text = if (request.purpose == VoltageModalPurpose.EDIT_CURRENT) "Отмена" else "Пропустить",
                        containerColor = VoltColors.SurfaceElevated,
                        contentColor = VoltColors.TextSecondary,
                        borderColor = VoltColors.BorderHairline,
                        onClick = {
                            if (request.purpose == VoltageModalPurpose.EDIT_CURRENT) {
                                onDismiss()
                            } else {
                                onConfirm(null)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OledActionButton(
                        text = when (request.purpose) {
                            VoltageModalPurpose.FINISH_RIDE -> "Сохранить"
                            VoltageModalPurpose.EDIT_CURRENT -> "Применить"
                            else -> "Поехали"
                        },
                        onClick = { onConfirm(parsedVoltage) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
