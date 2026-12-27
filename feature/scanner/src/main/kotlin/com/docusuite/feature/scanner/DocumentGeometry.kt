package com.docusuite.feature.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NormPoint(val x: Float, val y: Float)

/**
 * Normalized [0f..1f] quadrilateral representing document corners:
 * top-left, top-right, bottom-right, bottom-left.
 */
data class DocumentQuad(
    val topLeft: NormPoint,
    val topRight: NormPoint,
    val bottomRight: NormPoint,
    val bottomLeft: NormPoint
) {
    fun asList(): List<NormPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun withCorner(index: Int, pt: NormPoint): DocumentQuad {
        val clamped = NormPoint(pt.x.coerceIn(0f, 1f), pt.y.coerceIn(0f, 1f))
        return when (index) {
            0 -> copy(topLeft = clamped)
            1 -> copy(topRight = clamped)
            2 -> copy(bottomRight = clamped)
            else -> copy(bottomLeft = clamped)
        }
    }

    fun isFullFrame(): Boolean =
        topLeft.x <= 0.01f && topLeft.y <= 0.01f &&
            topRight.x >= 0.99f && topRight.y <= 0.01f &&
            bottomRight.x >= 0.99f && bottomRight.y >= 0.99f &&
            bottomLeft.x <= 0.01f && bottomLeft.y >= 0.99f

    companion object {
        val FULL_FRAME = DocumentQuad(
            topLeft = NormPoint(0f, 0f),
            topRight = NormPoint(1f, 0f),
            bottomRight = NormPoint(1f, 1f),
            bottomLeft = NormPoint(0f, 1f)
        )
        val DEFAULT_INSET = DocumentQuad(
            topLeft = NormPoint(0.06f, 0.06f),
            topRight = NormPoint(0.94f, 0.06f),
            bottomRight = NormPoint(0.94f, 0.94f),
            bottomLeft = NormPoint(0.06f, 0.94f)
        )
    }
}

/**
 * Normalized [0f..1f] freehand drawing stroke (pen or translucent highlighter).
 */
data class FreehandStroke(
    val points: List<NormPoint>,
    val colorArgb: Int,
    val widthFraction: Float, // stroke width relative to min(width, height)
    val isHighlighter: Boolean = false
)

/**
 * Fast, offline, Microsoft Lens-style auto document edge detector and perspective dewarp engine.
 */
object DocumentGeometry {

