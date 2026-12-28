package com.docusuite.feature.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.docusuite.conversion.archive.ArchiveEntryInfo
import com.docusuite.conversion.archive.ArchiveProcessor
import com.docusuite.conversion.office.OfficeDocumentExtractor
import com.docusuite.conversion.pdf.PdfConversionEngine
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.EmptyStateCard
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import com.docusuite.core.file.InspectedFile
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.domain.model.FileFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

private sealed interface ViewerContent {
    data object Idle : ViewerContent
    data object Loading : ViewerContent
    data class PdfDoc(val file: File, val pageCount: Int, val info: InspectedFile) : ViewerContent
    data class PdfPasswordRequired(val info: InspectedFile, val errorHint: String? = null) : ViewerContent
    data class ImageDoc(val bitmap: Bitmap, val info: InspectedFile) : ViewerContent
    data class TextDoc(val text: String, val truncated: Boolean, val info: InspectedFile, val label: String) : ViewerContent
    data class ArchiveDoc(val entries: List<ArchiveEntryInfo>, val info: InspectedFile) : ViewerContent
    data class MetadataOnly(val info: InspectedFile, val reason: String) : ViewerContent
    data class Error(val message: String) : ViewerContent
}

@HiltViewModel
class FileViewerViewModel @Inject constructor(
    val fileInspector: SafFileInspector,
    val tempFileManager: TempFileManager,
    val outputSaver: OutputSaver,
    val pdfEngine: PdfConversionEngine
) : ViewModel() {
    val officeExtractor = OfficeDocumentExtractor()
    val archiveProcessor = ArchiveProcessor()
}

