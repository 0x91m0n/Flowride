package xyz.x91m0n.volttrack.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader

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
                    Color.argb(150, r, g, b),
                    Color.argb(70, r, g, b),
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
}
