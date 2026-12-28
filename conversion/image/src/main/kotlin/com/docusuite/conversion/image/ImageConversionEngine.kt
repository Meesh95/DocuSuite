package com.docusuite.conversion.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.docusuite.core.error.AppError
import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.engine.ConversionEngine
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionProgress
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.ImageFilterPreset
import com.docusuite.domain.model.OutputArtifact
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Per-file outcome for batch image processing (a single failure never aborts the batch).
 */
data class BatchImageItemResult(
    val sourceFileName: String,
    val output: OutputArtifact? = null,
    val originalBytes: Long = 0L,
    val error: AppError? = null
)

/**
 * Real local image conversion, editing, filter enhancement, EXIF stripping, and compression engine.
 */
class ImageConversionEngine(
    private val fileInspector: SafFileInspector,
    private val tempFileManager: TempFileManager,
    private val outputSaver: OutputSaver
) : ConversionEngine {

    override val engineId: String = "android_image_engine"

    private val readableFormats = setOf(
        FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP, FileFormat.BMP, FileFormat.GIF, FileFormat.HEIC
    )
    private val writableFormats = setOf(FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP)

    override fun supports(sourceFormat: FileFormat, targetFormat: FileFormat): Boolean =
        sourceFormat in readableFormats && targetFormat in writableFormats

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: (ConversionProgress) -> Unit
    ): ConversionResult {
        val startMs = System.currentTimeMillis()
        val jobDir = tempFileManager.createJobDir(request.jobId)
        val outputs = mutableListOf<OutputArtifact>()
        var originalTotal = 0L
        val failures = mutableListOf<String>()

        request.sourceUris.forEachIndexed { index, uri ->
            coroutineContext.ensureActive()
            val sourceName = request.sourceFileNames.getOrNull(index) ?: "image_${index + 1}"
            onProgress(
                ConversionProgress(
                    jobId = request.jobId,
                    fraction = index.toFloat() / request.sourceUris.size.toFloat(),
                    currentStep = index + 1,
                    totalSteps = request.sourceUris.size,
                    message = "Processing $sourceName (${index + 1}/${request.sourceUris.size})"
                )
            )
            try {
                val inputFile = fileInspector.copyUriToTempFile(uri, File(jobDir, "src_$index"))
                originalTotal += inputFile.length()
                val baseName = if (request.sourceUris.size == 1) {
                    request.outputBaseName
                } else {
                    "${request.outputBaseName}_${index + 1}"
                }
                val tempOut = File(jobDir, "out_$index.${request.targetFormat.extension}")
                processImageFile(inputFile, tempOut, request.targetFormat, request.options)
                val artifact = outputSaver.saveFile(
                    tempOutput = tempOut,
                    desiredFileName = FilenameSanitizer.buildOutputFileName(baseName, request.targetFormat.extension),
                    mimeType = request.targetFormat.mimeType,
                    destinationTreeUri = request.destinationTreeUri
                )
                outputs.add(artifact)
            } catch (t: Throwable) {
                failures.add("$sourceName: ${t.message ?: "Failed"}")
            }
        }

        val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        return if (outputs.isNotEmpty()) {
            val warning = if (failures.isNotEmpty()) {
                "${failures.size} file(s) failed: ${failures.joinToString("; ")}"
            } else null
            ConversionResult.Success(
                jobId = request.jobId,
                outputs = outputs,
                durationMs = durationMs,
                originalTotalBytes = originalTotal,
                warningMessage = warning
            )
        } else {
            ConversionResult.Failure(
                jobId = request.jobId,
                error = AppError(
                    code = ErrorCode.CONVERSION_FAILED,
                    userMessage = failures.firstOrNull() ?: "No images could be converted."
                ),
                durationMs = durationMs
            )
        }
    }

    /**
     * Memory-safe bitmap decode, EXIF auto-orientation, resize, color adjustment, and encode.
     * Re-encoding via Bitmap.compress inherently strips EXIF/GPS metadata unless explicitly copied.
     */
    fun processImageFile(
        inputFile: File,
        outputFile: File,
        targetFormat: FileFormat,
        options: ConversionOptions,
        maxDecodeEdgePx: Int = 4096
    ) {
        val exifOrientation = readExifOrientation(inputFile)
        val decoded = decodeSampledBitmap(inputFile, maxDecodeEdgePx)
            ?: throw AppException(ErrorCode.INVALID_FILE, "Could not decode image file.")

        var working: Bitmap = decoded
        try {
            working = applyTransform(working, exifOrientation, options)
            if (options.targetWidthPx != null || options.targetHeightPx != null) {
                working = resizeBitmap(
                    working,
                    options.targetWidthPx,
                    options.targetHeightPx,
                    options.maintainAspectRatio
                )
            }
            if (needsColorFilter(options)) {
                working = applyColorFilter(working, options)
            }
            // Flatten alpha onto white background when saving to JPEG
            if (targetFormat == FileFormat.JPG && working.hasAlpha()) {
                val flattened = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(flattened)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(working, 0f, 0f, null)
                if (working !== decoded) working.recycle()
                working = flattened
            }

            val format = toCompressFormat(targetFormat, options.quality)
            val targetBytes = options.targetSizeBytes
            if (targetBytes != null && targetFormat != FileFormat.PNG) {
                compressToTargetSize(working, format, targetBytes, outputFile)
            } else {
                FileOutputStream(outputFile).use { out ->
                    val ok = working.compress(format, options.quality.coerceIn(1, 100), out)
                    if (!ok) throw AppException(ErrorCode.CONVERSION_FAILED, "Failed to encode image.")
                }
            }
            // Restore safe metadata tags when user opted to keep EXIF (BUG-007)
            if (!options.stripMetadata && targetFormat == FileFormat.JPG) {
                copySafeExifTags(inputFile, outputFile)
            }
        } finally {
            if (working !== decoded && !working.isRecycled) working.recycle()
            if (!decoded.isRecycled) decoded.recycle()
        }
    }

    private fun copySafeExifTags(source: File, target: File) {
        runCatching {
            val src = ExifInterface(source.absolutePath)
            val dst = ExifInterface(target.absolutePath)
            val tags = listOf(
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED,
                ExifInterface.TAG_FLASH,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_WHITE_BALANCE,
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LONGITUDE_REF,
                ExifInterface.TAG_GPS_ALTITUDE,
                ExifInterface.TAG_GPS_ALTITUDE_REF,
                ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_COPYRIGHT,
                ExifInterface.TAG_IMAGE_DESCRIPTION,
                ExifInterface.TAG_SOFTWARE
            )
            for (tag in tags) {
                val value = src.getAttribute(tag)
                if (!value.isNullOrBlank()) dst.setAttribute(tag, value)
            }
            // Orientation was already applied into pixels; keep NORMAL to prevent double rotation
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            dst.saveAttributes()
        }
    }

    /**
     * Reads EXIF metadata map for the Image Metadata Viewer utility.
     */
    fun readMetadata(file: File): Map<String, String> = runCatching {
        val exif = ExifInterface(file.absolutePath)
        val tags = listOf(
            ExifInterface.TAG_MAKE to "Camera Make",
            ExifInterface.TAG_MODEL to "Camera Model",
            ExifInterface.TAG_DATETIME to "Date Taken",
            ExifInterface.TAG_IMAGE_WIDTH to "Width",
            ExifInterface.TAG_IMAGE_LENGTH to "Height",
            ExifInterface.TAG_ORIENTATION to "Orientation",
            ExifInterface.TAG_FLASH to "Flash",
            ExifInterface.TAG_FOCAL_LENGTH to "Focal Length",
            ExifInterface.TAG_F_NUMBER to "Aperture",
            ExifInterface.TAG_GPS_LATITUDE to "GPS Latitude",
            ExifInterface.TAG_GPS_LONGITUDE to "GPS Longitude"
        )
        buildMap {
            for ((tag, label) in tags) {
                val value = exif.getAttribute(tag)
                if (!value.isNullOrBlank()) put(label, value)
            }
        }
    }.getOrDefault(emptyMap())

    private fun readExifOrientation(file: File): Int = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun decodeSampledBitmap(file: File, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxEdge) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun applyTransform(src: Bitmap, exifOrientation: Int, options: ConversionOptions): Bitmap {
        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (options.rotationDegrees != 0) matrix.postRotate(options.rotationDegrees.toFloat())
        val sx = if (options.flipHorizontal) -1f else 1f
        val sy = if (options.flipVertical) -1f else 1f
        if (sx != 1f || sy != 1f) matrix.postScale(sx, sy)
        if (matrix.isIdentity) return src
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun resizeBitmap(src: Bitmap, targetW: Int?, targetH: Int?, maintainAspect: Boolean): Bitmap {
        val (w, h) = when {
            targetW != null && targetH != null && maintainAspect -> {
                val scale = min(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
                (src.width * scale).roundToInt().coerceAtLeast(1) to (src.height * scale).roundToInt().coerceAtLeast(1)
            }
            targetW != null && targetH != null -> targetW to targetH
            targetW != null -> targetW to (src.height * (targetW.toFloat() / src.width)).roundToInt().coerceAtLeast(1)
            targetH != null -> (src.width * (targetH.toFloat() / src.height)).roundToInt().coerceAtLeast(1) to targetH
            else -> return src
        }
        if (w == src.width && h == src.height) return src
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun needsColorFilter(options: ConversionOptions): Boolean =
        options.filterPreset != ImageFilterPreset.ORIGINAL ||
            options.brightness != 0f ||
            options.contrast != 1f ||
            options.saturation != 1f ||
            options.warmth != 0f

    private fun applyColorFilter(src: Bitmap, options: ConversionOptions): Bitmap {
        val cm = ColorMatrix()
        when (options.filterPreset) {
            ImageFilterPreset.ORIGINAL -> Unit
            ImageFilterPreset.GRAYSCALE -> cm.setSaturation(0f)
            ImageFilterPreset.AUTO_ENHANCE -> cm.postConcat(buildContrastBrightnessMatrix(1.18f, 14f))
            ImageFilterPreset.HIGH_CONTRAST -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                cm.postConcat(gray)
                cm.postConcat(buildContrastBrightnessMatrix(1.65f, -30f))
            }
            ImageFilterPreset.BLACK_AND_WHITE -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                cm.postConcat(gray)
                cm.postConcat(buildContrastBrightnessMatrix(3.2f, -180f))
            }
            ImageFilterPreset.COLOR_DOCUMENT -> {
                cm.postConcat(ColorMatrix().apply { setSaturation(1.25f) })
                cm.postConcat(buildContrastBrightnessMatrix(1.25f, 18f))
            }
        }
        if (options.saturation != 1f) {
            cm.postConcat(ColorMatrix().apply { setSaturation(options.saturation.coerceIn(0f, 3f)) })
        }
        if (options.contrast != 1f || options.brightness != 0f) {
            cm.postConcat(buildContrastBrightnessMatrix(options.contrast, options.brightness))
        }
        if (options.warmth != 0f) {
            cm.postConcat(buildWarmthMatrix(options.warmth.coerceIn(-1f, 1f)))
        }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun buildWarmthMatrix(warmth: Float): ColorMatrix {
        val shift = warmth * 32f
        return ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, shift,
                0f, 1f, 0f, 0f, shift * 0.25f,
                0f, 0f, 1f, 0f, -shift,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun buildContrastBrightnessMatrix(contrast: Float, brightness: Float): ColorMatrix {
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

    private fun compressToTargetSize(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        targetBytes: Long,
        outputFile: File
    ) {
        var low = 10
        var high = 98
        var bestBytes: ByteArray? = null
        val baos = ByteArrayOutputStream()
        while (low <= high) {
            val mid = (low + high) / 2
            baos.reset()
            bitmap.compress(format, mid, baos)
            val candidate = baos.toByteArray()
            if (candidate.size <= targetBytes) {
                bestBytes = candidate
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        val finalBytes = bestBytes ?: run {
            baos.reset()
            bitmap.compress(format, 10, baos)
            baos.toByteArray()
        }
        if (finalBytes.isEmpty()) {
            throw AppException(ErrorCode.CONVERSION_FAILED, "Could not compress image to the target size.")
        }
        outputFile.writeBytes(finalBytes)
    }

    @Suppress("DEPRECATION")
    private fun toCompressFormat(target: FileFormat, quality: Int): Bitmap.CompressFormat = when (target) {
        FileFormat.JPG -> Bitmap.CompressFormat.JPEG
        FileFormat.PNG -> Bitmap.CompressFormat.PNG
        FileFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        else -> throw AppException(ErrorCode.UNSUPPORTED_FORMAT)
    }
}
