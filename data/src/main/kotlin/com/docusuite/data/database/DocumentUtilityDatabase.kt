package com.docusuite.data.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "files")
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "extension") val extension: String,
    @ColumnInfo(name = "file_size") val fileSize: Long,
    @ColumnInfo(name = "source_uri") val sourceUri: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "modified_at") val modifiedAt: Long,
    @ColumnInfo(name = "category") val category: String,
    @ColumnInfo(name = "is_starred") val isStarred: Boolean = false
)

@Entity(tableName = "conversion_history")
data class ConversionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "source_file_name") val sourceFileName: String,
    @ColumnInfo(name = "source_format") val sourceFormat: String,
    @ColumnInfo(name = "target_format") val targetFormat: String,
    @ColumnInfo(name = "output_uri") val outputUri: String?,
    @ColumnInfo(name = "output_file_name") val outputFileName: String?,
    @ColumnInfo(name = "output_size_bytes") val outputSizeBytes: Long,
    @ColumnInfo(name = "conversion_status") val conversionStatus: String,
    @ColumnInfo(name = "conversion_duration") val conversionDuration: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "error_code") val errorCode: String?,
    @ColumnInfo(name = "error_message") val errorMessage: String?
)

@Entity(tableName = "scan_documents")
data class ScanDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "document_name") val documentName: String,
    @ColumnInfo(name = "page_count") val pageCount: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "modified_at") val modifiedAt: Long,
    @ColumnInfo(name = "export_uri") val exportUri: String?,
    @ColumnInfo(name = "ocr_language") val ocrLanguage: String?,
    @ColumnInfo(name = "extracted_text_preview") val extractedTextPreview: String?
)

@Dao
interface FileDao {
    @Query("SELECT * FROM files ORDER BY modified_at DESC")
    fun observeAll(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE is_starred = 1 ORDER BY modified_at DESC")
    fun observeStarred(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files ORDER BY modified_at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<FileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FileEntity): Long

    @Query("UPDATE files SET is_starred = :starred WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean)

    @Query("UPDATE files SET display_name = :newName, modified_at = :modifiedAt WHERE id = :id")
    suspend fun rename(id: Long, newName: String, modifiedAt: Long)

    @Query("DELETE FROM files WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM files")
    suspend fun clearAll()
}

@Dao
interface ConversionHistoryDao {
    @Query("SELECT * FROM conversion_history ORDER BY created_at DESC")
    fun observeAll(): Flow<List<ConversionHistoryEntity>>

    @Query("SELECT * FROM conversion_history ORDER BY created_at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ConversionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ConversionHistoryEntity): Long

    @Query("DELETE FROM conversion_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM conversion_history")
    suspend fun clearAll()
}

@Dao
interface ScanDocumentDao {
    @Query("SELECT * FROM scan_documents ORDER BY modified_at DESC")
    fun observeAll(): Flow<List<ScanDocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScanDocumentEntity): Long

    @Query("DELETE FROM scan_documents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scan_documents")
    suspend fun clearAll()
}

@Database(
    entities = [
        FileEntity::class,
        ConversionHistoryEntity::class,
        ScanDocumentEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DocumentUtilityDatabase : RoomDatabase() {
    abstract fun fileDao(): FileDao
    abstract fun conversionHistoryDao(): ConversionHistoryDao
    abstract fun scanDocumentDao(): ScanDocumentDao
}
