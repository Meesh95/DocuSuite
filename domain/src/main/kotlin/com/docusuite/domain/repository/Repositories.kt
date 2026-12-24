package com.docusuite.domain.repository

import com.docusuite.domain.model.ConversionHistoryItem
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.model.ScanDocument
import com.docusuite.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow

interface FileRepository {
    fun observeFiles(): Flow<List<DocumentFile>>
    fun observeStarredFiles(): Flow<List<DocumentFile>>
    fun observeRecentFiles(limit: Int = 20): Flow<List<DocumentFile>>
    suspend fun upsertFile(file: DocumentFile): Long
    suspend fun setStarred(id: Long, starred: Boolean)
    suspend fun renameDisplay(id: Long, newName: String)
    suspend fun deleteFileEntry(id: Long)
    suspend fun clearAll()
}

interface ConversionHistoryRepository {
    fun observeHistory(): Flow<List<ConversionHistoryItem>>
    fun observeRecentHistory(limit: Int = 20): Flow<List<ConversionHistoryItem>>
    suspend fun insert(item: ConversionHistoryItem): Long
    suspend fun delete(id: Long)
    suspend fun clearAll()
}

interface ScanDocumentRepository {
    fun observeScans(): Flow<List<ScanDocument>>
    suspend fun upsert(scan: ScanDocument): Long
    suspend fun delete(id: Long)
    suspend fun clearAll()
}

interface SettingsRepository {
    fun observeSettings(): Flow<UserSettings>
    suspend fun updateSettings(transform: (UserSettings) -> UserSettings)
}

/**
 * Future monetization seam (ADR-007).
 * MVP returns free entitlement for every feature with zero ads or paywalls.
 */
interface EntitlementProvider {
    fun isPremiumActive(): Flow<Boolean>
    suspend fun canUseFeature(featureKey: String): Boolean
}
