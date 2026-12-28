package com.docusuite.conversion.core

import com.docusuite.core.common.AppDispatchers
import com.docusuite.core.error.AppError
import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.StorageChecker
import com.docusuite.core.file.TempFileManager
import com.docusuite.domain.engine.ConversionEngine
import com.docusuite.domain.engine.ConversionRegistry
import com.docusuite.domain.model.ConversionHistoryItem
import com.docusuite.domain.model.ConversionProgress
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.ConversionStatus
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.FileRepository
import com.docusuite.domain.usecase.ValidateConversionRequestUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

class DefaultConversionRegistry(
    private val engines: List<ConversionEngine>
) : ConversionRegistry {
    override fun findEngine(sourceFormat: FileFormat, targetFormat: FileFormat): ConversionEngine? =
        engines.firstOrNull { it.supports(sourceFormat, targetFormat) }

    override fun allEngines(): List<ConversionEngine> = engines

    override fun supportedTargetsFor(sourceFormat: FileFormat): List<FileFormat> =
        FileFormat.entries.filter { target ->
            target != FileFormat.UNKNOWN && engines.any { it.supports(sourceFormat, target) }
        }
}

/**
 * Executes the standard conversion pipeline:
 * validate request -> inspect/verify input -> resolve engine -> check storage ->
 * run off main thread -> record history & file entries -> clean temp files.
 */
@Singleton
class ConversionOrchestrator @Inject constructor(
    private val registry: ConversionRegistry,
    private val fileInspector: SafFileInspector,
    private val storageChecker: StorageChecker,
    private val tempFileManager: TempFileManager,
    private val historyRepository: ConversionHistoryRepository,
    private val fileRepository: FileRepository,
    private val dispatchers: AppDispatchers
) {
    private val validator = ValidateConversionRequestUseCase()

    suspend fun execute(
        request: ConversionRequest,
        onProgress: (ConversionProgress) -> Unit = {}
    ): ConversionResult = withContext(dispatchers.io) {
        val startMs = System.currentTimeMillis()
        try {
            val validationError = validator(request)
            if (validationError != null) {
                return@withContext recordFailure(request, validationError, startMs)
            }

            onProgress(ConversionProgress(request.jobId, null, 0, request.sourceUris.size, "Checking input file..."))

            var totalInputBytes = 0L
            for (uri in request.sourceUris) {
                val info = fileInspector.inspect(uri)
                totalInputBytes += info.sizeBytes
                if (info.resolvedFormat != FileFormat.UNKNOWN && info.resolvedFormat != request.sourceFormat) {
                    val compatible = isFormatFamilyCompatible(info.resolvedFormat, request.sourceFormat)
                    if (!compatible) {
                        return@withContext recordFailure(
                            request,
                            AppError(
                                ErrorCode.INVALID_FILE,
                                userMessage = "File '${info.displayName}' appears to be ${info.resolvedFormat.displayName} (detected from file content), not ${request.sourceFormat.displayName}."
                            ),
                            startMs
                        )
                    }
                }
            }

            val engine = registry.findEngine(request.sourceFormat, request.targetFormat)
                ?: return@withContext recordFailure(
                    request,
                    AppError(ErrorCode.UNSUPPORTED_FORMAT),
                    startMs
                )

            storageChecker.ensureHeadroom(maxOf(totalInputBytes, 5L * 1024L * 1024L))

            val result = engine.convert(request, onProgress)
            val now = System.currentTimeMillis()
            when (result) {
                is ConversionResult.Success -> {
                    historyRepository.insert(
                        ConversionHistoryItem(
                            sourceFileName = request.sourceFileNames.firstOrNull() ?: "document",
                            sourceFormat = request.sourceFormat.displayName,
                            targetFormat = request.targetFormat.displayName,
                            outputUri = result.primaryOutput.uri,
                            outputFileName = result.primaryOutput.fileName,
                            outputSizeBytes = result.outputTotalBytes,
                            status = ConversionStatus.SUCCESS,
                            durationMs = result.durationMs,
                            createdAt = now
                        )
                    )
                    for (artifact in result.outputs) {
                        val fmt = FileFormat.fromMimeType(artifact.mimeType)
                        fileRepository.upsertFile(
                            DocumentFile(
                                displayName = artifact.fileName,
                                mimeType = artifact.mimeType,
                                extension = fmt.extension,
                                fileSize = artifact.sizeBytes,
                                sourceUri = artifact.uri,
                                createdAt = now,
                                modifiedAt = now,
                                category = fmt.category
                            )
                        )
                    }
                    result
                }
                is ConversionResult.Failure -> {
                    recordFailure(request, result.error, startMs)
                }
            }
        } catch (ce: CancellationException) {
            recordFailure(request, AppError(ErrorCode.PROCESS_CANCELLED), startMs)
            throw ce
        } catch (ae: AppException) {
            recordFailure(request, ae.error, startMs)
        } catch (oom: OutOfMemoryError) {
            System.gc()
            recordFailure(request, AppError(ErrorCode.OUT_OF_MEMORY), startMs)
        } catch (t: Throwable) {
            recordFailure(
                request,
                AppError(ErrorCode.CONVERSION_FAILED, technicalDetail = t.message),
                startMs
            )
        } finally {
            tempFileManager.deleteJobDir(request.jobId)
        }
    }

    private suspend fun recordFailure(
        request: ConversionRequest,
        error: AppError,
        startMs: Long
    ): ConversionResult.Failure {
        val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        val status = if (error.code == ErrorCode.PROCESS_CANCELLED) {
            ConversionStatus.CANCELLED
        } else {
            ConversionStatus.FAILED
        }
        runCatching {
            historyRepository.insert(
                ConversionHistoryItem(
                    sourceFileName = request.sourceFileNames.firstOrNull() ?: "document",
                    sourceFormat = request.sourceFormat.displayName,
                    targetFormat = request.targetFormat.displayName,
                    outputUri = null,
                    outputFileName = null,
                    outputSizeBytes = 0L,
                    status = status,
                    durationMs = duration,
                    createdAt = System.currentTimeMillis(),
                    errorCode = error.code.name,
                    errorMessage = error.userMessage
                )
            )
        }
        return ConversionResult.Failure(request.jobId, error, duration)
    }

    private fun isFormatFamilyCompatible(detected: FileFormat, declared: FileFormat): Boolean {
        val rasterImages = setOf(
            FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP, FileFormat.BMP, FileFormat.GIF, FileFormat.HEIC, FileFormat.TIFF
        )
        val plainTexts = setOf(FileFormat.TXT, FileFormat.MARKDOWN, FileFormat.HTML, FileFormat.CSV)
        return (detected in rasterImages && declared in rasterImages) ||
            (detected in plainTexts && declared in plainTexts)
    }
}
