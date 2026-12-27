package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.media.NowPlayingState
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.OledCapsule
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography

/**
 * Compact handlebar-friendly music bar with enlarged touch targets (46dp / 50dp).
 * Tap the title/cover or swipe up to open [ExpandedMusicPlayerOverlay].
 */
@Composable
fun NowPlayingBar(
    nowPlaying: NowPlayingState,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!nowPlaying.hasTrack) return
    val palette = LocalVoltPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val expandThresholdPx = with(density) { 42.dp.toPx() }

    var positionMs by remember(nowPlaying.title, nowPlaying.positionMs, nowPlaying.isPlaying) {
        mutableLongStateOf(nowPlaying.currentEstimatedPositionMs())
    }
    LaunchedEffect(nowPlaying.title, nowPlaying.isPlaying, nowPlaying.positionUpdateElapsedMs) {
        while (true) {
            positionMs = nowPlaying.currentEstimatedPositionMs()
            if (!nowPlaying.isPlaying) break
            delay(500L)
        }
    }

    val progress = if (nowPlaying.durationMs > 0L) {
        (positionMs.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val musicTint = nowPlaying.accentColorInt?.let { Color(it) } ?: palette.accent
    val swipeThresholdPx = with(density) { 58.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface.copy(alpha = 0.96f))
            .border(1.dp, if (nowPlaying.isPlaying) musicTint.copy(alpha = 0.55f) else palette.border, RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                var dragY = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragY = 0f },
                    onVerticalDrag = { _, dy -> dragY += dy },
                    onDragEnd = {
                        if (dragY < -expandThresholdPx) onExpand()
                    }
                )
            }
            .pointerInput(Unit) {
                var dragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragX = 0f },
                    onHorizontalDrag = { _, dx -> dragX += dx },
                    onDragEnd = {
                        when {
                            dragX < -swipeThresholdPx -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onNext()
                            }
                            dragX > swipeThresholdPx -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPrev()
                            }
                        }
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Tappable cover + track info area opens expanded player
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onExpand)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val art = nowPlaying.albumArt
                if (art != null) {
                    Image(
                        bitmap = art.asImageBitmap(),
                        contentDescription = "Обложка",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = "Открыть плеер",
                            tint = if (nowPlaying.isPlaying) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (nowPlaying.isPlaying) {
                            MiniEqualizerBars(color = musicTint)
                        }
                        Text(
                            text = nowPlaying.title,
                            style = VoltMaterialTypography.bodyLarge.copy(
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Развернуть плеер",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = nowPlaying.artist.ifBlank { "Локальный плеер" },
                        style = VoltTypography.labelMicro,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (nowPlaying.durationMs > 0L) {
                        TnumText(
                            text = "${Formatters.durationSecCompact((positionMs / 1000L).toInt())} / ${Formatters.durationSecCompact((nowPlaying.durationMs / 1000L).toInt())}",
                            style = VoltTypography.labelMicro,
                            color = palette.textSecondary.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Large gloved/handlebar-friendly transport buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TransportCircleButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    size = 44.dp,
                    iconSize = 24.dp,
                    containerColor = palette.surfaceElevated,
                    iconTint = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPrev()
                    }
                )
                TransportCircleButton(
                    icon = if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (nowPlaying.isPlaying) "Пауза" else "Играть",
                    size = 48.dp,
                    iconSize = 28.dp,
                    containerColor = palette.accent,
                    iconTint = palette.onAccent,
                    borderColor = palette.accent,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPlayPause()
                    }
                )
                TransportCircleButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    size = 44.dp,
                    iconSize = 24.dp,
                    containerColor = palette.surfaceElevated,
                    iconTint = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onNext()
                    }
                )
            }
        }

        if (nowPlaying.durationMs > 0L) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(palette.border.copy(alpha = 0.5f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .background(musicTint)
                )
            }
        }
    }
}

/**
 * Full expandable handlebar music controller overlay with seek slider, large artwork,
 * 64/80dp transport buttons, ±10s skip pills, and pull-down-to-dismiss gesture.
 */