/**
 * Universal offline in-app file reader supporting PDF (with password prompt), images, text/code/CSV/MD/HTML,
 * DOCX/XLSX/PPTX offline extraction, ZIP/TAR inspection, and safe metadata fallback.
 * Uses Android Storage Access Framework (no MANAGE_EXTERNAL_STORAGE required — Play Store safe).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileViewerScreen(
    initialUri: String? = null,
    onBack: () -> Unit,
    viewModel: FileViewerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeUri by remember(initialUri) { mutableStateOf(initialUri) }
    var activePassword by remember(initialUri) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var content by remember { mutableStateOf<ViewerContent>(ViewerContent.Idle) }
    var currentJobDir by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var passwordInput by remember { mutableStateOf("") }

    // Recycle active viewer bitmap and delete temp job dir when leaving FileViewerScreen (fixes BUG-006)
    DisposableEffect(Unit) {
        onDispose {
            (content as? ViewerContent.ImageDoc)?.bitmap?.let { if (!it.isRecycled) it.recycle() }
            currentJobDir?.let { viewModel.tempFileManager.deleteJobDir(it) }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            activePassword = null
            passwordInput = ""
            activeUri = uri.toString()
        }
    }

    LaunchedEffect(activeUri, reloadNonce) {
        val target = activeUri ?: return@LaunchedEffect
        val prevImage = (content as? ViewerContent.ImageDoc)?.bitmap
        content = ViewerContent.Loading
        prevImage?.let { if (!it.isRecycled) it.recycle() }
        statusBanner = null
        currentJobDir?.let { viewModel.tempFileManager.deleteJobDir(it) }
        val jobId = "viewer_${UUID.randomUUID()}"
        currentJobDir = jobId
        val jobDir = viewModel.tempFileManager.createJobDir(jobId)

        content = runCatching {
            withContext(Dispatchers.IO) {
                val info = viewModel.fileInspector.inspect(target)
                when (info.resolvedFormat) {
                    FileFormat.PDF -> {
                        val localPdf = viewModel.fileInspector.copyUriToTempFile(target, File(jobDir, "view.pdf"))
                        try {
                            val readable = viewModel.pdfEngine.prepareReadablePdfForRenderer(localPdf, jobDir, activePassword)
                            val count = ParcelFileDescriptor.open(readable, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                                PdfRenderer(fd).use { it.pageCount }
                            }
                            ViewerContent.PdfDoc(readable, count, info)
                        } catch (se: SecurityException) {
                            ViewerContent.PdfPasswordRequired(info)
                        } catch (ae: AppException) {
                            if (ae.error.code == ErrorCode.INVALID_PASSWORD) {
                                ViewerContent.PdfPasswordRequired(info, "Incorrect password. Please try again.")
                            } else if (ae.error.code == ErrorCode.PASSWORD_REQUIRED) {
                                ViewerContent.PdfPasswordRequired(info)
                            } else {
                                throw ae
                            }
                        }
                    }
                    FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP, FileFormat.BMP, FileFormat.GIF, FileFormat.HEIC -> {
                        val localImg = viewModel.fileInspector.copyUriToTempFile(target, File(jobDir, "view_img"))
                        val bmp = decodeViewerBitmap(localImg, 2048)
                            ?: return@withContext ViewerContent.MetadataOnly(info, "Image could not be decoded on this device OS.")
                        ViewerContent.ImageDoc(bmp, info)
                    }
                    FileFormat.DOCX -> {
                        val localDoc = viewModel.fileInspector.copyUriToTempFile(target, File(jobDir, "view.docx"))
                        val text = localDoc.inputStream().use { viewModel.officeExtractor.docxToText(it) }
                        ViewerContent.TextDoc(text.ifBlank { "(No readable text found in DOCX)" }, false, info, "DOCX Text Preview")
                    }
                    FileFormat.XLSX -> {
                        val localDoc = viewModel.fileInspector.copyUriToTempFile(target, File(jobDir, "view.xlsx"))
                        val text = localDoc.inputStream().use { viewModel.officeExtractor.xlsxToCsv(it) }
                        ViewerContent.TextDoc(text.ifBlank { "(Sheet 1 is empty)" }, false, info, "XLSX Sheet 1 (CSV Preview)")
                    }
                    FileFormat.PPTX -> {
                        val localDoc = viewModel.fileInspector.copyUriToTempFile(target, File(jobDir, "view.pptx"))
                        val text = localDoc.inputStream().use { viewModel.officeExtractor.pptxToText(it) }
                        ViewerContent.TextDoc(text.ifBlank { "(No slide text found in PPTX)" }, false, info, "PPTX Slides Text")
                    }
                    FileFormat.ZIP -> {
                        val entries = viewModel.fileInspector.openInputStream(target).use {
                            viewModel.archiveProcessor.inspectZip(it)
                        }
                        ViewerContent.ArchiveDoc(entries, info)
                    }
                    FileFormat.TAR -> {
                        val entries = viewModel.fileInspector.openInputStream(target).use {
                            viewModel.archiveProcessor.inspectTar(it)
                        }
                        ViewerContent.ArchiveDoc(entries, info)
                    }
                    FileFormat.TXT, FileFormat.MARKDOWN, FileFormat.HTML, FileFormat.CSV, FileFormat.RTF -> {
                        val maxBytes = 256 * 1024
                        val buf = ByteArray(maxBytes + 1)
                        var readTotal = 0
                        viewModel.fileInspector.openInputStream(target).use { inp ->
                            while (readTotal < buf.size) {
                                val n = inp.read(buf, readTotal, buf.size - readTotal)
                                if (n <= 0) break
                                readTotal += n
                            }
                        }
                        val truncated = readTotal > maxBytes
                        val text = String(buf, 0, readTotal.coerceAtMost(maxBytes), Charsets.UTF_8)
                        ViewerContent.TextDoc(text, truncated, info, "${info.resolvedFormat.displayName} Reader")
                    }
                    else -> {
                        // Try reading small UTF-8 text files even with unknown extensions (e.g., .json, .log, .xml, .kt)
                        if (info.signature.name == "TEXT" || info.signature.name == "HTML") {
                            val maxBytes = 256 * 1024
                            val buf = ByteArray(maxBytes + 1)
                            var readTotal = 0
                            viewModel.fileInspector.openInputStream(target).use { inp ->
                                while (readTotal < buf.size) {
                                    val n = inp.read(buf, readTotal, buf.size - readTotal)
                                    if (n <= 0) break
                                    readTotal += n
                                }
                            }
                            val truncated = readTotal > maxBytes
                            ViewerContent.TextDoc(
                                String(buf, 0, readTotal.coerceAtMost(maxBytes), Charsets.UTF_8),
                                truncated,
                                info,
                                "Text Reader"
                            )
                        } else {
                            ViewerContent.MetadataOnly(
                                info,
                                "Binary format (${info.signature.name}) cannot be previewed directly inside DocuSuite. You can inspect its details below or open it with another app."
                            )
                        }
                    }
                }
            }
        }.getOrElse { err ->
            ViewerContent.Error(err.message ?: "Unable to read the selected file.")
        }
    }

    val topTitle = when (val c = content) {
        is ViewerContent.PdfDoc -> c.info.displayName
        is ViewerContent.PdfPasswordRequired -> c.info.displayName
        is ViewerContent.ImageDoc -> c.info.displayName
        is ViewerContent.TextDoc -> c.info.displayName
        is ViewerContent.ArchiveDoc -> c.info.displayName
        is ViewerContent.MetadataOnly -> c.info.displayName
        else -> "Open & Read File"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(topTitle, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { openLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Open another file")
                    }
                    if (activeUri != null) {
                        IconButton(onClick = {
                            runCatching {
                                val shareUri = viewModel.outputSaver.toShareableUri(activeUri!!)
                                val mime = context.contentResolver.getType(shareUri) ?: "*/*"
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = mime
                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                    clipData = ClipData.newRawUri(topTitle, shareUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Share file"))
                            }.onFailure {
                                statusBanner = "Could not share this file."
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share file")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (statusBanner != null) {
                StatusBanner(
                    message = statusBanner!!,
                    isSuccess = true,
                    onDismiss = { statusBanner = null },
                    modifier = Modifier.padding(DocuSpacing.md)
                )
            }

            when (val c = content) {
                ViewerContent.Idle -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(DocuSpacing.lg),
                        verticalArrangement = Arrangement.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Rounded.UploadFile,
                            title = "Read Any File Offline",
                            message = "Open PDFs, images, text/code/CSV/Markdown/HTML, Word (.docx), Excel (.xlsx), PowerPoint (.pptx), and ZIP/TAR archives from Downloads, WhatsApp, Drive, or storage.",
                            actionLabel = "Browse & Open File",
                            onAction = { openLauncher.launch(arrayOf("*/*")) }
                        )
                    }
                }
                ViewerContent.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(DocuSpacing.md))
                            Text("Reading file locally...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is ViewerContent.PdfPasswordRequired -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(DocuSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
                    ) {
                        StatusBanner(
                            message = c.errorHint ?: "This PDF is password-protected. Enter the password to view it locally.",
                            isError = c.errorHint != null
                        )
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text("PDF Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = passwordInput.isNotEmpty(),
                            onClick = {
                                activePassword = passwordInput
                                passwordInput = ""
                                reloadNonce++
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Unlock & View")
                        }
                    }
                }
                is ViewerContent.Error -> {
                    Column(modifier = Modifier.padding(DocuSpacing.lg), verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)) {
                        StatusBanner(message = c.message, isError = true)
                        Button(onClick = { openLauncher.launch(arrayOf("*/*")) }) {
                            Text("Choose Another File")
                        }
                    }
                }
                is ViewerContent.PdfDoc -> PdfReaderBody(c)
                is ViewerContent.ImageDoc -> ZoomableImageReaderBody(c)
                is ViewerContent.TextDoc -> TextReaderBody(
                    doc = c,
                    onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(c.info.displayName, c.text))
                        statusBanner = "Copied text to clipboard."
                    }
                )
                is ViewerContent.ArchiveDoc -> ArchiveReaderBody(c)
                is ViewerContent.MetadataOnly -> MetadataFallbackBody(
                    doc = c,
                    onOpenExternal = {
                        runCatching {
                            val uri = viewModel.outputSaver.toShareableUri(c.info.uri)
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, c.info.declaredMimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Open with"))
                        }.onFailure {
                            statusBanner = "No compatible app found to open this file."
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PdfReaderBody(doc: ViewerContent.PdfDoc) {
    var pageIndex by remember(doc.file) { mutableIntStateOf(0) }
    val renderedPage by produceState<Bitmap?>(initialValue = null, key1 = doc.file, key2 = pageIndex) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(doc.file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@use null
                        renderer.openPage(pageIndex).use { page ->
                            val scale = 2.0f
                            val rawW = (page.width * scale).roundToInt().coerceAtLeast(1)
                            val rawH = (page.height * scale).roundToInt().coerceAtLeast(1)
                            val clamp = if (max(rawW, rawH) > 2200) 2200f / max(rawW, rawH) else 1f
                            val w = (rawW * clamp).roundToInt().coerceAtLeast(1)
                            val h = (rawH * clamp).roundToInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }.getOrNull()
        }
    }

    var zoom by remember(pageIndex) { mutableFloatStateOf(1f) }
    var offsetX by remember(pageIndex) { mutableFloatStateOf(0f) }
    var offsetY by remember(pageIndex) { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(pageIndex) {
                    detectTransformGestures { _, pan, scaleChange, _ ->
                        val newZoom = (zoom * scaleChange).coerceIn(1f, 4f)
                        zoom = newZoom
                        if (newZoom > 1f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val bmp = renderedPage
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1} of ${doc.pageCount}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DocuSpacing.sm)
                        .graphicsLayer(
                            scaleX = zoom,
                            scaleY = zoom,
                            translationX = offsetX,
                            translationY = offsetY
                        )
                )
            } else {
                CircularProgressIndicator()
            }
        }

        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DocuSpacing.lg, vertical = DocuSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    enabled = pageIndex > 0,
                    onClick = { pageIndex-- }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Prev")
                }
                Text(
                    text = "Page ${pageIndex + 1} of ${doc.pageCount} • ${Formatters.formatBytes(doc.info.sizeBytes)}",
                    style = MaterialTheme.typography.labelLarge
                )
                OutlinedButton(
                    enabled = pageIndex < doc.pageCount - 1,
                    onClick = { pageIndex++ }
                ) {
                    Text("Next")
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ZoomableImageReaderBody(doc: ViewerContent.ImageDoc) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(androidx.compose.ui.graphics.Color(0xFF0B1120))
                .pointerInput(doc.info.uri) {
                    detectTransformGestures { _, pan, scaleChange, _ ->
                        val next = (zoom * scaleChange).coerceIn(1f, 5f)
                        zoom = next
                        if (next > 1f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = doc.bitmap.asImageBitmap(),
                contentDescription = doc.info.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoom,
                        scaleY = zoom,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )
        }
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "${doc.bitmap.width}×${doc.bitmap.height} px • ${Formatters.formatBytes(doc.info.sizeBytes)} • Pinch to zoom",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(DocuSpacing.md)
            )
        }
    }
}

