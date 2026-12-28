package com.docusuite.feature.image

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Button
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.docusuite.conversion.core.ConversionOrchestrator
import com.docusuite.core.common.Formatters
import com.docusuite.core.design.components.ProcessingCard
import com.docusuite.core.design.components.StatusBanner
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.ImageFilterPreset
import com.docusuite.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ImageToolViewModel @Inject constructor(
    val orchestrator: ConversionOrchestrator,
    val fileInspector: SafFileInspector,
    val settingsRepository: SettingsRepository
) : ViewModel()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageToolScreen(
    modeKey: String,
    initialUri: String? = null,
    onBack: () -> Unit,
    onTaskCompleted: (String) -> Unit = {},
    viewModel: ImageToolViewModel = hiltViewModel()
) {
    val scope = rememberCoroutineScope()
    val selectedUris = remember { mutableStateListOf<Uri>() }
    val selectedNames = remember { mutableStateListOf<String>() }

    var targetFormat by remember { mutableStateOf(FileFormat.WEBP) }
    var quality by remember { mutableFloatStateOf(if (modeKey == "compress") 65f else 88f) }
    var targetKbText by remember { mutableStateOf("") }
    var widthText by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("") }
    var rotation by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var filterPreset by remember { mutableStateOf(ImageFilterPreset.ORIGINAL) }
    var stripMetadata by remember { mutableStateOf(true) }
    var outputBaseName by remember { mutableStateOf("docusuite_image") }

    var processing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var progressLabel by remember { mutableStateOf("") }
    var successMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Wire persisted DataStore defaults (fixes BUG-008)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        runCatching { viewModel.settingsRepository.observeSettings().first() }.onSuccess { s ->
            if (modeKey != "compress") {
                quality = s.defaultImageQuality.toFloat().coerceIn(10f, 100f)
            }
            stripMetadata = s.stripMetadataByDefault
        }
    }

    // Pre-populate file handed off from HomeScreen conversion sheet (fixes BUG-009)
    androidx.compose.runtime.LaunchedEffect(initialUri) {
        val parsed = initialUri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return@LaunchedEffect
        if (selectedUris.isEmpty()) {
            viewModel.fileInspector.takePersistableReadPermission(parsed)
            selectedUris.add(parsed)
            val info = runCatching { withContext(Dispatchers.IO) { viewModel.fileInspector.inspect(parsed.toString()) } }.getOrNull()
            val name = info?.displayName ?: "image"
            selectedNames.add(name)
            outputBaseName = FilenameSanitizer.stripExtension(name) + "_out"
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                selectedUris.clear()
                selectedNames.clear()
                uris.forEach { uri ->
                    viewModel.fileInspector.takePersistableReadPermission(uri)
                    selectedUris.add(uri)
                    val info = runCatching { withContext(Dispatchers.IO) { viewModel.fileInspector.inspect(uri.toString()) } }.getOrNull()
                    selectedNames.add(info?.displayName ?: "image")
                }
                if (selectedNames.size == 1) {
                    outputBaseName = FilenameSanitizer.stripExtension(selectedNames.first()) + "_out"
                }
            }
        }
    }

    val title = when (modeKey) {
        "compress" -> "Compress Image"
        "edit" -> "Resize & Edit Image"
        "batch" -> "Batch Image Processing"
        else -> "Convert Image"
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
            item {
                OutlinedButton(
                    onClick = { launcher.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = DocuSpacing.xs))
                    Text(if (selectedUris.isEmpty()) "Select Image(s)" else "${selectedUris.size} Image(s) Selected")
                }
            }

            item {
                OutlinedTextField(
                    value = outputBaseName,
                    onValueChange = { outputBaseName = it },
                    label = { Text("Output base filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                    Text("Output Format", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        items(listOf(FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP)) { fmt ->
                            FilterChip(
                                selected = targetFormat == fmt,
                                onClick = { targetFormat = fmt },
                                label = { Text(fmt.displayName) }
                            )
                        }
                    }
                    Text("Quality: ${quality.toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    Slider(value = quality, onValueChange = { quality = it }, valueRange = 10f..100f)
                }
            }

            if (modeKey == "compress" || modeKey == "batch") {
                item {
                    OutlinedTextField(
                        value = targetKbText,
                        onValueChange = { targetKbText = it.filter(Char::isDigit) },
                        label = { Text("Target max size in KB (optional, JPG/WebP)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (modeKey == "edit" || modeKey == "batch") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            OutlinedTextField(
                                value = widthText,
                                onValueChange = { widthText = it.filter(Char::isDigit) },
                                label = { Text("Width px") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = heightText,
                                onValueChange = { heightText = it.filter(Char::isDigit) },
                                label = { Text("Height px") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text("Rotation", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            items(listOf(0, 90, 180, 270)) { deg ->
                                FilterChip(
                                    selected = rotation == deg,
                                    onClick = { rotation = deg },
                                    label = { Text("$deg°") }
                                )
                            }
                        }
                        Text("Filter Preset", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                            items(ImageFilterPreset.entries) { preset ->
                                FilterChip(
                                    selected = filterPreset == preset,
                                    onClick = { filterPreset = preset },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = flipH, onCheckedChange = { flipH = it })
                            Text("Flip horizontally")
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = stripMetadata, onCheckedChange = { stripMetadata = it })
                    Text("Remove EXIF / GPS metadata")
                }
            }

            if (processing) {
                item { ProcessingCard(label = progressLabel.ifEmpty { "Processing..." }, progressFraction = progress) }
            }
            if (errorMsg != null) {
                item { StatusBanner(message = errorMsg!!, isError = true, onDismiss = { errorMsg = null }) }
            }
            if (successMsg != null) {
                item { StatusBanner(message = successMsg!!, isSuccess = true, onDismiss = { successMsg = null }) }
            }

            item {
                Button(
                    enabled = selectedUris.isNotEmpty() && !processing,
                    onClick = {
                        processing = true
                        successMsg = null
                        errorMsg = null
                        scope.launch {
                            val firstInfo = runCatching {
                                withContext(Dispatchers.IO) {
                                    viewModel.fileInspector.inspect(selectedUris.first().toString())
                                }
                            }.getOrNull()
                            val detectedFormat = firstInfo?.resolvedFormat
                                ?.takeIf { it != FileFormat.UNKNOWN }
                                ?: FileFormat.JPG
                            val req = ConversionRequest(
                                jobId = UUID.randomUUID().toString(),
                                sourceUris = selectedUris.map { it.toString() },
                                sourceFileNames = selectedNames.toList(),
                                sourceFormat = detectedFormat,
                                targetFormat = targetFormat,
                                outputBaseName = outputBaseName,
                                options = ConversionOptions(
                                    quality = quality.toInt(),
                                    targetWidthPx = widthText.toIntOrNull(),
                                    targetHeightPx = heightText.toIntOrNull(),
                                    targetSizeBytes = targetKbText.toLongOrNull()?.takeIf { it > 0L }?.times(1024L),
                                    rotationDegrees = rotation,
                                    flipHorizontal = flipH,
                                    filterPreset = filterPreset,
                                    stripMetadata = stripMetadata
                                )
                            )
                            when (val res = viewModel.orchestrator.execute(req) { p ->
                                progress = p.fraction
                                progressLabel = p.message
                            }) {
                                is ConversionResult.Success -> {
                                    val delta = if (res.originalTotalBytes > 0L) {
                                        " • ${Formatters.formatSizeChangeSummary(res.originalTotalBytes, res.outputTotalBytes)}"
                                    } else ""
                                    val warn = res.warningMessage?.let { " ($it)" }.orEmpty()
                                    val msg = "Saved ${res.outputs.size} file(s) to Downloads/DocuSuite → ${Formatters.formatBytes(res.outputTotalBytes)}$delta$warn"
                                    successMsg = msg
                                    onTaskCompleted(msg)
                                }
                                is ConversionResult.Failure -> errorMsg = res.error.userMessage
                            }
                            processing = false
                            progress = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Process ${selectedUris.size.coerceAtLeast(1)} Image(s)")
                }
            }
        }
    }
}
