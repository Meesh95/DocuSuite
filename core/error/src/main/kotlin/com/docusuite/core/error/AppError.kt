package com.docusuite.core.error

/**
 * Centralized error taxonomy for DocuSuite conversions, storage, archives, security, and OCR.
 */
enum class ErrorCode {
    UNSUPPORTED_FORMAT,
    INVALID_FILE,
    FILE_NOT_FOUND,
    FILE_ACCESS_DENIED,
    STORAGE_INSUFFICIENT,
    PASSWORD_REQUIRED,
    INVALID_PASSWORD,
    CONVERSION_FAILED,
    PROCESS_CANCELLED,
    OUT_OF_MEMORY,
    OUTPUT_VALIDATION_FAILED,
    ARCHIVE_UNSAFE,
    REQUIRES_EXTERNAL_ENGINE,
    MODEL_UNAVAILABLE,
    INVALID_PARAMETERS
}

/**
 * Structured application error without exposing raw stack traces to end users.
 */
data class AppError(
    val code: ErrorCode,
    val userMessage: String = ErrorMessageMapper.defaultMessage(code),
    val technicalDetail: String? = null
)

class AppException(
    val error: AppError,
    cause: Throwable? = null
) : Exception(error.userMessage, cause) {
    constructor(
        code: ErrorCode,
        userMessage: String = ErrorMessageMapper.defaultMessage(code),
        technicalDetail: String? = null,
        cause: Throwable? = null
    ) : this(AppError(code, userMessage, technicalDetail), cause)
}

object ErrorMessageMapper {
    fun defaultMessage(code: ErrorCode): String = when (code) {
        ErrorCode.UNSUPPORTED_FORMAT ->
            "This file format or conversion pair is not currently supported."
        ErrorCode.INVALID_FILE ->
            "The selected file appears to be damaged, empty, or does not match its format."
        ErrorCode.FILE_NOT_FOUND ->
            "The selected file could not be found. It may have been moved or deleted."
        ErrorCode.FILE_ACCESS_DENIED ->
            "Permission to read or save this file was denied. Please select the file again."
        ErrorCode.STORAGE_INSUFFICIENT ->
            "There is not enough free storage space to complete this operation."
        ErrorCode.PASSWORD_REQUIRED ->
            "This PDF is password-protected. Enter the password to open or process it."
        ErrorCode.INVALID_PASSWORD ->
            "The password entered is incorrect. Please try again."
        ErrorCode.CONVERSION_FAILED ->
            "The conversion could not be completed. Your original file was not changed."
        ErrorCode.PROCESS_CANCELLED ->
            "The operation was cancelled."
        ErrorCode.OUT_OF_MEMORY ->
            "This file is too large for available memory. Try lowering resolution or quality."
        ErrorCode.OUTPUT_VALIDATION_FAILED ->
            "The generated file could not be verified and was discarded for safety."
        ErrorCode.ARCHIVE_UNSAFE ->
            "This archive contains unsafe paths or exceeds extraction safety limits and was blocked."
        ErrorCode.REQUIRES_EXTERNAL_ENGINE ->
            "This conversion requires an external rendering engine and is not supported locally. Your file was not uploaded."
        ErrorCode.MODEL_UNAVAILABLE ->
            "The OCR language model is not yet available on this device. Connect via Google Play Services to download it."
        ErrorCode.INVALID_PARAMETERS ->
            "One or more conversion settings are invalid. Please review and try again."
    }
}
