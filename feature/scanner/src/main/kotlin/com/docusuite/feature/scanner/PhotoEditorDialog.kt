package com.docusuite.feature.scanner

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.docusuite.core.design.theme.DocuSpacing
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.ImageFilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    COLOR("Color Grading"),
    TRANSFORM("Mirror & Rotate"),
    RESIZE("Resize"),
    SAVE("Save Format")
}

/**
 * Full-screen post-capture photo editor with live preview for:
 * - Mirroring (horizontal/vertical flip) & 90° rotation
 * - Color grading (presets + brightness, contrast, saturation, warmth)
 * - Resize (quick presets or custom width/height with aspect ratio lock)
 * - Saving (Apply to Scan + Keep, or Save Standalone JPG/PNG/WebP image)
 */
@Composable
fun PhotoEditorDialog(
    page: ScannedPage,
    pageNumber: Int,
    initialPreset: ImageFilterPreset,
    isSaving: Boolean,
    fromImmediateCapture: Boolean,
    onApplyAndContinue: (ConversionOptions) -> Unit,
    onSaveStandaloneImage: (ConversionOptions, FileFormat) -> Unit,
    onDeleteOrRetake: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableStateOf(EditorTab.COLOR) }
    var preset by remember(page.id) { mutableStateOf(initialPreset) }
    var brightness by remember(page.id) { mutableFloatStateOf(0f) }
    var contrast by remember(page.id) { mutableFloatStateOf(1f) }
    var saturation by remember(page.id) { mutableFloatStateOf(1f) }
    var warmth by remember(page.id) { mutableFloatStateOf(0f) }

    var extraRotation by remember(page.id) { mutableIntStateOf(page.rotationDegrees) }
    var flipH by remember(page.id) { mutableStateOf(false) }
    var flipV by remember(page.id) { mutableStateOf(false) }

    var widthText by remember(page.id) { mutableStateOf("") }
    var heightText by remember(page.id) { mutableStateOf("") }
    var keepAspect by remember(page.id) { mutableStateOf(true) }

    var saveFormat by remember { mutableStateOf(FileFormat.JPG) }
    var saveQuality by remember { mutableFloatStateOf(90f) }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = page.id, key2 = page.file.lastModified()) {
        value = withContext(Dispatchers.IO) {
            ScannerImageLoader.loadPreview(page.file, extraRotationDegrees = 0, maxEdgePx = 1280)
        }
    }

    val colorFilter = remember(preset, brightness, contrast, saturation, warmth) {
        ScannerImageLoader.colorFilterForGrading(
            filterPreset = preset,
            brightness = brightness,
            contrast = contrast,
            saturation = saturation,
            warmth = warmth
        )
    }

    val originalW = previewBitmap?.width ?: 0
    val originalH = previewBitmap?.height ?: 0
    val effectiveW = if (extraRotation % 180 == 0) originalW else originalH
    val effectiveH = if (extraRotation % 180 == 0) originalH else originalW

    val currentOptions = ConversionOptions(
        quality = saveQuality.toInt().coerceIn(10, 100),
        targetWidthPx = widthText.toIntOrNull()?.takeIf { it in 1..16_384 },
        targetHeightPx = heightText.toIntOrNull()?.takeIf { it in 1..16_384 },
        maintainAspectRatio = keepAspect,
        rotationDegrees = extraRotation,
        flipHorizontal = flipH,
        flipVertical = flipV,
        brightness = brightness,
        contrast = contrast,
        saturation = saturation,
        warmth = warmth,
        filterPreset = preset,
        stripMetadata = true
    )

    fun resetEdits() {
        preset = ImageFilterPreset.ORIGINAL
        brightness = 0f
        contrast = 1f
        saturation = 1f
        warmth = 0f
        extraRotation = 0
        flipH = false
        flipV = false
        widthText = ""
        heightText = ""
        keepAspect = true
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0D14))
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DocuSpacing.sm, vertical = DocuSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !isSaving, onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close editor", tint = Color.White)
                    }
                    Column {
                        Text(
                            text = if (fromImmediateCapture) "Edit Captured Photo (Page $pageNumber)" else "Edit Page $pageNumber",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (effectiveW > 0 && effectiveH > 0) {
                            Text(
                                text = "Original: ${effectiveW}×${effectiveH} px",
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                Row {
                    IconButton(enabled = !isSaving, onClick = ::resetEdits) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset edits", tint = Color.White)
                    }
                    IconButton(enabled = !isSaving, onClick = onDeleteOrRetake) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Retake or delete", tint = Color(0xFFF87171))
                    }
                }
            }

            // Live Edited Photo Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
                    .padding(DocuSpacing.sm),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Edited photo preview",
                        contentScale = ContentScale.Fit,
                        colorFilter = colorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                rotationZ = extraRotation.toFloat(),
                                scaleX = if (flipH) -1f else 1f,
                                scaleY = if (flipV) -1f else 1f
                            )
                    )
                } else {
                    CircularProgressIndicator(color = Color.White)
                }
            }

            // Editing Tools Panel
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TabRow(selectedTabIndex = activeTab.ordinal) {
                        EditorTab.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                text = { Text(tab.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = DocuSpacing.lg, vertical = DocuSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)
                    ) {
                        when (activeTab) {
                            EditorTab.COLOR -> {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                                    items(ImageFilterPreset.entries) { candidate ->
                                        FilterChip(
                                            selected = preset == candidate,
                                            onClick = { preset = candidate },
                                            label = { Text(candidate.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                Text("Brightness: ${brightness.roundToInt()}", style = MaterialTheme.typography.labelSmall)
                                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -100f..100f)

                                Text("Contrast: ${"%.2f".format(contrast)}×", style = MaterialTheme.typography.labelSmall)
                                Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.5f..2.0f)

                                Text("Saturation: ${"%.2f".format(saturation)}×", style = MaterialTheme.typography.labelSmall)
                                Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..2.0f)

                                Text(
                                    "Warmth: ${if (warmth > 0.05f) "Warm +" else if (warmth < -0.05f) "Cool " else "Neutral "}${"%.2f".format(warmth)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Slider(value = warmth, onValueChange = { warmth = it }, valueRange = -1f..1f)
                            }

                            EditorTab.TRANSFORM -> {
                                Text("Mirror & Orientation", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)
                                ) {
                                    FilterChip(
                                        selected = flipH,
                                        onClick = { flipH = !flipH },
                                        leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        label = { Text("Mirror ↔") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = flipV,
                                        onClick = { flipV = !flipV },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Flip,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .graphicsLayer(rotationZ = 90f)
                                            )
                                        },
                                        label = { Text("Flip ↕") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedButton(
                                    onClick = { extraRotation = (extraRotation + 90) % 360 },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Rotate 90° (Current: ${extraRotation}°)")
                                }
                            }

                            EditorTab.RESIZE -> {
                                Text("Resize Output Pixels", style = MaterialTheme.typography.titleSmall)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                                    item {
                                        FilterChip(
                                            selected = widthText.isEmpty() && heightText.isEmpty(),
                                            onClick = { widthText = ""; heightText = "" },
                                            label = { Text("Original") }
                                        )
                                    }
                                    items(listOf(1920, 1280, 1080, 800, 640)) { maxW ->
                                        FilterChip(
                                            selected = widthText == maxW.toString() && heightText.isEmpty(),
                                            onClick = {
                                                widthText = maxW.toString()
                                                heightText = ""
                                                keepAspect = true
                                            },
                                            label = { Text("${maxW}w") }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                                    OutlinedTextField(
                                        value = widthText,
                                        onValueChange = { widthText = it.filter(Char::isDigit).take(5) },
                                        label = { Text("Width px") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = heightText,
                                        onValueChange = { heightText = it.filter(Char::isDigit).take(5) },
                                        label = { Text("Height px") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = keepAspect, onCheckedChange = { keepAspect = it })
                                    Text("Keep aspect ratio", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            EditorTab.SAVE -> {
                                Text("Standalone Image Format", style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                                    listOf(FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP).forEach { fmt ->
                                        FilterChip(
                                            selected = saveFormat == fmt,
                                            onClick = { saveFormat = fmt },
                                            label = { Text(fmt.displayName) }
                                        )
                                    }
                                }
                                Text("Quality: ${saveQuality.toInt()}%", style = MaterialTheme.typography.labelSmall)
                                Slider(value = saveQuality, onValueChange = { saveQuality = it }, valueRange = 10f..100f)
                            }
                        }
                    }

                    // Bottom Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DocuSpacing.md, vertical = DocuSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            enabled = !isSaving,
                            onClick = { onSaveStandaloneImage(currentOptions, saveFormat) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save ${saveFormat.displayName}")
                        }
                        Button(
                            enabled = !isSaving,
                            onClick = { onApplyAndContinue(currentOptions) },
                            modifier = Modifier.weight(1.1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(if (fromImmediateCapture) "Apply & Next" else "Apply Edits")
                        }
                    }
                }
            }
        }
    }
}
