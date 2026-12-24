package com.docusuite.domain.usecase

import com.docusuite.core.error.AppError
import com.docusuite.core.error.ErrorCode
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.FileFormat

/**
 * Validates conversion requests before engine dispatch (pure Kotlin, independently testable).
 */
class ValidateConversionRequestUseCase {
    operator fun invoke(request: ConversionRequest): AppError? {
        if (request.sourceUris.isEmpty()) {
            return AppError(ErrorCode.FILE_NOT_FOUND, "Please select at least one input file.")
        }
        if (request.sourceFormat == FileFormat.UNKNOWN || request.targetFormat == FileFormat.UNKNOWN) {
            return AppError(ErrorCode.UNSUPPORTED_FORMAT)
        }
        if (request.outputBaseName.isBlank()) {
            return AppError(ErrorCode.INVALID_PARAMETERS, "Output filename cannot be empty.")
        }
        val opts = request.options
        if (opts.quality !in 1..100) {
            return AppError(ErrorCode.INVALID_PARAMETERS, "Quality must be between 1 and 100.")
        }
        if (opts.dpi !in 36..600) {
            return AppError(ErrorCode.INVALID_PARAMETERS, "DPI must be between 36 and 600.")
        }
        if (opts.targetWidthPx != null && opts.targetWidthPx !in 1..16_384) {
            return AppError(ErrorCode.INVALID_PARAMETERS, "Target width is out of supported range.")
        }
        if (opts.targetHeightPx != null && opts.targetHeightPx !in 1..16_384) {
            return AppError(ErrorCode.INVALID_PARAMETERS, "Target height is out of supported range.")
        }
        if (opts.targetSizeBytes != null && opts.targetSizeBytes < 1_024L) {
            return AppError(ErrorCode.INVALID_PARAMETERS, "Target file size must be at least 1 KB.")
        }
        return null
    }
}
