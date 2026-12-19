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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.random.Random

private data class Snowflake(
    val baseX: Float,
    val startY: Float,
    val speed: Float,
    val radiusDp: Float,
    val driftAmp: Float,
    val driftFreq: Float,
    val alpha: Float
)

@Composable
fun SnowfallOverlay(
    modifier: Modifier = Modifier,
    count: Int = 34
) {
    val flakes = remember(count) {
        val rng = Random(2026)
        List(count) {
            Snowflake(
                baseX = rng.nextFloat(),
                startY = rng.nextFloat(),
                speed = 0.032f + rng.nextFloat() * 0.055f,
                radiusDp = 1.4f + rng.nextFloat() * 2.5f,
                driftAmp = 0.008f + rng.nextFloat() * 0.02f,
                driftFreq = 0.7f + rng.nextFloat() * 1.4f,
                alpha = 0.16f + rng.nextFloat() * 0.40f
            )
        }
    }

    var timeNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                timeNanos = now - start
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = timeNanos / 1_000_000_000f
        val w = size.width
        val h = size.height
        for (f in flakes) {
            val yFrac = (f.startY + t * f.speed) % 1.05f - 0.025f
            val xFrac = (f.baseX + sin(t * f.driftFreq + f.baseX * 12f) * f.driftAmp).coerceIn(-0.02f, 1.02f)
            drawCircle(
                color = Color(0xFFE0F2FE).copy(alpha = f.alpha),
                radius = f.radiusDp.dp.toPx(),
                center = Offset(xFrac * w, yFrac * h)
            )
        }
    }
}
