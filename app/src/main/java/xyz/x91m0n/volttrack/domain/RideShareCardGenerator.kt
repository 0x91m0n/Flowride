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
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.cos

object RideShareCardGenerator {

    fun renderCardBitmap(
        ride: RideEntity,
        points: List<LiveTrackPoint>,
        trackPlays: List<RideTrackPlayEntity>,
        accentColorInt: Int
    ): Bitmap {
        val w = 1080
        val h = 1350
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Deep OLED background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                Color.parseColor("#0A0C12"),
                Color.parseColor("#040507"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Subtle outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#232836")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(28f, 28f, w - 28f, h - 28f), 40f, 40f, borderPaint)

        // Accent top bar
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColorInt }
        canvas.drawRoundRect(RectF(64f, 68f, 168f, 78f), 5f, 5f, accentPaint)

        // Header text
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        canvas.drawText("VOLTTRACK", 186f, 82f, brandPaint)

        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9BA3B4")
            textSize = 28f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(Formatters.dateTimeShort(ride.startedAtMs), w - 64f, 82f, datePaint)

        val titleText = ride.title.ifBlank {
            if (ride.isMock) "Тестовая поездка" else "Электросамокат · Поездка"
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(titleText.take(28), 64f, 152f, titlePaint)

        if (ride.weatherTempC != null) {
            val wText = "${ride.weatherTempC.toInt()}°C${ride.weatherLabel?.let { " · $it" } ?: ""}"
            val wPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7DD3FC")
                textSize = 26f
            }
            canvas.drawText(wText, 64f, 194f, wPaint)
        }

        // Route panel
        val mapBox = RectF(64f, 224f, w - 64f, 800f)
        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F131B")
        }
        canvas.drawRoundRect(mapBox, 32f, 32f, panelPaint)
        canvas.drawRoundRect(mapBox, 32f, 32f, borderPaint)

