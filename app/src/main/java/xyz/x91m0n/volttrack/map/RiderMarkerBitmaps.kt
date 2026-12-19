package xyz.x91m0n.volttrack.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

enum class RiderMarkerStyle(val id: String, val label: String) {
    SCOOTER("scooter", "Самокат"),
    BIKE("bike", "Велосипед"),
    ARROW("arrow", "Стрелка"),
    DOT("dot", "Точка"),
    CUSTOM("custom", "Своё фото");

    companion object {
        fun fromId(id: String?): RiderMarkerStyle =
            entries.firstOrNull { it.id == id } ?: SCOOTER
    }
}

object RiderMarkerBitmaps {
    fun createHeadingConeBitmap(accentColorInt: Int, sizePx: Int = 180): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = sizePx * 0.48f

        val r = Color.red(accentColorInt)
        val g = Color.green(accentColorInt)
        val b = Color.blue(accentColorInt)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(
                    Color.argb(135, r, g, b),
                    Color.argb(55, r, g, b),
                    Color.argb(0, r, g, b)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        // Draw a 62-degree cone pointing UP (North = 0 degrees rotation)
        val path = Path().apply {
            moveTo(cx, cy)
            val halfAngleRad = Math.toRadians(31.0)
            val leftX = cx - (radius * kotlin.math.sin(halfAngleRad)).toFloat()
            val rightX = cx + (radius * kotlin.math.sin(halfAngleRad)).toFloat()
            val topY = cy - (radius * kotlin.math.cos(halfAngleRad)).toFloat()
            lineTo(leftX, topY)
            quadTo(cx, cy - radius * 1.06f, rightX, topY)
            close()
        }
        canvas.drawPath(path, paint)
        return bitmap
    }

