package com.docusuite.feature.utilities

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.docusuite.conversion.image.ImageConversionEngine
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.InspectedFile
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.util.DiffType
import com.docusuite.domain.util.TextUtilities
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class UtilitiesViewModel @Inject constructor(
    val fileInspector: SafFileInspector,
    val imageEngine: ImageConversionEngine,
    val tempFileManager: TempFileManager,
    val outputSaver: OutputSaver
) : ViewModel()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UtilitiesScreen(
    modeKey: String,
    onBack: () -> Unit,
    viewModel: UtilitiesViewModel = hiltViewModel()
) {
    val title = when (modeKey) {
        "qr" -> "QR & Barcode Generator"
        "word_count" -> "Word & Character Counter"
        "text_diff" -> "Text Comparison"
        "file_info" -> "File Info & Signature"
        "exif" -> "Image Metadata Viewer"
        "size_calc" -> "File Size Calculator"
        else -> "Utility"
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
        when (modeKey) {
            "qr" -> QrGeneratorView(Modifier.padding(padding), viewModel)
            "word_count" -> WordCounterView(Modifier.padding(padding))
            "text_diff" -> TextDiffView(Modifier.padding(padding))
            "size_calc" -> SizeCalculatorView(Modifier.padding(padding))
            "exif" -> ExifMetadataView(Modifier.padding(padding), viewModel)
            else -> FileInfoView(Modifier.padding(padding), viewModel)
        }
    }
}

@Composable
private fun QrGeneratorView(modifier: Modifier, viewModel: UtilitiesViewModel) {
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("https://example.com") }
    var useBarcode by remember { mutableStateOf(false) }
    var generatedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                FilterChip(selected = !useBarcode, onClick = { useBarcode = false }, label = { Text("QR Code") })
                FilterChip(selected = useBarcode, onClick = { useBarcode = true }, label = { Text("CODE-128 Barcode") })
            }
        }
        item {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Text, URL, or code value") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(
                enabled = inputText.isNotBlank(),
                onClick = {
                    errorMsg = null
                    runCatching {
                        val format = if (useBarcode) BarcodeFormat.CODE_128 else BarcodeFormat.QR_CODE
                        val w = if (useBarcode) 720 else 512
                        val h = if (useBarcode) 240 else 512
                        val matrix = MultiFormatWriter().encode(inputText, format, w, h)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        for (x in 0 until w) {
                            for (y in 0 until h) {
                                bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                            }
                        }
                        bmp
                    }.onSuccess { generatedBitmap = it }
                        .onFailure { errorMsg = "Could not encode value: ${it.message}" }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Generate") }
        }
        if (errorMsg != null) item { StatusBanner(errorMsg!!, isError = true) }
        if (statusMsg != null) item { StatusBanner(statusMsg!!, isSuccess = true) }
        if (generatedBitmap != null) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Image(
                        bitmap = generatedBitmap!!.asImageBitmap(),
                        contentDescription = "Generated code",
                        modifier = Modifier.size(if (useBarcode) 260.dp else 220.dp)
                    )
                    Spacer(modifier = Modifier.height(DocuSpacing.md))
                    OutlinedButton(onClick = {
                        scope.launch {
                            val jobDir = viewModel.tempFileManager.createJobDir("qr_${UUID.randomUUID()}")
                            val tmp = File(jobDir, "code.png")
                            FileOutputStream(tmp).use { generatedBitmap!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            val saved = viewModel.outputSaver.saveFile(
                                tmp,
                                FilenameSanitizer.buildOutputFileName("docusuite_${if (useBarcode) "barcode" else "qr"}", "png"),
                                FileFormat.PNG.mimeType
                            )
                            statusMsg = "Saved ${saved.fileName}."
                            viewModel.tempFileManager.deleteJobDir(jobDir.name)
                        }
                    }) { Text("Save PNG") }
                }
            }
        }
    }
}

@Composable
private fun WordCounterView(modifier: Modifier) {
    var text by remember { mutableStateOf("") }
    val stats = remember(text) { TextUtilities.analyze(text) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        item {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Type or paste text") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(DocuSpacing.lg), verticalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                    Text("Words: ${stats.words}", style = MaterialTheme.typography.titleSmall)
                    Text("Characters (with spaces): ${stats.characters}")
                    Text("Characters (no spaces): ${stats.charactersNoSpaces}")
                    Text("Lines: ${stats.lines}")
                    Text("Paragraphs: ${stats.paragraphs}")
                    Text("Sentences: ${stats.sentences}")
                    Text("Est. Reading Time: ${stats.estimatedReadMinutes} min")
                }
            }
        }
    }
}

