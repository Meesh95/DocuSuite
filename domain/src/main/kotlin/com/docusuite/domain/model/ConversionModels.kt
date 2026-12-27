package com.docusuite.domain.model

import com.docusuite.core.error.AppError

enum class ConversionStatus {
    QUEUED,
    PROCESSING,
    SUCCESS,
    FAILED,
    CANCELLED
}

enum class CompressionLevel(val label: String, val jpegQuality: Int, val maxEdgePx: Int) {
    LOW("Low (High Quality)", 85, 2400),
    MEDIUM("Medium (Balanced)", 68, 1600),
    HIGH("High (Smallest Size)", 48, 1100)
}

enum class ImageFilterPreset(val label: String) {
    ORIGINAL("Original"),
    AUTO_ENHANCE("Auto Enhance"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("Black & White"),
    HIGH_CONTRAST("High Contrast"),
    COLOR_DOCUMENT("Color Document")
}

enum class OcrLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English (Latin)"),
    HINDI("hi", "Hindi (Devanagari)")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class SavePreference(val label: String) {
    ASK_DESTINATION("Ask every time"),
    APP_DOCUMENTS("DocuSuite folder")
}

data class ConversionOptions(
    val quality: Int = 85,
    val dpi: Int = 150,
    val pageRangeSpec: String = "",
    val targetWidthPx: Int? = null,
    val targetHeightPx: Int? = null,
    val maintainAspectRatio: Boolean = true,
    val targetSizeBytes: Long? = null,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val filterPreset: ImageFilterPreset = ImageFilterPreset.ORIGINAL,
    val stripMetadata: Boolean = true,
    val compressionLevel: CompressionLevel = CompressionLevel.MEDIUM,
    val watermarkText: String? = null,
    val addPageNumbers: Boolean = false,
    val password: String? = null,
    val ownerPassword: String? = null,
    val ocrLanguage: OcrLanguage = OcrLanguage.ENGLISH
)

data class ConversionRequest(
    val jobId: String,
    val sourceUris: List<String>,
    val sourceFileNames: List<String>,
    val sourceFormat: FileFormat,
    val targetFormat: FileFormat,
    val outputBaseName: String,
    val destinationTreeUri: String? = null,
    val options: ConversionOptions = ConversionOptions()
)

data class ConversionProgress(
    val jobId: String,
    val fraction: Float?, // null = honestly indeterminate
    val currentStep: Int,
    val totalSteps: Int,
    val message: String
)

data class OutputArtifact(
    val uri: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

sealed interface ConversionResult {
    val jobId: String
    val durationMs: Long

    data class Success(
        override val jobId: String,
        val outputs: List<OutputArtifact>,
        override val durationMs: Long,
        val originalTotalBytes: Long = 0L,
        val warningMessage: String? = null
    ) : ConversionResult {
        val primaryOutput: OutputArtifact get() = outputs.first()
        val outputTotalBytes: Long get() = outputs.sumOf { it.sizeBytes }
    }

    data class Failure(
        override val jobId: String,
        val error: AppError,
        override val durationMs: Long
    ) : ConversionResult
}

data class ConversionHistoryItem(
    val id: Long = 0L,
    val sourceFileName: String,
    val sourceFormat: String,
    val targetFormat: String,
    val outputUri: String?,
    val outputFileName: String?,
    val outputSizeBytes: Long,
    val status: ConversionStatus,
    val durationMs: Long,
    val createdAt: Long,
    val errorCode: String? = null,
    val errorMessage: String? = null
)

data class ScanDocument(
    val id: Long = 0L,
    val documentName: String,
    val pageCount: Int,
    val createdAt: Long,
    val modifiedAt: Long,
    val exportUri: String? = null,
    val ocrLanguage: String? = null,
    val extractedTextPreview: String? = null
)

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val applicationLanguage: String = "en",
    val defaultImageQuality: Int = 85,
    val defaultPdfCompression: CompressionLevel = CompressionLevel.MEDIUM,
    val preferredOutputFormat: FileFormat = FileFormat.PDF,
    val savePreference: SavePreference = SavePreference.ASK_DESTINATION,
    val stripMetadataByDefault: Boolean = true,
    val onboardingCompleted: Boolean = false
)
