package com.docusuite.feature.scanner

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    CROP("Auto Crop"),
    DRAW("Draw"),
    COLOR("Color"),
    TRANSFORM("Mirror"),
    RESIZE("Resize"),
    SAVE("Save")
}

data class PhotoEditPayload(
    val options: ConversionOptions,
    val cropQuad: DocumentQuad? = null, // null = full frame / already cropped
    val strokes: List<FreehandStroke> = emptyList()
)

private val PEN_COLORS = listOf(
    AndroidColor.parseColor("#111827") to Color(0xFF111827), // Black
    AndroidColor.parseColor("#1D4ED8") to Color(0xFF1D4ED8), // Blue
    AndroidColor.parseColor("#DC2626") to Color(0xFFDC2626), // Red
    AndroidColor.parseColor("#FFFFFF") to Color(0xFFFFFFFF), // White
    AndroidColor.parseColor("#FACC15") to Color(0xFFFACC15), // Yellow highlighter
    AndroidColor.parseColor("#4ADE80") to Color(0xFF4ADE80)  // Green highlighter
)

/**
 * Microsoft Lens-inspired post-capture document editor featuring:
 * - Auto edge detection + draggable 4-corner freehand perspective crop
 * - Freehand pen & translucent highlighter markup (normalized coords)
 * - Color grading (presets + brightness, contrast, saturation, warmth)
 * - Mirroring (horizontal/vertical flip) & 90° rotation
 * - Resize (quick presets or custom width/height with aspect ratio lock)
 * - Save standalone JPG/PNG/WebP or Apply & shoot next page
 */
