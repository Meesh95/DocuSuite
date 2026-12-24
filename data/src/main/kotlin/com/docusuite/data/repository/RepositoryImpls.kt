package com.docusuite.data.repository

import com.docusuite.data.database.ConversionHistoryDao
import com.docusuite.data.database.ConversionHistoryEntity
import com.docusuite.data.database.FileDao
import com.docusuite.data.database.FileEntity
import com.docusuite.data.database.ScanDocumentDao
import com.docusuite.data.database.ScanDocumentEntity
import com.docusuite.domain.model.ConversionHistoryItem
import com.docusuite.domain.model.ConversionStatus
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.model.FileCategory
import com.docusuite.domain.model.ScanDocument
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.EntitlementProvider
import com.docusuite.domain.repository.FileRepository
import com.docusuite.domain.repository.ScanDocumentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class RoomFileRepository(private val dao: FileDao) : FileRepository {
    override fun observeFiles(): Flow<List<DocumentFile>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeStarredFiles(): Flow<List<DocumentFile>> =
        dao.observeStarred().map { list -> list.map { it.toDomain() } }

    override fun observeRecentFiles(limit: Int): Flow<List<DocumentFile>> =
        dao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    override suspend fun upsertFile(file: DocumentFile): Long = dao.upsert(file.toEntity())

    override suspend fun setStarred(id: Long, starred: Boolean) = dao.setStarred(id, starred)

    override suspend fun renameDisplay(id: Long, newName: String) =
        dao.rename(id, newName, System.currentTimeMillis())

    override suspend fun deleteFileEntry(id: Long) = dao.deleteById(id)

    override suspend fun clearAll() = dao.clearAll()

    private fun FileEntity.toDomain() = DocumentFile(
        id = id,
        displayName = displayName,
        mimeType = mimeType,
        extension = extension,
        fileSize = fileSize,
        sourceUri = sourceUri,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        category = runCatching { FileCategory.valueOf(category) }.getOrDefault(FileCategory.OTHER),
        isStarred = isStarred
    )

    private fun DocumentFile.toEntity() = FileEntity(
        id = id,
        displayName = displayName,
        mimeType = mimeType,
        extension = extension,
        fileSize = fileSize,
        sourceUri = sourceUri,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        category = category.name,
        isStarred = isStarred
    )
}

class RoomConversionHistoryRepository(
    private val dao: ConversionHistoryDao
) : ConversionHistoryRepository {
    override fun observeHistory(): Flow<List<ConversionHistoryItem>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeRecentHistory(limit: Int): Flow<List<ConversionHistoryItem>> =
        dao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    override suspend fun insert(item: ConversionHistoryItem): Long = dao.insert(item.toEntity())

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun clearAll() = dao.clearAll()

    private fun ConversionHistoryEntity.toDomain() = ConversionHistoryItem(
        id = id,
        sourceFileName = sourceFileName,
        sourceFormat = sourceFormat,
        targetFormat = targetFormat,
        outputUri = outputUri,
        outputFileName = outputFileName,
        outputSizeBytes = outputSizeBytes,
        status = runCatching { ConversionStatus.valueOf(conversionStatus) }
            .getOrDefault(ConversionStatus.FAILED),
        durationMs = conversionDuration,
        createdAt = createdAt,
        errorCode = errorCode,
        errorMessage = errorMessage
    )

    private fun ConversionHistoryItem.toEntity() = ConversionHistoryEntity(
        id = id,
        sourceFileName = sourceFileName,
        sourceFormat = sourceFormat,
        targetFormat = targetFormat,
        outputUri = outputUri,
        outputFileName = outputFileName,
        outputSizeBytes = outputSizeBytes,
        conversionStatus = status.name,
        conversionDuration = durationMs,
        createdAt = createdAt,
        errorCode = errorCode,
        errorMessage = errorMessage
    )
}

class RoomScanDocumentRepository(
    private val dao: ScanDocumentDao
) : ScanDocumentRepository {
    override fun observeScans(): Flow<List<ScanDocument>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun upsert(scan: ScanDocument): Long = dao.upsert(scan.toEntity())

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun clearAll() = dao.clearAll()

    private fun ScanDocumentEntity.toDomain() = ScanDocument(
        id = id,
        documentName = documentName,
        pageCount = pageCount,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        exportUri = exportUri,
        ocrLanguage = ocrLanguage,
        extractedTextPreview = extractedTextPreview
    )

    private fun ScanDocument.toEntity() = ScanDocumentEntity(
        id = id,
        documentName = documentName,
        pageCount = pageCount,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        exportUri = exportUri,
        ocrLanguage = ocrLanguage,
        extractedTextPreview = extractedTextPreview
    )
}

/**
 * MVP entitlement provider: every feature is completely free with no ads or paywalls (ADR-007).
 */
class FreeMvpEntitlementProvider : EntitlementProvider {
    override fun isPremiumActive(): Flow<Boolean> = flowOf(false)
    override suspend fun canUseFeature(featureKey: String): Boolean = true
}