        // Subtle grid lines inside route panel
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#181E2B")
            strokeWidth = 2f
        }
        for (i in 1..4) {
            val gx = mapBox.left + mapBox.width() * i / 5f
            val gy = mapBox.top + mapBox.height() * i / 5f
            canvas.drawLine(gx, mapBox.top, gx, mapBox.bottom, gridPaint)
            canvas.drawLine(mapBox.left, gy, mapBox.right, gy, gridPaint)
        }

        if (points.size >= 2) {
            val minLat = points.minOf { it.latitude }
            val maxLat = points.maxOf { it.latitude }
            val minLng = points.minOf { it.longitude }
            val maxLng = points.maxOf { it.longitude }
            val midLat = (minLat + maxLat) / 2.0
            val lngScale = cos(Math.toRadians(midLat)).coerceAtLeast(0.2)

            val spanX = ((maxLng - minLng) * lngScale).coerceAtLeast(0.0005)
            val spanY = (maxLat - minLat).coerceAtLeast(0.0005)
            val innerPad = 64f
            val availW = mapBox.width() - innerPad * 2f
            val availH = mapBox.height() - innerPad * 2f
            val scale = minOf(availW / spanX.toFloat(), availH / spanY.toFloat())
            val drawW = spanX.toFloat() * scale
            val drawH = spanY.toFloat() * scale
            val offsetX = mapBox.left + (mapBox.width() - drawW) / 2f
            val offsetY = mapBox.top + (mapBox.height() - drawH) / 2f

            fun toX(lng: Double) = offsetX + ((lng - minLng) * lngScale).toFloat() * scale
            fun toY(lat: Double) = offsetY + drawH - ((lat - minLat).toFloat() * scale)

            // Dark casing stroke
            val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#040507")
                style = Paint.Style.STROKE
                strokeWidth = 18f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (i in 1 until points.size) {
                val a = points[i - 1]
                val b = points[i]
                canvas.drawLine(toX(a.longitude), toY(a.latitude), toX(b.longitude), toY(b.latitude), casingPaint)
            }

            // Speed-gradient track segments
            val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (i in 1 until points.size) {
                val a = points[i - 1]
                val b = points[i]
                segPaint.color = SpeedGradientBuilder.speedToColorInt(b.smoothedSpeedKmh)
                canvas.drawLine(toX(a.longitude), toY(a.latitude), toX(b.longitude), toY(b.latitude), segPaint)
            }

            // Start & Finish markers
            val start = points.first()
            val end = points.last()
            val startPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#22C55E") }
            val endPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EF4444") }
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 4f
            }
            canvas.drawCircle(toX(start.longitude), toY(start.latitude), 13f, startPaint)
            canvas.drawCircle(toX(start.longitude), toY(start.latitude), 13f, ringPaint)
            canvas.drawCircle(toX(end.longitude), toY(end.latitude), 13f, endPaint)
            canvas.drawCircle(toX(end.longitude), toY(end.latitude), 13f, ringPaint)
        } else {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B7280")
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Нет GPS точек маршрута", mapBox.centerX(), mapBox.centerY(), emptyPaint)
        }

        // Big primary metrics row
        val heroLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8B95A7")
            textSize = 24f
            letterSpacing = 0.08f
        }
        val heroValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            textSize = 96f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("ДИСТАНЦИЯ", 64f, 876f, heroLabelPaint)
        canvas.drawText("${Formatters.distanceKm(ride.distanceMeters)} км", 64f, 968f, heroValPaint)

        // Secondary metrics grid
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111520") }
        val cellW = (w - 128f - 32f) / 3f
        val cellH = 136f
        val rowY1 = 1018f
        val stats = listOf(
            Triple("ВРЕМЯ В ПУТИ", Formatters.durationHms(ride.movingDurationMs), Color.WHITE),
            Triple("МАКС. СКОРОСТЬ", "${Formatters.speedKmh(ride.maxSpeedKmh)} км/ч", Color.parseColor("#F59E0B")),
            Triple("СРЕДНЯЯ", "${Formatters.speedKmh(ride.movingAvgSpeedKmh)} км/ч", Color.WHITE)
        )
        stats.forEachIndexed { idx, (label, value, color) ->
            val left = 64f + idx * (cellW + 16f)
            val rect = RectF(left, rowY1, left + cellW, rowY1 + cellH)
            canvas.drawRoundRect(rect, 22f, 22f, cardPaint)
            canvas.drawRoundRect(rect, 22f, 22f, borderPaint)
            canvas.drawText(label, left + 22f, rowY1 + 46f, heroLabelPaint.apply { textSize = 18f })
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = 40f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(value, left + 22f, rowY1 + 102f, vPaint)
        }

        // Bottom metadata bar (elevation, heart rate, soundtrack)
        val bottomParts = buildList {
            if (ride.elevationGainMeters > 1.0 || ride.elevationLossMeters > 1.0) {
                add("Рельеф +${ride.elevationGainMeters.toInt()}/-${ride.elevationLossMeters.toInt()} м")
            }
            if (ride.avgHeartRateBpm != null) {
                add("Пульс ${ride.avgHeartRateBpm}${ride.maxHeartRateBpm?.let { "/$it" } ?: ""} bpm")
            }
            if (ride.whPerKm != null) {
                add(String.format(Locale.US, "%.1f Вт·ч/км", ride.whPerKm))
            }
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 26f
        }
        if (bottomParts.isNotEmpty()) {
            canvas.drawText(bottomParts.joinToString("   ·   "), 64f, 1222f, footerPaint)
        }
        val firstSong = trackPlays.firstOrNull()
        if (firstSong != null) {
            val songPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val songText = "♪ ${firstSong.title}${if (firstSong.artist.isNotBlank()) " — ${firstSong.artist}" else ""}"
            canvas.drawText(songText.take(46), 64f, 1278f, songPaint)
        } else {
            val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4B5563")
                textSize = 22f
            }
            canvas.drawText("Записано с VoltTrack", 64f, 1278f, creditPaint)
        }

        return bitmap
    }

    fun shareRideCard(
        context: Context,
        ride: RideEntity,
        points: List<LiveTrackPoint>,
        trackPlays: List<RideTrackPlayEntity>,
        accentColorInt: Int
    ) {
        val bmp = renderCardBitmap(ride, points, trackPlays, accentColorInt)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "volttrack_card_${ride.id}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Поделиться карточкой поездки").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
