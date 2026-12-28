package com.docusuite.feature.pdf

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.docusuite.conversion.core.ConversionOrchestrator
import com.docusuite.conversion.pdf.PdfConversionEngine
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.ProcessingCard
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.error.AppException
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.model.CompressionLevel
import com.docusuite.domain.model.ConversionHistoryItem
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.ConversionStatus
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.model.FileCategory
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.FileRepository
import com.docusuite.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

enum class PdfToolMode(val routeKey: String, val title: String) {
    TO_IMAGE("to_image", "PDF to Image"),
    FROM_IMAGE("from_image", "Images to PDF"),
    MERGE("merge", "Merge PDFs"),
    SPLIT("split", "Split PDF"),
    COMPRESS("compress", "Compress PDF"),
    ORGANIZE("organize", "Organize / Rotate PDF"),
    WATERMARK("watermark", "Watermark & Page Numbers"),
    SECURITY("security", "Protect / Unlock PDF"),
    EXTRACT_TEXT("extract_text", "PDF to Text");

    companion object {
        fun fromKey(key: String?): PdfToolMode = entries.firstOrNull { it.routeKey == key } ?: TO_IMAGE
    }
}

@HiltViewModel
class PdfToolViewModel @Inject constructor(
    val orchestrator: ConversionOrchestrator,
    val pdfEngine: PdfConversionEngine,
    val fileInspector: SafFileInspector,
    val tempFileManager: TempFileManager,
    val outputSaver: OutputSaver,
    val fileRepository: FileRepository,
    val historyRepository: ConversionHistoryRepository,
    val settingsRepository: SettingsRepository
) : ViewModel()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolScreen(
    modeKey: String,
    initialUri: String? = null,
    onBack: () -> Unit,
    onTaskCompleted: (String) -> Unit = {},
    viewModel: PdfToolViewModel = hiltViewModel()
) {
    val mode = PdfToolMode.fromKey(modeKey)
    val scope = rememberCoroutineScope()

    val selectedUris = remember { mutableStateListOf<Uri>() }
    val selectedNames = remember { mutableStateListOf<String>() }

    var outputBaseName by remember { mutableStateOf("docusuite_${mode.routeKey}") }
    var targetImageFormat by remember { mutableStateOf(FileFormat.JPG) }
    var dpi by remember { mutableIntStateOf(150) }
    var quality by remember { mutableFloatStateOf(85f) }
    var pageRange by remember { mutableStateOf("") }
    var compressionLevel by remember { mutableStateOf(CompressionLevel.MEDIUM) }
    var watermarkText by remember { mutableStateOf("") }
    var addPageNumbers by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var unlockMode by remember { mutableStateOf(false) }
    var rotateDegrees by remember { mutableIntStateOf(90) }

    var isProcessing by remember { mutableStateOf(false) }
    var progressFraction by remember { mutableStateOf<Float?>(null) }
    var progressMessage by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var extractedTextPreview by remember { mutableStateOf<String?>(null) }

    // Wire persisted DataStore defaults (fixes BUG-008)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        runCatching { viewModel.settingsRepository.observeSettings().first() }.onSuccess { s ->
            quality = s.defaultImageQuality.toFloat().coerceIn(10f, 100f)
            compressionLevel = s.defaultPdfCompression
        }
    }

    // Pre-populate file handed off from HomeScreen conversion sheet (fixes BUG-009)
    androidx.compose.runtime.LaunchedEffect(initialUri) {
        val parsed = initialUri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return@LaunchedEffect
        if (selectedUris.isEmpty()) {
            viewModel.fileInspector.takePersistableReadPermission(parsed)
            selectedUris.add(parsed)
            val info = runCatching { withContext(Dispatchers.IO) { viewModel.fileInspector.inspect(parsed.toString()) } }.getOrNull()
            val name = info?.displayName ?: parsed.lastPathSegment ?: "document.pdf"
            selectedNames.add(name)
            outputBaseName = FilenameSanitizer.stripExtension(name) + "_${mode.routeKey}"
        }
    }

    val multiPick = mode == PdfToolMode.FROM_IMAGE || mode == PdfToolMode.MERGE
    val mimeTypes = if (mode == PdfToolMode.FROM_IMAGE) {
        arrayOf("image/jpeg", "image/png", "image/webp")
    } else {
        arrayOf("application/pdf")
    }

    val multiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { uri ->
                    viewModel.fileInspector.takePersistableReadPermission(uri)
                    selectedUris.add(uri)
                    val info = runCatching { withContext(Dispatchers.IO) { viewModel.fileInspector.inspect(uri.toString()) } }.getOrNull()
                    selectedNames.add(info?.displayName ?: uri.lastPathSegment ?: "file")
                }
            }
        }
    }

    val singleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.fileInspector.takePersistableReadPermission(uri)
            scope.launch {
                selectedUris.clear()
                selectedNames.clear()
                selectedUris.add(uri)
                val info = runCatching { withContext(Dispatchers.IO) { viewModel.fileInspector.inspect(uri.toString()) } }.getOrNull()
                val name = info?.displayName ?: "document.pdf"
                selectedNames.add(name)
                outputBaseName = FilenameSanitizer.stripExtension(name) + "_${mode.routeKey}"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(mode.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(DocuSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
        ) {
            item {
                OutlinedButton(
                    onClick = {
                        if (multiPick) multiLauncher.launch(mimeTypes) else singleLauncher.launch(mimeTypes)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                    Text(if (multiPick) "Select Files" else "Select PDF File")
                }
            }

            if (selectedUris.isNotEmpty()) {
                items(selectedUris.size) { index ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DocuSpacing.md, vertical = DocuSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${index + 1}. ${selectedNames.getOrNull(index) ?: "file"}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (multiPick && index > 0) {
                                IconButton(onClick = {
                                    selectedUris.add(index - 1, selectedUris.removeAt(index))
                                    selectedNames.add(index - 1, selectedNames.removeAt(index))
                                }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                }
                            }
                            if (multiPick && index < selectedUris.lastIndex) {
                                IconButton(onClick = {
                                    selectedUris.add(index + 1, selectedUris.removeAt(index))
                                    selectedNames.add(index + 1, selectedNames.removeAt(index))
                                }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                }
                            }
                            IconButton(onClick = {
                                selectedUris.removeAt(index)
                                if (index < selectedNames.size) selectedNames.removeAt(index)
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = outputBaseName,
                    onValueChange = { outputBaseName = it },
                    label = { Text("Output Filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            when (mode) {
                PdfToolMode.TO_IMAGE -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        Text("Output Format", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            items(listOf(FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP)) { fmt ->
                                FilterChip(
                                    selected = targetImageFormat == fmt,
                                    onClick = { targetImageFormat = fmt },
                                    label = { Text(fmt.displayName) }
                                )
                            }
                        }
                        Text("Resolution (DPI)", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            items(listOf(72, 150, 300)) { candidate ->
                                FilterChip(
                                    selected = dpi == candidate,
                                    onClick = { dpi = candidate },
                                    label = { Text("$candidate DPI") }
                                )
                            }
                        }
                        Text("Image Quality: ${quality.toInt()}%", style = MaterialTheme.typography.bodyMedium)
                        Slider(value = quality, onValueChange = { quality = it }, valueRange = 30f..100f)
                        OutlinedTextField(
                            value = pageRange,
                            onValueChange = { pageRange = it },
                            label = { Text("Pages (blank = all, e.g. 1-3, 5)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                PdfToolMode.SPLIT -> item {
                    OutlinedTextField(
                        value = pageRange,
                        onValueChange = { pageRange = it },
                        label = { Text("Page range (e.g. 1-3, 5 — blank splits every page)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                PdfToolMode.COMPRESS -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        Text("Compression Level", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            items(CompressionLevel.entries) { level ->
                                FilterChip(
                                    selected = compressionLevel == level,
                                    onClick = { compressionLevel = level },
                                    label = { Text(level.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                        Text(
                            "Note: Output size is compared honestly against the original PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                PdfToolMode.ORGANIZE -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        Text("Rotation", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            items(listOf(90, 180, 270)) { deg ->
                                FilterChip(
                                    selected = rotateDegrees == deg,
                                    onClick = { rotateDegrees = deg },
                                    label = { Text("Rotate $deg°") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = pageRange,
                            onValueChange = { pageRange = it },
                            label = { Text("Pages to keep & rotate (blank = all)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                PdfToolMode.WATERMARK -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        OutlinedTextField(
                            value = watermarkText,
                            onValueChange = { watermarkText = it },
                            label = { Text("Watermark text (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = addPageNumbers, onCheckedChange = { addPageNumbers = it })
                            Text("Add page numbers (Page X of Y)")
                        }
                    }
                }
                PdfToolMode.SECURITY -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            FilterChip(
                                selected = !unlockMode,
                                onClick = { unlockMode = false },
                                label = { Text("Protect PDF") }
                            )
                            FilterChip(
                                selected = unlockMode,
                                onClick = { unlockMode = true },
                                label = { Text("Unlock PDF") }
                            )
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (unlockMode) "Current valid password" else "New password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                PdfToolMode.FROM_IMAGE, PdfToolMode.MERGE, PdfToolMode.EXTRACT_TEXT -> Unit
            }

            if (isProcessing) {
                item {
                    ProcessingCard(label = progressMessage.ifEmpty { "Processing PDF..." }, progressFraction = progressFraction)
                }
            }

            if (errorMessage != null) {
                item { StatusBanner(message = errorMessage!!, isError = true, onDismiss = { errorMessage = null }) }
            }
            if (successMessage != null) {
                item { StatusBanner(message = successMessage!!, isSuccess = true, onDismiss = { successMessage = null }) }
            }

            item {
                Button(
                    enabled = selectedUris.isNotEmpty() && !isProcessing,
                    onClick = {
                        isProcessing = true
                        errorMessage = null
                        successMessage = null
                        extractedTextPreview = null
                        val jobId = UUID.randomUUID().toString()
                        scope.launch {
                            val startMs = System.currentTimeMillis()
                            val jobDir = viewModel.tempFileManager.createJobDir(jobId)
                            try {
                                when (mode) {
                                    PdfToolMode.TO_IMAGE, PdfToolMode.FROM_IMAGE, PdfToolMode.EXTRACT_TEXT -> {
                                        val srcFmt = if (mode == PdfToolMode.FROM_IMAGE) FileFormat.JPG else FileFormat.PDF
                                        val tgtFmt = when (mode) {
                                            PdfToolMode.TO_IMAGE -> targetImageFormat
                                            PdfToolMode.FROM_IMAGE -> FileFormat.PDF
                                            else -> FileFormat.TXT
                                        }
                                        val res = viewModel.orchestrator.execute(
                                            ConversionRequest(
                                                jobId = jobId,
                                                sourceUris = selectedUris.map { it.toString() },
                                                sourceFileNames = selectedNames.toList(),
                                                sourceFormat = srcFmt,
                                                targetFormat = tgtFmt,
                                                outputBaseName = outputBaseName,
                                                options = ConversionOptions(
                                                    quality = quality.toInt(),
                                                    dpi = dpi,
                                                    pageRangeSpec = pageRange
                                                )
                                            )
                                        ) { p ->
                                            progressFraction = p.fraction
                                            progressMessage = p.message
                                        }
                                        when (res) {
                                            is ConversionResult.Success -> {
                                                val msg = "Saved ${res.outputs.size} file(s) to Downloads/DocuSuite (${Formatters.formatBytes(res.outputTotalBytes)})."
                                                successMessage = msg
                                                if (mode == PdfToolMode.EXTRACT_TEXT) {
                                                    extractedTextPreview = withContext(Dispatchers.IO) {
                                                        val tmp = viewModel.fileInspector.copyUriToTempFile(res.primaryOutput.uri, File(jobDir, "preview.txt"))
                                                        tmp.readText(Charsets.UTF_8).take(4000)
                                                    }
                                                } else {
                                                    onTaskCompleted(msg)
                                                }
                                            }
                                            is ConversionResult.Failure -> errorMessage = res.error.userMessage
                                        }
                                    }
                                    PdfToolMode.MERGE -> {
                                        progressFraction = null
                                        progressMessage = "Merging ${selectedUris.size} PDFs..."
                                        val saved = withContext(Dispatchers.IO) {
                                            val inputs = selectedUris.mapIndexed { i, uri ->
                                                viewModel.fileInspector.copyUriToTempFile(uri.toString(), File(jobDir, "in_$i.pdf"))
                                            }
                                            val outTmp = File(jobDir, "merged.pdf")
                                            viewModel.pdfEngine.mergePdfs(inputs, outTmp)
                                            viewModel.outputSaver.saveFile(
                                                outTmp,
                                                FilenameSanitizer.buildOutputFileName(outputBaseName, "pdf"),
                                                FileFormat.PDF.mimeType
                                            )
                                        }
                                        recordToolkitSuccess(viewModel, selectedNames.firstOrNull() ?: "PDFs", "PDF", saved.uri, saved.fileName, saved.sizeBytes, startMs)
                                        val msg = "Merged into ${saved.fileName} (${Formatters.formatBytes(saved.sizeBytes)}) in Downloads/DocuSuite."
                                        successMessage = msg
                                        onTaskCompleted(msg)
                                    }
                                    PdfToolMode.SPLIT -> {
                                        progressFraction = null
                                        progressMessage = "Splitting PDF..."
                                        if (pageRange.isBlank()) {
                                            val savedParts = withContext(Dispatchers.IO) {
                                                val input = viewModel.fileInspector.copyUriToTempFile(selectedUris.first().toString(), File(jobDir, "src.pdf"))
                                                val parts = viewModel.pdfEngine.splitEveryPage(input, File(jobDir, "parts"), outputBaseName)
                                                parts.map { part ->
                                                    viewModel.outputSaver.saveFile(part, part.name, FileFormat.PDF.mimeType)
                                                }
                                            }
                                            savedParts.forEach { saved ->
                                                recordToolkitSuccess(viewModel, selectedNames.firstOrNull() ?: "PDF", "PDF", saved.uri, saved.fileName, saved.sizeBytes, startMs)
                                            }
                                            val msg = "Saved ${savedParts.size} split PDF page(s) to Downloads/DocuSuite."
                                            successMessage = msg
                                            onTaskCompleted(msg)
                                        } else {
                                            val saved = withContext(Dispatchers.IO) {
                                                val input = viewModel.fileInspector.copyUriToTempFile(selectedUris.first().toString(), File(jobDir, "src.pdf"))
                                                val outTmp = File(jobDir, "split.pdf")
                                                viewModel.pdfEngine.splitPdf(input, pageRange, outTmp)
                                                viewModel.outputSaver.saveFile(
                                                    outTmp,
                                                    FilenameSanitizer.buildOutputFileName(outputBaseName, "pdf"),
                                                    FileFormat.PDF.mimeType
                                                )
                                            }
                                            recordToolkitSuccess(viewModel, selectedNames.firstOrNull() ?: "PDF", "PDF", saved.uri, saved.fileName, saved.sizeBytes, startMs)
                                            val msg = "Saved ${saved.fileName} (${Formatters.formatBytes(saved.sizeBytes)}) to Downloads/DocuSuite."
                                            successMessage = msg
                                            onTaskCompleted(msg)
                                        }
                                    }
                                    PdfToolMode.COMPRESS -> {
                                        progressFraction = null
                                        progressMessage = "Compressing PDF..."
                                        val (orig, result, saved) = withContext(Dispatchers.IO) {
                                            val input = viewModel.fileInspector.copyUriToTempFile(selectedUris.first().toString(), File(jobDir, "src.pdf"))
                                            val outTmp = File(jobDir, "compressed.pdf")
                                            val (o, r) = viewModel.pdfEngine.compressPdf(input, outTmp, compressionLevel)
                                            val s = viewModel.outputSaver.saveFile(
                                                outTmp,
                                                FilenameSanitizer.buildOutputFileName(outputBaseName, "pdf"),
                                                FileFormat.PDF.mimeType
                                            )
                                            Triple(o, r, s)
                                        }
                                        recordToolkitSuccess(viewModel, selectedNames.firstOrNull() ?: "PDF", "PDF", saved.uri, saved.fileName, saved.sizeBytes, startMs)
                                        val msg = "Saved ${saved.fileName}: ${Formatters.formatBytes(orig)} → ${Formatters.formatBytes(result)} (${Formatters.formatSizeChangeSummary(orig, result)})"
                                        successMessage = msg
                                        onTaskCompleted(msg)
                                    }
                                    PdfToolMode.ORGANIZE -> {
                                        progressFraction = null
                                        progressMessage = "Updating pages..."
                                        val (pageCount, saved) = withContext(Dispatchers.IO) {
                                            val input = viewModel.fileInspector.copyUriToTempFile(selectedUris.first().toString(), File(jobDir, "src.pdf"))
                                            val meta = viewModel.pdfEngine.inspectMetadata(input)
                                            val order = Formatters.parsePageSelection(pageRange, meta.pageCount)
                                            val rotMap = order.associateWith { rotateDegrees }
                                            val outTmp = File(jobDir, "organized.pdf")
                                            viewModel.pdfEngine.organizePdf(input, outTmp, order, rotMap)
                                            val s = viewModel.outputSaver.saveFile(
                                                outTmp,
                                                FilenameSanitizer.buildOutputFileName(outputBaseName, "pdf"),
                                                FileFormat.PDF.mimeType
                                            )
                                            order.size to s
                                        }
                                        recordToolkitSuccess(viewModel, selectedNames.firstOrNull() ?: "PDF", "PDF", saved.uri, saved.fileName, saved.sizeBytes, startMs)
                                        val msg = "Saved ${saved.fileName} ($pageCount page(s), rotated $rotateDegrees°) to Downloads/DocuSuite."
                                        successMessage = msg
                                        onTaskCompleted(msg)
                                    }
                                    PdfToolMode.WATERMARK -> {
                                        progressFraction = null
                                        progressMessage = "Applying watermark/numbers..."
                                        val saved = withContext(Dispatchers.IO) {
                                            val input = viewModel.fileInspector.copyUriToTempFile(selectedUris.first().toString(), File(jobDir, "src.pdf"))
                                            val outTmp = File(jobDir, "marked.pdf")
                                            viewModel.pdfEngine.addWatermarkAndPageNumbers(input, outTmp, watermarkText, addPageNumbers)
                                            viewModel.outputSaver.saveFile(
                                                outTmp,
                                                FilenameSanitizer.buildOutputFileName(outputBaseName, "pdf"),
                                                FileFormat.PDF.mimeType
                                            )
                                        }
                                        recordToolkitSuccess(viewModel, selectedNames.firstOrNull() ?: "PDF", "PDF", saved.uri, saved.fileName, saved.sizeBytes, startMs)
                                        val msg = "Saved ${saved.fileName} (${Formatters.formatBytes(saved.sizeBytes)}) to Downloads/DocuSuite."
                                        successMessage = msg
                                        onTaskCompleted(msg)
                                    }
                                    PdfToolMode.SECURITY -> {
                                        progressFraction = null
                                        progressMessage = if (unlockMode) "Unlocking PDF..." else "Encrypting PDF..."
                                        val pwd = password
                                        password = "" // Clear transient password from UI state immediately
                                        val saved = withContext(Dispatchers.IO) {
                                            val input = viewModel.fileInspector.copyUriToTempFile(selectedUris.first().toString(), File(jobDir, "src.pdf"))
                                            val outTmp = File(jobDir, "sec.pdf")
                                            if (unlockMode) {
                                                viewModel.pdfEngine.unlockPdf(input, outTmp, pwd)
                                            } else {
                                                viewModel.pdfEngine.encryptPdf(input, outTmp, pwd)
                                            }
                                            viewModel.outputSaver.saveFile(
                                                outTmp,
                                                FilenameSanitizer.buildOutputFileName(outputBaseName, "pdf"),
                                                FileFormat.PDF.mimeType
                                            )
                                        }
                                        recordToolkitSuccess(viewModel, selectedNames.firstOrNull() ?: "PDF", "PDF", saved.uri, saved.fileName, saved.sizeBytes, startMs)
                                        val msg = if (unlockMode) "Unlocked ${saved.fileName} in Downloads/DocuSuite." else "Password-protected ${saved.fileName} in Downloads/DocuSuite."
                                        successMessage = msg
                                        onTaskCompleted(msg)
                                    }
                                }
                            } catch (ae: AppException) {
                                errorMessage = ae.error.userMessage
                            } catch (t: Throwable) {
                                errorMessage = t.message ?: "Operation failed."
                            } finally {
                                viewModel.tempFileManager.deleteJobDir(jobId)
                                isProcessing = false
                                progressFraction = null
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(mode.title)
                }
            }

            if (extractedTextPreview != null) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                            Text("Extracted Text Preview", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(DocuSpacing.sm))
                            Text(extractedTextPreview!!, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun recordToolkitSuccess(
    viewModel: PdfToolViewModel,
    sourceName: String,
    targetFormat: String,
    uri: String,
    fileName: String,
    sizeBytes: Long,
    startMs: Long
) {
    val now = System.currentTimeMillis()
    viewModel.fileRepository.upsertFile(
        DocumentFile(
            displayName = fileName,
            mimeType = FileFormat.PDF.mimeType,
            extension = "pdf",
            fileSize = sizeBytes,
            sourceUri = uri,
            createdAt = now,
            modifiedAt = now,
            category = FileCategory.PDF
        )
    )
    viewModel.historyRepository.insert(
        ConversionHistoryItem(
            sourceFileName = sourceName,
            sourceFormat = "PDF",
            targetFormat = targetFormat,
            outputUri = uri,
            outputFileName = fileName,
            outputSizeBytes = sizeBytes,
            status = ConversionStatus.SUCCESS,
            durationMs = (now - startMs).coerceAtLeast(0L),
            createdAt = now
        )
    )
}
