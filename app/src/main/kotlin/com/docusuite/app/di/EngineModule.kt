package com.docusuite.app.di

import android.content.Context
import com.docusuite.conversion.core.DefaultConversionRegistry
import com.docusuite.conversion.image.ImageConversionEngine
import com.docusuite.conversion.pdf.PdfConversionEngine
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.domain.engine.ConversionRegistry
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object EngineModule {

    @Provides
    @Singleton
    fun provideImageConversionEngine(
        fileInspector: SafFileInspector,
        tempFileManager: TempFileManager,
        outputSaver: OutputSaver
    ): ImageConversionEngine = ImageConversionEngine(fileInspector, tempFileManager, outputSaver)

    @Provides
    @Singleton
    fun providePdfConversionEngine(
        @ApplicationContext context: Context,
        fileInspector: SafFileInspector,
        tempFileManager: TempFileManager,
        outputSaver: OutputSaver
    ): PdfConversionEngine = PdfConversionEngine(context, fileInspector, tempFileManager, outputSaver)

    @Provides
    @Singleton
    fun provideConversionRegistry(
        imageEngine: ImageConversionEngine,
        pdfEngine: PdfConversionEngine
    ): ConversionRegistry = DefaultConversionRegistry(
        engines = listOf(imageEngine, pdfEngine)
    )
}
