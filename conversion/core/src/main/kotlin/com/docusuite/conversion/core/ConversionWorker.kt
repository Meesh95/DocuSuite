package com.docusuite.conversion.core

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.FileFormat
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager wrapper for long-running background conversions (multi-page PDF, batch images).
 */
@HiltWorker
class ConversionWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val orchestrator: ConversionOrchestrator
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val sourceUris = inputData.getStringArray(KEY_SOURCE_URIS)?.toList().orEmpty()
        val sourceNames = inputData.getStringArray(KEY_SOURCE_NAMES)?.toList().orEmpty()
        val sourceExt = inputData.getString(KEY_SOURCE_EXT).orEmpty()
        val targetExt = inputData.getString(KEY_TARGET_EXT).orEmpty()
        val outputBase = inputData.getString(KEY_OUTPUT_BASE) ?: "converted"
        val destTree = inputData.getString(KEY_DEST_TREE_URI)
        val quality = inputData.getInt(KEY_QUALITY, 85)
        val dpi = inputData.getInt(KEY_DPI, 150)

        val request = ConversionRequest(
            jobId = jobId,
            sourceUris = sourceUris,
            sourceFileNames = sourceNames,
            sourceFormat = FileFormat.fromExtension(sourceExt),
            targetFormat = FileFormat.fromExtension(targetExt),
            outputBaseName = outputBase,
            destinationTreeUri = destTree,
            options = ConversionOptions(quality = quality, dpi = dpi)
        )

        return when (val res = orchestrator.execute(request)) {
            is ConversionResult.Success -> Result.success(
                Data.Builder()
                    .putString(KEY_OUTPUT_URI, res.primaryOutput.uri)
                    .putString(KEY_OUTPUT_NAME, res.primaryOutput.fileName)
                    .putLong(KEY_OUTPUT_SIZE, res.outputTotalBytes)
                    .build()
            )
            is ConversionResult.Failure -> Result.failure(
                Data.Builder()
                    .putString(KEY_ERROR_CODE, res.error.code.name)
                    .putString(KEY_ERROR_MESSAGE, res.error.userMessage)
                    .build()
            )
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val KEY_SOURCE_URIS = "source_uris"
        const val KEY_SOURCE_NAMES = "source_names"
        const val KEY_SOURCE_EXT = "source_ext"
        const val KEY_TARGET_EXT = "target_ext"
        const val KEY_OUTPUT_BASE = "output_base"
        const val KEY_DEST_TREE_URI = "dest_tree_uri"
        const val KEY_QUALITY = "quality"
        const val KEY_DPI = "dpi"
        const val KEY_OUTPUT_URI = "output_uri"
        const val KEY_OUTPUT_NAME = "output_name"
        const val KEY_OUTPUT_SIZE = "output_size"
        const val KEY_ERROR_CODE = "error_code"
        const val KEY_ERROR_MESSAGE = "error_message"
    }
}
