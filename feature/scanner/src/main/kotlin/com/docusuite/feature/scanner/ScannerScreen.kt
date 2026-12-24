package com.docusuite.feature.scanner

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.docusuite.conversion.image.ImageConversionEngine
import com.docusuite.conversion.pdf.PdfConversionEngine
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.ImageFilterPreset
import com.docusuite.domain.model.OcrLanguage
import com.docusuite.domain.model.ScanDocument
import com.docusuite.domain.repository.ScanDocumentRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@HiltViewModel
class ScannerViewModel @Inject constructor(
    val fileInspector: SafFileInspector,
    val tempFileManager: TempFileManager,
    val outputSaver: OutputSaver,
    val imageEngine: ImageConversionEngine,
    val pdfEngine: PdfConversionEngine,
    val scanRepository: ScanDocumentRepository
) : ViewModel()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    modeKey: String,
    onBack: () -> Unit,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPermission = it
    }

    val scanPages = remember { mutableStateListOf<File>() }
    var enhancement by remember { mutableStateOf(ImageFilterPreset.AUTO_ENHANCE) }
    var ocrLanguage by remember { mutableStateOf(OcrLanguage.ENGLISH) }
    var docName by remember { mutableStateOf("Scan_${System.currentTimeMillis() / 1000}") }
    var extractedText by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            uris.forEachIndexed { idx, uri ->
                val out = File(viewModel.tempFileManager.createJobDir("scan_import"), "page_${System.currentTimeMillis()}_$idx.jpg")
                runCatching { viewModel.fileInspector.copyUriToTempFile(uri.toString(), out) }
                    .onSuccess { scanPages.add(it) }
                    .onFailure { errorMsg = it.message }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (modeKey == "ocr") "Image to Text (OCR)" else "Document Scanner") },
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
            if (modeKey == "camera") {
                item {
                    if (!hasCameraPermission) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(DocuSpacing.lg)) {
                                Text("Camera Permission Needed", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(DocuSpacing.xs))
                                Text(
                                    "Camera access is used strictly when you scan documents locally. You can also import existing photos without granting camera access.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(modifier = Modifier.height(DocuSpacing.md))
                                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                        Text("Allow Camera")
                                    }
                                    OutlinedButton(onClick = { galleryPicker.launch(arrayOf("image/*")) }) {
                                        Text("Import Photos")
                                    }
                                }
                            }
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).also { previewView ->
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                    cameraProviderFuture.addListener({
                                        val provider = cameraProviderFuture.get()
                                        val preview = Preview.Builder().build().apply {
                                            setSurfaceProvider(previewView.surfaceProvider)
                                        }
                                        val capture = ImageCapture.Builder().build()
                                        imageCapture = capture
                                        runCatching {
                                            provider.unbindAll()
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                capture
                                            )
                                        }.onFailure {
                                            errorMsg = "Camera could not be started on this device."
                                        }
                                    }, ContextCompat.getMainExecutor(ctx))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                    if (modeKey == "camera" && hasCameraPermission) {
                        Button(
                            onClick = {
                                val capture = imageCapture ?: return@Button
                                val file = File(viewModel.tempFileManager.createJobDir("scan_cap"), "scan_${System.currentTimeMillis()}.jpg")
                                val outputOpts = ImageCapture.OutputFileOptions.Builder(file).build()
                                capture.takePicture(
                                    outputOpts,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            scanPages.add(file)
                                            statusMsg = "Captured page ${scanPages.size}."
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            errorMsg = "Failed to capture image: ${exception.message}"
                                        }
                                    }
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                            Text("Capture")
                        }
                    }
                    OutlinedButton(
                        onClick = { galleryPicker.launch(arrayOf("image/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                        Text("Pick Image(s)")
                    }
                }
            }

            item {
                Text("Enhancement Preset", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                    items(ImageFilterPreset.entries) { preset ->
                        FilterChip(
                            selected = enhancement == preset,
                            onClick = { enhancement = preset },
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
                            onClick = { ocrLanguage = lang },
                            label = { Text(lang.displayName) }
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = docName,
                    onValueChange = { docName = it },
                    label = { Text("Document Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (scanPages.isNotEmpty()) {
                items(scanPages.size) { index ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DocuSpacing.md, vertical = DocuSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Page ${index + 1} (${Formatters.formatBytes(scanPages[index].length())})",
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { scanPages.removeAt(index) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete page")
                            }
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
                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                    Button(
                        enabled = scanPages.isNotEmpty(),
                        onClick = {
                            errorMsg = null
                            statusMsg = null
                            scope.launch {
                                val jobId = UUID.randomUUID().toString()
                                val jobDir = viewModel.tempFileManager.createJobDir(jobId)
                                try {
                                    val enhancedUris = withContext(Dispatchers.IO) {
                                        scanPages.mapIndexed { idx, file ->
                                            val enhanced = File(jobDir, "enh_$idx.jpg")
                                            viewModel.imageEngine.processImageFile(
                                                file,
                                                enhanced,
                                                FileFormat.JPG,
                                                ConversionOptions(quality = 88, filterPreset = enhancement)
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
                                            viewModel.scanRepository.upsert(
                                                ScanDocument(
                                                    documentName = res.primaryOutput.fileName,
                                                    pageCount = scanPages.size,
                                                    createdAt = now,
                                                    modifiedAt = now,
                                                    exportUri = res.primaryOutput.uri
                                                )
                                            )
                                            statusMsg = "Exported ${res.primaryOutput.fileName} (${scanPages.size} page(s))."
                                        }
                                        is ConversionResult.Failure -> errorMsg = res.error.userMessage
                                    }
                                } catch (t: Throwable) {
                                    errorMsg = t.message ?: "Scan export failed."
                                } finally {
                                    viewModel.tempFileManager.deleteJobDir(jobId)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export PDF")
                    }

                    OutlinedButton(
                        enabled = scanPages.isNotEmpty(),
                        onClick = {
                            errorMsg = null
                            statusMsg = null
                            scope.launch {
                                try {
                                    val recognizer = if (ocrLanguage == OcrLanguage.HINDI) {
                                        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                                    } else {
                                        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                    }
                                    val sb = StringBuilder()
                                    scanPages.forEachIndexed { idx, file ->
                                        val inputImg = InputImage.fromFilePath(context, Uri.fromFile(file))
                                        val result = suspendCancellableCoroutine { cont ->
                                            recognizer.process(inputImg)
                                                .addOnSuccessListener { cont.resume(it) }
                                                .addOnFailureListener { cont.resumeWithException(it) }
                                        }
                                        if (scanPages.size > 1) sb.append("--- Page ${idx + 1} ---\n")
                                        sb.append(result.text).append("\n\n")
                                    }
                                    recognizer.close()
                                    extractedText = sb.toString().trim()
                                    statusMsg = if (extractedText.isEmpty()) {
                                        "No readable text detected in the selected page(s)."
                                    } else {
                                        "OCR completed (${ocrLanguage.displayName})."
                                    }
                                } catch (t: Throwable) {
                                    errorMsg = "OCR unavailable or model not yet downloaded via Google Play Services: ${t.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Run OCR")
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
                                    IconButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("OCR Text", extractedText))
                                        statusMsg = "Copied extracted text to clipboard."
                                    }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text")
                                    }
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            val jobDir = viewModel.tempFileManager.createJobDir("ocr_txt")
                                            val tmp = File(jobDir, "ocr.txt").apply { writeText(extractedText, Charsets.UTF_8) }
                                            val saved = viewModel.outputSaver.saveFile(
                                                tmp,
                                                FilenameSanitizer.buildOutputFileName("${docName}_ocr", "txt"),
                                                FileFormat.TXT.mimeType
                                            )
                                            statusMsg = "Saved ${saved.fileName}."
                                            viewModel.tempFileManager.deleteJobDir("ocr_txt")
                                        }
                                    }) {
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
}
