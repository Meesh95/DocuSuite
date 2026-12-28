package com.docusuite.feature.document

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.docusuite.conversion.archive.ArchiveEntryInfo
import com.docusuite.conversion.archive.ArchiveProcessor
import com.docusuite.conversion.office.ExternalOfficeRenderAdapter
import com.docusuite.conversion.office.OfficeDocumentExtractor
import com.docusuite.conversion.pdf.PdfConversionEngine
import com.docusuite.conversion.text.TextTransformer
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.error.AppException
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.model.ConversionHistoryItem
import com.docusuite.domain.model.ConversionStatus
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.FileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class DocumentToolViewModel @Inject constructor(
    val fileInspector: SafFileInspector,
    val tempFileManager: TempFileManager,
    val outputSaver: OutputSaver,
    val pdfEngine: PdfConversionEngine,
    val fileRepository: FileRepository,
    val historyRepository: ConversionHistoryRepository
) : ViewModel() {
    val officeExtractor = OfficeDocumentExtractor()
    val archiveProcessor = ArchiveProcessor()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentToolScreen(
    modeKey: String,
    initialUri: String? = null,
    onBack: () -> Unit,
    onTaskCompleted: (String) -> Unit = {},
    viewModel: DocumentToolViewModel = hiltViewModel()
) {
    val scope = rememberCoroutineScope()
    var selectedUri by remember(initialUri) { mutableStateOf(initialUri?.let { runCatching { Uri.parse(it) }.getOrNull() }) }
    var selectedName by remember { mutableStateOf<String?>(null) }
    var targetFormat by remember { mutableStateOf(if (modeKey == "office") FileFormat.TXT else FileFormat.PDF) }
    var destinationTreeUri by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var previewText by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var archiveEntries by remember { mutableStateOf<List<ArchiveEntryInfo>>(emptyList()) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            viewModel.fileInspector.takePersistableReadWritePermission(tree)
            destinationTreeUri = tree.toString()
        }
    }

    suspend fun inspectSelected(uri: Uri) {
        viewModel.fileInspector.takePersistableReadPermission(uri)
        val info = runCatching { withContext(Dispatchers.IO) { viewModel.fileInspector.inspect(uri.toString()) } }.getOrNull()
        selectedName = info?.displayName ?: "document"
        archiveEntries = emptyList()
        previewText = null
        if (modeKey == "archive" && info != null) {
            runCatching {
                withContext(Dispatchers.IO) {
                    when (info.resolvedFormat) {
                        FileFormat.ZIP -> viewModel.fileInspector.openInputStream(uri.toString()).use {
                            viewModel.archiveProcessor.inspectZip(it)
                        }
                        FileFormat.TAR -> viewModel.fileInspector.openInputStream(uri.toString()).use {
                            viewModel.archiveProcessor.inspectTar(it)
                        }
                        else -> emptyList()
                    }
                }
            }.onSuccess { archiveEntries = it }
                .onFailure { errorMsg = it.message }
        }
    }

    LaunchedEffect(initialUri) {
        val parsed = initialUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (parsed != null) {
            selectedUri = parsed
            inspectSelected(parsed)
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            scope.launch { inspectSelected(uri) }
        }
    }

    val title = when (modeKey) {
        "office" -> "Office Extractor (Offline)"
        "archive" -> "Archive Inspector & Extractor"
        else -> "TXT / Markdown / HTML"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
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
            if (modeKey == "office") {
                item {
                    StatusBanner(
                        message = "Extracts text, CSV & HTML locally offline from DOCX/XLSX/PPTX. High-fidelity Office → PDF requires an external server and is NOT performed silently.",
                        isError = false
                    )
                }
            }
            if (modeKey == "archive") {
                item {
                    StatusBanner(
                        message = "Protected against ZIP-Slip path traversal, oversized files, and ZIP bombs. Extracted files are saved to your chosen folder (or DocuSuite Documents).",
                        isError = false
                    )
                }
            }

            item {
                OutlinedButton(
                    onClick = { launcher.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                    Text(selectedName ?: "Select File")
                }
            }

            if (modeKey == "archive") {
                item {
                    OutlinedButton(
                        onClick = { folderPicker.launch(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (destinationTreeUri == null) "Output Folder: DocuSuite Documents (Tap to Change)"
                            else "Custom Output Folder Selected (Tap to Change)"
                        )
                    }
                }
            }

            if (modeKey != "archive") {
                item {
                    val targets = if (modeKey == "office") {
                        listOf(FileFormat.TXT, FileFormat.HTML, FileFormat.CSV, FileFormat.PDF)
                    } else {
                        listOf(FileFormat.PDF, FileFormat.HTML, FileFormat.TXT)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        items(targets) { fmt ->
                            FilterChip(
                                selected = targetFormat == fmt,
                                onClick = { targetFormat = fmt },
                                label = { Text(if (modeKey == "office" && fmt == FileFormat.PDF) "PDF (Info)" else fmt.displayName) }
                            )
                        }
                    }
                }
            }

            if (errorMsg != null) {
                item { StatusBanner(message = errorMsg!!, isError = true, onDismiss = { errorMsg = null }) }
            }
            if (statusMsg != null) {
                item { StatusBanner(message = statusMsg!!, isSuccess = true, onDismiss = { statusMsg = null }) }
            }

            item {
                Button(
                    enabled = selectedUri != null && !isProcessing,
                    onClick = {
                        val uri = selectedUri ?: return@Button
                        isProcessing = true
                        errorMsg = null
                        statusMsg = null
                        previewText = null
                        scope.launch {
                            val startMs = System.currentTimeMillis()
                            val jobId = UUID.randomUUID().toString()
                            val jobDir = viewModel.tempFileManager.createJobDir(jobId)
                            try {
                                val (resultMsg, resultPreview) = withContext(Dispatchers.IO) {
                                    val info = viewModel.fileInspector.inspect(uri.toString())
                                    val baseName = FilenameSanitizer.stripExtension(info.displayName)
                                    when (modeKey) {
                                        "office" -> {
                                            if (targetFormat == FileFormat.PDF) {
                                                ExternalOfficeRenderAdapter.requireExternalEngine()
                                            }
                                            val inputFile = viewModel.fileInspector.copyUriToTempFile(uri.toString(), File(jobDir, "src"))
                                            val outputText = when (info.resolvedFormat) {
                                                FileFormat.DOCX -> if (targetFormat == FileFormat.HTML) {
                                                    inputFile.inputStream().use { viewModel.officeExtractor.docxToHtml(it, baseName) }
                                                } else {
                                                    inputFile.inputStream().use { viewModel.officeExtractor.docxToText(it) }
                                                }
                                                FileFormat.XLSX -> if (targetFormat == FileFormat.HTML) {
                                                    inputFile.inputStream().use { viewModel.officeExtractor.xlsxToHtml(it, baseName) }
                                                } else {
                                                    inputFile.inputStream().use { viewModel.officeExtractor.xlsxToCsv(it) }
                                                }
                                                FileFormat.PPTX -> inputFile.inputStream().use { viewModel.officeExtractor.pptxToText(it) }
                                                FileFormat.DOC, FileFormat.XLS, FileFormat.PPT -> ExternalOfficeRenderAdapter.requireExternalEngine()
                                                else -> throw AppException(
                                                    com.docusuite.core.error.ErrorCode.UNSUPPORTED_FORMAT,
                                                    "Select a valid DOCX, XLSX, or PPTX file."
                                                )
                                            }
                                            val ext = if (info.resolvedFormat == FileFormat.XLSX && targetFormat == FileFormat.TXT) {
                                                "csv"
                                            } else {
                                                targetFormat.extension
                                            }
                                            val outFmt = FileFormat.fromExtension(ext)
                                            val outFile = File(jobDir, "out.$ext")
                                            outFile.writeText(outputText, Charsets.UTF_8)
                                            val saved = viewModel.outputSaver.saveFile(
                                                outFile,
                                                FilenameSanitizer.buildOutputFileName("${baseName}_extracted", ext),
                                                outFmt.mimeType
                                            )
                                            recordDocumentOutput(
                                                viewModel,
                                                info.displayName,
                                                info.resolvedFormat.displayName,
                                                outFmt,
                                                saved.uri,
                                                saved.fileName,
                                                saved.sizeBytes,
                                                startMs
                                            )
                                            "Saved ${saved.fileName} (${Formatters.formatBytes(saved.sizeBytes)})." to outputText.take(2500)
                                        }
                                        "archive" -> {
                                            val inputFile = viewModel.fileInspector.copyUriToTempFile(uri.toString(), File(jobDir, "archive"))
                                            val extractDir = File(jobDir, "extracted")
                                            val extractedFiles = when (info.resolvedFormat) {
                                                FileFormat.ZIP -> inputFile.inputStream().use {
                                                    viewModel.archiveProcessor.extractZipSafely(it, extractDir)
                                                }
                                                FileFormat.TAR -> inputFile.inputStream().use {
                                                    viewModel.archiveProcessor.extractTarSafely(it, extractDir)
                                                }
                                                FileFormat.GZIP -> {
                                                    val out = File(extractDir, baseName.ifBlank { "decompressed" })
                                                    listOf(
                                                        inputFile.inputStream().use {
                                                            viewModel.archiveProcessor.extractGzipSafely(it, out)
                                                        }
                                                    )
                                                }
                                                else -> throw AppException(com.docusuite.core.error.ErrorCode.UNSUPPORTED_FORMAT)
                                            }
                                            // Persist EVERY extracted file BEFORE temp jobDir is cleaned up (fixes BUG-001)
                                            var savedCount = 0
                                            var totalBytes = 0L
                                            var failedCount = 0
                                            for (extracted in extractedFiles) {
                                                if (!extracted.isFile || extracted.length() <= 0L) continue
                                                val ext = FilenameSanitizer.extractExtension(extracted.name)
                                                val outFmt = FileFormat.fromExtension(ext)
                                                val safeTargetName = FilenameSanitizer.buildOutputFileName(
                                                    "${baseName}_${FilenameSanitizer.stripExtension(extracted.name)}",
                                                    ext
                                                )
                                                runCatching {
                                                    val saved = viewModel.outputSaver.saveFile(
                                                        tempOutput = extracted,
                                                        desiredFileName = safeTargetName,
                                                        mimeType = outFmt.mimeType,
                                                        destinationTreeUri = destinationTreeUri
                                                    )
                                                    recordDocumentOutput(
                                                        viewModel,
                                                        info.displayName,
                                                        info.resolvedFormat.displayName,
                                                        outFmt,
                                                        saved.uri,
                                                        saved.fileName,
                                                        saved.sizeBytes,
                                                        startMs
                                                    )
                                                    savedCount++
                                                    totalBytes += saved.sizeBytes
                                                }.onFailure {
                                                    failedCount++
                                                }
                                            }
                                            if (savedCount == 0 && extractedFiles.isNotEmpty()) {
                                                throw AppException(
                                                    com.docusuite.core.error.ErrorCode.CONVERSION_FAILED,
                                                    "Extracted files could not be saved (empty files or folder permission denied)."
                                                )
                                            }
                                            val suffix = if (failedCount > 0) " ($failedCount skipped/failed)" else ""
                                            "Saved $savedCount extracted file(s) (${Formatters.formatBytes(totalBytes)})$suffix." to null
                                        }
                                        else -> {
                                            val raw = viewModel.fileInspector.openInputStream(uri.toString())
                                                .bufferedReader(Charsets.UTF_8).use { it.readText() }
                                            val outFile = when (targetFormat) {
                                                FileFormat.PDF -> {
                                                    val plain = when (info.resolvedFormat) {
                                                        FileFormat.HTML -> TextTransformer.htmlToTxt(raw)
                                                        FileFormat.MARKDOWN -> TextTransformer.markdownToTxt(raw)
                                                        else -> raw
                                                    }
                                                    viewModel.pdfEngine.renderPlainTextToPdf(plain, File(jobDir, "out.pdf"))
                                                }
                                                FileFormat.HTML -> {
                                                    val html = if (info.resolvedFormat == FileFormat.MARKDOWN) {
                                                        TextTransformer.markdownToHtml(raw, baseName)
                                                    } else {
                                                        TextTransformer.txtToHtml(raw, baseName)
                                                    }
                                                    File(jobDir, "out.html").apply { writeText(html, Charsets.UTF_8) }
                                                }
                                                else -> {
                                                    val txt = when (info.resolvedFormat) {
                                                        FileFormat.HTML -> TextTransformer.htmlToTxt(raw)
                                                        FileFormat.MARKDOWN -> TextTransformer.markdownToTxt(raw)
                                                        else -> raw
                                                    }
                                                    File(jobDir, "out.txt").apply { writeText(txt, Charsets.UTF_8) }
                                                }
                                            }
                                            val saved = viewModel.outputSaver.saveFile(
                                                outFile,
                                                FilenameSanitizer.buildOutputFileName(baseName, targetFormat.extension),
                                                targetFormat.mimeType
                                            )
                                            recordDocumentOutput(
                                                viewModel,
                                                info.displayName,
                                                info.resolvedFormat.displayName,
                                                targetFormat,
                                                saved.uri,
                                                saved.fileName,
                                                saved.sizeBytes,
                                                startMs
                                            )
                                            "Saved ${saved.fileName} (${Formatters.formatBytes(saved.sizeBytes)})." to null
                                        }
                                    }
                                }
                                statusMsg = resultMsg
                                previewText = resultPreview
                                if (resultPreview == null) {
                                    onTaskCompleted(resultMsg)
                                }
                            } catch (ae: AppException) {
                                errorMsg = ae.error.userMessage
                            } catch (t: Throwable) {
                                errorMsg = t.message ?: "Operation failed."
                            } finally {
                                viewModel.tempFileManager.deleteJobDir(jobId)
                                isProcessing = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when (modeKey) {
                            "archive" -> "Safely Extract Archive"
                            "office" -> "Extract Offline"
                            else -> "Convert to ${targetFormat.displayName}"
                        }
                    )
                }
            }

            if (archiveEntries.isNotEmpty()) {
                item {
                    Text("Archive Contents (${archiveEntries.size} entries)", style = MaterialTheme.typography.titleSmall)
                }
                items(archiveEntries.take(100)) { entry ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text(
                            text = "${entry.name} (${if (entry.isDirectory) "dir" else Formatters.formatBytes(entry.uncompressedSize.coerceAtLeast(0L))})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DocuSpacing.sm)
                        )
                    }
                }
            }

            if (previewText != null) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                            Text("Preview", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(DocuSpacing.sm))
                            Text(previewText!!, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun recordDocumentOutput(
    viewModel: DocumentToolViewModel,
    sourceName: String,
    sourceFormat: String,
    outFormat: FileFormat,
    outputUri: String,
    fileName: String,
    sizeBytes: Long,
    startMs: Long
) {
    val now = System.currentTimeMillis()
    runCatching {
        viewModel.fileRepository.upsertFile(
            DocumentFile(
                displayName = fileName,
                mimeType = outFormat.mimeType,
                extension = outFormat.extension,
                fileSize = sizeBytes,
                sourceUri = outputUri,
                createdAt = now,
                modifiedAt = now,
                category = outFormat.category
            )
        )
        viewModel.historyRepository.insert(
            ConversionHistoryItem(
                sourceFileName = sourceName,
                sourceFormat = sourceFormat,
                targetFormat = outFormat.displayName,
                outputUri = outputUri,
                outputFileName = fileName,
                outputSizeBytes = sizeBytes,
                status = ConversionStatus.SUCCESS,
                durationMs = (now - startMs).coerceAtLeast(0L),
                createdAt = now
            )
        )
    }
}
