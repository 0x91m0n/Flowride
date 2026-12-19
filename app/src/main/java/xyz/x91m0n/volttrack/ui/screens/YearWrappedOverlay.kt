package xyz.x91m0n.volttrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.x91m0n.volttrack.domain.Formatters
import xyz.x91m0n.volttrack.domain.RideAnalyticsSummary
import xyz.x91m0n.volttrack.ui.components.SnowfallOverlay
import xyz.x91m0n.volttrack.ui.theme.OledActionButton
import xyz.x91m0n.volttrack.ui.theme.OledCard
import xyz.x91m0n.volttrack.ui.theme.TnumText
import xyz.x91m0n.volttrack.ui.theme.VoltMaterialTypography
import xyz.x91m0n.volttrack.ui.theme.VoltTypography
import java.util.Locale

private val GoldAccent = Color(0xFFF5C451)
private val IceAccent = Color(0xFF7DD3FC)

@Composable
fun YearWrappedOverlay(
    year: Int,
    summary: RideAnalyticsSummary,
    onSharePng: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalSlides = 6
    var slideIdx by remember { mutableIntStateOf(0) }

    val slideBrush = when (slideIdx) {
        0 -> Brush.verticalGradient(listOf(Color(0xFF0E1D3B), Color(0xFF050912)))
        1 -> Brush.verticalGradient(listOf(Color(0xFF0A2233), Color(0xFF060A14)))
        2 -> Brush.verticalGradient(listOf(Color(0xFF231338), Color(0xFF060A14)))
        3 -> Brush.verticalGradient(listOf(Color(0xFF1E1A0E), Color(0xFF07090F)))
        4 -> Brush.verticalGradient(listOf(Color(0xFF0D2330), Color(0xFF070A12)))
        else -> Brush.verticalGradient(listOf(Color(0xFF14223D), Color(0xFF1E132F)))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(slideBrush)
    ) {
        SnowfallOverlay(count = 40)

        // Left / Right tap zones for effortless Spotify-style navigation
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (slideIdx > 0) slideIdx--
                    }
            )
            Box(
                modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (slideIdx < totalSlides - 1) slideIdx++
                    }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top progress bars + close
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    repeat(totalSlides) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when {
                                        idx <= slideIdx -> GoldAccent
                                        else -> Color.White.copy(alpha = 0.22f)
                                    }
                                )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VOLTTRACK · ИТОГИ $year",
                        style = VoltTypography.labelMicro.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.8.sp
                        ),
                        color = GoldAccent
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, "Закрыть", tint = Color.White)
                    }
                }
            }

            // Slide center content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                when (slideIdx) {
                    0 -> IntroSlide(year, summary.usedMockFallback)
                    1 -> DistanceSlide(summary)
                    2 -> MusicSlide(summary)
                    3 -> SpeedRecordsSlide(summary)
                    4 -> WeatherRhythmSlide(summary)
                    else -> ArchetypeFinalSlide(year, summary, onSharePng)
                }
            }

            // Bottom hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (slideIdx > 0) "← Назад" else "",
                    style = VoltTypography.labelMicro,
                    color = Color.White.copy(alpha = 0.55f)
                )
                TnumText(
                    text = "${slideIdx + 1} / $totalSlides",
                    style = VoltTypography.labelMicro,
                    color = Color.White.copy(alpha = 0.65f)
                )
                Text(
                    text = if (slideIdx < totalSlides - 1) "Дальше →" else "С Новым годом ❄",
                    style = VoltTypography.labelMicro,
                    color = GoldAccent.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun IntroSlide(year: Int, usedMockFallback: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.AcUnit, null, tint = IceAccent, modifier = Modifier.size(56.dp))
        Text(
            text = "ТВОЙ СЕЗОН",
            style = VoltTypography.labelMicro.copy(fontSize = 14.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold),
            color = IceAccent
        )
        Text(
            text = year.toString(),
            style = VoltTypography.dashSpeed.copy(
                fontSize = 96.sp,
                lineHeight = 96.sp,
                brush = Brush.linearGradient(listOf(GoldAccent, IceAccent))
            )
        )
        Text(
            text = "Давай вспомним километры, скорость, музыку и погоду, которые сделали этот год твоим.",
            style = VoltMaterialTypography.bodyLarge,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center
        )
        if (usedMockFallback) {
            Text(
                text = "(Показано превью с учётом тестовых заездов)",
                style = VoltTypography.labelMicro,
                color = GoldAccent.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun DistanceSlide(summary: RideAnalyticsSummary) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("ПРОЙДЕНО ЗА ГОД", style = VoltTypography.labelMicro.copy(letterSpacing = 2.4.sp), color = IceAccent)
        TnumText(
            text = String.format(Locale.US, "%.1f км", summary.totalDistanceKm),
            style = VoltTypography.dashSpeed.copy(fontSize = 68.sp, lineHeight = 72.sp),
            color = GoldAccent
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            WrappedStatPill("Поездок", "${summary.rideCount}")
            WrappedStatPill("В пути", Formatters.durationHms(summary.totalMovingMs))
            WrappedStatPill("Набор", "+${summary.totalElevationGainM.toInt()} м")
        }

        // Monthly mini bars
        val maxMonth = (summary.monthlyKm.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val labels = listOf("Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д")
        OledCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = Color(0xFF0A1224).copy(alpha = 0.78f),
            borderColor = Color(0xFF24385C)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                summary.monthlyKm.forEachIndexed { idx, km ->
                    val frac = (km / maxMonth).coerceIn(0.06f, 1f)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 12.dp, height = (68f * frac).dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (km > 0f) GoldAccent else Color.White.copy(alpha = 0.14f))
                        )
                        Text(labels[idx], style = VoltTypography.labelMicro.copy(fontSize = 9.sp), color = Color.White.copy(alpha = 0.65f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicSlide(summary: RideAnalyticsSummary) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = GoldAccent, modifier = Modifier.size(48.dp))
        Text("САУНДТРЕК ТВОИХ ПОЕЗДОК", style = VoltTypography.labelMicro.copy(letterSpacing = 2.sp), color = IceAccent)
        if (summary.topTracks.isEmpty()) {
            Text(
                text = "В следующем сезоне включи локальный плеер — мы соберём твой главный чарт года!",
                style = VoltMaterialTypography.bodyLarge,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
        } else {
            val hero = summary.topTracks.first()
            Text(
                text = hero.title,
                style = VoltTypography.heroMetric.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${hero.artist.ifBlank { "Локальный плеер" }} · ${hero.playCount}× · ${Formatters.durationSecCompact(hero.totalListenedSec)}",
                style = VoltMaterialTypography.bodyMedium,
                color = GoldAccent
            )
            Spacer(modifier = Modifier.height(6.dp))
            OledCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = Color(0xFF140D26).copy(alpha = 0.8f),
                borderColor = Color(0xFF3E296B)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.topTracks.forEachIndexed { i, tr ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${i + 1}. ${tr.title}${if (tr.artist.isNotBlank()) " — ${tr.artist}" else ""}",
                                style = VoltMaterialTypography.bodyMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            TnumText("${tr.playCount}×", VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold), color = GoldAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedRecordsSlide(summary: RideAnalyticsSummary) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(Icons.Rounded.Speed, null, tint = GoldAccent, modifier = Modifier.size(48.dp))
        Text("РЕКОРД СКОРОСТИ", style = VoltTypography.labelMicro.copy(letterSpacing = 2.4.sp), color = IceAccent)
        TnumText(
            text = "${Formatters.speedKmh(summary.maxSpeedKmh)} км/ч",
            style = VoltTypography.dashSpeed.copy(fontSize = 60.sp, lineHeight = 64.sp),
            color = GoldAccent
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WrappedStatPill("Средняя", "${Formatters.speedKmh(summary.avgMovingSpeedKmh)} км/ч")
            WrappedStatPill("Дальняя", String.format(Locale.US, "%.1f км", summary.longestRideKm))
            WrappedStatPill("Серия", "${summary.bestStreakDays} дн")
        }
        summary.avgHeartRateBpm?.let { hr ->
            OledCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = Color(0xFF1F141A).copy(alpha = 0.8f),
                borderColor = Color(0xFF5A2538)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Пульс за сезон", style = VoltMaterialTypography.bodyLarge, color = Color.White)
                    TnumText(
                        "ср $hr${summary.maxHeartRateBpm?.let { " / пик $it" } ?: ""} bpm",
                        VoltTypography.compactMetric.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFFB7185)
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherRhythmSlide(summary: RideAnalyticsSummary) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("ПОГОДА И РИТМ НЕДЕЛИ", style = VoltTypography.labelMicro.copy(letterSpacing = 2.sp), color = IceAccent)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WrappedStatPill("Холоднее", summary.coldestTempC?.let { "${it.toInt()}°C" } ?: "—")
            WrappedStatPill("Теплее", summary.warmestTempC?.let { "${it.toInt()}°C" } ?: "—")
            WrappedStatPill("Ср. заезд", String.format(Locale.US, "%.1f км", summary.avgRideDistanceKm))
        }

        val days = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
        val maxDay = (summary.weekdayKm.maxOrNull() ?: 1f).coerceAtLeast(1f)
        OledCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = Color(0xFF0A1624).copy(alpha = 0.82f),
            borderColor = Color(0xFF23425E)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                summary.weekdayKm.forEachIndexed { idx, km ->
                    val frac = (km / maxDay).coerceIn(0.08f, 1f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(width = 24.dp, height = (72f * frac).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (km > 0f) IceAccent else Color.White.copy(alpha = 0.14f))
                        )
                        Text(days[idx], style = VoltTypography.labelMicro, color = Color.White.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchetypeFinalSlide(
    year: Int,
    summary: RideAnalyticsSummary,
    onSharePng: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(Icons.Rounded.AutoAwesome, null, tint = GoldAccent, modifier = Modifier.size(54.dp))
        Text("ТВОЙ СТИЛЬ $year", style = VoltTypography.labelMicro.copy(letterSpacing = 2.4.sp), color = IceAccent)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0D1628).copy(alpha = 0.85f))
                .border(1.5.dp, GoldAccent.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = summary.archetypeTitle,
                    style = VoltTypography.heroMetric.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                    color = GoldAccent,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = summary.archetypeSubtitle,
                    style = VoltMaterialTypography.bodyLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OledActionButton(
            text = "Поделиться итогами $year (PNG)",
            icon = Icons.Rounded.Image,
            containerColor = GoldAccent,
            contentColor = Color(0xFF0A0E17),
            borderColor = GoldAccent,
            onClick = onSharePng,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 52.dp
        )
    }
}

@Composable
private fun WrappedStatPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TnumText(
            text = value,
            style = VoltTypography.cardMetric.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Text(
            text = label.uppercase(),
            style = VoltTypography.labelMicro,
            color = Color.White.copy(alpha = 0.65f)
        )
    }
}
