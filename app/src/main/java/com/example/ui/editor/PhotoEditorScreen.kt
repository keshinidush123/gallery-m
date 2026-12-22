package com.example.ui.editor

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.create.DrawStroke
import com.example.data.create.TextOverlay
import com.example.domain.model.CropAspect
import com.example.domain.model.EditParams
import com.example.domain.model.FilterPreset
import com.example.domain.model.MediaItem
import com.example.ui.theme.ViewerBackdrop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Direct top-level tools exposing all requested photo editor options immediately:
 * AI eraser · Adjust · Crop · Rotate · Filter · Draw · Text.
 */
enum class EditorMainTool(val label: String) {
    AI_ERASER("AI eraser"),
    ADJUST("Adjust"),
    CROP("Crop"),
    ROTATE("Rotate"),
    FILTER("Filter"),
    DRAW("Draw"),
    TEXT("Text")
}

private enum class AdjustSlider(val label: String) {
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    WARMTH("Warmth"),
    VIGNETTE("Vignette"),
    HIGHLIGHTS("Highlights"),
    SHADOWS("Shadows")
}

private data class EditorSnapshot(
    val bitmap: Bitmap?,
    val params: EditParams,
    val strokes: List<DrawStroke>,
    val texts: List<TextOverlay>
)

private val EditorActiveBlue = Color(0xFF5FB0FF)
private val EditorDockSurface = Color(0xFF0E0E12)
private val EditorPillDark = Color(0xCC252630)

