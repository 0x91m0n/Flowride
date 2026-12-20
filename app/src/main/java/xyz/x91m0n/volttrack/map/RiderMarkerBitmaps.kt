package xyz.x91m0n.volttrack.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

enum class RiderMarkerStyle(val id: String, val label: String) {
    ARROW("arrow", "Курсор"),
    DOT("dot", "Точка + курс"),
    CUSTOM("custom", "Своё фото");

    companion object {
        fun fromId(id: String?): RiderMarkerStyle =
            entries.firstOrNull { it.id == id } ?: ARROW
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
                cy - sizePx * 0.05f,
                reach,
                intArrayOf(
                    Color.argb(170, 224, 246, 255),
                    Color.argb(85, 165, 228, 255),
                    Color.argb(24, 125, 211, 252),
                    Color.argb(0, 125, 211, 252)
                ),
                floatArrayOf(0f, 0.28f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val path = Path().apply {
            moveTo(cx - sizePx * 0.05f, cy - sizePx * 0.05f)
            lineTo(cx - reach * 0.56f, cy - reach)
            quadTo(cx, cy - reach * 1.07f, cx + reach * 0.56f, cy - reach)
            lineTo(cx + sizePx * 0.05f, cy - sizePx * 0.05f)
            close()
        }
        canvas.drawPath(path, paint)
        return bitmap
    }

    /**
     * Glowing crimson rear brake-light cone pointing DOWN behind the marker during braking.
     */
    fun createBrakeLightBitmap(sizePx: Int = 200): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx * 0.62f
        val radius = sizePx * 0.34f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(
                    Color.argb(225, 255, 45, 45),
                    Color.argb(125, 239, 68, 68),
                    Color.argb(0, 239, 68, 68)
                ),
                floatArrayOf(0f, 0.4f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius, paint)
        return bitmap
    }

    fun createHeadingConeBitmap(accentColorInt: Int, sizePx: Int = 220): Bitmap {
        return createHeadlightBeamBitmap(sizePx)
    }

    fun createMusicPinBitmap(accentColorInt: Int, sizePx: Int = 80): Bitmap {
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
     * Minimalist, crisp high-DPI map position markers:
     * - ARROW ("Курсор"): Floating Tesla/Apple-Maps geometric 2-facet dart (NO white circular plate!)
     * - DOT ("Точка + курс"): Precision GPS dot with sleek forward heading arc
     */
    fun createRiderMarkerBitmap(
        style: RiderMarkerStyle,
        accentColorInt: Int,
        isLightMap: Boolean = false,
        sizePx: Int = 220
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f

        when (style) {
            RiderMarkerStyle.DOT -> drawPrecisionDotWithArc(canvas, cx, cy, sizePx, accentColorInt, isLightMap)
            else -> drawStealthDartCursor(canvas, cx, cy, sizePx, accentColorInt, isLightMap)
        }
        return out
    }

    private fun drawStealthDartCursor(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        sizePx: Int,
        accentColorInt: Int,
        isLightMap: Boolean
    ) {
        val tipY = cy - sizePx * 0.36f
        val wingX = sizePx * 0.24f
        val wingY = cy + sizePx * 0.28f
        val notchY = cy + sizePx * 0.13f

        val fullPath = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx - wingX, wingY)
            lineTo(cx, notchY)
            lineTo(cx + wingX, wingY)
            close()
        }

