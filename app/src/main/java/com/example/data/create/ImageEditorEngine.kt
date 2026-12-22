package com.example.data.create

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.domain.model.CropAspect
import com.example.domain.model.EditParams
import com.example.domain.model.FilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class DrawStroke(
    val points: List<Pair<Float, Float>>, // normalized 0..1 relative to image
    val colorArgb: Int,
    val widthFraction: Float = 0.012f
)

data class TextOverlay(
    val text: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val colorArgb: Int = Color.WHITE,
    val sizeFraction: Float = 0.06f
)

object ImageEditorEngine {

    fun buildColorMatrix(params: EditParams): ColorMatrix {
        val result = ColorMatrix()

        // Filter preset matrix blended by filterStrength
        val presetMatrix = presetColorMatrix(params.filter)
        if (params.filter != FilterPreset.ORIGINAL && params.filterStrength > 0f) {
            val blended = blendMatrix(ColorMatrix().array, presetMatrix.array, params.filterStrength.coerceIn(0f, 1f))
            result.postConcat(ColorMatrix(blended))
        }

        // Brightness (-1..1 -> translate -100..100) + highlights/shadows subtle lift
        val brightnessShift = (params.brightness * 90f) + (params.highlights * 22f) + (params.shadows * 18f)
        if (abs(brightnessShift) > 0.5f) {
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, brightnessShift,
                        0f, 1f, 0f, 0f, brightnessShift,
                        0f, 0f, 1f, 0f, brightnessShift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Contrast (-1..1 -> scale 0.5..1.8)
        if (abs(params.contrast) > 0.01f) {
            val c = (1f + params.contrast * 0.7f).coerceIn(0.4f, 2.0f)
            val t = (-0.5f * c + 0.5f) * 255f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Saturation (-1..1 -> 0..2)
        if (abs(params.saturation) > 0.01f) {
            val sat = ColorMatrix()
            sat.setSaturation((1f + params.saturation).coerceIn(0f, 2.2f))
            result.postConcat(sat)
        }

        // Warmth (-1..1 -> red/blue balance)
        if (abs(params.warmth) > 0.01f) {
            val w = params.warmth * 35f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, w,
                        0f, 1f, 0f, 0f, w * 0.15f,
                        0f, 0f, 1f, 0f, -w,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        return result
    }

    private fun presetColorMatrix(preset: FilterPreset): ColorMatrix {
        return when (preset) {
            FilterPreset.ORIGINAL -> ColorMatrix()
            FilterPreset.VIVID -> ColorMatrix(
                floatArrayOf(
                    1.22f, 0f, 0f, 0f, 8f,
                    0f, 1.18f, 0f, 0f, 6f,
                    0f, 0f, 1.24f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.WARM -> ColorMatrix(
                floatArrayOf(
                    1.14f, 0f, 0f, 0f, 18f,
                    0f, 1.04f, 0f, 0f, 6f,
                    0f, 0f, 0.88f, 0f, -14f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.COOL -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -8f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 1.18f, 0f, 18f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.FILM -> ColorMatrix(
                floatArrayOf(
                    1.08f, 0.06f, 0f, 0f, 12f,
                    0.02f, 1.02f, 0.02f, 0f, 10f,
                    0f, 0.04f, 0.90f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.FADE -> ColorMatrix(
                floatArrayOf(
                    0.85f, 0.05f, 0.05f, 0f, 24f,
                    0.03f, 0.86f, 0.04f, 0f, 22f,
                    0.04f, 0.04f, 0.88f, 0f, 26f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.MONO -> ColorMatrix().apply { setSaturation(0f) }
            FilterPreset.NOIR -> ColorMatrix(
                floatArrayOf(
                    0.42f, 0.72f, 0.14f, 0f, -24f,
                    0.42f, 0.72f, 0.14f, 0f, -24f,
                    0.42f, 0.72f, 0.14f, 0f, -24f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.SEPIA -> ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.DREAM -> ColorMatrix(
                floatArrayOf(
                    1.06f, 0.04f, 0.08f, 0f, 12f,
                    0.02f, 0.96f, 0.06f, 0f, 10f,
                    0.08f, 0.04f, 1.12f, 0f, 20f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.GOLDEN -> ColorMatrix(
                floatArrayOf(
                    1.20f, 0.08f, 0f, 0f, 20f,
                    0.04f, 1.08f, 0f, 0f, 8f,
                    0f, 0f, 0.78f, 0f, -18f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FilterPreset.CYBER -> ColorMatrix(
                floatArrayOf(
                    1.15f, 0f, 0.18f, 0f, -6f,
                    0f, 0.92f, 0.14f, 0f, 4f,
                    0.12f, 0.12f, 1.28f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }

    private fun blendMatrix(a: FloatArray, b: FloatArray, t: Float): FloatArray {
        val out = FloatArray(20)
        for (i in 0 until 20) {
            out[i] = a[i] * (1f - t) + b[i] * t
        }
        return out
    }

    suspend fun renderEditedBitmap(
        source: Bitmap,
        params: EditParams,
        strokes: List<DrawStroke>,
        texts: List<TextOverlay>
    ): Bitmap = withContext(Dispatchers.Default) {
        // 1. Apply rotation, straighten & flip
        val matrix = Matrix()
        val totalRotation = (params.rotationQuarterTurns * 90f) + params.straightenDegrees
        matrix.postRotate(totalRotation)
        matrix.postScale(
            if (params.flipHorizontal) -1f else 1f,
            if (params.flipVertical) -1f else 1f
        )
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

        // 2. Apply crop aspect ratio
        val cropped = applyCrop(transformed, params.cropAspect)

        // 3. Apply color filter + adjustments + vignette + strokes + texts
        val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildColorMatrix(params))
        }
        canvas.drawBitmap(cropped, 0f, 0f, paint)

        if (params.vignette > 0.01f) {
            val radius = max(out.width, out.height) * 0.72f
            val grad = RadialGradient(
                out.width / 2f,
                out.height / 2f,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.argb((params.vignette * 175).toInt().coerceIn(0, 200), 10, 8, 18)),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), Paint().apply { shader = grad })
        }

        // Draw freehand strokes
        strokes.forEach { stroke ->
            if (stroke.points.size >= 2) {
                val path = Path().apply {
                    moveTo(stroke.points[0].first * out.width, stroke.points[0].second * out.height)
                    for (i in 1 until stroke.points.size) {
                        lineTo(stroke.points[i].first * out.width, stroke.points[i].second * out.height)
                    }
                }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stroke.colorArgb
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = max(4f, stroke.widthFraction * min(out.width, out.height))
                }
                canvas.drawPath(path, strokePaint)
            }
        }

        // Draw text overlays
        texts.forEach { t ->
            if (t.text.isNotBlank()) {
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = t.colorArgb
                    textSize = max(24f, t.sizeFraction * min(out.width, out.height))
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                    setShadowLayer(8f, 0f, 3f, Color.argb(140, 0, 0, 0))
                }
                canvas.drawText(t.text, t.xFraction * out.width, t.yFraction * out.height, tp)
            }
        }

        if (transformed !== source) transformed.recycle()
        if (cropped !== transformed && cropped !== source) cropped.recycle()
        out
    }

    private fun applyCrop(src: Bitmap, aspect: CropAspect): Bitmap {
        val ratio = aspect.ratio ?: return src
        val w = src.width
        val h = src.height
        val currentRatio = w.toFloat() / h.toFloat()
        return if (currentRatio > ratio) {
            val newW = (h * ratio).toInt().coerceIn(1, w)
            val startX = (w - newW) / 2
            Bitmap.createBitmap(src, startX, 0, newW, h)
        } else {
            val newH = (w / ratio).toInt().coerceIn(1, h)
            val startY = (h - newH) / 2
            Bitmap.createBitmap(src, 0, startY, w, newH)
        }
    }

    /**
     * Offline on-device AI Eraser using iterative harmonic/diffusion inpainting with
     * boundary-weighted patch initialization. Produces clean, visible object removal
     * with zero cloud upload or API keys required.
     */
    suspend fun eraseMaskedRegion(
        source: Bitmap,
        maskStrokes: List<DrawStroke>
    ): Bitmap = withContext(Dispatchers.Default) {
        if (maskStrokes.isEmpty()) return@withContext source
        val w = source.width
        val h = source.height
        val result = source.copy(Bitmap.Config.ARGB_8888, true)

        // Rasterize mask strokes onto a binary mask bitmap
        val maskBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(maskBmp)
        maskCanvas.drawColor(Color.BLACK)
        maskStrokes.forEach { s ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = max(14f, s.widthFraction * min(w, h))
            }
            if (s.points.size == 1) {
                val p = s.points[0]
                paint.style = Paint.Style.FILL
                maskCanvas.drawCircle(p.first * w, p.second * h, paint.strokeWidth / 2f, paint)
            } else if (s.points.size >= 2) {
                val path = Path().apply {
                    moveTo(s.points[0].first * w, s.points[0].second * h)
                    for (i in 1 until s.points.size) {
                        lineTo(s.points[i].first * w, s.points[i].second * h)
                    }
                }
                maskCanvas.drawPath(path, paint)
            }
        }

        // Work at a fast processing scale (max 560px) for crisp speed, then composite softly back
        val scale = min(1f, 520f / max(w, h).toFloat())
        val pw = max(16, (w * scale).toInt())
        val ph = max(16, (h * scale).toInt())
        val workSrc = if (scale < 0.99f) Bitmap.createScaledBitmap(source, pw, ph, true) else source.copy(Bitmap.Config.ARGB_8888, false)
        val workMaskBmp = if (scale < 0.99f) Bitmap.createScaledBitmap(maskBmp, pw, ph, false) else maskBmp

        val n = pw * ph
        val pixels = IntArray(n)
        val maskPixels = IntArray(n)
        workSrc.getPixels(pixels, 0, pw, 0, 0, pw, ph)
        workMaskBmp.getPixels(maskPixels, 0, pw, 0, 0, pw, ph)

        val isMasked = BooleanArray(n)
        val r = FloatArray(n)
        val g = FloatArray(n)
        val b = FloatArray(n)
        var anyMasked = false
        for (i in 0 until n) {
            val mp = maskPixels[i]
            val m = (Color.red(mp) > 80)
            isMasked[i] = m
            if (m) anyMasked = true
            val p = pixels[i]
            r[i] = Color.red(p).toFloat()
            g[i] = Color.green(p).toFloat()
            b[i] = Color.blue(p).toFloat()
        }
        if (!anyMasked) {
            maskBmp.recycle()
            if (workMaskBmp !== maskBmp) workMaskBmp.recycle()
            if (workSrc !== source) workSrc.recycle()
            return@withContext result
        }

        // Step 1: Fast inward onion-peel fill so inner pixels start close to real surrounding color
        val known = BooleanArray(n) { !isMasked[it] }
        val nextKnown = known.copyOf()
        val dx = intArrayOf(-1, 1, 0, 0, -1, 1, -1, 1)
        val dy = intArrayOf(0, 0, -1, 1, -1, -1, 1, 1)

        var remaining = isMasked.count { it }
        var guard = 0
        while (remaining > 0 && guard < 180) {
            guard++
            var filledThisPass = 0
            for (y in 0 until ph) {
                for (x in 0 until pw) {
                    val idx = y * pw + x
                    if (known[idx]) continue
                    var sr = 0f
                    var sg = 0f
                    var sb = 0f
                    var count = 0f
                    for (k in 0 until 8) {
                        val nx = x + dx[k]
                        val ny = y + dy[k]
                        if (nx in 0 until pw && ny in 0 until ph) {
                            val nIdx = ny * pw + nx
                            if (known[nIdx]) {
                                val wgt = if (k < 4) 1.5f else 1.0f
                                sr += r[nIdx] * wgt
                                sg += g[nIdx] * wgt
                                sb += b[nIdx] * wgt
                                count += wgt
                            }
                        }
                    }
                    if (count > 0f) {
                        r[idx] = sr / count
                        g[idx] = sg / count
                        b[idx] = sb / count
                        nextKnown[idx] = true
                        filledThisPass++
                    }
                }
            }
            System.arraycopy(nextKnown, 0, known, 0, n)
            remaining -= filledThisPass
            if (filledThisPass == 0) break
        }

        // Step 2: Iterative Laplace diffusion smoothing strictly inside masked pixels
        repeat(28) {
            for (y in 1 until ph - 1) {
                for (x in 1 until pw - 1) {
                    val idx = y * pw + x
                    if (!isMasked[idx]) continue
                    r[idx] = (r[idx - 1] + r[idx + 1] + r[idx - pw] + r[idx + pw]) * 0.25f
                    g[idx] = (g[idx - 1] + g[idx + 1] + g[idx - pw] + g[idx + pw]) * 0.25f
                    b[idx] = (b[idx - 1] + b[idx + 1] + b[idx - pw] + b[idx + pw]) * 0.25f
                }
            }
        }

        val outPixels = IntArray(n)
        for (i in 0 until n) {
            outPixels[i] = Color.rgb(
                r[i].toInt().coerceIn(0, 255),
                g[i].toInt().coerceIn(0, 255),
                b[i].toInt().coerceIn(0, 255)
            )
        }
        val inpaintedSmall = Bitmap.createBitmap(outPixels, pw, ph, Bitmap.Config.ARGB_8888)
        val inpaintedFull = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(inpaintedSmall, w, h, true).also { inpaintedSmall.recycle() }
        } else inpaintedSmall

        // Composite strictly within the masked region back onto full-res copy
        val fullOrig = IntArray(w * h)
        val fullPatch = IntArray(w * h)
        val fullMask = IntArray(w * h)
        result.getPixels(fullOrig, 0, w, 0, 0, w, h)
        inpaintedFull.getPixels(fullPatch, 0, w, 0, 0, w, h)
        maskBmp.getPixels(fullMask, 0, w, 0, 0, w, h)
        for (i in fullOrig.indices) {
            val alpha = Color.red(fullMask[i]) / 255f
            if (alpha > 0.05f) {
                val o = fullOrig[i]
                val p = fullPatch[i]
                val nr = (Color.red(o) * (1f - alpha) + Color.red(p) * alpha).toInt().coerceIn(0, 255)
                val ng = (Color.green(o) * (1f - alpha) + Color.green(p) * alpha).toInt().coerceIn(0, 255)
                val nb = (Color.blue(o) * (1f - alpha) + Color.blue(p) * alpha).toInt().coerceIn(0, 255)
                fullOrig[i] = Color.rgb(nr, ng, nb)
            }
        }
        result.setPixels(fullOrig, 0, w, 0, 0, w, h)

        inpaintedFull.recycle()
        maskBmp.recycle()
        if (workMaskBmp !== maskBmp) workMaskBmp.recycle()
        if (workSrc !== source) workSrc.recycle()
        result
    }
}
