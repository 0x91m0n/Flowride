package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import xyz.x91m0n.volttrack.domain.TrackEditTool
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.VoltTypography

@Composable
fun TrackEditorOverlay(
    toolMode: TrackEditTool,
    totalPointsCount: Int,
    addedWaypointsCount: Int,
    undoStackSize: Int,
    cutPreviewCount: Int = 0,
    hasCutStartSelected: Boolean = false,
    hasMoveVertexSelected: Boolean = false,
    onSelectTool: (TrackEditTool) -> Unit,
    onAddAtCenter: () -> Unit,
    onConfirmCutRange: () -> Unit = {},
    onAutoCleanArtifacts: () -> Unit = {},
    onUndo: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    val dangerRed = Color(0xFFEF4444)

    Box(modifier = modifier.fillMaxSize()) {
        // Precision crosshair at exact zero-padded map center
        Canvas(
            modifier = Modifier
                .size(44.dp)
                .align(Alignment.Center)
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val arm = 12.dp.toPx()
            val gap = 4.dp.toPx()
            val ringColor = when (toolMode) {
                TrackEditTool.DELETE_NEAREST, TrackEditTool.CUT_RANGE -> dangerRed
                TrackEditTool.MOVE_VERTEX -> Color(0xFF38BDF8)
                TrackEditTool.ADD_AUTO -> palette.accent
            }
            drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = 10.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = ringColor, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
            drawLine(ringColor, Offset(cx - arm, cy), Offset(cx - gap, cy), strokeWidth = 2.dp.toPx())
            drawLine(ringColor, Offset(cx + gap, cy), Offset(cx + arm, cy), strokeWidth = 2.dp.toPx())
            drawLine(ringColor, Offset(cx, cy - arm), Offset(cx, cy - gap), strokeWidth = 2.dp.toPx())
            drawLine(ringColor, Offset(cx, cy + gap), Offset(cx, cy + arm), strokeWidth = 2.dp.toPx())
        }

        // Top contextual instruction pill
        OledCard(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            borderColor = if (cutPreviewCount > 0) dangerRed.copy(alpha = 0.8f) else palette.accent.copy(alpha = 0.65f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "РЕДАКТОР ТРЕКА · $totalPointsCount тчк${if (addedWaypointsCount > 0) " (+$addedWaypointsCount)" else ""}",
                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                    color = if (cutPreviewCount > 0) dangerRed else palette.accent
                )
                Text(
                    text = when (toolMode) {
                        TrackEditTool.CUT_RANGE -> when {
                            cutPreviewCount > 0 -> "Красный участок ($cutPreviewCount тчк) готов к удалению — нажмите «Вырезать участок»."
                            hasCutStartSelected -> "Отлично! Теперь нажмите на нормальную точку ПОСЛЕ сбоя."
                            else -> "Нажмите на нормальную точку ДО сбойного выброса/иглы."
                        }
                        TrackEditTool.MOVE_VERTEX -> if (hasMoveVertexSelected) {
                            "Точка выбрана (голубое кольцо) — нажмите, куда её перенести."
                        } else {
                            "Нажмите на нужную точку, чтобы сдвинуть её на дорогу."
                        }
                        TrackEditTool.DELETE_NEAREST -> "Приблизьте карту и нажмите на лишнюю точку (радиус 28 м)."
                        TrackEditTool.ADD_AUTO -> "Нажмите на карту или «В центр» — точка встроится с медианной скоростью."
                    },
                    style = VoltTypography.compactMetric,
                    color = palette.textPrimary
                )
            }
        }

        // Bottom editor control bar
        OledCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            borderColor = palette.border
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 4-tool selector row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TrackEditTool.entries.forEach { tool ->
                        val active = tool == toolMode
                        val icon = when (tool) {
                            TrackEditTool.CUT_RANGE -> Icons.Rounded.ContentCut
                            TrackEditTool.MOVE_VERTEX -> Icons.Rounded.OpenWith
                            TrackEditTool.DELETE_NEAREST -> Icons.Rounded.DeleteOutline
                            TrackEditTool.ADD_AUTO -> Icons.Rounded.AddLocationAlt
                        }
                        val activeTint = when (tool) {
                            TrackEditTool.CUT_RANGE, TrackEditTool.DELETE_NEAREST -> dangerRed
                            TrackEditTool.MOVE_VERTEX -> Color(0xFF38BDF8)
                            TrackEditTool.ADD_AUTO -> palette.accent
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) activeTint.copy(alpha = 0.2f) else palette.background)
                                .border(
                                    1.dp,
                                    if (active) activeTint else palette.border,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectTool(tool) }
                                .padding(horizontal = 4.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tool.label,
                                tint = if (active) activeTint else palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tool.label,
                                style = VoltTypography.labelMicro.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) activeTint else palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Contextual confirm/center + auto-clean + undo row
                if (toolMode == TrackEditTool.CUT_RANGE && cutPreviewCount > 0) {
                    OledActionButton(
                        text = "Вырезать участок ($cutPreviewCount тчк)",
                        icon = Icons.Rounded.ContentCut,
                        containerColor = dangerRed,
                        contentColor = Color.White,
                        borderColor = dangerRed,
                        onClick = onConfirmCutRange,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 42.dp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OledActionButton(
                        text = when (toolMode) {
                            TrackEditTool.DELETE_NEAREST -> "Уд. центр"
                            TrackEditTool.CUT_RANGE -> if (hasCutStartSelected) "Конец" else "Начало"
                            TrackEditTool.MOVE_VERTEX -> if (hasMoveVertexSelected) "Сюда" else "Выбрать"
                            TrackEditTool.ADD_AUTO -> "В центр"
                        },
                        icon = when (toolMode) {
                            TrackEditTool.DELETE_NEAREST -> Icons.Rounded.DeleteOutline
                            TrackEditTool.CUT_RANGE -> Icons.Rounded.ContentCut
                            TrackEditTool.MOVE_VERTEX -> Icons.Rounded.OpenWith
                            TrackEditTool.ADD_AUTO -> Icons.Rounded.AddLocationAlt
                        },
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = onAddAtCenter,
                        modifier = Modifier.weight(1.1f),
                        minHeight = 38.dp
                    )
                    OledActionButton(
                        text = "Авто-чистка",
                        icon = Icons.Rounded.AutoFixHigh,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.accent,
                        borderColor = palette.accent.copy(alpha = 0.5f),
                        onClick = onAutoCleanArtifacts,
                        modifier = Modifier.weight(1.15f),
                        minHeight = 38.dp
                    )
                    OledActionButton(
                        text = if (undoStackSize > 0) "($undoStackSize)" else "",
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        containerColor = palette.surfaceElevated,
                        contentColor = if (undoStackSize > 0) palette.textPrimary else palette.textSecondary,
                        borderColor = palette.border,
                        onClick = { if (undoStackSize > 0) onUndo() },
                        modifier = Modifier.weight(0.75f),
                        minHeight = 38.dp
                    )
                }

                // Cancel / Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OledActionButton(
                        text = "Отмена",
                        icon = Icons.Rounded.Close,
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textSecondary,
                        borderColor = palette.border,
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        minHeight = 42.dp
                    )
                    OledActionButton(
                        text = "Сохранить",
                        icon = Icons.Rounded.Check,
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                        borderColor = palette.accent,
                        onClick = onSave,
                        modifier = Modifier.weight(1.2f),
                        minHeight = 42.dp
                    )
                }
            }
        }
    }
}
