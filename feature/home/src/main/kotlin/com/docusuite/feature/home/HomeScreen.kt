package com.docusuite.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.EmptyStateCard
import com.docusuite.core.design.components.SectionHeader
import com.docusuite.core.design.components.ToolCard
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.StorageChecker
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.model.ToolCatalog
import com.docusuite.domain.repository.FileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    fileRepository: FileRepository,
    storageChecker: StorageChecker
) : ViewModel() {
    val recentFiles: StateFlow<List<DocumentFile>> = fileRepository
        .observeRecentFiles(limit = 6)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val freeStorageBytes: Long = storageChecker.availableBytes()
}

@Composable
fun HomeScreen(
    onNavigateToRoute: (String) -> Unit,
    onOpenToolsTab: () -> Unit,
    onOpenFilesTab: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    val filteredTools = remember(searchQuery) {
        if (searchQuery.isBlank()) emptyList() else ToolCatalog.search(searchQuery)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.lg)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = "DocuSuite Logo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(DocuSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DocuSuite",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Offline-first document converter & PDF utility",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Local",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search tools (PDF, merge, JPG, OCR, ZIP...)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium
            )
        }

        if (searchQuery.isNotBlank()) {
            item {
                SectionHeader(title = "Search Results (${filteredTools.size})")
            }
            if (filteredTools.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Search,
                        title = "No matching tools",
                        message = "Try searching for PDF, Image, Merge, OCR, or Archive."
                    )
                }
            } else {
                items(filteredTools, key = { it.id }) { tool ->
                    ToolCard(
                        title = tool.title,
                        subtitle = tool.subtitle,
                        icon = iconForToolId(tool.id),
                        badge = tool.badge,
                        onClick = { onNavigateToRoute(tool.route) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            item {
                SectionHeader(title = "Quick Actions", actionLabel = "All tools", onActionClick = onOpenToolsTab)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.md)) {
                        ToolCard(
                            title = "Scan Document",
                            subtitle = "Camera scan to PDF",
                            icon = Icons.Rounded.DocumentScanner,
                            badge = "OCR",
                            onClick = { onNavigateToRoute("scanner/camera") },
                            modifier = Modifier.weight(1f)
                        )
                        ToolCard(
                            title = "Images to PDF",
                            subtitle = "Combine photos cleanly",
                            icon = Icons.Rounded.PictureAsPdf,
                            onClick = { onNavigateToRoute("pdf/from_image") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.md)) {
                        ToolCard(
                            title = "Merge PDFs",
                            subtitle = "Join & reorder files",
                            icon = Icons.Rounded.Merge,
                            onClick = { onNavigateToRoute("pdf/merge") },
                            modifier = Modifier.weight(1f)
                        )
                        ToolCard(
                            title = "Convert Image",
                            subtitle = "JPG, PNG, WebP, BMP",
                            icon = Icons.Rounded.Image,
                            onClick = { onNavigateToRoute("image/convert") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ToolCard(
                        title = "Open & Read Any File",
                        subtitle = "PDF, images, text, Word, Excel, PowerPoint & ZIP offline",
                        icon = Icons.Rounded.FolderOpen,
                        badge = "Reader",
                        onClick = { onNavigateToRoute("files/viewer") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DocuSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Available Device Storage",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Files stay on your device — never auto-uploaded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = Formatters.formatBytes(viewModel.freeStorageBytes),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Recent Files", actionLabel = "View all", onActionClick = onOpenFilesTab)
            }
            if (recentFiles.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.FolderOpen,
                        title = "No recent files yet",
                        message = "Files you convert, scan, or create will appear here automatically.",
                        actionLabel = "Explore Tools",
                        onAction = onOpenToolsTab
                    )
                }
            } else {
                items(recentFiles, key = { it.id }) { file ->
                    Card(
                        onClick = {
                            val encoded = java.net.URLEncoder.encode(file.sourceUri, "UTF-8")
                            onNavigateToRoute("files/viewer?uri=$encoded")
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
                            Icon(
                                imageVector = Icons.Rounded.TextSnippet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(DocuSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${file.extension.uppercase()} • ${Formatters.formatBytes(file.fileSize)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun iconForToolId(id: String): ImageVector = when {
    id.startsWith("pdf") -> Icons.Rounded.PictureAsPdf
    id.startsWith("img") -> Icons.Rounded.Image
    id.startsWith("scan") || id.startsWith("ocr") -> Icons.Rounded.DocumentScanner
    else -> Icons.Rounded.Description
}