    /**
     * Estimates document corners on a small downsampled copy of [bitmap].
     * Always returns a safe, valid quadrilateral (falls back to [DocumentQuad.DEFAULT_INSET]
     * on low-contrast scenes).
     */
    fun detectDocumentQuad(bitmap: Bitmap): DocumentQuad {
        return runCatching {
            val maxDim = 220f
            val scale = min(1f, maxDim / max(bitmap.width, bitmap.height).toFloat())
            val w = (bitmap.width * scale).roundToInt().coerceAtLeast(16)
            val h = (bitmap.height * scale).roundToInt().coerceAtLeast(16)
            val small = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap

            try {
                val pixels = IntArray(w * h)
                small.getPixels(pixels, 0, w, 0, 0, w, h)

                // Estimate outer border background color/luminance
                var borderR = 0L
                var borderG = 0L
                var borderB = 0L
                var borderLum = 0L
                var borderCount = 0L
                val stripX = max(2, (w * 0.04f).toInt())
                val stripY = max(2, (h * 0.04f).toInt())
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        if (x < stripX || x >= w - stripX || y < stripY || y >= h - stripY) {
                            val c = pixels[y * w + x]
                            val r = Color.red(c)
                            val g = Color.green(c)
                            val b = Color.blue(c)
                            borderR += r
                            borderG += g
                            borderB += b
                            borderLum += (r * 299 + g * 587 + b * 114) / 1000
                            borderCount++
                        }
                    }
                }
                if (borderCount == 0L) return DocumentQuad.DEFAULT_INSET
                val bgR = (borderR / borderCount).toInt()
                val bgG = (borderG / borderCount).toInt()
                val bgB = (borderB / borderCount).toInt()
                val bgLum = (borderLum / borderCount).toInt()

                // Candidate mask: pixels distinctly brighter/different from background desk
                var minSum = Int.MAX_VALUE
                var maxSum = Int.MIN_VALUE
                var minDiff = Int.MAX_VALUE
                var maxDiff = Int.MIN_VALUE
                var tl = NormPoint(0.06f, 0.06f)
                var tr = NormPoint(0.94f, 0.06f)
                var br = NormPoint(0.94f, 0.94f)
                var bl = NormPoint(0.06f, 0.94f)
                var hitCount = 0

                val marginX = max(1, (w * 0.02f).toInt())
                val marginY = max(1, (h * 0.02f).toInt())
                for (y in marginY until h - marginY) {
                    for (x in marginX until w - marginX) {
                        val c = pixels[y * w + x]
                        val r = Color.red(c)
                        val g = Color.green(c)
                        val b = Color.blue(c)
                        val lum = (r * 299 + g * 587 + b * 114) / 1000
                        val colorDist = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
                        val isDocPixel = (lum > bgLum + 26 && lum > 115) || colorDist > 110
                        if (isDocPixel) {
                            hitCount++
                            val sum = x + y
                            val diff = x - y
                            if (sum < minSum) { minSum = sum; tl = NormPoint(x.toFloat() / w, y.toFloat() / h) }
                            if (diff > maxDiff) { maxDiff = diff; tr = NormPoint(x.toFloat() / w, y.toFloat() / h) }
                            if (sum > maxSum) { maxSum = sum; br = NormPoint(x.toFloat() / w, y.toFloat() / h) }
                            if (diff < minDiff) { minDiff = diff; bl = NormPoint(x.toFloat() / w, y.toFloat() / h) }
                        }
                    }
                }

                val coverage = hitCount.toFloat() / (w * h).toFloat()
                if (coverage < 0.14f || coverage > 0.95f) return DocumentQuad.DEFAULT_INSET

                val quad = DocumentQuad(tl, tr, br, bl)
                val area = quadArea(quad)
                if (area < 0.16f || area > 0.97f) DocumentQuad.DEFAULT_INSET else quad
            } finally {
                if (small !== bitmap && !small.isRecycled) small.recycle()
            }
        }.getOrDefault(DocumentQuad.DEFAULT_INSET)
    }

    /**
     * Warps the selected [quad] region into a crisp, straight rectangular Bitmap using
     * perspective homography ([Matrix.setPolyToPoly]).
     */
    fun warpPerspective(source: Bitmap, quad: DocumentQuad, maxOutputEdgePx: Int = 2400): Bitmap {
        if (quad.isFullFrame()) return source.copy(Bitmap.Config.ARGB_8888, true)

        val sw = source.width.toFloat()
        val sh = source.height.toFloat()
        val srcPts = floatArrayOf(
            quad.topLeft.x * sw, quad.topLeft.y * sh,
            quad.topRight.x * sw, quad.topRight.y * sh,
            quad.bottomRight.x * sw, quad.bottomRight.y * sh,
            quad.bottomLeft.x * sw, quad.bottomLeft.y * sh
        )

        val topW = hypot((srcPts[2] - srcPts[0]).toDouble(), (srcPts[3] - srcPts[1]).toDouble())
        val botW = hypot((srcPts[4] - srcPts[6]).toDouble(), (srcPts[5] - srcPts[7]).toDouble())
        val leftH = hypot((srcPts[6] - srcPts[0]).toDouble(), (srcPts[7] - srcPts[1]).toDouble())
        val rightH = hypot((srcPts[4] - srcPts[2]).toDouble(), (srcPts[5] - srcPts[3]).toDouble())

        var dstW = max(topW, botW).toFloat().coerceAtLeast(32f)
        var dstH = max(leftH, rightH).toFloat().coerceAtLeast(32f)
        val maxSide = max(dstW, dstH)
        if (maxSide > maxOutputEdgePx) {
            val factor = maxOutputEdgePx / maxSide
            dstW *= factor
            dstH *= factor
        }

        val outW = dstW.roundToInt().coerceAtLeast(32)
        val outH = dstH.roundToInt().coerceAtLeast(32)
        val dstPts = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        if (!ok) return source.copy(Bitmap.Config.ARGB_8888, true)

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    /**
     * Renders normalized [FreehandStroke]s cleanly onto a mutable copy of [bitmap].
     */
    fun applyFreehandStrokes(bitmap: Bitmap, strokes: List<FreehandStroke>): Bitmap {
        if (strokes.isEmpty()) return bitmap
        val out = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val minDim = min(out.width, out.height).toFloat()

        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.colorArgb
                alpha = if (stroke.isHighlighter) 95 else 255
                style = Paint.Style.STROKE
                strokeCap = if (stroke.isHighlighter) Paint.Cap.SQUARE else Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (stroke.widthFraction * minDim).coerceAtLeast(2f)
            }
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                paint.style = Paint.Style.FILL
                canvas.drawCircle(p.x * out.width, p.y * out.height, paint.strokeWidth / 2f, paint)
            } else {
                val path = Path().apply {
                    val first = stroke.points.first()
                    moveTo(first.x * out.width, first.y * out.height)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        lineTo(pt.x * out.width, pt.y * out.height)
                    }
                }
                canvas.drawPath(path, paint)
            }
        }
        return out
    }

    private fun quadArea(q: DocumentQuad): Float {
        val pts = q.asList()
        var sum = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += (a.x * b.y - b.x * a.y)
        }
        return abs(sum) * 0.5f
    }
}
