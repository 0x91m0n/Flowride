package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import xyz.x91m0n.volttrack.data.db.MaintenanceItemEntity
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.MetricColumn
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@Composable
fun MaintenanceTabContent(
    totalOdometerKm: Double,
    initialOdometerKm: Double = 0.0,
    items: List<MaintenanceItemEntity>,
    onUpdateTotalOdometerKm: (Double) -> Unit = {},
    onMarkDone: (MaintenanceItemEntity) -> Unit,
    onAddItem: (name: String, intervalKm: Double) -> Unit,
    onDeleteItem: (MaintenanceItemEntity) -> Unit
) {
    val palette = LocalVoltPalette.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showOdoDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Odometer header card
        OledCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetricColumn(
                        label = "Общий одометр",
                        value = String.format(Locale.US, "%.1f", totalOdometerKm),
                        unit = "км",
                        valueStyle = VoltTypography.heroMetric.copy(fontSize = 28.sp),
                        valueColor = palette.accent
                    )
                    IconButton(onClick = { showOdoDialog = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Edit, "Задать пробег самоката", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                }
                OledActionButton(
                    text = "Добавить",
                    icon = Icons.Rounded.Add,
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.accent,
                    borderColor = palette.accent.copy(alpha = 0.5f),
                    onClick = { showAddDialog = true },
                    minHeight = 40.dp
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { it.id }) { item ->
                val drivenSince = (totalOdometerKm - item.lastServiceOdometerKm).coerceAtLeast(0.0)
                val remaining = item.intervalKm - drivenSince
                val progress = (drivenSince / item.intervalKm.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                val isOverdue = remaining <= 0.0
                val isWarning = !isOverdue && remaining <= item.notifyThresholdKm
                val barColor = when {
                    isOverdue -> palette.danger
                    isWarning -> palette.warning
                    else -> palette.accent
                }

                OledCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (isOverdue) palette.danger.copy(alpha = 0.6f) else palette.border
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Build,
                                    contentDescription = null,
                                    tint = barColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = item.name,
                                    style = VoltMaterialTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteItem(item) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Progress bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.background)
                                .border(1.dp, palette.border, RoundedCornerShape(3.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(6.dp)
                                    .background(barColor)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                TnumText(
                                    text = if (isOverdue) {
                                        "ПРОСРОЧЕНО +${(-remaining).toInt()} км"
                                    } else {
                                        "Осталось ${remaining.toInt()} км из ${item.intervalKm.toInt()} км"
                                    },
                                    style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isOverdue || isWarning) barColor else palette.textSecondary
                                )
                            }

                            OledActionButton(
                                text = "Сделано",
                                icon = Icons.Rounded.CheckCircleOutline,
                                containerColor = palette.surfaceElevated,
                                contentColor = palette.textPrimary,
                                borderColor = palette.border,
                                onClick = { onMarkDone(item) },
                                minHeight = 36.dp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMaintenanceDialog(
            onConfirm = { name, interval ->
                onAddItem(name, interval)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showOdoDialog) {
        val recordedKm = (totalOdometerKm - initialOdometerKm).coerceAtLeast(0.0)
        EditOdometerDialog(
            currentTotalKm = totalOdometerKm,
            recordedKm = recordedKm,
            onConfirm = { target ->
                onUpdateTotalOdometerKm(target)
                showOdoDialog = false
            },
            onDismiss = { showOdoDialog = false }
        )
    }
}

@Composable
private fun EditOdometerDialog(
    currentTotalKm: Double,
    recordedKm: Double,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    var odoStr by remember { mutableStateOf(String.format(Locale.US, "%.1f", currentTotalKm)) }

    Dialog(onDismissRequest = onDismiss) {
        OledCard(shape = RoundedCornerShape(20.dp)) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Одометр самоката", style = VoltMaterialTypography.titleLarge, color = palette.textPrimary)
                Text(
                    text = String.format(Locale.US, "Введите реальный пробег с дисплея самоката. В Flowride записано: %.1f км (базовый пробег скорректируется автоматически).", recordedKm),
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )
                OutlinedTextField(
                    value = odoStr,
                    onValueChange = { odoStr = it },
                    label = { Text("Пробег на дисплее, км") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        onClick = {
                            val valKm = odoStr.replace(',', '.').toDoubleOrNull()
                            if (valKm != null && valKm >= 0.0) onConfirm(valKm)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddMaintenanceDialog(
    onConfirm: (String, Double) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    var name by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf("1000") }

    Dialog(onDismissRequest = onDismiss) {
        OledCard(shape = RoundedCornerShape(20.dp)) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Новый расходник / ТО", style = VoltMaterialTypography.titleLarge, color = palette.textPrimary)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название (напр. Задние колодки)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = interval,
                    onValueChange = { interval = it },
                    label = { Text("Интервал, км") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                        text = "Добавить",
                        onClick = {
                            val km = interval.toDoubleOrNull() ?: 1000.0
                            if (name.isNotBlank()) onConfirm(name, km)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
