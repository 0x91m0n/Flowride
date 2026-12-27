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
import androidx.compose.material.icons.rounded.AcUnit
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
import androidx.compose.ui.graphics.Color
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

data class FreezeZoneDraft(
    val editingZoneId: Long? = null,
    val name: String = "Лифт / Мост",
    val radiusMeters: Double = 45.0
)

private val FreezeIceCyan = Color(0xFF38BDF8)

@Composable
fun FreezeZonePickerOverlay(
    draft: FreezeZoneDraft,
    mapCenterLat: Double,
    mapCenterLng: Double,
    onUpdateDraft: (FreezeZoneDraft) -> Unit,
    onSnapToGps: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val palette = LocalVoltPalette.current

    Box(modifier = Modifier.fillMaxSize()) {
        OledCapsule(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp),
            borderColor = FreezeIceCyan.copy(alpha = 0.75f)
        ) {
            Icon(Icons.Rounded.AcUnit, null, tint = FreezeIceCyan, modifier = Modifier.size(15.dp))
            Text(
                text = "Двигайте карту или нажмите на нужную точку",
                style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
        }

        // Crosshair reticle pinned to exact map center
        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .border(2.dp, FreezeIceCyan, CircleShape)
            )
            Icon(
                imageVector = Icons.Rounded.AcUnit,
                contentDescription = "Центр точки заморозки",
                tint = FreezeIceCyan,
                modifier = Modifier.size(17.dp)
            )
        }

        OledIconCircleButton(
            icon = Icons.Rounded.MyLocation,
            contentDescription = "Моя позиция",
            onClick = onSnapToGps,
            iconTint = FreezeIceCyan,
            borderColor = FreezeIceCyan.copy(alpha = 0.65f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 285.dp)
        )

        OledCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(12.dp),
            shape = RoundedCornerShape(22.dp),
            borderColor = FreezeIceCyan.copy(alpha = 0.55f)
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
                        if (draft.editingZoneId != null) "Редактировать заморозку" else "Точка заморозки GPS",
                        style = VoltMaterialTypography.titleLarge,
                        color = palette.textPrimary
                    )
                    TnumText(
                        text = String.format(Locale.US, "%.4f, %.4f", mapCenterLat, mapCenterLng),
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary
                    )
                }

                Text(
                    text = "Внутри этой зоны запись GPS и дистанции ставится на мягкую паузу, а на выходе трек продолжается без скачков.",
                    style = VoltTypography.labelMicro,
                    color = palette.textSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Лифт / Мост", "Подземка", "Тоннель", "Переход").forEach { preset ->
                        val active = draft.name == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) FreezeIceCyan else palette.surfaceElevated)
                                .border(1.dp, if (active) FreezeIceCyan else palette.border, RoundedCornerShape(8.dp))
                                .clickable { onUpdateDraft(draft.copy(name = preset)) }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = preset,
                                style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) Color(0xFF06131C) else palette.textPrimary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onUpdateDraft(draft.copy(name = it)) },
                    label = { Text("Название точки") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FreezeIceCyan,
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
                        Text("Радиус заморозки", style = VoltMaterialTypography.bodyMedium)
                        TnumText(
                            text = "${draft.radiusMeters.toInt()} м",
                            style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                            color = FreezeIceCyan
                        )
                    }
                    Slider(
                        value = draft.radiusMeters.toFloat(),
                        onValueChange = { onUpdateDraft(draft.copy(radiusMeters = it.toDouble())) },
                        valueRange = 20f..150f,
                        colors = SliderDefaults.colors(
                            thumbColor = FreezeIceCyan,
                            activeTrackColor = FreezeIceCyan
                        )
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
                        text = "Сохранить",
                        containerColor = FreezeIceCyan,
                        contentColor = Color(0xFF06131C),
                        borderColor = FreezeIceCyan,
                        onClick = onSave,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
