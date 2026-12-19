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
import android.graphics.RectF
import android.graphics.Shader
import xyz.x91m0n.volttrack.R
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

    /**
     * Soft volumetric LED headlight beam pointing straight UP (North = 0 degrees rotation).
     */
    fun createHeadlightBeamBitmap(sizePx: Int = 260): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val reach = sizePx * 0.49f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy - sizePx * 0.04f,
                reach,
                intArrayOf(
                    Color.argb(185, 224, 246, 255),
                    Color.argb(95, 165, 228, 255),
                    Color.argb(28, 125, 211, 252),
                    Color.argb(0, 125, 211, 252)
                ),
                floatArrayOf(0f, 0.25f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val path = Path().apply {
            moveTo(cx - sizePx * 0.045f, cy - sizePx * 0.05f)
            lineTo(cx - reach * 0.56f, cy - reach)
            quadTo(cx, cy - reach * 1.07f, cx + reach * 0.56f, cy - reach)
            lineTo(cx + sizePx * 0.045f, cy - sizePx * 0.05f)
            close()
        }
        canvas.drawPath(path, paint)
        return bitmap
    }

    /**
     * Glowing crimson rear brake-light cone pointing DOWN behind the vehicle during braking.
     */
    fun createBrakeLightBitmap(sizePx: Int = 180): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx * 0.58f
        val radius = sizePx * 0.34f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(
                    Color.argb(235, 255, 45, 45),
                    Color.argb(135, 239, 68, 68),
                    Color.argb(0, 239, 68, 68)
                ),
                floatArrayOf(0f, 0.4f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius, paint)
        return bitmap
    }

    fun createHeadingConeBitmap(accentColorInt: Int, sizePx: Int = 180): Bitmap {
        return createHeadlightBeamBitmap(sizePx)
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

    /**
     * Loads a photorealistic 3D top-down rendered vehicle marker from drawable-nodpi
     * and composites a soft ambient contact shadow underneath for grounded depth on the map.
     */
    fun create3dModelMarkerBitmap(
        context: Context,
        style: RiderMarkerStyle,
        sizePx: Int = 152
    ): Bitmap {
        val resId = when (style) {
            RiderMarkerStyle.SCOOTER -> R.drawable.marker_3d_scooter
            RiderMarkerStyle.BIKE -> R.drawable.marker_3d_bike
            RiderMarkerStyle.ARROW -> R.drawable.marker_3d_arrow
            else -> R.drawable.marker_3d_scooter
        }
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f

        // Grounded ambient drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 0, 0, 0)
        }
        val shadowW = if (style == RiderMarkerStyle.ARROW) sizePx * 0.62f else sizePx * 0.34f
        val shadowH = sizePx * 0.72f
        canvas.drawOval(
            RectF(cx - shadowW / 2f + 2f, cy - shadowH / 2f + 6f, cx + shadowW / 2f + 2f, cy + shadowH / 2f + 6f),
            shadowPaint
        )

        val src = runCatching { BitmapFactory.decodeResource(context.resources, resId) }.getOrNull()
        if (src != null) {
            val destSize = (sizePx * 0.90f).toInt()
            val off = (sizePx - destSize) / 2f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(src, null, RectF(off, off, off + destSize, off + destSize), paint)
            src.recycle()
        }
        return out
    }

    fun createCustomPhotoMarkerBitmap(
        filePath: String,
        accentColorInt: Int,
        sizePx: Int = 128
    ): Bitmap? {
        if (filePath.isBlank()) return null
        val file = File(filePath)
        if (!file.exists()) return null
        val src = runCatching { BitmapFactory.decodeFile(filePath) }.getOrNull() ?: return null

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val r = sizePx * 0.40f

        // 3D ambient shadow
        canvas.drawCircle(
            cx + 2f,
            cy + 5f,
            r + sizePx * 0.055f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 0, 0, 0) }
        )

        // Metallic outer rim
        canvas.drawCircle(
            cx,
            cy,
            r + sizePx * 0.05f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E2430") }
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

        // Crisp accent bezel
        canvas.drawCircle(
            cx,
            cy,
            r,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.065f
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
