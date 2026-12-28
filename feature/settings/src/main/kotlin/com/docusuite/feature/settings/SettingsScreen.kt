package com.docusuite.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.PrivacyConfirmationDialog
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.TempFileManager
import com.docusuite.domain.model.CompressionLevel
import com.docusuite.domain.model.ThemeMode
import com.docusuite.domain.model.UserSettings
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: ConversionHistoryRepository,
    private val tempFileManager: TempFileManager
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepository.observeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun cacheSizeBytes(): Long = tempFileManager.currentCacheBytes()

    fun setTheme(mode: ThemeMode) = viewModelScope.launch {
        settingsRepository.updateSettings { it.copy(themeMode = mode) }
    }

    fun setImageQuality(quality: Int) = viewModelScope.launch {
        settingsRepository.updateSettings { it.copy(defaultImageQuality = quality.coerceIn(10, 100)) }
    }

    fun setPdfCompression(level: CompressionLevel) = viewModelScope.launch {
        settingsRepository.updateSettings { it.copy(defaultPdfCompression = level) }
    }

    fun setStripMetadata(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.updateSettings { it.copy(stripMetadataByDefault = enabled) }
    }

    fun setLanguage(lang: String) = viewModelScope.launch {
        settingsRepository.updateSettings { it.copy(applicationLanguage = lang) }
    }

    fun clearTempCache(): Long = tempFileManager.clearAllCache()

    fun clearHistory() = viewModelScope.launch {
        historyRepository.clearAll()
    }
}

@Composable
fun SettingsScreen(
    appVersionName: String = "0.1.0-alpha",
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var cacheBytes by remember { mutableLongStateOf(viewModel.cacheSizeBytes()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.lg)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }

        if (statusMsg != null) {
            item {
                StatusBanner(message = statusMsg!!, isSuccess = true, onDismiss = { statusMsg = null })
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(DocuSpacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setTheme(mode) },
                                label = { Text(mode.label.substringBefore(' ')) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(DocuSpacing.md))
                    Text("Language (Localization Ready)", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(DocuSpacing.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        FilterChip(
                            selected = settings.applicationLanguage == "en",
                            onClick = {
                                if (settings.applicationLanguage != "en") {
                                    viewModel.setLanguage("en")
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                        ctx.getSystemService(android.app.LocaleManager::class.java)?.let { lm ->
                                            val desired = android.os.LocaleList.forLanguageTags("en")
                                            if (lm.applicationLocales != desired) lm.applicationLocales = desired
                                        }
                                    }
                                    statusMsg = "Language updated to English."
                                }
                            },
                            label = { Text("English") }
                        )
                        FilterChip(
                            selected = settings.applicationLanguage == "hi",
                            onClick = {
                                if (settings.applicationLanguage != "hi") {
                                    viewModel.setLanguage("hi")
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                        ctx.getSystemService(android.app.LocaleManager::class.java)?.let { lm ->
                                            val desired = android.os.LocaleList.forLanguageTags("hi")
                                            if (lm.applicationLocales != desired) lm.applicationLocales = desired
                                        }
                                    }
                                    statusMsg = "भाषा हिन्दी में बदल दी गई है।"
                                }
                            },
                            label = { Text("हिन्दी (Hindi)") }
                        )
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                    Text("Conversion Defaults", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(DocuSpacing.sm))
                    Text(
                        "Default Image Quality: ${settings.defaultImageQuality}%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.defaultImageQuality.toFloat(),
                        onValueChange = { viewModel.setImageQuality(it.toInt()) },
                        valueRange = 10f..100f
                    )
                    Spacer(modifier = Modifier.height(DocuSpacing.sm))
                    Text("Default PDF Compression", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(DocuSpacing.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        CompressionLevel.entries.forEach { level ->
                            FilterChip(
                                selected = settings.defaultPdfCompression == level,
                                onClick = { viewModel.setPdfCompression(level) },
                                label = { Text(level.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(DocuSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Strip EXIF Metadata by Default", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Removes camera & GPS tags when converting images",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.stripMetadataByDefault,
                            onCheckedChange = viewModel::setStripMetadata
                        )
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                    Text("Storage Management", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(DocuSpacing.xs))
                    Text(
                        "Temporary conversion cache: ${Formatters.formatBytes(cacheBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(DocuSpacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        Button(onClick = {
                            val freed = viewModel.clearTempCache()
                            cacheBytes = viewModel.cacheSizeBytes()
                            statusMsg = "Cleared ${Formatters.formatBytes(freed)} of temporary cache."
                        }) {
                            Text("Clear Cache")
                        }
                        OutlinedButton(onClick = { confirmClearHistory = true }) {
                            Text("Clear History")
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                    Text("Privacy & About", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(DocuSpacing.xs))
                    Text(
                        "DocuSuite processes documents locally on your device. No silent uploads, no document tracking, no ads in MVP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(DocuSpacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        OutlinedButton(onClick = { showPrivacyDialog = true }) {
                            Text("Privacy Policy")
                        }
                    }
                    Spacer(modifier = Modifier.height(DocuSpacing.md))
                    Text(
                        "Version $appVersionName • Play Store Target API 36",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPrivacyDialog) {
        PrivacyConfirmationDialog(
            title = "Privacy Policy (Offline-First)",
            message = "All conversions, PDF tools, archives, and QR generation run locally on your device. Camera access is requested only when you open the Document Scanner. OCR runs on-device via Google Play Services ML Kit models. You can delete history and temporary cache anytime.",
            confirmLabel = "Close",
            dismissLabel = "Done",
            onConfirm = { showPrivacyDialog = false },
            onDismiss = { showPrivacyDialog = false }
        )
    }

    if (confirmClearHistory) {
        PrivacyConfirmationDialog(
            title = "Clear Conversion History?",
            message = "This removes local history log entries only. Your actual converted files will not be deleted.",
            confirmLabel = "Clear",
            onConfirm = {
                viewModel.clearHistory()
                confirmClearHistory = false
                statusMsg = "Conversion history cleared."
            },
            onDismiss = { confirmClearHistory = false }
        )
    }
}
