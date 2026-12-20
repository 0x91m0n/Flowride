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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Timeline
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
    onSelectTool: (TrackEditTool) -> Unit,
    onAddAtCenter: () -> Unit,
    onUndo: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle precision crosshair at exact map center for surgical waypoint placement
        Canvas(
            modifier = Modifier
                .size(44.dp)
                .align(Alignment.Center)
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val arm = 12.dp.toPx()
            val gap = 4.dp.toPx()
            val ringColor = if (toolMode == TrackEditTool.DELETE_NEAREST) Color(0xFFEF4444) else palette.accent
            drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = 10.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = ringColor, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
            drawLine(ringColor, Offset(cx - arm, cy), Offset(cx - gap, cy), strokeWidth = 2.dp.toPx())
            drawLine(ringColor, Offset(cx + gap, cy), Offset(cx + arm, cy), strokeWidth = 2.dp.toPx())
            drawLine(ringColor, Offset(cx, cy - arm), Offset(cx, cy - gap), strokeWidth = 2.dp.toPx())
            drawLine(ringColor, Offset(cx, cy + gap), Offset(cx, cy + arm), strokeWidth = 2.dp.toPx())
        }

        // Top instruction pill
        OledCard(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            borderColor = palette.accent.copy(alpha = 0.65f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "РЕДАКТОР ТРЕКА · $totalPointsCount тчк (+$addedWaypointsCount доб.)",
                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.Bold),
                    color = palette.accent
                )
                Text(
                    text = when (toolMode) {
                        TrackEditTool.ADD_AUTO -> "Нажмите на карту или «В центр» — точка встроится в ближайший отрезок."
                        TrackEditTool.ADD_CHAIN -> "Ставьте точки по порядку — следующая соединится с предыдущей."
                        TrackEditTool.DELETE_NEAREST -> "Нажмите рядом с лишней/сбойной точкой, чтобы удалить её."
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Tool selector row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrackEditTool.entries.forEach { tool ->
                        val active = tool == toolMode
                        val icon = when (tool) {
                            TrackEditTool.ADD_AUTO -> Icons.Rounded.AddLocationAlt
                            TrackEditTool.ADD_CHAIN -> Icons.Rounded.Timeline
                            TrackEditTool.DELETE_NEAREST -> Icons.Rounded.DeleteOutline
                        }
                        val activeTint = if (tool == TrackEditTool.DELETE_NEAREST) palette.danger else palette.accent
                        Row(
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
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tool.label,
                                tint = if (active) activeTint else palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = " ${tool.label}",
                                style = VoltTypography.labelMicro.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) activeTint else palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Precision action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OledActionButton(
                        text = if (toolMode == TrackEditTool.DELETE_NEAREST) "Удалить в центре" else "В центр",
                        icon = if (toolMode == TrackEditTool.DELETE_NEAREST) Icons.Rounded.DeleteOutline else Icons.Rounded.AddLocationAlt,
                        containerColor = if (toolMode == TrackEditTool.DELETE_NEAREST) palette.danger.copy(alpha = 0.2f) else palette.surfaceElevated,
                        contentColor = if (toolMode == TrackEditTool.DELETE_NEAREST) palette.danger else palette.accent,
                        borderColor = if (toolMode == TrackEditTool.DELETE_NEAREST) palette.danger.copy(alpha = 0.6f) else palette.accent.copy(alpha = 0.5f),
                        onClick = onAddAtCenter,
                        modifier = Modifier.weight(1.3f),
                        minHeight = 40.dp
                    )
                    OledActionButton(
                        text = if (undoStackSize > 0) "Назад ($undoStackSize)" else "Назад",
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        containerColor = palette.surfaceElevated,
                        contentColor = if (undoStackSize > 0) palette.textPrimary else palette.textSecondary,
                        borderColor = palette.border,
                        onClick = { if (undoStackSize > 0) onUndo() },
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp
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