@Composable
fun ExpandedMusicPlayerOverlay(
    nowPlaying: NowPlayingState,
    isRecordingRide: Boolean,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekByDelta: (Long) -> Unit,
    onSetVolume: (Int) -> Unit = {},
    onAdjustVolume: (Int) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onSelectSession: (String) -> Unit = {},
    onOpenPlayerApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVoltPalette.current
    val musicTint = nowPlaying.accentColorInt?.let { Color(it) } ?: palette.accent
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 80.dp.toPx() }

    var positionMs by remember(nowPlaying.title, nowPlaying.positionMs, nowPlaying.isPlaying) {
        mutableLongStateOf(nowPlaying.currentEstimatedPositionMs())
    }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(nowPlaying.title, nowPlaying.isPlaying, nowPlaying.positionUpdateElapsedMs) {
        while (true) {
            if (!isDraggingSlider) {
                positionMs = nowPlaying.currentEstimatedPositionMs()
            }
            if (!nowPlaying.isPlaying) break
            delay(400L)
        }
    }

    val sliderValue = if (isDraggingSlider) {
        sliderDragFraction
    } else if (nowPlaying.durationMs > 0L) {
        (positionMs.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false, onClick = {}) // swallow taps inside sheet
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(top = 12.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Pull-down drag header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var totalDragY = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDragY = 0f },
                            onVerticalDrag = { _, dy -> totalDragY += dy },
                            onDragEnd = {
                                if (totalDragY > dismissThresholdPx) onDismiss()
                            }
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(palette.border)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OledCapsule(
                        onClick = onOpenPlayerApp,
                        borderColor = palette.border
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Открыть плеер",
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = nowPlaying.sourceAppLabel.ifBlank { "Открыть плеер" },
                            style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary
                        )
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Свернуть плеер",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Large Album Art
            val art = nowPlaying.albumArt
            if (art != null) {
                Image(
                    bitmap = art.asImageBitmap(),
                    contentDescription = "Обложка альбома",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(164.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.border, RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(64.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = nowPlaying.title,
                style = VoltMaterialTypography.titleLarge.copy(
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = buildString {
                    append(nowPlaying.artist.ifBlank { "Локальный плеер" })
                    if (nowPlaying.album.isNotBlank()) {
                        append(" · ")
                        append(nowPlaying.album)
                    }
                },
                style = VoltMaterialTypography.bodyLarge,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Live ride soundtrack commitment badge
            if (isRecordingRide) {
                Spacer(modifier = Modifier.height(8.dp))
                val rem = nowPlaying.remainingSkipFilterSec
                OledCapsule(
                    borderColor = if (nowPlaying.isCommittedToRide) palette.success.copy(alpha = 0.6f) else palette.border
                ) {
                    Text(
                        text = when {
                            nowPlaying.isCommittedToRide -> "✓ В саундтреке поездки (${Formatters.durationSecCompact(nowPlaying.listenedSeconds)})"
                            rem != null && rem > 0 -> "Учтётся в поездке через $rem сек"
                            else -> "Прослушивание…"
                        },
                        style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                        color = if (nowPlaying.isCommittedToRide) palette.success else palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Seek Slider with live second-by-second tabular timers
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = sliderValue,
                    onValueChange = { frac ->
                        isDraggingSlider = true
                        sliderDragFraction = frac
                    },
                    onValueChangeFinished = {
                        if (nowPlaying.durationMs > 0L) {
                            val targetMs = (sliderDragFraction * nowPlaying.durationMs).toLong()
                            positionMs = targetMs
                            onSeekTo(targetMs)
                        }
                        isDraggingSlider = false
                    },
                    enabled = nowPlaying.durationMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val displayPos = if (isDraggingSlider && nowPlaying.durationMs > 0L) {
                        (sliderDragFraction * nowPlaying.durationMs).toLong()
                    } else positionMs
                    TnumText(
                        text = Formatters.durationSecCompact((displayPos / 1000L).toInt()),
                        style = VoltTypography.compactMetric,
                        color = palette.textSecondary
                    )
                    TnumText(
                        text = if (nowPlaying.durationMs > 0L) {
                            Formatters.durationSecCompact((nowPlaying.durationMs / 1000L).toInt())
                        } else "--:--",
                        style = VoltTypography.compactMetric,
                        color = palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // GIANT handlebar transport buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportCircleButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    size = 64.dp,
                    iconSize = 34.dp,
                    containerColor = palette.surfaceElevated,
                    iconTint = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPrev()
                    }
                )
                TransportCircleButton(
                    icon = if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (nowPlaying.isPlaying) "Пауза" else "Играть",
                    size = 80.dp,
                    iconSize = 44.dp,
                    containerColor = palette.accent,
                    iconTint = palette.onAccent,
                    borderColor = palette.accent,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPlayPause()
                    }
                )
                TransportCircleButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    size = 64.dp,
                    iconSize = 34.dp,
                    containerColor = palette.surfaceElevated,
                    iconTint = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onNext()
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick -10s / +10s seek pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OledCapsule(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSeekByDelta(-10_000L)
                    },
                    containerColor = palette.surfaceElevated
                ) {
                    Icon(Icons.Rounded.Replay10, "-10 сек", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                    TnumText("-10с", VoltTypography.compactMetric, color = palette.textPrimary)
                }
                OledCapsule(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSeekByDelta(+10_000L)
                    },
                    containerColor = palette.surfaceElevated
                ) {
                    Icon(Icons.Rounded.Forward10, "+10 сек", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                    TnumText("+10с", VoltTypography.compactMetric, color = palette.textPrimary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Glove-friendly media volume bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onToggleMute, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (nowPlaying.isMuted || nowPlaying.volumeLevel <= 0) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = "Без звука",
                        tint = if (nowPlaying.isMuted) palette.danger else musicTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAdjustVolume(-1)
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Remove, "Тише", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
                Slider(
                    value = nowPlaying.volumeLevel.toFloat(),
                    onValueChange = { onSetVolume(it.toInt()) },
                    valueRange = 0f..nowPlaying.maxVolume.coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = musicTint,
                        activeTrackColor = musicTint,
                        inactiveTrackColor = palette.border
                    ),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAdjustVolume(+1)
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Add, "Громче", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
            }

            // Player switcher when multiple media sessions are active
            if (nowPlaying.availableSessions.size > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    nowPlaying.availableSessions.forEach { sess ->
                        val active = sess.packageName == nowPlaying.packageName
                        OledCapsule(
                            onClick = { onSelectSession(sess.packageName) },
                            containerColor = if (active) musicTint.copy(alpha = 0.2f) else palette.surfaceElevated,
                            borderColor = if (active) musicTint else palette.border
                        ) {
                            if (sess.isPlaying) {
                                MiniEqualizerBars(color = if (active) musicTint else palette.accent)
                            }
                            Text(
                                text = sess.appLabel,
                                style = VoltTypography.labelMicro.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                                color = if (active) musicTint else palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniEqualizerBars(color: Color) {
    val transition = rememberInfiniteTransition(label = "eq")
    val b1 by transition.animateFloat(
        initialValue = 0.35f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.9f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(510, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.45f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(12.dp)
    ) {
        listOf(b1, b2, b3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((12f * frac).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun TransportCircleButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    iconSize: Dp,
    containerColor: Color,
    iconTint: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.size(size),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}