@Composable
fun PhotoEditorScreen(
    item: MediaItem,
    startInAiEraser: Boolean = false,
    decodeBitmap: suspend (android.net.Uri, Int) -> Bitmap?,
    renderPreview: suspend (Bitmap, EditParams, List<DrawStroke>, List<TextOverlay>) -> Bitmap,
    runAiEraser: suspend (Bitmap, List<DrawStroke>) -> Bitmap,
    onSave: suspend (Bitmap, EditParams, Boolean) -> android.net.Uri?,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()

    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var baseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var params by remember { mutableStateOf(EditParams()) }
    var mainTool by remember {
        mutableStateOf(if (startInAiEraser) EditorMainTool.AI_ERASER else EditorMainTool.ADJUST)
    }
    var activeAdjust by remember { mutableStateOf(AdjustSlider.BRIGHTNESS) }
    var showOriginal by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(true) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var pendingText by remember { mutableStateOf("") }

    val drawStrokes = remember { mutableStateListOf<DrawStroke>() }
    val aiMaskStrokes = remember { mutableStateListOf<DrawStroke>() }
    val activeDragPoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    val textOverlays = remember { mutableStateListOf<TextOverlay>() }

    // Unified undo/redo stack covering AI Eraser, Adjust, Crop, Rotate, Filter, Draw & Text
    val undoStack = remember { mutableStateListOf<EditorSnapshot>() }
    val redoStack = remember { mutableStateListOf<EditorSnapshot>() }

    var brushColor by remember { mutableIntStateOf(AndroidColor.parseColor("#FF4D6D")) }
    var drawBrushSize by remember { mutableFloatStateOf(0.015f) }
    var aiBrushSize by remember { mutableFloatStateOf(0.055f) }

    fun pushUndoSnapshot() {
        undoStack.add(
            EditorSnapshot(
                bitmap = baseBitmap,
                params = params,
                strokes = drawStrokes.toList(),
                texts = textOverlays.toList()
            )
        )
        if (undoStack.size > 20) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun applyParamsChange(next: EditParams, recordHistory: Boolean = false) {
        if (recordHistory && next != params) {
            pushUndoSnapshot()
        }
        params = next
    }

    fun performUndo() {
        if (undoStack.isEmpty()) return
        val current = EditorSnapshot(baseBitmap, params, drawStrokes.toList(), textOverlays.toList())
        val prev = undoStack.removeAt(undoStack.lastIndex)
        redoStack.add(current)
        baseBitmap = prev.bitmap
        params = prev.params
        drawStrokes.clear()
        drawStrokes.addAll(prev.strokes)
        textOverlays.clear()
        textOverlays.addAll(prev.texts)
    }

    fun performRedo() {
        if (redoStack.isEmpty()) return
        val current = EditorSnapshot(baseBitmap, params, drawStrokes.toList(), textOverlays.toList())
        val next = redoStack.removeAt(redoStack.lastIndex)
        undoStack.add(current)
        baseBitmap = next.bitmap
        params = next.params
        drawStrokes.clear()
        drawStrokes.addAll(next.strokes)
        textOverlays.clear()
        textOverlays.addAll(next.texts)
    }

    LaunchedEffect(item.uri) {
        isBusy = true
        val bmp = decodeBitmap(item.contentUri, 1280)
        originalBitmap = bmp
        baseBitmap = bmp
        previewBitmap = bmp
        isBusy = false
    }

    LaunchedEffect(baseBitmap, params, drawStrokes.size, textOverlays.size) {
        val src = baseBitmap ?: return@LaunchedEffect
        val rendered = renderPreview(src, params, drawStrokes.toList(), textOverlays.toList())
        previewBitmap = rendered
    }

    val hasAnyChanges = params != EditParams() ||
        drawStrokes.isNotEmpty() ||
        textOverlays.isNotEmpty() ||
        (baseBitmap != null && originalBitmap != null && baseBitmap !== originalBitmap)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ViewerBackdrop)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar: Floating Undo/Redo pill on left (Screenshot 3 style) + Back/Compare/Save on right
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = CircleShape,
                    color = EditorPillDark,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = Color.White
                        )
                    }
                }

                // Floating dark capsule Undo / Redo pill matching reference Screenshot 3
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = EditorPillDark
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            enabled = undoStack.isNotEmpty(),
                            onClick = ::performUndo,
                            modifier = Modifier.size(48.dp).testTag("editor_undo_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = stringResource(R.string.action_undo),
                                tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                        IconButton(
                            enabled = redoStack.isNotEmpty(),
                            onClick = ::performRedo,
                            modifier = Modifier.size(48.dp).testTag("editor_redo_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Redo,
                                contentDescription = stringResource(R.string.action_redo),
                                tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasAnyChanges) {
                    Surface(
                        shape = CircleShape,
                        color = if (showOriginal) EditorActiveBlue.copy(alpha = 0.3f) else EditorPillDark,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = { showOriginal = !showOriginal },
                            modifier = Modifier.testTag("editor_compare_button")
                        ) {
                            Icon(
                                Icons.Rounded.Compare,
                                contentDescription = "Compare original",
                                tint = if (showOriginal) EditorActiveBlue else Color.White
                            )
                        }
                    }
                }
                Button(
                    onClick = { showSaveDialog = true },
                    enabled = previewBitmap != null && !isBusy,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EditorActiveBlue, contentColor = Color(0xFF06131F)),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.height(48.dp).testTag("editor_save_button")
                ) {
                    Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Photo Preview Area with floating AI Eraser hint pill (Screenshot 3 style)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            val bmp = if (showOriginal) originalBitmap else previewBitmap
            if (bmp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(mainTool, brushColor, drawBrushSize, aiBrushSize) {
                            val drawingEnabled = mainTool == EditorMainTool.AI_ERASER || mainTool == EditorMainTool.DRAW
                            if (drawingEnabled) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activeDragPoints.clear()
                                        val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        activeDragPoints.add(nx to ny)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        activeDragPoints.add(nx to ny)
                                    },
                                    onDragEnd = {
                                        if (activeDragPoints.isNotEmpty()) {
                                            val stroke = DrawStroke(
                                                points = activeDragPoints.toList(),
                                                colorArgb = if (mainTool == EditorMainTool.AI_ERASER) {
                                                    AndroidColor.argb(150, 95, 176, 255)
                                                } else brushColor,
                                                widthFraction = if (mainTool == EditorMainTool.AI_ERASER) aiBrushSize else drawBrushSize
                                            )
                                            if (mainTool == EditorMainTool.AI_ERASER) {
                                                aiMaskStrokes.add(stroke)
                                            } else {
                                                pushUndoSnapshot()
                                                drawStrokes.add(stroke)
                                            }
                                            activeDragPoints.clear()
                                        }
                                    }
                                )
                            }
                        }
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Crop grid guide overlay when in Crop mode
                    if (mainTool == EditorMainTool.CROP && !showOriginal) {
                        CropRuleOfThirdsOverlay()
                    }

                    // Overlay live AI eraser mask strokes
                    if (mainTool == EditorMainTool.AI_ERASER && (aiMaskStrokes.isNotEmpty() || activeDragPoints.isNotEmpty())) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            aiMaskStrokes.forEach { stroke ->
                                drawNormalizedStroke(stroke, size.width, size.height, Color(0x885FB0FF))
                            }
                            if (activeDragPoints.size >= 2) {
                                drawNormalizedStroke(
                                    DrawStroke(activeDragPoints.toList(), AndroidColor.CYAN, aiBrushSize),
                                    size.width,
                                    size.height,
                                    Color(0xAA5FB0FF)
                                )
                            }
                        }
                    }

                    // Active freehand draw preview
                    if (mainTool == EditorMainTool.DRAW && activeDragPoints.size >= 2) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawNormalizedStroke(
                                DrawStroke(activeDragPoints.toList(), brushColor, drawBrushSize),
                                size.width,
                                size.height,
                                Color(brushColor)
                            )
                        }
                    }
                }
            }

            // Floating Before/Original badge when comparing
            if (showOriginal) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = EditorPillDark,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                ) {
                    Text(
                        text = "Original",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Floating dark pill hint matching Screenshot 3
            androidx.compose.animation.AnimatedVisibility(
                visible = mainTool == EditorMainTool.AI_ERASER && aiMaskStrokes.isEmpty() && !isBusy,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xD91E1F28)
                ) {
                    Text(
                        text = "Tap or draw around anything you want to erase.",
                        color = Color.White.copy(alpha = 0.94f),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }

            if (isBusy) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        CircularProgressIndicator(color = EditorActiveBlue, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Processing…", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Bottom Controls Dock matching reference dark editor chrome
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(EditorDockSurface)
                .padding(top = 10.dp, bottom = 8.dp)
        ) {
            // Contextual Tool Controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                when (mainTool) {
                    EditorMainTool.AI_ERASER -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Brush",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Slider(
                                    value = aiBrushSize,
                                    onValueChange = { aiBrushSize = it },
                                    valueRange = 0.02f..0.14f,
                                    colors = editorSliderColors(),
                                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                                )
                                if (aiMaskStrokes.isNotEmpty()) {
                                    TextButton(onClick = { aiMaskStrokes.clear() }) {
                                        Text("Clear", color = Color.White.copy(alpha = 0.85f))
                                    }
                                }
                            }
                            if (aiMaskStrokes.isNotEmpty()) {
                                Button(
                                    enabled = !isBusy && baseBitmap != null,
                                    onClick = {
                                        val src = baseBitmap ?: return@Button
                                        scope.launch {
                                            isBusy = true
                                            pushUndoSnapshot()
                                            val erased = runAiEraser(src, aiMaskStrokes.toList())
                                            aiMaskStrokes.clear()
                                            baseBitmap = erased
                                            isBusy = false
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EditorActiveBlue,
                                        contentColor = Color(0xFF06131F)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ai_erase_apply_button")
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.editor_ai_apply), fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.editor_ai_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }
                    }

                    EditorMainTool.ADJUST -> {
                        val currentVal = when (activeAdjust) {
                            AdjustSlider.BRIGHTNESS -> params.brightness
                            AdjustSlider.CONTRAST -> params.contrast
                            AdjustSlider.SATURATION -> params.saturation
                            AdjustSlider.WARMTH -> params.warmth
                            AdjustSlider.VIGNETTE -> params.vignette
                            AdjustSlider.HIGHLIGHTS -> params.highlights
                            AdjustSlider.SHADOWS -> params.shadows
                        }
                        val range = if (activeAdjust == AdjustSlider.VIGNETTE) 0f..1f else -1f..1f
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(AdjustSlider.entries) { adj ->
                                    val value = when (adj) {
                                        AdjustSlider.BRIGHTNESS -> params.brightness
                                        AdjustSlider.CONTRAST -> params.contrast
                                        AdjustSlider.SATURATION -> params.saturation
                                        AdjustSlider.WARMTH -> params.warmth
                                        AdjustSlider.VIGNETTE -> params.vignette
                                        AdjustSlider.HIGHLIGHTS -> params.highlights
                                        AdjustSlider.SHADOWS -> params.shadows
                                    }
                                    val modified = kotlin.math.abs(value) > 0.01f
                                    FilterChip(
                                        selected = activeAdjust == adj,
                                        onClick = { activeAdjust = adj },
                                        label = {
                                            Text(
                                                text = if (modified) "${adj.label} •" else adj.label,
                                                maxLines = 1
                                            )
                                        },
                                        colors = editorChipColors()
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${(currentVal * 100f).roundToInt()}",
                                    color = EditorActiveBlue,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(40.dp)
                                )
                                Slider(
                                    value = currentVal,
                                    valueRange = range,
                                    colors = editorSliderColors(),
                                    onValueChange = { v ->
                                        val next = when (activeAdjust) {
                                            AdjustSlider.BRIGHTNESS -> params.copy(brightness = v)
                                            AdjustSlider.CONTRAST -> params.copy(contrast = v)
                                            AdjustSlider.SATURATION -> params.copy(saturation = v)
                                            AdjustSlider.WARMTH -> params.copy(warmth = v)
                                            AdjustSlider.VIGNETTE -> params.copy(vignette = v)
                                            AdjustSlider.HIGHLIGHTS -> params.copy(highlights = v)
                                            AdjustSlider.SHADOWS -> params.copy(shadows = v)
                                        }
                                        applyParamsChange(next, recordHistory = false)
                                    },
                                    onValueChangeFinished = {
                                        // Snapshot right after releasing slider for smooth undo
                                        pushUndoSnapshot()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        applyParamsChange(
                                            when (activeAdjust) {
                                                AdjustSlider.BRIGHTNESS -> params.copy(brightness = 0f)
                                                AdjustSlider.CONTRAST -> params.copy(contrast = 0f)
                                                AdjustSlider.SATURATION -> params.copy(saturation = 0f)
                                                AdjustSlider.WARMTH -> params.copy(warmth = 0f)
                                                AdjustSlider.VIGNETTE -> params.copy(vignette = 0f)
                                                AdjustSlider.HIGHLIGHTS -> params.copy(highlights = 0f)
                                                AdjustSlider.SHADOWS -> params.copy(shadows = 0f)
                                            },
                                            recordHistory = true
                                        )
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Reset ${activeAdjust.label}",
                                        tint = Color.White.copy(alpha = 0.78f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    EditorMainTool.CROP -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                            ) {
                                Text(
                                    text = "Crop aspect ratio",
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                if (params.cropAspect != CropAspect.FREE) {
                                    TextButton(onClick = { applyParamsChange(params.copy(cropAspect = CropAspect.FREE), true) }) {
                                        Text("Reset", color = EditorActiveBlue)
                                    }
                                }
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            ) {
                                items(CropAspect.entries) { aspect ->
                                    FilterChip(
                                        selected = params.cropAspect == aspect,
                                        onClick = { applyParamsChange(params.copy(cropAspect = aspect), true) },
                                        label = { Text(aspect.label) },
                                        colors = editorChipColors()
                                    )
                                }
                            }
                        }
                    }

                    EditorMainTool.ROTATE -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Straighten",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Slider(
                                    value = params.straightenDegrees,
                                    onValueChange = {
                                        applyParamsChange(params.copy(straightenDegrees = it), false)
                                    },
                                    onValueChangeFinished = { pushUndoSnapshot() },
                                    valueRange = -30f..30f,
                                    colors = editorSliderColors(),
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                )
                                Text(
                                    text = "${params.straightenDegrees.roundToInt()}°",
                                    color = EditorActiveBlue,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(36.dp)
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        applyParamsChange(
                                            params.copy(rotationQuarterTurns = (params.rotationQuarterTurns + 3) % 4),
                                            true
                                        )
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("-90°", color = Color.White)
                                }
                                TextButton(
                                    onClick = {
                                        applyParamsChange(
                                            params.copy(rotationQuarterTurns = (params.rotationQuarterTurns + 1) % 4),
                                            true
                                        )
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+90°", color = Color.White)
                                }
                                TextButton(
                                    onClick = {
                                        applyParamsChange(params.copy(flipHorizontal = !params.flipHorizontal), true)
                                    }
                                ) {
                                    Icon(Icons.Rounded.Flip, contentDescription = null, tint = if (params.flipHorizontal) EditorActiveBlue else Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Flip H", color = if (params.flipHorizontal) EditorActiveBlue else Color.White)
                                }
                                TextButton(
                                    onClick = {
                                        applyParamsChange(params.copy(flipVertical = !params.flipVertical), true)
                                    }
                                ) {
                                    Icon(Icons.Rounded.Crop, contentDescription = null, tint = if (params.flipVertical) EditorActiveBlue else Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Flip V", color = if (params.flipVertical) EditorActiveBlue else Color.White)
                                }
                            }
                        }
                    }

                    EditorMainTool.FILTER -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(FilterPreset.entries) { preset ->
                                    val selected = params.filter == preset
                                    val swatchColor = filterSwatchColor(preset)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) EditorActiveBlue.copy(alpha = 0.22f) else Color(0xFF1E1E28),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .then(
                                                if (selected) Modifier.border(1.5.dp, EditorActiveBlue, RoundedCornerShape(14.dp))
                                                else Modifier
                                            )
                                            .clickable {
                                                applyParamsChange(params.copy(filter = preset), true)
                                            }
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor)
                                                    .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) EditorActiveBlue else Color.White,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            if (params.filter != FilterPreset.ORIGINAL) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = "Intensity",
                                        color = Color.White.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Slider(
                                        value = params.filterStrength,
                                        onValueChange = { applyParamsChange(params.copy(filterStrength = it), false) },
                                        onValueChangeFinished = { pushUndoSnapshot() },
                                        valueRange = 0f..1f,
                                        colors = editorSliderColors(),
                                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                    )
                                    Text(
                                        text = "${(params.filterStrength * 100f).roundToInt()}%",
                                        color = EditorActiveBlue,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.width(36.dp)
                                    )
                                }
                            }
                        }
                    }

                    EditorMainTool.DRAW -> {
                        val palette = listOf(
                            AndroidColor.parseColor("#FF4D6D"),
                            AndroidColor.parseColor("#5FB0FF"),
                            AndroidColor.WHITE,
                            AndroidColor.parseColor("#FFD166"),
                            AndroidColor.parseColor("#06D6A0"),
                            AndroidColor.BLACK
                        )
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    palette.forEach { argb ->
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color(argb))
                                                .then(
                                                    if (brushColor == argb) Modifier.border(2.5.dp, EditorActiveBlue, CircleShape)
                                                    else Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                                )
                                                .clickable { brushColor = argb }
                                        )
                                    }
                                }
                                TextButton(
                                    enabled = drawStrokes.isNotEmpty(),
                                    onClick = {
                                        if (drawStrokes.isNotEmpty()) {
                                            pushUndoSnapshot()
                                            drawStrokes.removeAt(drawStrokes.lastIndex)
                                        }
                                    }
                                ) {
                                    Text("Undo stroke", color = Color.White.copy(alpha = 0.85f))
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Size", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = drawBrushSize,
                                    onValueChange = { drawBrushSize = it },
                                    valueRange = 0.006f..0.04f,
                                    colors = editorSliderColors(),
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                )
                            }
                        }
                    }

                    EditorMainTool.TEXT -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        ) {
                            Button(
                                onClick = { showTextDialog = true },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EditorActiveBlue, contentColor = Color(0xFF06131F))
                            ) {
                                Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add text", fontWeight = FontWeight.SemiBold)
                            }
                            if (textOverlays.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        pushUndoSnapshot()
                                        textOverlays.removeAt(textOverlays.lastIndex)
                                    }
                                ) {
                                    Text("Remove last", color = Color.White.copy(alpha = 0.85f))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Horizontal scrollable bottom tool dock with ALL requested options directly visible
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(EditorMainTool.entries) { tool ->
                    val selected = mainTool == tool
                    EditorBottomTab(
                        tool = tool,
                        selected = selected,
                        onClick = { mainTool = tool }
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(stringResource(R.string.editor_save_title)) },
            text = { Text("Saving a copy preserves your original photo untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSaveDialog = false
                        val bmp = previewBitmap ?: return@TextButton
                        scope.launch {
                            isBusy = true
                            onSave(bmp, params, false)
                            isBusy = false
                            onClose()
                        }
                    }
                ) { Text(stringResource(R.string.action_save_copy), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveDialog = false
                        val bmp = previewBitmap ?: return@TextButton
                        scope.launch {
                            isBusy = true
                            onSave(bmp, params, true)
                            isBusy = false
                            onClose()
                        }
                    }
                ) { Text(stringResource(R.string.action_overwrite)) }
            }
        )
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add caption") },
            text = {
                OutlinedTextField(
                    value = pendingText,
                    onValueChange = { pendingText = it },
                    label = { Text("Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pendingText.isNotBlank()) {
                            pushUndoSnapshot()
                            textOverlays.add(TextOverlay(text = pendingText.trim(), colorArgb = brushColor))
                            pendingText = ""
                        }
                        showTextDialog = false
                    }
                ) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun editorSliderColors() = SliderDefaults.colors(
    thumbColor = EditorActiveBlue,
    activeTrackColor = EditorActiveBlue,
    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
)

@Composable
private fun editorChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = Color(0xFF1E1E28),
    labelColor = Color.White.copy(alpha = 0.85f),
    selectedContainerColor = EditorActiveBlue.copy(alpha = 0.22f),
    selectedLabelColor = EditorActiveBlue
)

