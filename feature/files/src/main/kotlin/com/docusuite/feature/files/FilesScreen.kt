package com.docusuite.feature.files

import android.content.ClipData
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.EmptyStateCard
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.domain.model.ConversionHistoryItem
import com.docusuite.domain.model.ConversionStatus
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.FileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class FilesTab(val label: String) {
    ALL("All Files"),
    STARRED("Starred"),
    HISTORY("History")
}

enum class SortOption(val label: String) {
    DATE("Newest"),
    NAME("Name"),
    SIZE("Size"),
    TYPE("Type")
}

@HiltViewModel
class FilesViewModel @Inject constructor(
    private val fileRepository: FileRepository,
    private val historyRepository: ConversionHistoryRepository,
    private val outputSaver: OutputSaver,
    private val fileInspector: SafFileInspector
) : ViewModel() {

    val files: StateFlow<List<DocumentFile>> = fileRepository.observeFiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<ConversionHistoryItem>> = historyRepository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun isAccessible(uri: String): Boolean = fileInspector.isUriAccessible(uri)

    fun shareableUri(uri: String): Uri = outputSaver.toShareableUri(uri)

    fun toggleStar(file: DocumentFile) = viewModelScope.launch {
        fileRepository.setStarred(file.id, !file.isStarred)
    }

    fun deleteFile(file: DocumentFile) = viewModelScope.launch {
        outputSaver.deleteIfAppManaged(file.sourceUri)
        fileRepository.deleteFileEntry(file.id)
    }

    fun deleteHistory(id: Long) = viewModelScope.launch {
        historyRepository.delete(id)
    }
}

@Composable
fun FilesScreen(
    onOpenFile: (String?) -> Unit = {},
    viewModel: FilesViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val files by viewModel.files.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(FilesTab.ALL) }
    var sortOption by remember { mutableStateOf(SortOption.DATE) }
    var message by remember { mutableStateOf<String?>(null) }

    val displayedFiles = remember(files, activeTab, sortOption) {
        val base = if (activeTab == FilesTab.STARRED) files.filter { it.isStarred } else files
        when (sortOption) {
            SortOption.DATE -> base.sortedByDescending { it.modifiedAt }
            SortOption.NAME -> base.sortedBy { it.displayName.lowercase() }
            SortOption.SIZE -> base.sortedByDescending { it.fileSize }
            SortOption.TYPE -> base.sortedBy { it.extension.lowercase() }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Files & History", style = MaterialTheme.typography.headlineSmall)
                androidx.compose.material3.OutlinedButton(onClick = { onOpenFile(null) }) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                    Text("Open File")
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                items(FilesTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label) }
                    )
                }
            }
        }

        if (activeTab != FilesTab.HISTORY) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                    items(SortOption.entries) { opt ->
                        FilterChip(
                            selected = sortOption == opt,
                            onClick = { sortOption = opt },
                            label = { Text("Sort: ${opt.label}") }
                        )
                    }
                }
            }
        }

        if (message != null) {
            item {
                StatusBanner(message = message!!, isError = true, onDismiss = { message = null })
            }
        }

        if (activeTab == FilesTab.HISTORY) {
            if (history.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        title = "No conversion history",
                        message = "Completed and failed conversion jobs will be logged locally here."
                    )
                }
            } else {
                items(history, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DocuSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.sourceFileName} (${item.sourceFormat} → ${item.targetFormat})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(modifier = Modifier.height(DocuSpacing.xs))
                                val statusLine = if (item.status == ConversionStatus.SUCCESS) {
                                    "Success • ${Formatters.formatBytes(item.outputSizeBytes)} • ${Formatters.formatDurationMs(item.durationMs)}"
                                } else {
                                    "${item.status.name} • ${item.errorMessage ?: "Error"}"
                                }
                                Text(
                                    text = statusLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.status == ConversionStatus.SUCCESS) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            IconButton(onClick = { viewModel.deleteHistory(item.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove history entry")
                            }
                        }
                    }
                }
            }
        } else {
            if (displayedFiles.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.FolderOpen,
                        title = if (activeTab == FilesTab.STARRED) "No starred files" else "No saved files yet",
                        message = "Outputs created with DocuSuite will appear here for quick sharing and organization."
                    )
                }
            } else {
                items(displayedFiles, key = { it.id }) { file ->
                    Card(
                        onClick = {
                            if (viewModel.isAccessible(file.sourceUri)) {
                                onOpenFile(file.sourceUri)
                            } else {
                                message = "File URI is no longer accessible or permission was revoked."
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DocuSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${file.extension.uppercase()} • ${Formatters.formatBytes(file.fileSize)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.toggleStar(file) }) {
                                Icon(
                                    imageVector = if (file.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = if (file.isStarred) "Unstar file" else "Star file"
                                )
                            }
                            IconButton(onClick = {
                                if (!viewModel.isAccessible(file.sourceUri)) {
                                    message = "File URI is no longer accessible or permission was revoked."
                                } else {
                                    runCatching {
                                        val shareUri = viewModel.shareableUri(file.sourceUri)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = file.mimeType
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            clipData = ClipData.newRawUri(file.displayName, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share ${file.displayName}"))
                                    }.onFailure {
                                        message = "Could not open share dialog for this file."
                                    }
                                }
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share file")
                            }
                            IconButton(onClick = { viewModel.deleteFile(file) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete file")
                            }
                        }
                    }
                }
            }
        }
    }
}
