package xyz.x91m0n.volttrack.domain

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.random.Random

object YearWrappedCardGenerator {

    fun renderWrappedBitmap(
        year: Int,
        summary: RideAnalyticsSummary
    ): Bitmap {
        val w = 1080
        val h = 1920
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Deep winter midnight gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    Color.parseColor("#0B162C"),
                    Color.parseColor("#060A14"),
                    Color.parseColor("#181128")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Decorative snowflakes
        val rng = Random(year)
        val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(65) {
            val sx = rng.nextFloat() * w
            val sy = rng.nextFloat() * h
            val r = 2f + rng.nextFloat() * 5.5f
            snowPaint.color = Color.argb((35 + rng.nextInt(95)), 224, 242, 254)
            canvas.drawCircle(sx, sy, r, snowPaint)
        }

        val gold = Color.parseColor("#F5C451")
        val ice = Color.parseColor("#7DD3FC")

        // Outer subtle frame
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A3D5F")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(44f, 44f, w - 44f, h - 44f), 48f, 48f, borderPaint)

        // Top badge
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("VOLTTRACK · ИТОГИ ГОДА", w / 2f, 162f, badgePaint)

        val yearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                240f, 200f, 840f, 380f,
                gold, ice, Shader.TileMode.CLAMP
            )
            textSize = 188f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(year.toString(), w / 2f, 355f, yearPaint)

        // Archetype pill
        val archRect = RectF(100f, 415f, w - 100f, 565f)
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 13, 22, 40)
        }
        canvas.drawRoundRect(archRect, 32f, 32f, cardFill)
        val goldBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(165, 245, 196, 81)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(archRect, 32f, 32f, goldBorder)

        val archTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(summary.archetypeTitle, w / 2f, 482f, archTitlePaint)

        val archSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ice
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(summary.archetypeSubtitle.take(48), w / 2f, 532f, archSubPaint)

        // Hero Distance
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#93A8C7")
            textSize = 26f
            letterSpacing = 0.1f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("ВСЕГО ПРОЙДЕНО ЗА СЕЗОН", w / 2f, 678f, labelPaint)

        val distValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 136f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(String.format(Locale.US, "%.1f км", summary.totalDistanceKm), w / 2f, 812f, distValPaint)

        // 2x2 Grid of key metrics
        val stats = listOf(
            "ПОЕЗДОК" to "${summary.rideCount}",
            "В ДВИЖЕНИИ" to Formatters.durationHms(summary.totalMovingMs),
            "МАКС. СКОРОСТЬ" to "${Formatters.speedInt(summary.maxSpeedKmh)} км/ч",
            "ДАЛЬНЯЯ ПОЕЗДКА" to String.format(Locale.US, "%.1f км", summary.longestRideKm)
        )
        val cellW = (w - 160f - 28f) / 2f
        val cellH = 195f
        stats.forEachIndexed { idx, (label, value) ->
            val col = idx % 2
            val row = idx / 2
            val left = 80f + col * (cellW + 28f)
            val top = 885f + row * (cellH + 28f)
            val rect = RectF(left, top, left + cellW, top + cellH)
            canvas.drawRoundRect(rect, 28f, 28f, cardFill)
            canvas.drawRoundRect(rect, 28f, 28f, borderPaint)

            val lP = Paint(labelPaint).apply { textSize = 22f }
            canvas.drawText(label, rect.centerX(), top + 64f, lP)

            val vP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 54f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(value, rect.centerX(), top + 138f, vP)
        }

        // Coldest / Warmest / Elevation line
        val extParts = buildList {
            summary.coldestTempC?.let { add("Мин ${it.toInt()}°C") }
            summary.warmestTempC?.let { add("Макс ${it.toInt()}°C") }
            if (summary.totalElevationGainM >= 1.0) add("Набор +${summary.totalElevationGainM.toInt()} м")
            if (summary.bestStreakDays >= 2) add("Серия ${summary.bestStreakDays} дн")
        }
        if (extParts.isNotEmpty()) {
            val extPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ice
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(extParts.joinToString("  ·  "), w / 2f, 1396f, extPaint)
        }

        // Top Track Spotlight
        val topSong = summary.topTracks.firstOrNull()
        if (topSong != null) {
            val songBox = RectF(80f, 1460f, w - 80f, 1690f)
            canvas.drawRoundRect(songBox, 30f, 30f, cardFill)
            canvas.drawRoundRect(songBox, 30f, 30f, borderPaint)

            val sLabel = Paint(labelPaint).apply {
                textSize = 24f
                color = gold
            }
            canvas.drawText("ГЛАВНЫЙ ТРЕК ГОДА  ♪", w / 2f, 1525f, sLabel)

            val sTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 46f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(topSong.title.take(28), w / 2f, 1598f, sTitle)

            val sArtist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = 30f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "${topSong.artist.ifBlank { "Локальный плеер" }} · ${topSong.playCount}× за сезон",
                w / 2f,
                1650f,
                sArtist
            )
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#93A8C7")
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("С Новым годом! Впереди ещё больше километров ❄", w / 2f, 1816f, footerPaint)

        return bitmap
    }

    fun shareWrappedCard(
        context: Context,
        year: Int,
        summary: RideAnalyticsSummary
    ) {
        val bmp = renderWrappedBitmap(year, summary)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "volttrack_wrapped_$year.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Поделиться итогами $year").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
