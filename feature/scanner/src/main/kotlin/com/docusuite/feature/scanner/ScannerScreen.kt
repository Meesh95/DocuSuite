package com.docusuite.feature.scanner

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docusuite.conversion.image.ImageConversionEngine
import com.docusuite.conversion.pdf.PdfConversionEngine
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.model.ConversionHistoryItem
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.ConversionStatus
import com.docusuite.domain.model.DocumentFile
import com.docusuite.domain.model.FileCategory
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.ImageFilterPreset
import com.docusuite.domain.model.OcrLanguage
import com.docusuite.domain.model.ScanDocument
import com.docusuite.domain.repository.ConversionHistoryRepository
import com.docusuite.domain.repository.FileRepository
import com.docusuite.domain.repository.ScanDocumentRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ScannedPage(
    val id: String = UUID.randomUUID().toString(),
    val file: File,
    val rotationDegrees: Int = 0
)

@HiltViewModel
class ScannerViewModel @Inject constructor(
    val fileInspector: SafFileInspector,
    val tempFileManager: TempFileManager,
    val outputSaver: OutputSaver,
    val imageEngine: ImageConversionEngine,
    val pdfEngine: PdfConversionEngine,
    val scanRepository: ScanDocumentRepository,
    val fileRepository: FileRepository,
    val historyRepository: ConversionHistoryRepository
) : ViewModel() {

    private val _pages = MutableStateFlow<List<ScannedPage>>(emptyList())
    val pages: StateFlow<List<ScannedPage>> = _pages.asStateFlow()

    fun addPage(file: File): Int {
        var newIndex = 0
        _pages.update { current ->
            val updated = current + ScannedPage(file = file)
            newIndex = updated.lastIndex
            updated
        }
        return newIndex
    }

    fun rotatePage(index: Int) {
        _pages.update { list ->
            if (index !in list.indices) return@update list
            list.toMutableList().apply {
                val p = this[index]
                this[index] = p.copy(rotationDegrees = (p.rotationDegrees + 90) % 360)
            }
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        _pages.update { list ->
            if (fromIndex !in list.indices || toIndex !in list.indices) return@update list
            list.toMutableList().apply {
                val item = removeAt(fromIndex)
                add(toIndex, item)
            }
        }
    }

    fun removePage(index: Int) {
        var removedFile: File? = null
        _pages.update { list ->
            if (index !in list.indices) return@update list
            removedFile = list[index].file
            list.toMutableList().apply { removeAt(index) }
        }
        removedFile?.let { file ->
            ScannerImageLoader.clearCacheForFile(file)
            runCatching { file.delete() }
        }
    }

    fun replacePageFile(index: Int, newFile: File) {
        var oldFile: File? = null
        _pages.update { list ->
            if (index !in list.indices) return@update list
            oldFile = list[index].file
            list.toMutableList().apply {
                this[index] = ScannedPage(
                    id = UUID.randomUUID().toString(),
                    file = newFile,
                    rotationDegrees = 0
                )
            }
        }
        oldFile?.let { file ->
            if (file.absolutePath != newFile.absolutePath) {
                ScannerImageLoader.clearCacheForFile(file)
                runCatching { file.delete() }
            }
        }
    }

    fun clearAllPages() {
        val current = _pages.value
        _pages.value = emptyList()
        current.forEach { page ->
            ScannerImageLoader.clearCacheForFile(page.file)
            runCatching { page.file.delete() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    modeKey: String,
    onBack: () -> Unit,
    onTaskCompleted: (String) -> Unit = {},
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scanPages by viewModel.pages.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPermission = it
    }

    // Start in live camera capture mode for "camera", or review/import mode for "ocr".
    var inCameraMode by remember(modeKey) { mutableStateOf(modeKey == "camera") }
    var autoEditAfterShot by remember { mutableStateOf(true) }
    var previewPageIndex by remember { mutableStateOf<Int?>(null) }
    var editorPageIndex by remember { mutableStateOf<Int?>(null) }
    var editorFromCapture by remember { mutableStateOf(false) }
    var isSavingEdit by remember { mutableStateOf(false) }

    var enhancement by remember { mutableStateOf(ImageFilterPreset.AUTO_ENHANCE) }
    var ocrLanguage by remember { mutableStateOf(OcrLanguage.ENGLISH) }
    var docName by remember { mutableStateOf("Scan_${System.currentTimeMillis() / 1000}") }
    var extractedText by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var addedCount = 0
            val importDir = viewModel.tempFileManager.createJobDir("scan_import")
            uris.forEach { uri ->
                val out = File(importDir, "page_${UUID.randomUUID()}.jpg")
                runCatching {
                    withContext(Dispatchers.IO) {
                        viewModel.fileInspector.copyUriToTempFile(uri.toString(), out)
                    }
                }.onSuccess {
                    viewModel.addPage(it)
                    addedCount++
                }.onFailure {
                    errorMsg = it.message ?: "Failed to import image."
                }
            }
            if (addedCount > 0) {
                statusMsg = "Added $addedCount image(s)."
                errorMsg = null
                inCameraMode = false
            }
        }
    }

    val activeColorFilter = remember(enhancement) {
        ScannerImageLoader.colorFilterForPreset(enhancement)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val label = when {
                        modeKey == "ocr" -> "Image to Text (OCR)"
                        inCameraMode -> "Scan Documents"
                        else -> "Review & Export (${scanPages.size})"
                    }
                    Text(label)
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (!inCameraMode && modeKey == "camera" && hasCameraPermission) {
                            inCameraMode = true
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (inCameraMode && scanPages.isNotEmpty()) {
                        TextButton(onClick = { inCameraMode = false }) {
                            Text("Review (${scanPages.size})")
                        }
                    } else if (!inCameraMode && modeKey == "camera" && hasCameraPermission) {
                        IconButton(onClick = { inCameraMode = true }) {
                            Icon(Icons.Rounded.AddAPhoto, contentDescription = "Scan more pages")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (modeKey == "camera" && inCameraMode) {
            CameraCaptureView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                hasCameraPermission = hasCameraPermission,
                pages = scanPages,
                colorFilter = activeColorFilter,
                autoPreviewAfterShot = autoEditAfterShot,
                errorMsg = errorMsg,
                onRequestCameraPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onImportGallery = { galleryPicker.launch(arrayOf("image/*")) },
                onToggleAutoPreview = { autoEditAfterShot = it },
                onCreateOutputFile = {
                    File(
                        viewModel.tempFileManager.createJobDir("scan_cap"),
                        "scan_${UUID.randomUUID()}.jpg"
                    )
                },
                onPageCaptured = { file ->
                    val newIdx = viewModel.addPage(file)
                    errorMsg = null
                    statusMsg = "Captured page ${newIdx + 1}."
                    if (autoEditAfterShot) {
                        editorFromCapture = true
                        editorPageIndex = newIdx
                    }
                },
                onCaptureError = { errorMsg = it },
                onOpenPreview = { idx -> previewPageIndex = idx },
                onDeletePage = { idx -> viewModel.removePage(idx) },
                onDoneReview = { inCameraMode = false }
            )
        } else {
            ReviewAndExportView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                modeKey = modeKey,
                pages = scanPages,
                enhancement = enhancement,
                colorFilter = activeColorFilter,
                ocrLanguage = ocrLanguage,
                docName = docName,
                extractedText = extractedText,
                statusMsg = statusMsg,
                errorMsg = errorMsg,
                isBusy = isExporting,
                onDismissStatus = { statusMsg = null },
                onDismissError = { errorMsg = null },
                onSelectEnhancement = { enhancement = it },
                onSelectOcrLanguage = { ocrLanguage = it },
                onDocNameChange = { docName = it },
                onScanMoreCamera = {
                    if (hasCameraPermission) {
                        inCameraMode = true
                    } else {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onPickGallery = { galleryPicker.launch(arrayOf("image/*")) },
                onOpenPreview = { idx -> previewPageIndex = idx },
                onEditPage = { idx ->
                    editorFromCapture = false
                    editorPageIndex = idx
                },
                onRotatePage = { idx -> viewModel.rotatePage(idx) },
                onMovePage = { from, to -> viewModel.movePage(from, to) },
                onDeletePage = { idx -> viewModel.removePage(idx) },
                onExportPdf = {
                    if (scanPages.isEmpty()) return@ReviewAndExportView
                    isExporting = true
                    errorMsg = null
                    statusMsg = null
                    scope.launch {
                        val jobId = UUID.randomUUID().toString()
                        val jobDir = viewModel.tempFileManager.createJobDir(jobId)
                        val startMs = System.currentTimeMillis()
                        try {
                            val enhancedUris = withContext(Dispatchers.IO) {
                                scanPages.mapIndexed { idx, page ->
                                    val enhanced = File(jobDir, "enh_$idx.jpg")
                                    viewModel.imageEngine.processImageFile(
                                        page.file,
                                        enhanced,
                                        FileFormat.JPG,
                                        ConversionOptions(
                                            quality = 88,
                                            rotationDegrees = page.rotationDegrees,
                                            filterPreset = enhancement
                                        )
                                    )
                                    Uri.fromFile(enhanced).toString()
                                }
                            }
                            val res = viewModel.pdfEngine.convert(
                                ConversionRequest(
                                    jobId = jobId,
                                    sourceUris = enhancedUris,
                                    sourceFileNames = enhancedUris.indices.map { "page_${it + 1}.jpg" },
                                    sourceFormat = FileFormat.JPG,
                                    targetFormat = FileFormat.PDF,
                                    outputBaseName = docName
                                )
                            )
                            when (res) {
                                is ConversionResult.Success -> {
                                    val now = System.currentTimeMillis()
                                    val output = res.primaryOutput
                                    viewModel.scanRepository.upsert(
                                        ScanDocument(
                                            documentName = output.fileName,
                                            pageCount = scanPages.size,
                                            createdAt = now,
                                            modifiedAt = now,
                                            exportUri = output.uri
                                        )
                                    )
                                    viewModel.fileRepository.upsertFile(
                                        DocumentFile(
                                            displayName = output.fileName,
                                            mimeType = output.mimeType,
                                            extension = "pdf",
                                            fileSize = output.sizeBytes,
                                            sourceUri = output.uri,
                                            createdAt = now,
                                            modifiedAt = now,
                                            category = FileCategory.PDF
                                        )
                                    )
                                    viewModel.historyRepository.insert(
                                        ConversionHistoryItem(
                                            sourceFileName = "$docName (${scanPages.size} scan page(s))",
                                            sourceFormat = "SCAN",
                                            targetFormat = "PDF",
                                            outputUri = output.uri,
                                            outputFileName = output.fileName,
                                            outputSizeBytes = output.sizeBytes,
                                            status = ConversionStatus.SUCCESS,
                                            durationMs = (now - startMs).coerceAtLeast(0L),
                                            createdAt = now
                                        )
                                    )
                                    val msg = "Exported ${output.fileName} (${scanPages.size} page(s), ${Formatters.formatBytes(output.sizeBytes)}) to Downloads/DocuSuite."
                                    statusMsg = msg
                                    onTaskCompleted(msg)
                                }
                                is ConversionResult.Failure -> errorMsg = res.error.userMessage
                            }
                        } catch (t: Throwable) {
                            errorMsg = t.message ?: "Scan export failed."
                        } finally {
                            viewModel.tempFileManager.deleteJobDir(jobId)
                            isExporting = false
                        }
                    }
                },
                onRunOcr = {
                    if (scanPages.isEmpty()) return@ReviewAndExportView
                    isExporting = true
                    errorMsg = null
                    statusMsg = null
                    scope.launch {
                        val jobDir = viewModel.tempFileManager.createJobDir("ocr_prep_${UUID.randomUUID()}")
                        val recognizer = if (ocrLanguage == OcrLanguage.HINDI) {
                            TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                        } else {
                            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        }
                        try {
                            val sb = StringBuilder()
                            scanPages.forEachIndexed { idx, page ->
                                val ocrFile = if (page.rotationDegrees != 0) {
                                    withContext(Dispatchers.IO) {
                                        val rotated = File(jobDir, "ocr_$idx.jpg")
                                        viewModel.imageEngine.processImageFile(
                                            page.file,
                                            rotated,
                                            FileFormat.JPG,
                                            ConversionOptions(
                                                quality = 92,
                                                rotationDegrees = page.rotationDegrees
                                            )
                                        )
                                        rotated
                                    }
                                } else {
                                    page.file
                                }
                                val inputImg = InputImage.fromFilePath(context, Uri.fromFile(ocrFile))
                                val result = suspendCancellableCoroutine { cont ->
                                    recognizer.process(inputImg)
                                        .addOnSuccessListener { cont.resume(it) }
                                        .addOnFailureListener { cont.resumeWithException(it) }
                                }
                                if (scanPages.size > 1) sb.append("--- Page ${idx + 1} ---\n")
                                sb.append(result.text).append("\n\n")
                            }
                            extractedText = sb.toString().trim()
                            statusMsg = if (extractedText.isEmpty()) {
                                "No readable text detected in the selected page(s)."
                            } else {
                                "OCR completed (${ocrLanguage.displayName})."
                            }
                        } catch (t: Throwable) {
                            errorMsg = "OCR unavailable or model not yet downloaded via Google Play Services: ${t.message}"
                        } finally {
                            runCatching { recognizer.close() }
                            viewModel.tempFileManager.deleteJobDir(jobDir.name)
                            isExporting = false
                        }
                    }
                },
                onCopyText = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("OCR Text", extractedText))
                    statusMsg = "Copied extracted text to clipboard."
                },
                onSaveOcrTxt = {
                    scope.launch {
                        val startMs = System.currentTimeMillis()
                        val jobDir = viewModel.tempFileManager.createJobDir("ocr_txt_${UUID.randomUUID()}")
                        try {
                            val saved = withContext(Dispatchers.IO) {
                                val tmp = File(jobDir, "ocr.txt").apply { writeText(extractedText, Charsets.UTF_8) }
                                viewModel.outputSaver.saveFile(
                                    tmp,
                                    FilenameSanitizer.buildOutputFileName("${docName}_ocr", "txt"),
                                    FileFormat.TXT.mimeType
                                )
                            }
                            val now = System.currentTimeMillis()
                            viewModel.fileRepository.upsertFile(
                                DocumentFile(
                                    displayName = saved.fileName,
                                    mimeType = saved.mimeType,
                                    extension = "txt",
                                    fileSize = saved.sizeBytes,
                                    sourceUri = saved.uri,
                                    createdAt = now,
                                    modifiedAt = now,
                                    category = FileCategory.TEXT
                                )
                            )
                            viewModel.historyRepository.insert(
                                ConversionHistoryItem(
                                    sourceFileName = "$docName (OCR)",
                                    sourceFormat = "SCAN",
                                    targetFormat = "TXT",
                                    outputUri = saved.uri,
                                    outputFileName = saved.fileName,
                                    outputSizeBytes = saved.sizeBytes,
                                    status = ConversionStatus.SUCCESS,
                                    durationMs = (now - startMs).coerceAtLeast(0L),
                                    createdAt = now
                                )
                            )
                            val msg = "Saved ${saved.fileName} to Downloads/DocuSuite."
                            statusMsg = msg
                            onTaskCompleted(msg)
                        } catch (t: Throwable) {
                            errorMsg = t.message ?: "Failed to save TXT."
                        } finally {
                            viewModel.tempFileManager.deleteJobDir(jobDir.name)
                        }
                    }
                }
            )
        }
    }

    val currentPreviewIdx = previewPageIndex
    if (currentPreviewIdx != null && currentPreviewIdx in scanPages.indices) {
        FullScreenPagePreviewDialog(
            pages = scanPages,
            initialIndex = currentPreviewIdx,
            colorFilter = activeColorFilter,
            onNavigateIndex = { previewPageIndex = it },
            onEdit = { idx ->
                previewPageIndex = null
                editorFromCapture = false
                editorPageIndex = idx
            },
            onRotate = { idx -> viewModel.rotatePage(idx) },
            onDelete = { idx ->
                viewModel.removePage(idx)
                val remaining = scanPages.size - 1
                previewPageIndex = when {
                    remaining <= 0 -> null
                    idx >= remaining -> remaining - 1
                    else -> idx
                }
            },
            onDismiss = { previewPageIndex = null }
        )
    }

    val currentEditorIdx = editorPageIndex
    if (currentEditorIdx != null && currentEditorIdx in scanPages.indices) {
        val editingPage = scanPages[currentEditorIdx]
        PhotoEditorDialog(
            page = editingPage,
            pageNumber = currentEditorIdx + 1,
            initialPreset = enhancement,
            isSaving = isSavingEdit,
            fromImmediateCapture = editorFromCapture,
            onApplyAndContinue = { payload ->
                isSavingEdit = true
                scope.launch {
                    val outDir = viewModel.tempFileManager.createJobDir("scan_cap")
                    val workDir = viewModel.tempFileManager.createJobDir("edit_work_${UUID.randomUUID()}")
                    val editedFile = File(outDir, "edited_${UUID.randomUUID()}.jpg")
                    runCatching {
                        withContext(Dispatchers.IO) {
                            renderEditedPayload(
                                sourceFile = editingPage.file,
                                workDir = workDir,
                                outputFile = editedFile,
                                outputFormat = FileFormat.JPG,
                                payload = payload.copy(
                                    options = payload.options.copy(quality = payload.options.quality.coerceAtLeast(85))
                                ),
                                imageEngine = viewModel.imageEngine
                            )
                        }
                    }.onSuccess {
                        viewModel.replacePageFile(currentEditorIdx, editedFile)
                        statusMsg = "Saved edits to Page ${currentEditorIdx + 1}."
                        errorMsg = null
                        editorPageIndex = null
                    }.onFailure { err ->
                        runCatching { editedFile.delete() }
                        errorMsg = err.message ?: "Could not apply edits."
                    }
                    viewModel.tempFileManager.deleteJobDir(workDir.name)
                    isSavingEdit = false
                }
            },
            onSaveStandaloneImage = { payload, format ->
                isSavingEdit = true
                scope.launch {
                    val jobDir = viewModel.tempFileManager.createJobDir("edit_save_${UUID.randomUUID()}")
                    val tmpOut = File(jobDir, "out.${format.extension}")
                    val startMs = System.currentTimeMillis()
                    runCatching {
                        withContext(Dispatchers.IO) {
                            renderEditedPayload(
                                sourceFile = editingPage.file,
                                workDir = jobDir,
                                outputFile = tmpOut,
                                outputFormat = format,
                                payload = payload,
                                imageEngine = viewModel.imageEngine
                            )
                            val name = FilenameSanitizer.buildOutputFileName(
                                "${docName}_p${currentEditorIdx + 1}_edited",
                                format.extension
                            )
                            viewModel.outputSaver.saveFile(tmpOut, name, format.mimeType)
                        }
                    }.onSuccess { saved ->
                        val now = System.currentTimeMillis()
                        viewModel.fileRepository.upsertFile(
                            DocumentFile(
                                displayName = saved.fileName,
                                mimeType = saved.mimeType,
                                extension = format.extension,
                                fileSize = saved.sizeBytes,
                                sourceUri = saved.uri,
                                createdAt = now,
                                modifiedAt = now,
                                category = FileCategory.IMAGE
                            )
                        )
                        viewModel.historyRepository.insert(
                            ConversionHistoryItem(
                                sourceFileName = "Scan Page ${currentEditorIdx + 1}",
                                sourceFormat = "SCAN",
                                targetFormat = format.displayName,
                                outputUri = saved.uri,
                                outputFileName = saved.fileName,
                                outputSizeBytes = saved.sizeBytes,
                                status = ConversionStatus.SUCCESS,
                                durationMs = (now - startMs).coerceAtLeast(0L),
                                createdAt = now
                            )
                        )
                        val msg = "Saved ${saved.fileName} (${Formatters.formatBytes(saved.sizeBytes)}) to Downloads/DocuSuite."
                        statusMsg = msg
                        errorMsg = null
                        editorPageIndex = null
                        onTaskCompleted(msg)
                    }.onFailure { err ->
                        errorMsg = err.message ?: "Could not save edited image."
                    }
                    viewModel.tempFileManager.deleteJobDir(jobDir.name)
                    isSavingEdit = false
                }
            },
            onDeleteOrRetake = {
                viewModel.removePage(currentEditorIdx)
                editorPageIndex = null
                statusMsg = "Removed page — capture again when ready."
            },
            onDismiss = { editorPageIndex = null }
        )
    }
}

private fun renderEditedPayload(
    sourceFile: File,
    workDir: File,
    outputFile: File,
    outputFormat: FileFormat,
    payload: PhotoEditPayload,
    imageEngine: ImageConversionEngine
) {
    val needsGeomStage = payload.cropQuad != null || payload.strokes.isNotEmpty()
    val stageInput = if (needsGeomStage) {
        val base = ScannerImageLoader.decodeOrientedBitmap(sourceFile, maxEdgePx = 2400, extraRotationDegrees = 0)
            ?: throw IllegalStateException("Could not decode image for editing.")
        var current: Bitmap = base
        try {
            if (payload.cropQuad != null) {
                val warped = DocumentGeometry.warpPerspective(current, payload.cropQuad, maxOutputEdgePx = 2400)
                if (warped !== current) {
                    if (current !== base) current.recycle()
                    current = warped
                }
            }
            if (payload.strokes.isNotEmpty()) {
                val drawn = DocumentGeometry.applyFreehandStrokes(current, payload.strokes)
                if (drawn !== current) {
                    if (current !== base) current.recycle()
                    current = drawn
                }
            }
            val intermediate = File(workDir, "geom_stage.jpg")
            java.io.FileOutputStream(intermediate).use { out ->
                current.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            intermediate
        } finally {
            if (current !== base && !current.isRecycled) current.recycle()
            if (!base.isRecycled) base.recycle()
        }
    } else {
        sourceFile
    }

    imageEngine.processImageFile(
        inputFile = stageInput,
        outputFile = outputFile,
        targetFormat = outputFormat,
        options = payload.options
    )
}

@Composable
private fun CameraCaptureView(
    modifier: Modifier,
    hasCameraPermission: Boolean,
    pages: List<ScannedPage>,
    colorFilter: ColorFilter?,
    autoPreviewAfterShot: Boolean,
    errorMsg: String?,
    onRequestCameraPermission: () -> Unit,
    onImportGallery: () -> Unit,
    onToggleAutoPreview: (Boolean) -> Unit,
    onCreateOutputFile: () -> File,
    onPageCaptured: (File) -> Unit,
    onCaptureError: (String) -> Unit,
    onOpenPreview: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onDoneReview: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val stripState = rememberLazyListState()

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    val shutterFlashAlpha = remember { Animatable(0f) }

    // Auto-scroll the captured photo strip to show the latest photo immediately.
    LaunchedEffect(pages.size) {
        if (pages.isNotEmpty()) {
            stripState.animateScrollToItem(pages.lastIndex)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = modifier.padding(DocuSpacing.lg),
            contentAlignment = Alignment.Center
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(DocuSpacing.xl)) {
                    Text("Camera Permission Needed", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(DocuSpacing.sm))
                    Text(
                        "Camera access is used only while scanning documents on your device. You can also import existing photos without camera access.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(DocuSpacing.lg))
                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        Button(onClick = onRequestCameraPermission) {
                            Text("Allow Camera")
                        }
                        OutlinedButton(onClick = onImportGallery) {
                            Text("Import Photos")
                        }
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .background(Color(0xFF0A0D14))
            .padding(horizontal = DocuSpacing.md, vertical = DocuSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)
    ) {
        if (errorMsg != null) {
            StatusBanner(message = errorMsg, isError = true)
        }

        // Live CameraX Viewfinder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
        ) {
            val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
            var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

            DisposableEffect(lifecycleOwner) {
                onDispose {
                    runCatching { cameraProvider?.unbindAll() }
                }
            }

            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }.also { previewView ->
                        cameraProviderFuture.addListener({
                            runCatching {
                                val provider = cameraProviderFuture.get()
                                cameraProvider = provider
                                val preview = Preview.Builder().build().apply {
                                    setSurfaceProvider(previewView.surfaceProvider)
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = capture
                                provider.unbindAll()
                                boundCamera = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture
                                )
                            }.onFailure {
                                onCaptureError("Camera could not be started on this device: ${it.message}")
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Subtle corner framing guide
            Canvas(modifier = Modifier.fillMaxSize().padding(22.dp)) {
                val len = 36.dp.toPx()
                val stroke = 3.dp.toPx()
                val col = Color.White.copy(alpha = 0.72f)
                // Top-left
                drawLine(col, Offset(0f, 0f), Offset(len, 0f), stroke)
                drawLine(col, Offset(0f, 0f), Offset(0f, len), stroke)
                // Top-right
                drawLine(col, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke)
                drawLine(col, Offset(size.width, 0f), Offset(size.width, len), stroke)
                // Bottom-left
                drawLine(col, Offset(0f, size.height), Offset(len, size.height), stroke)
                drawLine(col, Offset(0f, size.height), Offset(0f, size.height - len), stroke)
                // Bottom-right
                drawLine(col, Offset(size.width, size.height), Offset(size.width - len, size.height), stroke)
                drawLine(col, Offset(size.width, size.height), Offset(size.width, size.height - len), stroke)
            }

            // Shutter flash visual feedback
            if (shutterFlashAlpha.value > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = shutterFlashAlpha.value))
                )
            }

            // Top overlay controls (page count, auto-preview toggle, flash toggle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DocuSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (pages.isEmpty()) "Ready to scan" else "${pages.size} page(s)",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = autoPreviewAfterShot,
                        onClick = { onToggleAutoPreview(!autoPreviewAfterShot) },
                        label = {
                            Text(
                                text = "Edit shot",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (autoPreviewAfterShot) Color.Black else Color.White
                            )
                        }
                    )
                    val hasFlash = boundCamera?.cameraInfo?.hasFlashUnit() == true
                    if (hasFlash) {
                        IconButton(
                            onClick = {
                                val next = !torchEnabled
                                torchEnabled = next
                                boundCamera?.cameraControl?.enableTorch(next)
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = if (torchEnabled) "Turn flash off" else "Turn flash on",
                                tint = if (torchEnabled) Color(0xFFFFD54F) else Color.White
                            )
                        }
                    }
                }
            }
        }

        // Immediate Live Captured Thumbnail Strip (visible right after taking each picture!)
        if (pages.isNotEmpty()) {
            LazyRow(
                state = stripState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                itemsIndexed(pages, key = { _, p -> p.id }) { index, page ->
                    Box(
                        modifier = Modifier
                            .size(width = 76.dp, height = 98.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (index == pages.lastIndex) 2.dp else 1.dp,
                                color = if (index == pages.lastIndex) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onOpenPreview(index) }
                    ) {
                        ScannedPageBitmap(
                            page = page,
                            isThumbnail = true,
                            colorFilter = colorFilter,
                            contentScale = ContentScale.Crop,
                            contentDescription = "Captured page ${index + 1}",
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(22.dp)
                                .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                                .clickable { onDeletePage(index) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove page ${index + 1}",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                text = "Tap the shutter button repeatedly to capture multiple pages in one go. Captured photos appear right here.",
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = DocuSpacing.xs)
            )
        }

        // Bottom Camera Control Bar (Gallery / Last Shot | Shutter | Done)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DocuSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Left: Last captured preview OR Gallery import
            if (pages.isNotEmpty()) {
                val lastIdx = pages.lastIndex
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                        .clickable { onOpenPreview(lastIdx) }
                ) {
                    ScannedPageBitmap(
                        page = pages[lastIdx],
                        isThumbnail = true,
                        colorFilter = colorFilter,
                        contentScale = ContentScale.Crop,
                        contentDescription = "Preview latest photo",
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                IconButton(
                    onClick = onImportGallery,
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color.White.copy(alpha = 0.14f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Import from gallery",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Center: Prominent Multi-Shot Shutter Button
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (isCapturing) Color.Gray else Color.White)
                    .clickable(enabled = !isCapturing) {
                        val capture = imageCapture ?: run {
                            onCaptureError("Camera is still initializing. Please try again.")
                            return@clickable
                        }
                        isCapturing = true
                        scope.launch {
                            shutterFlashAlpha.snapTo(0.75f)
                            shutterFlashAlpha.animateTo(0f, tween(220))
                        }
                        val file = onCreateOutputFile()
                        val opts = ImageCapture.OutputFileOptions.Builder(file).build()
                        capture.takePicture(
                            opts,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    isCapturing = false
                                    if (file.exists() && file.length() > 0L) {
                                        onPageCaptured(file)
                                    } else {
                                        onCaptureError("Photo file was empty. Please capture again.")
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    isCapturing = false
                                    runCatching { file.delete() }
                                    onCaptureError("Capture failed: ${exception.message}")
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Right: Done / Review button
            Button(
                enabled = pages.isNotEmpty(),
                onClick = onDoneReview,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (pages.isEmpty()) "Done" else "Done (${pages.size})")
            }
        }
    }
}

@Composable
private fun ReviewAndExportView(
    modifier: Modifier,
    modeKey: String,
    pages: List<ScannedPage>,
    enhancement: ImageFilterPreset,
    colorFilter: ColorFilter?,
    ocrLanguage: OcrLanguage,
    docName: String,
    extractedText: String,
    statusMsg: String?,
    errorMsg: String?,
    isBusy: Boolean,
    onDismissStatus: () -> Unit,
    onDismissError: () -> Unit,
    onSelectEnhancement: (ImageFilterPreset) -> Unit,
    onSelectOcrLanguage: (OcrLanguage) -> Unit,
    onDocNameChange: (String) -> Unit,
    onScanMoreCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onOpenPreview: (Int) -> Unit,
    onEditPage: (Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onExportPdf: () -> Unit,
    onRunOcr: () -> Unit,
    onCopyText: () -> Unit,
    onSaveOcrTxt: () -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                Button(onClick = onScanMoreCamera, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pages.isEmpty()) "Open Camera" else "Add Pages")
                }
                OutlinedButton(onClick = onPickGallery, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Image(s)")
                }
            }
        }

        if (pages.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DocuSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No pages yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(DocuSpacing.xs))
                        Text(
                            "Capture one or more pages with the camera, or pick images from your gallery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "Captured Pages (${pages.size}) — tap any photo to view full screen",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            val rows = pages.indices.chunked(2)
            items(rows, key = { r -> r.joinToString("_") { pages[it].id } }) { rowIndices ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DocuSpacing.md)
                ) {
                    rowIndices.forEach { idx ->
                        val page = pages[idx]
                        ScannedPageGridCard(
                            page = page,
                            pageNumber = idx + 1,
                            totalPages = pages.size,
                            colorFilter = colorFilter,
                            onPreview = { onOpenPreview(idx) },
                            onEdit = { onEditPage(idx) },
                            onRotate = { onRotatePage(idx) },
                            onMoveLeft = if (idx > 0) ({ onMovePage(idx, idx - 1) }) else null,
                            onMoveRight = if (idx < pages.lastIndex) ({ onMovePage(idx, idx + 1) }) else null,
                            onDelete = { onDeletePage(idx) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowIndices.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Text("Enhancement Preset (live preview)", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                items(ImageFilterPreset.entries) { preset ->
                    FilterChip(
                        selected = enhancement == preset,
                        onClick = { onSelectEnhancement(preset) },
                        label = { Text(preset.label) }
                    )
                }
            }
        }

        item {
            Text("OCR Language (On-Device ML Kit)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                OcrLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = ocrLanguage == lang,
                        onClick = { onSelectOcrLanguage(lang) },
                        label = { Text(lang.displayName) }
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = docName,
                onValueChange = onDocNameChange,
                label = { Text("Document Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (errorMsg != null) {
            item { StatusBanner(message = errorMsg, isError = true, onDismiss = onDismissError) }
        }
        if (statusMsg != null) {
            item { StatusBanner(message = statusMsg, isSuccess = true, onDismiss = onDismissStatus) }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                Button(
                    enabled = pages.isNotEmpty() && !isBusy,
                    onClick = onExportPdf,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Export PDF")
                }
                OutlinedButton(
                    enabled = pages.isNotEmpty() && !isBusy,
                    onClick = onRunOcr,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (modeKey == "ocr") "Extract Text" else "Run OCR")
                }
            }
        }

        if (extractedText.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Extracted Text", style = MaterialTheme.typography.titleSmall)
                            Row {
                                IconButton(onClick = onCopyText) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text")
                                }
                                OutlinedButton(onClick = onSaveOcrTxt) {
                                    Text("Save TXT")
                                }
                            }
                        }
                        Text(extractedText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedPageGridCard(
    page: ScannedPage,
    pageNumber: Int,
    totalPages: Int,
    colorFilter: ColorFilter?,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onRotate: () -> Unit,
    onMoveLeft: (() -> Unit)?,
    onMoveRight: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onPreview)
            ) {
                ScannedPageBitmap(
                    page = page,
                    isThumbnail = true,
                    colorFilter = colorFilter,
                    contentScale = ContentScale.Crop,
                    contentDescription = "Page $pageNumber of $totalPages",
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "Page $pageNumber",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = Formatters.formatBytes(page.file.length()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Edit page", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRotate, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate page", modifier = Modifier.size(18.dp))
                }
                IconButton(enabled = onMoveLeft != null, onClick = { onMoveLeft?.invoke() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Move earlier", modifier = Modifier.size(18.dp))
                }
                IconButton(enabled = onMoveRight != null, onClick = { onMoveRight?.invoke() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Move later", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete page", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun FullScreenPagePreviewDialog(
    pages: List<ScannedPage>,
    initialIndex: Int,
    colorFilter: ColorFilter?,
    onNavigateIndex: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onRotate: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val safeIndex = initialIndex.coerceIn(0, pages.lastIndex)
    val page = pages[safeIndex]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070A0F))
                .padding(DocuSpacing.md),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Page ${safeIndex + 1} of ${pages.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = Formatters.formatBytes(page.file.length()),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = DocuSpacing.sm),
                contentAlignment = Alignment.Center
            ) {
                ScannedPageBitmap(
                    page = page,
                    isThumbnail = false,
                    colorFilter = colorFilter,
                    contentScale = ContentScale.Fit,
                    contentDescription = "Full preview page ${safeIndex + 1}",
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    enabled = safeIndex > 0,
                    onClick = { onNavigateIndex(safeIndex - 1) }
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Previous page",
                        tint = if (safeIndex > 0) Color.White else Color.Gray
                    )
                }
                TextButton(onClick = { onEdit(safeIndex) }) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color(0xFF93C5FD))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", color = Color(0xFF93C5FD))
                }
                TextButton(onClick = { onRotate(safeIndex) }) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rotate", color = Color.White)
                }
                TextButton(onClick = { onDelete(safeIndex) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFF87171))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = Color(0xFFF87171))
                }
                IconButton(
                    enabled = safeIndex < pages.lastIndex,
                    onClick = { onNavigateIndex(safeIndex + 1) }
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Next page",
                        tint = if (safeIndex < pages.lastIndex) Color.White else Color.Gray
                    )
                }
                Button(onClick = onDismiss) {
                    Text("Keep")
                }
            }
        }
    }
}

@Composable
private fun ScannedPageBitmap(
    page: ScannedPage,
    isThumbnail: Boolean,
    colorFilter: ColorFilter?,
    contentScale: ContentScale,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = page.id,
        key2 = page.rotationDegrees,
        key3 = isThumbnail
    ) {
        value = withContext(Dispatchers.IO) {
            if (isThumbnail) {
                ScannerImageLoader.loadThumbnail(page.file, page.rotationDegrees)
            } else {
                ScannerImageLoader.loadPreview(page.file, page.rotationDegrees)
            }
        }
    }

    val bmp = bitmap
    if (bmp != null && !bmp.isRecycled) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            colorFilter = colorFilter,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(Color(0xFF1F2937)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
