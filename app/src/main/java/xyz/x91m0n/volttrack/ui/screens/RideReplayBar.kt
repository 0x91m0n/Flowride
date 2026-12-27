package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.ReplayFrame
import xyz.x91m0n.volttrack.domain.RideReplayEngine
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

@Composable
fun RideReplayBar(
    frame: ReplayFrame?,
    currentTrackPlay: RideTrackPlayEntity? = null,
    isPlaying: Boolean,
    speedMultiplier: Float,
    followCamera: Boolean,
    onPlayPause: () -> Unit,
    onRestart: () -> Unit,
    onSeek: (Float) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleFollowCamera: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    val curSpd = frame?.point?.smoothedSpeedKmh ?: 0f
    val curDistKm = (frame?.distanceMeters ?: 0.0) / 1000.0
    val totDistKm = (frame?.totalDistanceMeters ?: 0.0) / 1000.0
    val curElapsedMs = frame?.elapsedMs ?: 0L
    val totDurationMs = frame?.totalDurationMs ?: 0L
    val curAlt = frame?.point?.altitudeMeters ?: 0.0
    val curHr = frame?.point?.heartRateBpm

    OledCard(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        shape = RoundedCornerShape(22.dp),
        borderColor = palette.accent.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Live telemetry strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TnumText(
                        text = Formatters.speedKmh(curSpd),
                        style = VoltTypography.heroMetric.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold),
                        color = palette.accent
                    )
                    Text(
                        text = "км/ч",
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TnumText(
                        text = String.format(Locale.US, "%.2f / %.2f км", curDistKm, totDistKm),
                        style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TnumText(
                            text = "${Formatters.durationHms(curElapsedMs)} / ${Formatters.durationHms(totDurationMs)}",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary
                        )
                        if (curAlt != 0.0) {
                            TnumText(
                                text = "${curAlt.toInt()} м",
                                style = VoltTypography.labelMicro,
                                color = palette.elevation
                            )
                        }
                        if (curHr != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Icon(Icons.Rounded.Favorite, null, tint = palette.heartRate, modifier = Modifier.size(11.dp))
                                TnumText("$curHr", VoltTypography.labelMicro, color = palette.heartRate)
                            }
                        }
                    }
                }

                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, "Закрыть реплей", tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                }
            }

            // Synced soundtrack pill for the song playing at this moment of the ride
            if (currentTrackPlay != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = palette.accent, modifier = Modifier.size(14.dp))
                    Text(
                        text = buildString {
                            append(currentTrackPlay.title)
                            if (currentTrackPlay.artist.isNotBlank()) {
                                append(" — ")
                                append(currentTrackPlay.artist)
                            }
                        },
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Timeline scrubber
            Slider(
                value = (frame?.fraction ?: 0f).coerceIn(0f, 1f),
                onValueChange = onSeek,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.border
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Playback controls + speed preset chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                        tint = palette.onAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.border, CircleShape)
                        .clickable(onClick = onRestart),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Сначала",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (followCamera) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated)
                        .border(1.dp, if (followCamera) palette.accent else palette.border, CircleShape)
                        .clickable(onClick = onToggleFollowCamera),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "Следить камерой",
                        tint = if (followCamera) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    RideReplayEngine.SPEED_PRESETS.forEach { preset ->
                        val active = kotlin.math.abs(speedMultiplier - preset) < 0.01f
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accent else palette.surfaceElevated)
                                .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable { onSelectSpeed(preset) }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            TnumText(
                                text = "${preset.toInt()}x",
                                style = VoltTypography.labelMicro.copy(
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold
                                ),
                                color = if (active) palette.onAccent else palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
