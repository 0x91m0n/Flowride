package xyz.x91m0n.volttrack.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import xyz.x91m0n.volttrack.ui.theme.LocalVoltPalette
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class DashStyle(val id: String, val label: String) {
    ARC_SPORT("arc_sport", "Спорт Дуга"),
    NEON_PRISM("neon_prism", "Неон Призма"),
    ANALOG_DIAL("analog_dial", "Стрелка"),
    MINIMAL_DIGITS("minimal_digits", "Цифры OLED");

    fun next(): DashStyle {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromId(id: String?): DashStyle =
            entries.firstOrNull { it.id == id } ?: ARC_SPORT
    }
}

private val PrismColors = listOf(
    Color(0xFFFF2E93),
    Color(0xFF9B5DE5),
    Color(0xFF00BBF9),
    Color(0xFF00F5D4),
    Color(0xFFFEE440),
    Color(0xFFFF595E),
    Color(0xFFFF2E93)
)

@Composable
fun SpeedometerDisplay(
    speedKmh: Float,
    maxSpeedKmh: Float,
    accelMs2: Float,
    style: DashStyle,
    isOverSpeedWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val safeMax = maxSpeedKmh.coerceIn(25f, 120f)
    val animatedSpeed by animateFloatAsState(
        targetValue = speedKmh.coerceAtLeast(0f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "gaugeSpeed"
    )
    val frac = (animatedSpeed / safeMax).coerceIn(0f, 1f)

    when (style) {
        DashStyle.ARC_SPORT -> ArcSportGauge(animatedSpeed, safeMax, frac, accelMs2, isOverSpeedWarning, modifier)
        DashStyle.NEON_PRISM -> NeonPrismGauge(animatedSpeed, safeMax, frac, isOverSpeedWarning, modifier)
        DashStyle.ANALOG_DIAL -> AnalogDialGauge(animatedSpeed, safeMax, frac, isOverSpeedWarning, modifier)
        DashStyle.MINIMAL_DIGITS -> MinimalDigitsGauge(animatedSpeed, frac, isOverSpeedWarning, modifier)
    }
}

@Composable
private fun ArcSportGauge(
    speedKmh: Float,
    maxSpeedKmh: Float,
    fraction: Float,
    accelMs2: Float,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    val activeColor by animateColorAsState(
        targetValue = when {
            isWarning -> palette.danger
            speedKmh < 1.8f -> palette.textPrimary
            else -> Color(SpeedGradientBuilder.speedToColorInt(speedKmh))
        },
        label = "arcColor"
    )

    Box(
        modifier = modifier
            .sizeIn(maxWidth = 344.dp, maxHeight = 344.dp)
            .fillMaxWidth(0.92f)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 18.dp.toPx()
            val inset = strokeW * 1.15f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 150f
            val sweepTotal = 240f
            val center = Offset(size.width / 2f, size.height / 2f)
            val tickOuter = arcSize.width / 2f - strokeW * 0.9f

            // Background track
            drawArc(
                color = Color(0xFF1A1F2B),
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )

            // Redline zone (last 18%)
            drawArc(
                color = palette.danger.copy(alpha = 0.28f),
                startAngle = startAngle + sweepTotal * 0.82f,
                sweepAngle = sweepTotal * 0.18f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
            )

            // Active gradient arc
            if (fraction > 0.005f) {
                val gradient = Brush.sweepGradient(
                    0f to Color(0xFF00E5FF),
                    0.4f to palette.accent,
                    0.75f to Color(0xFFF59E0B),
                    1f to Color(0xFFEF4444)
                )
                drawArc(
                    brush = if (isWarning) Brush.linearGradient(listOf(palette.danger, Color(0xFFFF6B6B))) else gradient,
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Glowing tip dot
                val tipRad = ((startAngle + sweepTotal * fraction) * PI / 180.0)
                val r = arcSize.width / 2f
                val tip = Offset(
                    center.x + (r * cos(tipRad)).toFloat(),
                    center.y + (r * sin(tipRad)).toFloat()
                )
                drawCircle(color = activeColor.copy(alpha = 0.35f), radius = strokeW * 1.15f, center = tip)
                drawCircle(color = Color.White, radius = strokeW * 0.35f, center = tip)
            }

            // Inner tick marks
            val tickCount = 24
            for (i in 0..tickCount) {
                val t = i.toFloat() / tickCount
                val angleRad = ((startAngle + sweepTotal * t) * PI / 180.0)
                val major = i % 4 == 0
                val innerR = tickOuter - (if (major) 12.dp.toPx() else 6.dp.toPx())
                val start = Offset(center.x + (innerR * cos(angleRad)).toFloat(), center.y + (innerR * sin(angleRad)).toFloat())
                val end = Offset(center.x + (tickOuter * cos(angleRad)).toFloat(), center.y + (tickOuter * sin(angleRad)).toFloat())
                drawLine(
                    color = when {
                        t <= fraction -> activeColor
                        t >= 0.82f -> palette.danger.copy(alpha = 0.55f)
                        else -> Color(0xFF333B4D)
                    },
                    start = start,
                    end = end,
                    strokeWidth = if (major) 3.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TnumText(
                text = Formatters.speedKmh(speedKmh),
                style = VoltTypography.dashSpeed.copy(fontSize = 80.sp, lineHeight = 80.sp),
                color = if (isWarning) palette.danger else Color.White
            )
            Text(
                text = "КМ/Ч · MAX ${maxSpeedKmh.roundToInt()}",
                style = VoltTypography.labelMicro.copy(fontSize = 12.sp, letterSpacing = 1.8.sp),
                color = if (isWarning) palette.danger else palette.textSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            TnumText(
                text = String.format("%+.1f м/с²", accelMs2),
                style = VoltTypography.compactMetric.copy(fontWeight = FontWeight.SemiBold),
                color = when {
                    accelMs2 > 0.3f -> palette.success
                    accelMs2 < -0.3f -> palette.warning
                    else -> palette.textSecondary
                }
            )
        }
    }
}

@Composable
private fun NeonPrismGauge(
    speedKmh: Float,
    maxSpeedKmh: Float,
    fraction: Float,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    Box(
        modifier = modifier
            .sizeIn(maxWidth = 348.dp, maxHeight = 348.dp)
            .fillMaxWidth(0.93f)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 20.dp.toPx()
            val inset = 28.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 140f
            val sweepTotal = 260f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Subtle dark outer halo ring
            drawCircle(
                brush = Brush.sweepGradient(PrismColors),
                radius = size.minDimension / 2f - 6.dp.toPx(),
                center = center,
                alpha = 0.25f,
                style = Stroke(width = 3.dp.toPx())
            )

            // Segmented ghost ring
            val segments = 26
            val segGap = 2.6f
            val segSweep = (sweepTotal - segGap * (segments - 1)) / segments
            val filledCount = (segments * fraction).roundToInt()
            for (i in 0 until segments) {
                val a = startAngle + i * (segSweep + segGap)
                val color = PrismColors[(i * (PrismColors.size - 1)) / segments]
                val active = i < filledCount
                drawArc(
                    color = if (active) color else Color(0xFF1D1D2C),
                    startAngle = a,
                    sweepAngle = segSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                )
                if (active) {
                    drawArc(
                        color = color.copy(alpha = 0.30f),
                        startAngle = a,
                        sweepAngle = segSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW * 1.9f, cap = StrokeCap.Butt)
                    )
                }
            }

            // Inner glowing progress arc
            if (fraction > 0.01f) {
                val innerInset = inset + 24.dp.toPx()
                val innerSize = Size(size.width - innerInset * 2f, size.height - innerInset * 2f)
                drawArc(
                    brush = Brush.sweepGradient(PrismColors),
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * fraction,
                    useCenter = false,
                    topLeft = Offset(innerInset, innerInset),
                    size = innerSize,
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "★ PRISM ★",
                style = VoltTypography.labelMicro.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp
                ),
                color = if (isWarning) palette.danger else Color(0xFFFF2E93)
            )
            Text(
                text = Formatters.speedKmh(speedKmh),
                style = VoltTypography.dashSpeed.copy(
                    fontSize = 82.sp,
                    lineHeight = 82.sp,
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFFF2E93), Color(0xFF00F5D4), Color(0xFFFEE440))
                    ),
                    fontFeatureSettings = "tnum"
                )
            )
            Text(
                text = "КМ/Ч · MAX ${maxSpeedKmh.roundToInt()}",
                style = VoltTypography.labelMicro.copy(letterSpacing = 1.6.sp),
                color = if (isWarning) palette.danger else Color(0xFF00BBF9)
            )
        }
    }
}

