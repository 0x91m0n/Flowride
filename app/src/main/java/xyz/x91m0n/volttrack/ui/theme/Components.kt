package xyz.x91m0n.volttrack.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun OledCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = LocalVoltPalette.current.surface,
    borderColor: Color = LocalVoltPalette.current.border,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val clickableMod = if (onClick != null) {
        Modifier.clip(shape).clickable(onClick = onClick)
    } else {
        Modifier.clip(shape)
    }
    Box(
        modifier = modifier
            .then(clickableMod)
            .background(containerColor, shape)
            .border(1.dp, borderColor, shape),
        content = content
    )
}

@Composable
fun OledCapsule(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalVoltPalette.current.surface.copy(alpha = 0.92f),
    borderColor: Color = LocalVoltPalette.current.border,
    padding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val palette = LocalVoltPalette.current
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = palette.textPrimary,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor),
        onClick = onClick ?: {},
        enabled = onClick != null
    ) {
        Row(
            modifier = Modifier.padding(padding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

@Composable
fun OledIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    containerColor: Color = LocalVoltPalette.current.surface.copy(alpha = 0.92f),
    borderColor: Color = LocalVoltPalette.current.border,
    iconTint: Color = LocalVoltPalette.current.textPrimary
) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = containerColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor),
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
fun TnumText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalVoltPalette.current.textPrimary,
    maxLines: Int = 1
) {
    Text(
        text = text,
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
fun MetricColumn(
    label: String,
    value: String,
    unit: String? = null,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = VoltTypography.cardMetric,
    valueColor: Color = LocalVoltPalette.current.textPrimary,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    val palette = LocalVoltPalette.current
    Column(modifier = modifier, horizontalAlignment = alignment) {
        Text(
            text = label.uppercase(),
            style = VoltTypography.labelMicro,
            color = palette.textSecondary,
            maxLines = 1
        )
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TnumText(text = value, style = valueStyle, color = valueColor)
            if (unit != null) {
                Text(
                    text = unit,
                    style = VoltTypography.labelMicro.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
    }
}

@Composable
fun OledActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = LocalVoltPalette.current.accent,
    contentColor: Color = LocalVoltPalette.current.onAccent,
    borderColor: Color = containerColor,
    minHeight: Dp = 46.dp
) {
    Surface(
        modifier = modifier.defaultMinSize(minHeight = minHeight),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.size(7.dp))
            }
            Text(
                text = text,
                style = VoltMaterialTypography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Safety button requiring a continuous ~850ms press to finish a ride,
 * preventing accidental stops while riding in gloves or over bumps.
 */
@Composable
fun HoldToStopButton(
    text: String,
    icon: ImageVector,
    onConfirmedStop: () -> Unit,
    onShortTapHint: () -> Unit,
    modifier: Modifier = Modifier,
    holdDurationMs: Int = 850,
    minHeight: Dp = 46.dp
) {
    val palette = LocalVoltPalette.current
    val haptic = LocalHapticFeedback.current
    val progress = remember { Animatable(0f) }
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .height(minHeight)
            .clip(shape)
            .background(palette.danger.copy(alpha = 0.22f), shape)
            .border(1.dp, palette.danger.copy(alpha = 0.85f), shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        var completed = false
                        coroutineScope {
                            val animJob = launch {
                                progress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(holdDurationMs, easing = LinearEasing)
                                )
                                completed = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onConfirmedStop()
                            }
                            tryAwaitRelease()
                            if (!completed) {
                                animJob.cancel()
                                launch { progress.animateTo(0f, tween(140)) }
                                onShortTapHint()
                            } else {
                                launch { progress.snapTo(0f) }
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.value)
                    .fillMaxHeight()
                    .background(palette.danger)
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Box(modifier = Modifier.size(6.dp))
            Text(
                text = if (progress.value > 0.05f) "Держи…" else text,
                style = VoltMaterialTypography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
