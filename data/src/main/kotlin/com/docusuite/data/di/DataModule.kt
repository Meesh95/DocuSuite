package com.docusuite.data.di

import android.content.Context
import androidx.room.Room
import com.docusuite.core.common.AppDispatchers
import com.docusuite.core.common.DefaultAppDispatchers
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.StorageChecker
import com.docusuite.core.file.TempFileManager
import com.docusuite.data.database.DocumentUtilityDatabase
import com.docusuite.data.preferences.DataStoreSettingsRepository
import com.docusuite.data.repository.FreeMvpEntitlementProvider
import com.docusuite.data.repository.RoomConversionHistoryRepository
import com.docusuite.data.repository.RoomFileRepository
import com.docusuite.data.repository.RoomScanDocumentRepository
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.EntitlementProvider
import com.docusuite.domain.repository.FileRepository
import com.docusuite.domain.repository.ScanDocumentRepository
import com.docusuite.domain.repository.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDispatchers(): AppDispatchers = DefaultAppDispatchers()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DocumentUtilityDatabase =
        Room.databaseBuilder(
            context,
            DocumentUtilityDatabase::class.java,
            "docusuite.db"
        )
            // Schema exports enabled; explicit Migrations must be added for future schema bumps.
            .build()

    @Provides
    @Singleton
    fun provideFileRepository(db: DocumentUtilityDatabase): FileRepository =
        RoomFileRepository(db.fileDao())

    @Provides
    @Singleton
    fun provideHistoryRepository(db: DocumentUtilityDatabase): ConversionHistoryRepository =
        RoomConversionHistoryRepository(db.conversionHistoryDao())

    @Provides
    @Singleton
    fun provideScanRepository(db: DocumentUtilityDatabase): ScanDocumentRepository =
        RoomScanDocumentRepository(db.scanDocumentDao())

    @Provides
    @Singleton
    fun provideSettingsRepository(@ApplicationContext context: Context): SettingsRepository =
        DataStoreSettingsRepository(context)

    @Provides
    @Singleton
    fun provideEntitlementProvider(): EntitlementProvider = FreeMvpEntitlementProvider()

    @Provides
    @Singleton
    fun provideSafFileInspector(@ApplicationContext context: Context): SafFileInspector =
        SafFileInspector(context)

    @Provides
    @Singleton
    fun provideTempFileManager(@ApplicationContext context: Context): TempFileManager =
        TempFileManager(context)

    @Provides
    @Singleton
    fun provideStorageChecker(@ApplicationContext context: Context): StorageChecker =
        StorageChecker(context)

    @Provides
    @Singleton
    fun provideOutputSaver(@ApplicationContext context: Context): OutputSaver =
        OutputSaver(context)
}