@Composable
fun PhotoEditorDialog(
    page: ScannedPage,
    pageNumber: Int,
    initialPreset: ImageFilterPreset,
    isSaving: Boolean,
    fromImmediateCapture: Boolean,
    onApplyAndContinue: (PhotoEditPayload) -> Unit,
    onSaveStandaloneImage: (PhotoEditPayload, FileFormat) -> Unit,
    onDeleteOrRetake: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember(page.id) {
        mutableStateOf(if (fromImmediateCapture) EditorTab.CROP else EditorTab.COLOR)
    }

    // Load upright preview bitmap once per file
    val rawBitmap by produceState<Bitmap?>(initialValue = null, key1 = page.id, key2 = page.file.lastModified()) {
        value = withContext(Dispatchers.IO) {
            ScannerImageLoader.loadPreview(page.file, rotationDegrees = 0, maxEdgePx = 1280)
        }
    }

    // Auto-detected perspective crop quadrilateral
    var quad by remember(page.id) { mutableStateOf(DocumentQuad.FULL_FRAME) }
    var autoDetectedQuad by remember(page.id) { mutableStateOf<DocumentQuad?>(null) }
    var cropAppliedInPreview by remember(page.id) { mutableStateOf(false) }

    // Automatically run document edge detection the moment a freshly captured photo loads!
    LaunchedEffect(rawBitmap, page.id) {
        val bmp = rawBitmap ?: return@LaunchedEffect
        if (autoDetectedQuad == null) {
            val detected = withContext(Dispatchers.IO) {
                DocumentGeometry.detectDocumentQuad(bmp)
            }
            autoDetectedQuad = detected
            if (fromImmediateCapture) {
                quad = detected
            }
        }
    }

    // If user applies crop inside editor, show the dewarped preview for Draw / Color / Mirror / Resize
    val workingBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = rawBitmap,
        key2 = cropAppliedInPreview,
        key3 = quad
    ) {
        val base = rawBitmap ?: run { value = null; return@produceState }
        val warped = if (cropAppliedInPreview && !quad.isFullFrame()) {
            withContext(Dispatchers.IO) { DocumentGeometry.warpPerspective(base, quad, 1280) }
        } else {
            null
        }
        value = warped ?: base
        awaitDispose {
            if (warped != null && warped !== base && !warped.isRecycled) {
                warped.recycle()
            }
        }
    }

    // Freehand drawing state
    val strokes = remember(page.id) { mutableStateListOf<FreehandStroke>() }
    var liveStroke by remember(page.id) { mutableStateOf<FreehandStroke?>(null) }
    var selectedColorIdx by remember { mutableIntStateOf(1) } // Blue pen default
    var isHighlighter by remember { mutableStateOf(false) }
    var strokeWidthFraction by remember { mutableFloatStateOf(0.012f) }

    // Color grading
    var preset by remember(page.id) {
        mutableStateOf(if (fromImmediateCapture) ImageFilterPreset.AUTO_ENHANCE else initialPreset)
    }
    var brightness by remember(page.id) { mutableFloatStateOf(0f) }
    var contrast by remember(page.id) { mutableFloatStateOf(1f) }
    var saturation by remember(page.id) { mutableFloatStateOf(1f) }
    var warmth by remember(page.id) { mutableFloatStateOf(0f) }

    // Transform / Mirror
    var extraRotation by remember(page.id) { mutableIntStateOf(page.rotationDegrees) }
    var flipH by remember(page.id) { mutableStateOf(false) }
    var flipV by remember(page.id) { mutableStateOf(false) }

    // Resize
    var widthText by remember(page.id) { mutableStateOf("") }
    var heightText by remember(page.id) { mutableStateOf("") }
    var keepAspect by remember(page.id) { mutableStateOf(true) }

    // Save
    var saveFormat by remember { mutableStateOf(FileFormat.JPG) }
    var saveQuality by remember { mutableFloatStateOf(90f) }

    val colorFilter = remember(preset, brightness, contrast, saturation, warmth) {
        ScannerImageLoader.colorFilterForGrading(
            filterPreset = preset,
            brightness = brightness,
            contrast = contrast,
            saturation = saturation,
            warmth = warmth
        )
    }

    val activeBmp = workingBitmap ?: rawBitmap
    val originalW = activeBmp?.width ?: 0
    val originalH = activeBmp?.height ?: 0
    val effectiveW = if (extraRotation % 180 == 0) originalW else originalH
    val effectiveH = if (extraRotation % 180 == 0) originalH else originalW

    fun buildPayload(): PhotoEditPayload = PhotoEditPayload(
        options = ConversionOptions(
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
        ),
        cropQuad = quad.takeUnless { it.isFullFrame() },
        strokes = strokes.toList()
    )

    fun resetAllEdits() {
        quad = DocumentQuad.FULL_FRAME
        cropAppliedInPreview = false
        strokes.clear()
        liveStroke = null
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
            // Top Header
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
                            text = if (fromImmediateCapture) "Adjust & Edit (Page $pageNumber)" else "Edit Page $pageNumber",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (effectiveW > 0 && effectiveH > 0) {
                            Text(
                                text = "${effectiveW}×${effectiveH} px" + if (!quad.isFullFrame()) " • Auto-framed" else "",
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                Row {
                    IconButton(enabled = !isSaving, onClick = ::resetAllEdits) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset edits", tint = Color.White)
                    }
                    IconButton(enabled = !isSaving, onClick = onDeleteOrRetake) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Retake or delete", tint = Color(0xFFF87171))
                    }
                }
            }

            // Interactive Canvas Preview Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
                    .padding(DocuSpacing.sm),
                contentAlignment = Alignment.Center
            ) {
                val bmp = if (activeTab == EditorTab.CROP && !cropAppliedInPreview) rawBitmap else activeBmp
                if (bmp != null && !bmp.isRecycled) {
                    val showQuadOverlay = activeTab == EditorTab.CROP && !cropAppliedInPreview
                    if (showQuadOverlay) {
                        InteractiveQuadCropOverlay(
                            bitmap = bmp,
                            quad = quad,
                            onQuadChange = { quad = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (activeTab == EditorTab.DRAW) {
                        InteractiveDrawOverlay(
                            bitmap = bmp,
                            colorFilter = colorFilter,
                            strokes = strokes,
                            liveStroke = liveStroke,
                            colorArgb = PEN_COLORS[selectedColorIdx].first,
                            widthFraction = if (isHighlighter) 0.042f else strokeWidthFraction,
                            isHighlighter = isHighlighter,
                            onStrokeStart = { liveStroke = it },
                            onStrokeUpdate = { liveStroke = it },
                            onStrokeEnd = { finished ->
                                if (finished != null) strokes.add(finished)
                                liveStroke = null
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = if (flipH) -1f else 1f,
                                    scaleY = if (flipV) -1f else 1f
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Edited document preview",
                                contentScale = ContentScale.Fit,
                                colorFilter = colorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(rotationZ = extraRotation.toFloat())
                            )
                            // Show existing freehand strokes over preview
                            if (strokes.isNotEmpty()) {
                                StrokesPreviewCanvas(
                                    bitmapWidth = bmp.width,
                                    bitmapHeight = bmp.height,
                                    strokes = strokes,
                                    liveStroke = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(rotationZ = extraRotation.toFloat())
                                )
                            }
                        }
                    }
                } else {
                    CircularProgressIndicator(color = Color.White)
                }
            }

            // Tool Panel
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ScrollableTabRow(
                        selectedTabIndex = activeTab.ordinal,
                        edgePadding = 8.dp
                    ) {
                        EditorTab.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = {
                                    // If moving from CROP to DRAW/COLOR/etc., preview flattened document automatically
                                    if (activeTab == EditorTab.CROP && tab != EditorTab.CROP && !quad.isFullFrame()) {
                                        cropAppliedInPreview = true
                                    }
                                    activeTab = tab
                                },
                                text = { Text(tab.label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(195.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = DocuSpacing.lg, vertical = DocuSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DocuSpacing.sm)
                    ) {
                        when (activeTab) {
                            EditorTab.CROP -> {
                                if (extraRotation.mod(360) != 0) {
                                    Text(
                                        text = "Corner crop uses original photo orientation (${extraRotation.mod(360)}° rotation applies after crop).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "Drag the 4 orange corners to frame your document (Microsoft Lens style).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                                    OutlinedButton(
                                        onClick = {
                                            cropAppliedInPreview = false
                                            quad = autoDetectedQuad ?: DocumentQuad.DEFAULT_INSET
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Auto Adjust")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            cropAppliedInPreview = false
                                            quad = DocumentQuad.FULL_FRAME
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Full Page")
                                    }
                                }
                                if (!quad.isFullFrame()) {
                                    Button(
                                        onClick = {
                                            cropAppliedInPreview = !cropAppliedInPreview
                                            if (cropAppliedInPreview) activeTab = EditorTab.COLOR
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(if (cropAppliedInPreview) "Re-adjust Corners" else "Preview Straightened Document")
                                    }
                                }
                            }

                            EditorTab.DRAW -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                                        FilterChip(
                                            selected = !isHighlighter,
                                            onClick = { isHighlighter = false },
                                            label = { Text("Pen") }
                                        )
                                        FilterChip(
                                            selected = isHighlighter,
                                            onClick = {
                                                isHighlighter = true
                                                if (selectedColorIdx < 4) selectedColorIdx = 4
                                            },
                                            label = { Text("Highlighter") }
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            enabled = strokes.isNotEmpty(),
                                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo stroke")
                                        }
                                        TextButton(
                                            enabled = strokes.isNotEmpty(),
                                            onClick = { strokes.clear() }
                                        ) {
                                            Text("Clear")
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.sm)) {
                                    PEN_COLORS.forEachIndexed { idx, (_, composeColor) ->
                                        val selected = selectedColorIdx == idx
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(composeColor)
                                                .border(
                                                    width = if (selected) 3.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    selectedColorIdx = idx
                                                    isHighlighter = idx >= 4
                                                }
                                        )
                                    }
                                }
                                if (!isHighlighter) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(DocuSpacing.xs)) {
                                        listOf("Thin" to 0.006f, "Medium" to 0.012f, "Thick" to 0.024f).forEach { (label, wFrac) ->
                                            FilterChip(
                                                selected = strokeWidthFraction == wFrac,
                                                onClick = { strokeWidthFraction = wFrac },
                                                label = { Text(label) }
                                            )
                                        }
                                    }
                                }
                            }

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
                            onClick = { onSaveStandaloneImage(buildPayload(), saveFormat) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save ${saveFormat.displayName}")
                        }
                        Button(
                            enabled = !isSaving,
                            onClick = { onApplyAndContinue(buildPayload()) },
                            modifier = Modifier.weight(1.15f),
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

/**
 * Interactive 4-corner draggable perspective crop overlay inspired by Microsoft Lens.
 */
@Composable
private fun InteractiveQuadCropOverlay(
    bitmap: Bitmap,
    quad: DocumentQuad,
    onQuadChange: (DocumentQuad) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentQuad by rememberUpdatedState(quad)

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val imgAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val boxAspect = boxW / boxH
        val drawW: Float
        val drawH: Float
        if (imgAspect > boxAspect) {
            drawW = boxW
            drawH = boxW / imgAspect
        } else {
            drawH = boxH
            drawW = boxH * imgAspect
        }
        val offsetX = (boxW - drawW) / 2f
        val offsetY = (boxH - drawH) / 2f

        var draggingCorner by remember { mutableIntStateOf(-1) }

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Document to frame",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(drawW, drawH, offsetX, offsetY) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val pts = currentQuad.asList().map {
                                Offset(offsetX + it.x * drawW, offsetY + it.y * drawH)
                            }
                            val hitRadius = 56.dp.toPx()
                            var best = -1
                            var bestDist = hitRadius
                            pts.forEachIndexed { idx, p ->
                                val d = hypot((start.x - p.x).toDouble(), (start.y - p.y).toDouble()).toFloat()
                                if (d < bestDist) {
                                    bestDist = d
                                    best = idx
                                }
                            }
                            draggingCorner = best
                        },
                        onDragEnd = { draggingCorner = -1 },
                        onDragCancel = { draggingCorner = -1 },
                        onDrag = { change, _ ->
                            if (draggingCorner in 0..3) {
                                change.consume()
                                val nx = ((change.position.x - offsetX) / drawW).coerceIn(0f, 1f)
                                val ny = ((change.position.y - offsetY) / drawH).coerceIn(0f, 1f)
                                onQuadChange(currentQuad.withCorner(draggingCorner, NormPoint(nx, ny)))
                            }
                        }
                    )
                }
        ) {
            val pts = currentQuad.asList().map {
                Offset(offsetX + it.x * drawW, offsetY + it.y * drawH)
            }
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                lineTo(pts[1].x, pts[1].y)
                lineTo(pts[2].x, pts[2].y)
                lineTo(pts[3].x, pts[3].y)
                close()
            }
            val accent = Color(0xFFF97316) // Brand warm orange
            drawPath(path, color = accent.copy(alpha = 0.14f))
            drawPath(path, color = accent, style = Stroke(width = 3.dp.toPx()))
            pts.forEachIndexed { idx, p ->
                val active = idx == draggingCorner
                drawCircle(
                    color = accent.copy(alpha = if (active) 0.45f else 0.25f),
                    radius = (if (active) 24.dp else 18.dp).toPx(),
                    center = p
                )
                drawCircle(
                    color = Color.White,
                    radius = (if (active) 11.dp else 9.dp).toPx(),
                    center = p
                )
                drawCircle(
                    color = accent,
                    radius = (if (active) 11.dp else 9.dp).toPx(),
                    center = p,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }
    }
}

/**
 * Interactive freehand drawing overlay storing normalized [0f..1f] strokes.
 */
@Composable
private fun InteractiveDrawOverlay(
    bitmap: Bitmap,
    colorFilter: androidx.compose.ui.graphics.ColorFilter?,
    strokes: List<FreehandStroke>,
    liveStroke: FreehandStroke?,
    colorArgb: Int,
    widthFraction: Float,
    isHighlighter: Boolean,
    onStrokeStart: (FreehandStroke) -> Unit,
    onStrokeUpdate: (FreehandStroke) -> Unit,
    onStrokeEnd: (FreehandStroke?) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentLive by rememberUpdatedState(liveStroke)

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val imgAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val boxAspect = boxW / boxH
        val drawW: Float
        val drawH: Float
        if (imgAspect > boxAspect) {
            drawW = boxW
            drawH = boxW / imgAspect
        } else {
            drawH = boxH
            drawW = boxH * imgAspect
        }
        val offsetX = (boxW - drawW) / 2f
        val offsetY = (boxH - drawH) / 2f

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Freehand markup canvas",
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(drawW, drawH, offsetX, offsetY, colorArgb, widthFraction, isHighlighter) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val nx = ((start.x - offsetX) / drawW).coerceIn(0f, 1f)
                            val ny = ((start.y - offsetY) / drawH).coerceIn(0f, 1f)
                            onStrokeStart(
                                FreehandStroke(
                                    points = listOf(NormPoint(nx, ny)),
                                    colorArgb = colorArgb,
                                    widthFraction = widthFraction,
                                    isHighlighter = isHighlighter
                                )
                            )
                        },
                        onDragEnd = { onStrokeEnd(currentLive) },
                        onDragCancel = { onStrokeEnd(null) },
                        onDrag = { change, _ ->
                            change.consume()
                            val active = currentLive ?: return@detectDragGestures
                            val nx = ((change.position.x - offsetX) / drawW).coerceIn(0f, 1f)
                            val ny = ((change.position.y - offsetY) / drawH).coerceIn(0f, 1f)
                            onStrokeUpdate(active.copy(points = active.points + NormPoint(nx, ny)))
                        }
                    )
                }
        ) {
            val minDim = min(drawW, drawH)
            (strokes + listOfNotNull(liveStroke)).forEach { stroke ->
                if (stroke.points.isEmpty()) return@forEach
                val c = Color(stroke.colorArgb).copy(alpha = if (stroke.isHighlighter) 0.38f else 1f)
                val sw = (stroke.widthFraction * minDim).coerceAtLeast(2f)
                if (stroke.points.size == 1) {
                    val p = stroke.points.first()
                    drawCircle(c, radius = sw / 2f, center = Offset(offsetX + p.x * drawW, offsetY + p.y * drawH))
                } else {
                    val p = Path().apply {
                        val first = stroke.points.first()
                        moveTo(offsetX + first.x * drawW, offsetY + first.y * drawH)
                        for (i in 1 until stroke.points.size) {
                            val pt = stroke.points[i]
                            lineTo(offsetX + pt.x * drawW, offsetY + pt.y * drawH)
                        }
                    }
                    drawPath(
                        path = p,
                        color = c,
                        style = Stroke(
                            width = sw,
                            cap = if (stroke.isHighlighter) StrokeCap.Square else StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun StrokesPreviewCanvas(
    bitmapWidth: Int,
    bitmapHeight: Int,
    strokes: List<FreehandStroke>,
    liveStroke: FreehandStroke?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val imgAspect = bitmapWidth.toFloat() / bitmapHeight.toFloat().coerceAtLeast(1f)
        val boxAspect = size.width / size.height.coerceAtLeast(1f)
        val drawW: Float
        val drawH: Float
        if (imgAspect > boxAspect) {
            drawW = size.width
            drawH = size.width / imgAspect
        } else {
            drawH = size.height
            drawW = size.height * imgAspect
        }
        val offsetX = (size.width - drawW) / 2f
        val offsetY = (size.height - drawH) / 2f
        val minDim = min(drawW, drawH)

        (strokes + listOfNotNull(liveStroke)).forEach { stroke ->
            if (stroke.points.size < 2) return@forEach
            val c = Color(stroke.colorArgb).copy(alpha = if (stroke.isHighlighter) 0.38f else 1f)
            val sw = (stroke.widthFraction * minDim).coerceAtLeast(2f)
            val p = Path().apply {
                val first = stroke.points.first()
                moveTo(offsetX + first.x * drawW, offsetY + first.y * drawH)
                for (i in 1 until stroke.points.size) {
                    val pt = stroke.points[i]
                    lineTo(offsetX + pt.x * drawW, offsetY + pt.y * drawH)
                }
            }
            drawPath(
                path = p,
                color = c,
                style = Stroke(
                    width = sw,
                    cap = if (stroke.isHighlighter) StrokeCap.Square else StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}
