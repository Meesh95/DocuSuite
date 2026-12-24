package com.docusuite.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.docusuite.domain.model.CompressionLevel
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.SavePreference
import com.docusuite.domain.model.ThemeMode
import com.docusuite.domain.model.UserSettings
import com.docusuite.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.docuDataStore: DataStore<Preferences> by preferencesDataStore(name = "docusuite_settings")

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("app_language")
        val DEFAULT_IMAGE_QUALITY = intPreferencesKey("default_image_quality")
        val DEFAULT_PDF_COMPRESSION = stringPreferencesKey("default_pdf_compression")
        val PREFERRED_OUTPUT_FORMAT = stringPreferencesKey("preferred_output_format")
        val SAVE_PREFERENCE = stringPreferencesKey("save_preference")
        val STRIP_METADATA = booleanPreferencesKey("strip_metadata_default")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    override fun observeSettings(): Flow<UserSettings> = context.docuDataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            applicationLanguage = prefs[Keys.LANGUAGE] ?: "en",
            defaultImageQuality = (prefs[Keys.DEFAULT_IMAGE_QUALITY] ?: 85).coerceIn(10, 100),
            defaultPdfCompression = prefs[Keys.DEFAULT_PDF_COMPRESSION]
                ?.let { runCatching { CompressionLevel.valueOf(it) }.getOrNull() }
                ?: CompressionLevel.MEDIUM,
            preferredOutputFormat = prefs[Keys.PREFERRED_OUTPUT_FORMAT]
                ?.let { FileFormat.fromExtension(it) }
                ?.takeIf { it != FileFormat.UNKNOWN }
                ?: FileFormat.PDF,
            savePreference = prefs[Keys.SAVE_PREFERENCE]
                ?.let { runCatching { SavePreference.valueOf(it) }.getOrNull() }
                ?: SavePreference.ASK_DESTINATION,
            stripMetadataByDefault = prefs[Keys.STRIP_METADATA] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
        )
    }

    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val current = observeSettings().first()
        val updated = transform(current)
        context.docuDataStore.edit { prefs ->
            prefs[Keys.THEME] = updated.themeMode.name
            prefs[Keys.LANGUAGE] = updated.applicationLanguage
            prefs[Keys.DEFAULT_IMAGE_QUALITY] = updated.defaultImageQuality.coerceIn(10, 100)
            prefs[Keys.DEFAULT_PDF_COMPRESSION] = updated.defaultPdfCompression.name
            prefs[Keys.PREFERRED_OUTPUT_FORMAT] = updated.preferredOutputFormat.extension
            prefs[Keys.SAVE_PREFERENCE] = updated.savePreference.name
            prefs[Keys.STRIP_METADATA] = updated.stripMetadataByDefault
            prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
        }
    }
}