@Composable
private fun TextReaderBody(
    doc: ViewerContent.TextDoc,
    onCopy: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DocuSpacing.lg, vertical = DocuSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${doc.label} • ${Formatters.formatBytes(doc.info.sizeBytes)}" +
                        if (doc.truncated) " (showing first 256 KB)" else "",
                    style = MaterialTheme.typography.labelLarge
                )
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text")
                }
            }
        }
        SelectionContainer {
            Text(
                text = doc.text,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(DocuSpacing.lg)
            )
        }
    }
}

@Composable
private fun ArchiveReaderBody(doc: ViewerContent.ArchiveDoc) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)
    ) {
        item {
            Text(
                text = "${doc.entries.size} entries • ${Formatters.formatBytes(doc.info.sizeBytes)}",
                style = MaterialTheme.typography.titleSmall
            )
        }
        items(doc.entries.take(250)) { entry ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text(
                    text = "${entry.name} (${if (entry.isDirectory) "folder" else Formatters.formatBytes(entry.uncompressedSize.coerceAtLeast(0L))})",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DocuSpacing.md)
                )
            }
        }
    }
}

@Composable
private fun MetadataFallbackBody(
    doc: ViewerContent.MetadataOnly,
    onOpenExternal: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        StatusBanner(message = doc.reason, isError = false)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(DocuSpacing.lg), verticalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                Text("File Details", style = MaterialTheme.typography.titleSmall)
                Text("Name: ${doc.info.displayName}")
                Text("Size: ${Formatters.formatBytes(doc.info.sizeBytes)} (${doc.info.sizeBytes} bytes)")
                Text("Extension: .${doc.info.extension.ifEmpty { "none" }}")
                Text("MIME Type: ${doc.info.declaredMimeType}")
                Text("Detected Signature: ${doc.info.signature.name}")
            }
        }
        Button(onClick = onOpenExternal, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open with Another App")
        }
    }
}

private fun decodeViewerBitmap(file: File, maxEdgePx: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxEdgePx) sample *= 2
    val raw = BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample }
    ) ?: return null
    val orientation = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
    }
    if (matrix.isIdentity) return raw
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (rotated !== raw) raw.recycle()
    rotated
}.getOrNull()
