package com.docusuite.feature.home

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.EmptyStateCard
import com.docusuite.core.design.components.SectionHeader
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.components.ToolCard
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.InspectedFile
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.StorageChecker
import com.docusuite.domain.model.ConversionStatus
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.ToolCatalog
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.FileRepository
import com.docusuite.domain.repository.ScanDocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.net.URLEncoder
import javax.inject.Inject

data class RecentWorkItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val timestamp: Long,
    val uri: String?,
    val isScan: Boolean = false
)

data class ConversionOptionAction(
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: ImageVector
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    fileRepository: FileRepository,
    historyRepository: ConversionHistoryRepository,
    scanRepository: ScanDocumentRepository,
    val fileInspector: SafFileInspector,
    storageChecker: StorageChecker
) : ViewModel() {

    val recentWorks: StateFlow<List<RecentWorkItem>> = combine(
        fileRepository.observeRecentFiles(limit = 15),
        scanRepository.observeScans(),
        historyRepository.observeRecentHistory(limit = 15)
    ) { files, scans, history ->
        val items = mutableListOf<RecentWorkItem>()
        val seenUris = mutableSetOf<String>()

        scans.forEach { scan ->
            val u = scan.exportUri
            if (!u.isNullOrBlank()) seenUris.add(u)
            items.add(
                RecentWorkItem(
                    key = "scan_${scan.id}",
                    title = scan.documentName,
                    subtitle = "${scan.pageCount} page(s) scanned",
                    badge = "SCAN",
                    timestamp = scan.modifiedAt,
                    uri = u,
                    isScan = true
                )
            )
        }

        files.forEach { file ->
            if (file.sourceUri !in seenUris) {
                seenUris.add(file.sourceUri)
                items.add(
                    RecentWorkItem(
                        key = "file_${file.id}",
                        title = file.displayName,
                        subtitle = "${file.extension.uppercase()} • ${Formatters.formatBytes(file.fileSize)}",
                        badge = file.category.displayName.uppercase(),
                        timestamp = file.modifiedAt,
                        uri = file.sourceUri
                    )
                )
            }
        }

        history.forEach { h ->
            val u = h.outputUri
            if (u.isNullOrBlank() || u !in seenUris) {
                if (!u.isNullOrBlank()) seenUris.add(u)
                val statusLabel = if (h.status == ConversionStatus.SUCCESS) {
                    "${h.sourceFormat} → ${h.targetFormat} • ${Formatters.formatBytes(h.outputSizeBytes)}"
                } else {
                    "${h.status.name}: ${h.sourceFormat} → ${h.targetFormat}"
                }
                items.add(
                    RecentWorkItem(
                        key = "hist_${h.id}",
                        title = h.outputFileName ?: h.sourceFileName,
                        subtitle = statusLabel,
                        badge = if (h.status == ConversionStatus.SUCCESS) h.targetFormat else h.status.name,
                        timestamp = h.createdAt,
                        uri = u
                    )
                )
            }
        }

        items.sortedByDescending { it.timestamp }.take(20)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val freeStorageBytes: Long = storageChecker.availableBytes()

    fun isAccessible(uri: String): Boolean = fileInspector.isUriAccessible(uri)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToRoute: (String) -> Unit,
    onOpenToolsTab: () -> Unit,
    onOpenFilesTab: () -> Unit,
    externalSuccessMessage: String? = null,
    onDismissExternalSuccess: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recentWorks by viewModel.recentWorks.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var inspectedSelection by remember { mutableStateOf<InspectedFile?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val filteredTools = remember(searchQuery) {
        if (searchQuery.isBlank()) emptyList() else ToolCatalog.search(searchQuery)
    }

    // Pick ANY file from internal storage and present all genuinely supported conversion/action options!
    val pickAndConvertLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.fileInspector.takePersistableReadPermission(uri)
            scope.launch {
                runCatching { viewModel.fileInspector.inspect(uri.toString()) }
                    .onSuccess {
                        inspectedSelection = it
                        bannerMessage = null
                    }
                    .onFailure {
                        bannerMessage = it.message ?: "Unable to read the selected file."
                    }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.lg)
    ) {
        // Minimal Header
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
                        text = "Scan, read & convert offline",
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

        if (!externalSuccessMessage.isNullOrBlank()) {
            item {
                StatusBanner(
                    message = externalSuccessMessage,
                    isSuccess = true,
                    onDismiss = onDismissExternalSuccess
                )
            }
        }

        if (bannerMessage != null) {
            item {
                StatusBanner(
                    message = bannerMessage!!,
                    isError = true,
                    onDismiss = { bannerMessage = null }
                )
            }
        }

        // Two Minimal Primary Hero Actions (Clean, uncluttered!)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)) {
                Button(
                    onClick = { onNavigateToRoute("scanner/camera") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(DocuSpacing.md))
                    Column {
                        Text("Scan / Click Document", style = MaterialTheme.typography.titleMedium)
                        Text("Auto-adjust corners, edit, save or PDF", style = MaterialTheme.typography.labelSmall)
                    }
                }

                OutlinedButton(
                    onClick = { pickAndConvertLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(DocuSpacing.md))
                    Column {
                        Text("Pick File & Convert", style = MaterialTheme.typography.titleMedium)
                        Text("Choose any file from phone storage for all options", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Compact Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search any tool (merge, split, OCR, ZIP...)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium
            )
        }

        if (searchQuery.isNotBlank()) {
            item { SectionHeader(title = "Matching Tools (${filteredTools.size})") }
            if (filteredTools.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Search,
                        title = "No matching tools",
                        message = "Try PDF, Image, Merge, OCR, or Archive."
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
            // All Recent Work (Scans + Files + Conversions — directly accessible!)
            item {
                SectionHeader(
                    title = "Recent Work",
                    actionLabel = "All files",
                    onActionClick = onOpenFilesTab
                )
            }
            if (recentWorks.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        title = "Your recent work appears here",
                        message = "Scanned documents, converted files, and edits will show up right here for one-tap access.",
                        actionLabel = "Explore All Tools",
                        onAction = onOpenToolsTab
                    )
                }
            } else {
                items(recentWorks, key = { it.key }) { work ->
                    Card(
                        onClick = {
                            val u = work.uri
                            if (u.isNullOrBlank()) {
                                bannerMessage = "This entry has no output file saved."
                            } else if (!viewModel.isAccessible(u)) {
                                bannerMessage = "This file was moved or permission expired."
                            } else {
                                val encoded = android.net.Uri.encode(u)
                                onNavigateToRoute("files/viewer?uri=$encoded")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DocuSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    imageVector = when {
                                        work.isScan -> Icons.Rounded.DocumentScanner
                                        work.badge == "IMAGE" -> Icons.Rounded.Image
                                        work.badge == "PDF" -> Icons.Rounded.PictureAsPdf
                                        else -> Icons.Rounded.TextSnippet
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(DocuSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = work.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = work.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = work.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    onClick = onOpenToolsTab,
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(DocuSpacing.md))
                            Column {
                                Text("Browse All Tools", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Free space: ${Formatters.formatBytes(viewModel.freeStorageBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text("Open", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    // Bottom sheet showing ALL supported conversion & reader options for the selected file!
    val selected = inspectedSelection
    if (selected != null) {
        val options = remember(selected) { buildConversionOptionsForFile(selected) }
        ModalBottomSheet(
            onDismissRequest = { inspectedSelection = null },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = DocuSpacing.lg)
                    .padding(bottom = DocuSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)
            ) {
                Text(
                    text = selected.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${selected.resolvedFormat.displayName} • ${Formatters.formatBytes(selected.sizeBytes)} • Choose an action",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (selected.extensionMismatch) {
                    StatusBanner(
                        message = "Note: File extension differs from detected format (${selected.signature.name}).",
                        isError = false
                    )
                }
                Spacer(modifier = Modifier.height(DocuSpacing.xs))
                options.forEach { opt ->
                    Card(
                        onClick = {
                            inspectedSelection = null
                            onNavigateToRoute(opt.route)
                        },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DocuSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(opt.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(DocuSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(opt.title, style = MaterialTheme.typography.titleSmall)
                                Text(opt.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildConversionOptionsForFile(file: InspectedFile): List<ConversionOptionAction> {
    val encodedUri = android.net.Uri.encode(file.uri)
    val viewerOption = ConversionOptionAction(
        title = "Open & Read File",
        subtitle = "View right inside DocuSuite offline",
        route = "files/viewer?uri=$encodedUri",
        icon = Icons.Rounded.FolderOpen
    )
    val infoOption = ConversionOptionAction(
        title = "File Info & Signature",
        subtitle = "Inspect MIME type, size & magic bytes",
        route = "utilities/file_info",
        icon = Icons.Rounded.Info
    )
    return when (file.resolvedFormat) {
        FileFormat.PDF -> listOf(
            viewerOption,
            ConversionOptionAction("PDF to JPG / PNG / WebP", "Export pages as images (72–300 DPI)", "pdf/to_image?uri=$encodedUri", Icons.Rounded.Image),
            ConversionOptionAction("PDF to Text", "Extract embedded text layer", "pdf/extract_text?uri=$encodedUri", Icons.Rounded.TextSnippet),
            ConversionOptionAction("Compress PDF", "Reduce size with honest comparison", "pdf/compress?uri=$encodedUri", Icons.Rounded.SwapHoriz),
            ConversionOptionAction("Merge PDFs", "Combine with other PDF files", "pdf/merge?uri=$encodedUri", Icons.Rounded.PictureAsPdf),
            ConversionOptionAction("Split / Extract Pages", "Split by range or individual pages", "pdf/split?uri=$encodedUri", Icons.Rounded.PictureAsPdf),
            ConversionOptionAction("Organize / Rotate Pages", "Rotate or pick page order", "pdf/organize?uri=$encodedUri", Icons.Rounded.PictureAsPdf),
            ConversionOptionAction("Watermark & Page Numbers", "Stamp text watermark or page numbers", "pdf/watermark?uri=$encodedUri", Icons.Rounded.PictureAsPdf),
            ConversionOptionAction("Protect / Unlock PDF", "Encrypt or unlock with valid password", "pdf/security?uri=$encodedUri", Icons.Rounded.Shield),
            infoOption
        )
        FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP, FileFormat.BMP, FileFormat.GIF, FileFormat.HEIC -> listOf(
            viewerOption,
            ConversionOptionAction("Convert Image Format", "JPG, PNG, or WebP output", "image/convert?uri=$encodedUri", Icons.Rounded.SwapHoriz),
            ConversionOptionAction("Resize, Edit & Color Grade", "Mirror, rotate, resize & enhance", "image/edit?uri=$encodedUri", Icons.Rounded.Image),
            ConversionOptionAction("Compress Image", "Quality or target KB size", "image/compress?uri=$encodedUri", Icons.Rounded.Image),
            ConversionOptionAction("Convert to PDF", "Save photo(s) as PDF document", "pdf/from_image?uri=$encodedUri", Icons.Rounded.PictureAsPdf),
            ConversionOptionAction("Extract Text (OCR EN/HI)", "Read text from photo on-device", "scanner/ocr", Icons.Rounded.DocumentScanner),
            ConversionOptionAction("Image Metadata (EXIF)", "View or strip camera & GPS tags", "utilities/exif", Icons.Rounded.Info)
        )
        FileFormat.DOCX, FileFormat.XLSX, FileFormat.PPTX -> listOf(
            viewerOption,
            ConversionOptionAction("Extract to TXT / CSV / HTML", "Offline OOXML text & table extraction", "document/office?uri=$encodedUri", Icons.Rounded.SwapHoriz),
            infoOption
        )
        FileFormat.TXT, FileFormat.MARKDOWN, FileFormat.HTML, FileFormat.CSV -> listOf(
            viewerOption,
            ConversionOptionAction("Convert to PDF / HTML / TXT", "Format-preserving local conversion", "document/text?uri=$encodedUri", Icons.Rounded.SwapHoriz),
            ConversionOptionAction("Word & Character Counter", "Count words, lines & read time", "utilities/word_count", Icons.Rounded.TextSnippet),
            infoOption
        )
        FileFormat.ZIP, FileFormat.TAR, FileFormat.GZIP -> listOf(
            viewerOption,
            ConversionOptionAction("Inspect & Safely Extract", "ZIP-Slip & bomb protected extraction", "document/archive?uri=$encodedUri", Icons.Rounded.Archive),
            infoOption
        )
        else -> listOf(
            viewerOption,
            infoOption
        )
    }
}

private fun iconForToolId(id: String): ImageVector = when {
    id.startsWith("pdf") -> Icons.Rounded.PictureAsPdf
    id.startsWith("img") -> Icons.Rounded.Image
    id.startsWith("scan") || id.startsWith("ocr") -> Icons.Rounded.DocumentScanner
    else -> Icons.Rounded.Description
}