@Composable
private fun TextDiffView(modifier: Modifier) {
    var left by remember { mutableStateOf("") }
    var right by remember { mutableStateOf("") }
    val diff = remember(left, right) { TextUtilities.diffLines(left, right) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)
    ) {
        item {
            OutlinedTextField(value = left, onValueChange = { left = it }, label = { Text("Original text") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        }
        item {
            OutlinedTextField(value = right, onValueChange = { right = it }, label = { Text("Updated text") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        }
        items(diff) { line ->
            val prefix = when (line.type) {
                DiffType.ADDED -> "+ "
                DiffType.REMOVED -> "- "
                DiffType.SAME -> "  "
            }
            val color = when (line.type) {
                DiffType.ADDED -> MaterialTheme.colorScheme.secondary
                DiffType.REMOVED -> MaterialTheme.colorScheme.error
                DiffType.SAME -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text("$prefix${line.text}", color = color, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SizeCalculatorView(modifier: Modifier) {
    var inputMb by remember { mutableStateOf("10") }
    val bytes = (inputMb.toDoubleOrNull() ?: 0.0) * 1024.0 * 1024.0

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        item {
            OutlinedTextField(
                value = inputMb,
                onValueChange = { inputMb = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Size in MB") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(DocuSpacing.lg), verticalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                    Text("Bytes: ${bytes.toLong()}")
                    Text("Binary KB (KiB): ${"%.2f".format(bytes / 1024.0)}")
                    Text("Decimal MB: ${"%.2f".format(bytes / 1_000_000.0)}")
                    Text("Binary GB (GiB): ${"%.4f".format(bytes / (1024.0 * 1024.0 * 1024.0))}")
                }
            }
        }
    }
}

@Composable
private fun FileInfoView(modifier: Modifier, viewModel: UtilitiesViewModel) {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<InspectedFile?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching { viewModel.fileInspector.inspect(uri.toString()) }
                    .onSuccess { info = it; errorMsg = null }
                    .onFailure { errorMsg = it.message }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        item {
            OutlinedButton(onClick = { launcher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                Text("Inspect File")
            }
        }
        if (errorMsg != null) item { StatusBanner(errorMsg!!, isError = true) }
        info?.let { f ->
            if (f.extensionMismatch) {
                item {
                    StatusBanner(
                        "Warning: Extension (.${f.extension}) does not match detected magic-byte signature (${f.signature.name}).",
                        isError = true
                    )
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(DocuSpacing.lg), verticalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                        Text("Name: ${f.displayName}", style = MaterialTheme.typography.titleSmall)
                        Text("Size: ${Formatters.formatBytes(f.sizeBytes)} (${f.sizeBytes} bytes)")
                        Text("Extension: .${f.extension.ifEmpty { "none" }}")
                        Text("Declared MIME: ${f.declaredMimeType}")
                        Text("Magic-Byte Signature: ${f.signature.name}")
                        Text("Resolved Format: ${f.resolvedFormat.displayName}")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExifMetadataView(modifier: Modifier, viewModel: UtilitiesViewModel) {
    val scope = rememberCoroutineScope()
    var metadata by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedName by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            scope.launch {
                val jobDir = viewModel.tempFileManager.createJobDir("exif_read")
                val info = runCatching { viewModel.fileInspector.inspect(uri.toString()) }.getOrNull()
                selectedName = info?.displayName ?: "image"
                val tmp = runCatching { viewModel.fileInspector.copyUriToTempFile(uri.toString(), File(jobDir, "img")) }.getOrNull()
                if (tmp != null) {
                    metadata = withContext(Dispatchers.IO) { viewModel.imageEngine.readMetadata(tmp) }
                }
                viewModel.tempFileManager.deleteJobDir("exif_read")
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(DocuSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DocuSpacing.md)
    ) {
        item {
            OutlinedButton(onClick = { launcher.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                Text(selectedName ?: "Select Image")
            }
        }
        if (statusMsg != null) item { StatusBanner(statusMsg!!, isSuccess = true) }
        if (selectedUri != null) {
            item {
                Button(
                    onClick = {
                        scope.launch {
                            val jobDir = viewModel.tempFileManager.createJobDir("exif_strip")
                            val src = viewModel.fileInspector.copyUriToTempFile(selectedUri.toString(), File(jobDir, "src"))
                            val out = File(jobDir, "clean.jpg")
                            withContext(Dispatchers.IO) {
                                viewModel.imageEngine.processImageFile(
                                    src,
                                    out,
                                    FileFormat.JPG,
                                    ConversionOptions(quality = 95, stripMetadata = true)
                                )
                            }
                            val saved = viewModel.outputSaver.saveFile(
                                out,
                                FilenameSanitizer.buildOutputFileName("${FilenameSanitizer.stripExtension(selectedName ?: "image")}_clean", "jpg"),
                                FileFormat.JPG.mimeType
                            )
                            statusMsg = "Saved metadata-free copy: ${saved.fileName}."
                            viewModel.tempFileManager.deleteJobDir("exif_strip")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Clean Copy (Strip EXIF/GPS)") }
            }
            if (metadata.isEmpty()) {
                item { Text("No EXIF metadata tags detected in this image.") }
            } else {
                items(metadata.entries.toList()) { (k, v) ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DocuSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(k, style = MaterialTheme.typography.titleSmall)
                            Text(v, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