private fun filterSwatchColor(preset: FilterPreset): Brush = when (preset) {
    FilterPreset.ORIGINAL -> Brush.linearGradient(listOf(Color(0xFFBDBDBD), Color(0xFF757575)))
    FilterPreset.VIVID -> Brush.linearGradient(listOf(Color(0xFFFF6B6B), Color(0xFF4ECDC4)))
    FilterPreset.WARM -> Brush.linearGradient(listOf(Color(0xFFFFB347), Color(0xFFFF7043)))
    FilterPreset.COOL -> Brush.linearGradient(listOf(Color(0xFF64B5F6), Color(0xFF3949AB)))
    FilterPreset.FILM -> Brush.linearGradient(listOf(Color(0xFFD7CCC8), Color(0xFF795548)))
    FilterPreset.FADE -> Brush.linearGradient(listOf(Color(0xFFC5CAE9), Color(0xFF9FA8DA)))
    FilterPreset.MONO -> Brush.linearGradient(listOf(Color(0xFFEEEEEE), Color(0xFF424242)))
    FilterPreset.NOIR -> Brush.linearGradient(listOf(Color(0xFF616161), Color(0xFF121212)))
    FilterPreset.SEPIA -> Brush.linearGradient(listOf(Color(0xFFD4A373), Color(0xFF6B4423)))
    FilterPreset.DREAM -> Brush.linearGradient(listOf(Color(0xFFF3E5F5), Color(0xFF9575CD)))
    FilterPreset.GOLDEN -> Brush.linearGradient(listOf(Color(0xFFFFD54F), Color(0xFFF57C00)))
    FilterPreset.CYBER -> Brush.linearGradient(listOf(Color(0xFFFF00A0), Color(0xFF00E5FF)))
}

