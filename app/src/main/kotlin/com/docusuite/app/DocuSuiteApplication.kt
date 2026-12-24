package com.docusuite.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.docusuite.core.file.TempFileManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DocuSuiteApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var tempFileManager: TempFileManager

    override fun onCreate() {
        super.onCreate()
        // Sweep stale temporary conversion scratch files (>24h old) on startup
        tempFileManager.sweepStaleFiles()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
