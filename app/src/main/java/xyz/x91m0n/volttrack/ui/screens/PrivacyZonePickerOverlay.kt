package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCapsule
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.OledIconCircleButton
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

data class PrivacyZoneDraft(
    val editingZoneId: Long? = null,
    val name: String = "Дом",
    val radiusMeters: Double = 300.0,
    val trimStart: Boolean = true,
    val trimEnd: Boolean = true
)

@Composable
fun PrivacyZonePickerOverlay(
    draft: PrivacyZoneDraft,
    mapCenterLat: Double,
    mapCenterLng: Double,
    onUpdateDraft: (PrivacyZoneDraft) -> Unit,
    onSnapToGps: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val palette = LocalVoltPalette.current

    Box(modifier = Modifier.fillMaxSize()) {
        // Top hint capsule
        OledCapsule(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp),
            borderColor = palette.accent.copy(alpha = 0.6f)
        ) {
            Text(
                text = "Двигайте карту или нажмите на нужную точку",
                style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
        }

        // Crosshair reticle pinned to exact center of the map
        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .border(2.dp, palette.accent, CircleShape)
            )
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Центр приватной зоны",
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
        }

        // Snap to real GPS button above bottom sheet
        OledIconCircleButton(
            icon = Icons.Rounded.MyLocation,
            contentDescription = "Моя позиция",
            onClick = onSnapToGps,
            iconTint = palette.accent,
            borderColor = palette.accent.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 310.dp)
        )

        // Bottom editor card
        OledCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(12.dp),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (draft.editingZoneId != null) "Редактировать зону" else "Новая приватная зона",
                        style = VoltMaterialTypography.titleLarge
                    )
                    TnumText(
                        text = String.format(Locale.US, "%.4f, %.4f", mapCenterLat, mapCenterLng),
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary
                    )
                }

                // Preset name chips
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Дом", "Работа", "Гараж", "Учёба").forEach { preset ->
                        val active = draft.name == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) palette.accent else palette.surfaceElevated)
                                .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(8.dp))
                                .clickable { onUpdateDraft(draft.copy(name = preset)) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = preset,
                                style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) palette.onAccent else palette.textPrimary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onUpdateDraft(draft.copy(name = it)) },
                    label = { Text("Название зоны") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedContainerColor = palette.background,
                        unfocusedContainerColor = palette.background
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Радиус скрытия", style = VoltMaterialTypography.bodyMedium)
                        TnumText(
                            text = "${draft.radiusMeters.toInt()} м",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                    }
                    Slider(
                        value = draft.radiusMeters.toFloat(),
                        onValueChange = { onUpdateDraft(draft.copy(radiusMeters = it.toDouble())) },
                        valueRange = 50f..1000f,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent
                        )
                    )
                }

                // Independent start / end trim toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterToggleChip(
                        label = "Обрезать старт",
                        checked = draft.trimStart,
                        onClick = { onUpdateDraft(draft.copy(trimStart = !draft.trimStart)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterToggleChip(
                        label = "Обрезать финиш",
                        checked = draft.trimEnd,
                        onClick = { onUpdateDraft(draft.copy(trimEnd = !draft.trimEnd)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OledActionButton(
                        text = "Отмена",
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textSecondary,
                        borderColor = palette.border,
                        onClick = onCancel,
                        modifier = Modifier.weight(1f)
                    )
                    OledActionButton(
                        text = "Сохранить зону",
                        onClick = onSave,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterToggleChip(
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (checked) palette.accent.copy(alpha = 0.16f) else palette.surfaceElevated)
            .border(
                1.dp,
                if (checked) palette.accent else palette.border,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (checked) "✓ $label" else label,
            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
            color = if (checked) palette.accent else palette.textSecondary
        )
    }
}