@Composable
private fun CropRuleOfThirdsOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val stroke = Color.White.copy(alpha = 0.45f)
        val w = size.width
        val h = size.height
        drawLine(stroke, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.5f)
        drawLine(stroke, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), strokeWidth = 1.5f)
        drawLine(stroke, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.5f)
        drawLine(stroke, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), strokeWidth = 1.5f)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNormalizedStroke(
    stroke: DrawStroke,
    w: Float,
    h: Float,
    color: Color
) {
    if (stroke.points.isEmpty()) return
    val strokeWidth = kotlin.math.max(12f, stroke.widthFraction * kotlin.math.min(w, h))
    if (stroke.points.size == 1) {
        val p = stroke.points[0]
        drawCircle(color = color, radius = strokeWidth / 2f, center = Offset(p.first * w, p.second * h))
    } else {
        val path = Path().apply {
            moveTo(stroke.points[0].first * w, stroke.points[0].second * h)
            for (i in 1 until stroke.points.size) {
                lineTo(stroke.points[i].first * w, stroke.points[i].second * h)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun EditorBottomTab(
    tool: EditorMainTool,
    selected: Boolean,
    onClick: () -> Unit
) {
    val fg = if (selected) EditorActiveBlue else Color.White.copy(alpha = 0.72f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("editor_tab_${tool.name.lowercase()}")
    ) {
        if (tool == EditorMainTool.AI_ERASER) {
            // Dashed selection eraser icon closely matching Screenshot 3
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(26.dp)) {
                Canvas(modifier = Modifier.size(24.dp)) {
                    drawRoundRect(
                        color = fg,
                        topLeft = Offset(1f, 1f),
                        size = Size(size.width - 2f, size.height - 2f),
                        cornerRadius = CornerRadius(7f, 7f),
                        style = Stroke(
                            width = 2.6f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                        )
                    )
                    drawCircle(color = fg, radius = 4.2f, center = Offset(size.width * 0.65f, size.height * 0.65f))
                }
            }
        } else {
            val icon: ImageVector = when (tool) {
                EditorMainTool.ADJUST -> Icons.Rounded.Tune
                EditorMainTool.CROP -> Icons.Rounded.Crop
                EditorMainTool.ROTATE -> Icons.AutoMirrored.Rounded.RotateRight
                EditorMainTool.FILTER -> Icons.Rounded.FilterVintage
                EditorMainTool.DRAW -> Icons.Rounded.Brush
                EditorMainTool.TEXT -> Icons.Rounded.TextFields
                EditorMainTool.AI_ERASER -> Icons.Rounded.AutoFixHigh
            }
            Icon(
                imageVector = icon,
                contentDescription = tool.label,
                tint = fg,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = tool.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
