package xyz.x91m0n.volttrack.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Dynamic speed lines and subtle acceleration/braking ambient edge glow for Dash Mode.
 * Quiet when stationary; wakes up smoothly above 20 km/h and intensifies toward 65+ km/h.
 */
@Composable
fun SpeedEffectsOverlay(
    speedKmh: Float,
    accelMs2: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val rays = remember {
        val rng = Random(77)
        List(26) { i ->
            val angleDeg = (i * 360f / 26f) + (rng.nextFloat() - 0.5f) * 8f
            Triple(Math.toRadians(angleDeg.toDouble()), rng.nextFloat(), 0.5f + rng.nextFloat() * 0.9f)
        }
    }

    val speedFactor = ((speedKmh - 18f) / 47f).coerceIn(0f, 1f)
    val accelGlow = ((accelMs2 - 0.6f) / 2.2f).coerceIn(0f, 0.45f)
    val brakeGlow = ((-accelMs2 - 0.6f) / 2.2f).coerceIn(0f, 0.55f)

    if (speedFactor <= 0.01f && accelGlow <= 0.01f && brakeGlow <= 0.01f) {
        return
    }

    var timeNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(speedFactor > 0.01f) {
        if (speedFactor <= 0.01f) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> timeNanos = now - start }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.maxDimension * 0.62f

        // Acceleration / braking edge vignette
        if (accelGlow > 0.02f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, accentColor.copy(alpha = accelGlow * 0.45f)),
                    center = Offset(cx, cy),
                    radius = maxR
                )
            )
        }
        if (brakeGlow > 0.02f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0xFFEF4444).copy(alpha = brakeGlow * 0.55f)),
                    center = Offset(cx, cy),
                    radius = maxR
                )
            )
        }

        // Radial warp speed lines around the outer periphery
        if (speedFactor > 0.02f) {
            val t = timeNanos / 1_000_000_000f
            val speedMult = 1.2f + speedFactor * 3.0f
            for ((angleRad, phase, lenScale) in rays) {
                val p = ((phase + t * speedMult * 0.65f) % 1f)
                val innerR = maxR * (0.42f + p * 0.52f)
                val rayLen = maxR * (0.08f + speedFactor * 0.14f) * lenScale
                val outerR = innerR + rayLen
                val cosA = cos(angleRad).toFloat()
                val sinA = sin(angleRad).toFloat()
                val alpha = (1f - kotlin.math.abs(p - 0.5f) * 2f).coerceIn(0f, 1f) * speedFactor * 0.34f
                drawLine(
                    color = accentColor.copy(alpha = alpha),
                    start = Offset(cx + cosA * innerR, cy + sinA * innerR),
                    end = Offset(cx + cosA * outerR, cy + sinA * outerR),
                    strokeWidth = (1.5f + speedFactor * 1.4f).dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
