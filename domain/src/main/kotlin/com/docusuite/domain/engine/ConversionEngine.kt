package com.docusuite.domain.engine

import com.docusuite.domain.model.ConversionProgress
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.FileFormat

/**
 * Independent conversion engine adapter contract.
 * New formats can be registered without modifying UI or orchestration layers.
 */
interface ConversionEngine {
    val engineId: String

    fun supports(sourceFormat: FileFormat, targetFormat: FileFormat): Boolean

    suspend fun convert(
        request: ConversionRequest,
        onProgress: (ConversionProgress) -> Unit = {}
    ): ConversionResult
}

interface ConversionRegistry {
    fun findEngine(sourceFormat: FileFormat, targetFormat: FileFormat): ConversionEngine?
    fun allEngines(): List<ConversionEngine>
    fun supportedTargetsFor(sourceFormat: FileFormat): List<FileFormat>
}
