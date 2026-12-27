package com.docusuite.feature.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.LruCache
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.exifinterface.media.ExifInterface
import com.docusuite.domain.model.ImageFilterPreset
import java.io.File
import kotlin.math.max

/**
 * Memory-safe, EXIF-aware bitmap loader and small bounded LRU cache for camera scan thumbnails.
 */
object ScannerImageLoader {
    private const val MAX_CACHE_KB = 8 * 1024 // 8 MB cap for low-RAM devices

    private val thumbnailCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun loadThumbnail(file: File, rotationDegrees: Int = 0, maxEdgePx: Int = 420): Bitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        val key = "${file.absolutePath}_${file.lastModified()}_${rotationDegrees}_$maxEdgePx"
        thumbnailCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        val decoded = decodeOrientedBitmap(file, maxEdgePx, rotationDegrees)
        if (decoded != null) {
            thumbnailCache.put(key, decoded)
        }
        return decoded
    }

    fun loadPreview(file: File, rotationDegrees: Int = 0, maxEdgePx: Int = 1600): Bitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        return decodeOrientedBitmap(file, maxEdgePx, rotationDegrees)
    }

    fun clearCacheForFile(file: File) {
        val prefix = file.absolutePath
        thumbnailCache.snapshot().keys
            .filter { it.startsWith(prefix) }
            .forEach { thumbnailCache.remove(it) }
    }

    fun decodeOrientedBitmap(file: File, maxEdgePx: Int, extraRotationDegrees: Int = 0): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxEdgePx) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null

            val exifOrientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val matrix = Matrix()
            when (exifOrientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
            }
            val normalizedExtra = ((extraRotationDegrees % 360) + 360) % 360
            if (normalizedExtra != 0) {
                matrix.postRotate(normalizedExtra.toFloat())
            }
            if (matrix.isIdentity) return raw

            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated !== raw) raw.recycle()
            rotated
        }.getOrNull()
    }

    /**
     * Approximate Compose ColorFilter preview matching [ImageFilterPreset] so users see
     * enhancement changes before exporting the PDF.
     */
    fun colorFilterForPreset(preset: ImageFilterPreset): ColorFilter? =
        colorFilterForGrading(filterPreset = preset)

    fun colorFilterForGrading(
        filterPreset: ImageFilterPreset = ImageFilterPreset.ORIGINAL,
        brightness: Float = 0f,
        contrast: Float = 1f,
        saturation: Float = 1f,
        warmth: Float = 0f
    ): ColorFilter? {
        if (filterPreset == ImageFilterPreset.ORIGINAL &&
            brightness == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            warmth == 0f
        ) {
            return null
        }

        // Compose ColorMatrix.timesAssign(other) applies `other` first, then `this`.
        var combined = ColorMatrix()
        fun postConcat(next: ColorMatrix) {
            val copy = ColorMatrix(next.values)
            copy.timesAssign(combined)
            combined = copy
        }

        when (filterPreset) {
            ImageFilterPreset.ORIGINAL -> Unit
            ImageFilterPreset.GRAYSCALE -> postConcat(ColorMatrix().apply { setToSaturation(0f) })
            ImageFilterPreset.AUTO_ENHANCE -> postConcat(contrastBrightness(1.18f, 14f))
            ImageFilterPreset.HIGH_CONTRAST -> {
                postConcat(ColorMatrix().apply { setToSaturation(0f) })
                postConcat(contrastBrightness(1.65f, -30f))
            }
            ImageFilterPreset.BLACK_AND_WHITE -> {
                postConcat(ColorMatrix().apply { setToSaturation(0f) })
                postConcat(contrastBrightness(3.2f, -180f))
            }
            ImageFilterPreset.COLOR_DOCUMENT -> {
                postConcat(ColorMatrix().apply { setToSaturation(1.25f) })
                postConcat(contrastBrightness(1.25f, 18f))
            }
        }
        if (saturation != 1f) {
            postConcat(ColorMatrix().apply { setToSaturation(saturation.coerceIn(0f, 3f)) })
        }
        if (contrast != 1f || brightness != 0f) {
            postConcat(contrastBrightness(contrast, brightness))
        }
        if (warmth != 0f) {
            val shift = warmth.coerceIn(-1f, 1f) * 32f
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, shift,
                        0f, 1f, 0f, 0f, shift * 0.25f,
                        0f, 0f, 1f, 0f, -shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        return ColorFilter.colorMatrix(combined)
    }

    private fun contrastBrightness(contrast: Float, brightness: Float): ColorMatrix {
        val t = (1f - contrast) / 2f * 255f + brightness
        return ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }
}