    fun createMusicPinBitmap(accentColorInt: Int, sizePx: Int = 72): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val r = sizePx * 0.42f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B0E14")
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.08f
        }
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.50f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawCircle(cx, cy, r, bgPaint)
        canvas.drawCircle(cx, cy, r, ringPaint)
        val textY = cy - (notePaint.descent() + notePaint.ascent()) / 2f
        canvas.drawText("♪", cx, textY, notePaint)
        return bitmap
    }

    private fun drawBadgeBase(canvas: Canvas, sizePx: Int, accentColorInt: Int) {
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val r = sizePx * 0.40f
        // Soft shadow ring
        canvas.drawCircle(
            cx,
            cy,
            r + sizePx * 0.055f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 0, 0, 0) }
        )
        // Dark OLED badge fill
        canvas.drawCircle(
            cx,
            cy,
            r,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D111A") }
        )
        // Crisp accent ring
        canvas.drawCircle(
            cx,
            cy,
            r,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.07f
            }
        )
    }

    fun createScooterMarkerBitmap(accentColorInt: Int, sizePx: Int = 108): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawBadgeBase(canvas, sizePx, accentColorInt)

        val s = sizePx.toFloat()
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = s * 0.062f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            style = Paint.Style.STROKE
            strokeWidth = s * 0.055f
        }
        // Deck
        canvas.drawLine(s * 0.31f, s * 0.59f, s * 0.62f, s * 0.59f, stroke)
        // Steering column
        canvas.drawLine(s * 0.62f, s * 0.59f, s * 0.67f, s * 0.34f, stroke)
        // Handlebar
        canvas.drawLine(s * 0.58f, s * 0.34f, s * 0.72f, s * 0.34f, stroke)
        // Wheels
        canvas.drawCircle(s * 0.31f, s * 0.62f, s * 0.082f, wheelPaint)
        canvas.drawCircle(s * 0.68f, s * 0.62f, s * 0.082f, wheelPaint)
        return bitmap
    }

    fun createBikeMarkerBitmap(accentColorInt: Int, sizePx: Int = 108): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawBadgeBase(canvas, sizePx, accentColorInt)

        val s = sizePx.toFloat()
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = s * 0.05f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            style = Paint.Style.STROKE
            strokeWidth = s * 0.052f
        }
        // Wheels
        canvas.drawCircle(s * 0.31f, s * 0.61f, s * 0.105f, wheelPaint)
        canvas.drawCircle(s * 0.69f, s * 0.61f, s * 0.105f, wheelPaint)
        // Frame
        val frame = Path().apply {
            moveTo(s * 0.31f, s * 0.61f)
            lineTo(s * 0.48f, s * 0.61f)
            lineTo(s * 0.62f, s * 0.42f)
            lineTo(s * 0.41f, s * 0.42f)
            close()
            moveTo(s * 0.69f, s * 0.61f)
            lineTo(s * 0.60f, s * 0.35f)
            lineTo(s * 0.68f, s * 0.35f)
            moveTo(s * 0.48f, s * 0.61f)
            lineTo(s * 0.40f, s * 0.38f)
            moveTo(s * 0.36f, s * 0.38f)
            lineTo(s * 0.44f, s * 0.38f)
        }
        canvas.drawPath(frame, stroke)
        return bitmap
    }

    fun createArrowMarkerBitmap(accentColorInt: Int, sizePx: Int = 108): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = sizePx.toFloat()

        val arrow = Path().apply {
            moveTo(s * 0.50f, s * 0.14f)
            lineTo(s * 0.80f, s * 0.82f)
            lineTo(s * 0.50f, s * 0.66f)
            lineTo(s * 0.20f, s * 0.82f)
            close()
        }
        // Dark crisp outline
        canvas.drawPath(
            arrow,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#050508")
                style = Paint.Style.STROKE
                strokeWidth = s * 0.12f
                strokeJoin = Paint.Join.ROUND
            }
        )
        // Accent fill
        canvas.drawPath(
            arrow,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                style = Paint.Style.FILL
            }
        )
        // Inner white highlight chevron
        canvas.drawPath(
            arrow,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = s * 0.032f
                strokeJoin = Paint.Join.ROUND
            }
        )
        return bitmap
    }

    fun createCustomPhotoMarkerBitmap(
        filePath: String,
        accentColorInt: Int,
        sizePx: Int = 112
    ): Bitmap? {
        if (filePath.isBlank()) return null
        val file = File(filePath)
        if (!file.exists()) return null
        val src = runCatching { BitmapFactory.decodeFile(filePath) }.getOrNull() ?: return null

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val r = sizePx * 0.42f

        // Shadow ring
        canvas.drawCircle(
            cx,
            cy,
            r + sizePx * 0.05f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(135, 0, 0, 0) }
        )

        // Center-crop image into circle via BitmapShader
        val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = maxOf((r * 2f) / src.width, (r * 2f) / src.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(cx - (src.width * scale) / 2f, cy - (src.height * scale) / 2f)
        }
        shader.setLocalMatrix(matrix)
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })

        // Crisp accent border
        canvas.drawCircle(
            cx,
            cy,
            r,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.075f
            }
        )
        src.recycle()
        return out
    }

    fun saveCustomMarkerFromStream(context: Context, inputStream: InputStream): String? {
        return runCatching {
            val bytes = inputStream.readBytes()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null

            val minSide = minOf(decoded.width, decoded.height).coerceAtLeast(1)
            val cropX = (decoded.width - minSide) / 2
            val cropY = (decoded.height - minSide) / 2
            val square = Bitmap.createBitmap(decoded, cropX, cropY, minSide, minSide)
            val finalBmp = Bitmap.createScaledBitmap(square, 256, 256, true)

            val dest = File(context.filesDir, "custom_rider_marker.png")
            FileOutputStream(dest).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            if (square !== decoded) square.recycle()
            if (finalBmp !== square) finalBmp.recycle()
            decoded.recycle()
            dest.absolutePath
        }.getOrNull()
    }
}