        // Soft ambient drop shadow offset downward
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (isLightMap) 95 else 155, 0, 0, 0)
            maskFilter = BlurMaskFilter(sizePx * 0.05f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.save()
        canvas.translate(0f, sizePx * 0.032f)
        canvas.drawPath(fullPath, shadowPaint)
        canvas.restore()

        // Clean 2-facet directional shading
        val leftFacet = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx - wingX, wingY)
            lineTo(cx, notchY)
            close()
        }
        val rightFacet = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx + wingX, wingY)
            lineTo(cx, notchY)
            close()
        }
        canvas.drawPath(
            leftFacet,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftBrightness(accentColorInt, 1.18f) }
        )
        canvas.drawPath(
            rightFacet,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftBrightness(accentColorInt, 0.78f) }
        )

        // Crisp slim outer edge for instant contrast against roads & buildings
        canvas.drawPath(
            fullPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isLightMap) Color.parseColor("#090D16") else Color.argb(230, 248, 250, 252)
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.024f
                strokeJoin = Paint.Join.ROUND
            }
        )

        // Ultra-subtle center specular ridge
        canvas.drawLine(
            cx,
            tipY + sizePx * 0.028f,
            cx,
            notchY - sizePx * 0.015f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(115, 255, 255, 255)
                strokeWidth = sizePx * 0.011f
                strokeCap = Paint.Cap.ROUND
            }
        )
    }

    private fun drawPrecisionDotWithArc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        sizePx: Int,
        accentColorInt: Int,
        isLightMap: Boolean
    ) {
        val coreR = sizePx * 0.165f
        val ringR = coreR + sizePx * 0.035f
        val arcR = coreR + sizePx * 0.095f

        // Soft shadow under the dot
        canvas.drawCircle(
            cx,
            cy + sizePx * 0.025f,
            ringR * 1.06f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(if (isLightMap) 85 else 145, 0, 0, 0)
                maskFilter = BlurMaskFilter(sizePx * 0.04f, BlurMaskFilter.Blur.NORMAL)
            }
        )

        // Sleek forward directional arc hugging the top (-132 deg to -48 deg)
        val arcRect = RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
        canvas.drawArc(
            arcRect,
            -132f,
            84f,
            false,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.038f
                strokeCap = Paint.Cap.ROUND
            }
        )

        // Subtle small forward pointer triangle at 12 o'clock
        val tipY = cy - arcR - sizePx * 0.068f
        val baseY = cy - arcR + sizePx * 0.004f
        val halfW = sizePx * 0.056f
        val tipPath = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx - halfW, baseY)
            lineTo(cx + halfW, baseY)
            close()
        }
        canvas.drawPath(tipPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColorInt })

        // Crisp white outer ring (with subtle dark hairline on light maps)
        canvas.drawCircle(
            cx,
            cy,
            ringR,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        )
        if (isLightMap) {
            canvas.drawCircle(
                cx,
                cy,
                ringR,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(70, 15, 23, 42)
                    style = Paint.Style.STROKE
                    strokeWidth = sizePx * 0.014f
                }
            )
        }

        // Solid vibrant core
        canvas.drawCircle(
            cx,
            cy,
            coreR,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColorInt }
        )

        // Subtle specular highlight dot
        canvas.drawCircle(
            cx - coreR * 0.28f,
            cy - coreR * 0.28f,
            coreR * 0.22f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 255, 255, 255) }
        )
    }

    private fun shiftBrightness(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    fun createCustomPhotoMarkerBitmap(
        filePath: String,
        accentColorInt: Int,
        sizePx: Int = 180
    ): Bitmap? {
        if (filePath.isBlank()) return null
        val file = File(filePath)
        if (!file.exists()) return null
        val src = runCatching { BitmapFactory.decodeFile(filePath) }.getOrNull() ?: return null

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val r = sizePx * 0.39f

        // Soft ambient shadow
        canvas.drawCircle(
            cx,
            cy + sizePx * 0.03f,
            r + sizePx * 0.045f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(135, 0, 0, 0)
                maskFilter = BlurMaskFilter(sizePx * 0.04f, BlurMaskFilter.Blur.NORMAL)
            }
        )

        // Crisp white hairline outer ring
        canvas.drawCircle(
            cx,
            cy,
            r + sizePx * 0.04f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.025f
            }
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

        // Slim accent bezel
        canvas.drawCircle(
            cx,
            cy,
            r,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.04f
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