@Composable
private fun AnalogDialGauge(
    speedKmh: Float,
    maxSpeedKmh: Float,
    fraction: Float,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    Box(
        modifier = modifier
            .sizeIn(maxWidth = 348.dp, maxHeight = 348.dp)
            .fillMaxWidth(0.93f)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - 10.dp.toPx()
            val startAngle = 135f
            val sweepTotal = 270f

            // Dial face
            drawCircle(color = Color(0xFF0B0E14), radius = radius, center = center)
            drawCircle(
                color = if (isWarning) palette.danger else Color(0xFF2B3242),
                radius = radius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )

            // Redline arc
            val arcInset = 18.dp.toPx()
            val arcSize = Size(radius * 2f - arcInset * 2f, radius * 2f - arcInset * 2f)
            val arcTopLeft = Offset(center.x - arcSize.width / 2f, center.y - arcSize.height / 2f)
            drawArc(
                color = palette.danger.copy(alpha = 0.7f),
                startAngle = startAngle + sweepTotal * 0.8f,
                sweepAngle = sweepTotal * 0.2f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Butt)
            )

            // Tick marks & numeric labels
            val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#CBD5E1")
                textSize = 13.dp.toPx()
                textAlign = android.graphics.Paint.Align.CENTER
                isFakeBoldText = true
            }
            val majorStep = when {
                maxSpeedKmh <= 45f -> 5
                maxSpeedKmh <= 80f -> 10
                else -> 20
            }
            val tickTotal = (maxSpeedKmh / (majorStep / 2f)).roundToInt().coerceAtLeast(10)
            for (i in 0..tickTotal) {
                val t = i.toFloat() / tickTotal
                val value = t * maxSpeedKmh
                val angleDeg = startAngle + sweepTotal * t
                val rad = angleDeg * PI / 180.0
                val isMajor = i % 2 == 0
                val outerR = radius - 14.dp.toPx()
                val innerR = outerR - if (isMajor) 14.dp.toPx() else 7.dp.toPx()
                drawLine(
                    color = if (t >= 0.8f) palette.danger else Color(0xFF94A3B8),
                    start = Offset(center.x + (innerR * cos(rad)).toFloat(), center.y + (innerR * sin(rad)).toFloat()),
                    end = Offset(center.x + (outerR * cos(rad)).toFloat(), center.y + (outerR * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 3.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                if (isMajor) {
                    val textR = innerR - 14.dp.toPx()
                    val tx = center.x + (textR * cos(rad)).toFloat()
                    val ty = center.y + (textR * sin(rad)).toFloat() + 4.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(value.roundToInt().toString(), tx, ty, labelPaint)
                }
            }

            // Rotating needle
            val needleAngle = startAngle + sweepTotal * fraction
            rotate(degrees = needleAngle, pivot = center) {
                drawLine(
                    color = if (isWarning) palette.danger else palette.accent,
                    start = Offset(center.x - 16.dp.toPx(), center.y),
                    end = Offset(center.x + radius - 26.dp.toPx(), center.y),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(color = Color(0xFF1E2433), radius = 14.dp.toPx(), center = center)
            drawCircle(color = palette.accent, radius = 6.dp.toPx(), center = center)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(width = 120.dp, height = 74.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            TnumText(
                text = Formatters.speedKmh(speedKmh),
                style = VoltTypography.cardMetric.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                color = if (isWarning) palette.danger else Color.White
            )
            Text(
                text = "КМ/Ч",
                style = VoltTypography.labelMicro,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun MinimalDigitsGauge(
    speedKmh: Float,
    fraction: Float,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalVoltPalette.current
    val speedColor by animateColorAsState(
        targetValue = when {
            isWarning -> palette.danger
            speedKmh < 1.8f -> palette.textPrimary
            else -> Color(SpeedGradientBuilder.speedToColorInt(speedKmh))
        },
        label = "minimalSpeedColor"
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TnumText(
            text = Formatters.speedKmh(speedKmh),
            style = VoltTypography.dashSpeed.copy(fontSize = 124.sp, lineHeight = 124.sp),
            color = speedColor
        )
        Text(
            text = "КМ/Ч",
            style = VoltTypography.labelMicro.copy(fontSize = 14.sp, letterSpacing = 3.sp),
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .background(speedColor)
            )
        }
    }
}
