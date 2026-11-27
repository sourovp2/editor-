package com.example.photostudio.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bridge.StudioTransferAction
import com.example.photostudio.drawing.EditorTool
import com.example.photostudio.layer.LayerType
import com.example.photostudio.layer.ShapeKind
import com.example.photostudio.render.RenderEngine
import com.example.ui.icons.PhotoEditorToolIcons
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ActiveHandleDrag {
    NONE,
    CROP_TL,
    CROP_TR,
    CROP_BL,
    CROP_BR,
    LAYER_SCALE,
    LAYER_ROTATE
}

@Composable
fun PhotoEditorScreen(
    photoViewModel: PhotoStudioViewModel,
    onBackToPhotoStudio: () -> Unit,
    onTransferAction: (StudioTransferAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by photoViewModel.uiState.collectAsStateWithLifecycle()
    val previewBitmap by photoViewModel.previewBitmap.collectAsStateWithLifecycle()
    val histogram by photoViewModel.histogram.collectAsStateWithLifecycle()

    var showExportDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var pickingSecondaryColor by remember { mutableStateOf<Boolean?>(null) }

    BackHandler(onBack = onBackToPhotoStudio)

    if (showExportDialog) {
        PhotoExportDialog(
            document = uiState.document,
            photoViewModel = photoViewModel,
            onTransferAction = onTransferAction,
            onDismiss = { showExportDialog = false }
        )
    }

    if (showRenameDialog) {
        var draft by remember(uiState.document.name) { mutableStateOf(uiState.document.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Project Name") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    photoViewModel.renameCurrentDocument(draft)
                    showRenameDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    pickingSecondaryColor?.let { isSecondary ->
        StudioColorPickerDialog(
            initialColor = if (isSecondary) uiState.brushSettings.secondaryColor else uiState.brushSettings.primaryColor,
            onDismiss = { pickingSecondaryColor = null },
            onPick = { picked ->
                photoViewModel.updateBrushSettings { b ->
                    if (isSecondary) b.copy(secondaryColor = picked) else b.copy(primaryColor = picked)
                }
                pickingSecondaryColor = null
            }
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. TOP BAR
            EditorTopBar(
                projectName = uiState.document.name,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                zoomPercent = (uiState.zoomScale * 100).roundToInt(),
                showBefore = uiState.showBeforePreview,
                onBack = onBackToPhotoStudio,
                onRenameClick = { showRenameDialog = true },
                onUndo = { photoViewModel.undo() },
                onRedo = { photoViewModel.redo() },
                onResetZoom = { photoViewModel.resetViewport() },
                onToggleBefore = { photoViewModel.toggleBeforeAfterPreview() },
                onSave = { photoViewModel.saveCurrentProject() },
                onExport = { showExportDialog = true }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 2. ADAPTIVE WORKSPACE (Portrait vs Landscape/Tablet)
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 660.dp

                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LeftToolRail(
                            activeTool = uiState.activeTool,
                            primaryColor = uiState.brushSettings.primaryColor,
                            secondaryColor = uiState.brushSettings.secondaryColor,
                            onSelectTool = { photoViewModel.selectTool(it) },
                            onPickPrimary = { pickingSecondaryColor = false },
                            onPickSecondary = { pickingSecondaryColor = true },
                            onSwapColors = { photoViewModel.swapPrimarySecondaryColors() }
                        )
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            InteractivePhotoCanvas(
                                uiState = uiState,
                                previewBitmap = previewBitmap,
                                photoViewModel = photoViewModel,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                            BottomToolSettingsBar(
                                uiState = uiState,
                                photoViewModel = photoViewModel,
                                onOpenColorPicker = { pickingSecondaryColor = false }
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.width(292.dp).fillMaxHeight()
                        ) {
                            PhotoInspectorContent(
                                uiState = uiState,
                                histogram = histogram,
                                photoViewModel = photoViewModel,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LeftToolRail(
                                activeTool = uiState.activeTool,
                                primaryColor = uiState.brushSettings.primaryColor,
                                secondaryColor = uiState.brushSettings.secondaryColor,
                                onSelectTool = { photoViewModel.selectTool(it) },
                                onPickPrimary = { pickingSecondaryColor = false },
                                onPickSecondary = { pickingSecondaryColor = true },
                                onSwapColors = { photoViewModel.swapPrimarySecondaryColors() }
                            )
                            InteractivePhotoCanvas(
                                uiState = uiState,
                                previewBitmap = previewBitmap,
                                photoViewModel = photoViewModel,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }

                        BottomToolSettingsBar(
                            uiState = uiState,
                            photoViewModel = photoViewModel,
                            onOpenColorPicker = { pickingSecondaryColor = false }
                        )

                        // Expandable Bottom Inspector Panel (Portrait)
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { photoViewModel.toggleInspectorExpanded() }
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${uiState.activeInspectorTab.label} • ${uiState.document.layers.size} Layer(s) • ${uiState.document.canvasWidth}×${uiState.document.canvasHeight}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = if (uiState.isInspectorExpanded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                        contentDescription = "Toggle Inspector",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (uiState.isInspectorExpanded) {
                                    PhotoInspectorContent(
                                        uiState = uiState,
                                        histogram = histogram,
                                        photoViewModel = photoViewModel,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(232.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Busy Overlay
                if (uiState.isBusy) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x88000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Text(uiState.busyMessage.ifBlank { "Processing..." }, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorTopBar(
    projectName: String,
    canUndo: Boolean,
    canRedo: Boolean,
    zoomPercent: Int,
    showBefore: Boolean,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onResetZoom: () -> Unit,
    onToggleBefore: () -> Unit,
    onSave: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(40.dp)
                .testTag("editor_back_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to Photo Studio",
                modifier = Modifier.size(22.dp)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onRenameClick)
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = projectName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$zoomPercent% zoom • Tap to rename",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onResetZoom)
            )
        }
        IconButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier
                .size(40.dp)
                .testTag("editor_undo_btn")
        ) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = onRedo,
            enabled = canRedo,
            modifier = Modifier
                .size(40.dp)
                .testTag("editor_redo_btn")
        ) {
            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = onToggleBefore,
            modifier = Modifier
                .size(40.dp)
                .testTag("editor_before_after_btn")
        ) {
            Icon(
                imageVector = Icons.Outlined.Compare,
                contentDescription = "Before/After Compare",
                tint = if (showBefore) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onSave,
            modifier = Modifier
                .size(40.dp)
                .testTag("editor_save_btn")
        ) {
            Icon(Icons.Outlined.Save, contentDescription = "Save Project", modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = onExport,
            modifier = Modifier
                .size(40.dp)
                .testTag("editor_export_btn")
        ) {
            Icon(
                imageVector = Icons.Outlined.FileDownload,
                contentDescription = "Export",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LeftToolRail(
    activeTool: EditorTool,
    primaryColor: Int,
    secondaryColor: Int,
    onSelectTool: (EditorTool) -> Unit,
    onPickPrimary: () -> Unit,
    onPickSecondary: () -> Unit,
    onSwapColors: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(60.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Color Swatches centered symmetrically at top of tool rail
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .padding(1.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(Color(secondaryColor))
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable(onClick = onPickSecondary)
                        .testTag("tool_secondary_color")
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.TopStart)
                        .clip(CircleShape)
                        .background(Color(primaryColor))
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable(onClick = onPickPrimary)
                        .testTag("tool_primary_color")
                )
            }
            IconButton(onClick = onSwapColors, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = "Swap colors", modifier = Modifier.size(18.dp))
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))

            // All 20 Tools — symmetrically centered along vertical axis
            EditorTool.entries.forEach { tool ->
                val selected = tool == activeTool
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    modifier = Modifier
                        .width(52.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .clickable { onSelectTool(tool) }
                        .padding(horizontal = 2.dp, vertical = 5.dp)
                        .testTag("tool_btn_${tool.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = iconForTool(tool),
                        contentDescription = tool.label,
                        tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tool.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractivePhotoCanvas(
    uiState: PhotoEditorUiState,
    previewBitmap: Bitmap?,
    photoViewModel: PhotoStudioViewModel,
    modifier: Modifier = Modifier
) {
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    val docW = max(1, uiState.document.canvasWidth).toFloat()
    val docH = max(1, uiState.document.canvasHeight).toFloat()

    fun computeCanvasDrawRect(viewW: Float, viewH: Float, zoom: Float, panX: Float, panY: Float): androidx.compose.ui.geometry.Rect {
        val margin = 24f
        val availW = max(32f, viewW - margin * 2)
        val availH = max(32f, viewH - margin * 2)
        val baseScale = min(availW / docW, availH / docH)
        val drawW = docW * baseScale * zoom
        val drawH = docH * baseScale * zoom
        val left = (viewW - drawW) * 0.5f + panX
        val top = (viewH - drawH) * 0.5f + panY
        return androidx.compose.ui.geometry.Rect(left, top, left + drawW, top + drawH)
    }

    data class LayerHandleGeometry(
        val center: Offset,
        val corners: List<Offset>, // TL, TR, BR, BL in screen coordinates
        val rotateKnob: Offset,
        val topMid: Offset
    )

    fun computeSelectedLayerHandles(
        rect: androidx.compose.ui.geometry.Rect
    ): LayerHandleGeometry? {
        if (uiState.activeTool != EditorTool.MOVE) return null
        val layer = uiState.selectedLayer ?: return null
        if (!layer.visible || layer.locked) return null
        if (layer.type == LayerType.GROUP || layer.type == LayerType.ADJUSTMENT) return null

        val (baseW, baseH) = RenderEngine.estimateLayerBaseSize(layer, docW, docH)
        val t = layer.transform
        val sx = rect.width / docW
        val sy = rect.height / docH

        val centerDocX = docW * 0.5f + t.offsetX
        val centerDocY = docH * 0.5f + t.offsetY
        val centerScreen = Offset(rect.left + centerDocX * sx, rect.top + centerDocY * sy)

        val halfW = (baseW * abs(t.scaleX) * 0.5f * sx).coerceAtLeast(24f)
        val halfH = (baseH * abs(t.scaleY) * 0.5f * sy).coerceAtLeast(24f)
        val rad = t.rotationDegrees * (PI / 180.0)
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        fun rotPoint(localX: Float, localY: Float): Offset {
            val rx = localX * cosA - localY * sinA
            val ry = localX * sinA + localY * cosA
            return Offset(centerScreen.x + rx, centerScreen.y + ry)
        }

        val tl = rotPoint(-halfW, -halfH)
        val tr = rotPoint(halfW, -halfH)
        val br = rotPoint(halfW, halfH)
        val bl = rotPoint(-halfW, halfH)
        val topMid = rotPoint(0f, -halfH)
        val rotateKnob = rotPoint(0f, -halfH - 42f)

        return LayerHandleGeometry(
            center = centerScreen,
            corners = listOf(tl, tr, br, bl),
            rotateKnob = rotateKnob,
            topMid = topMid
        )
    }

    Box(
        modifier = modifier
            .background(Color(0xFF171C24))
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .pointerInput(photoViewModel) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startState = photoViewModel.uiState.value
                    val startDocW = max(1, startState.document.canvasWidth).toFloat()
                    val startDocH = max(1, startState.document.canvasHeight).toFloat()

                    fun computeRectNow(st: PhotoEditorUiState): androidx.compose.ui.geometry.Rect {
                        val vw = viewportSize.width.toFloat()
                        val vh = viewportSize.height.toFloat()
                        val margin = 24f
                        val availW = max(32f, vw - margin * 2)
                        val availH = max(32f, vh - margin * 2)
                        val dw = max(1, st.document.canvasWidth).toFloat()
                        val dh = max(1, st.document.canvasHeight).toFloat()
                        val baseScale = min(availW / dw, availH / dh)
                        val drawW = dw * baseScale * st.zoomScale
                        val drawH = dh * baseScale * st.zoomScale
                        val left = (vw - drawW) * 0.5f + st.panOffsetX
                        val top = (vh - drawH) * 0.5f + st.panOffsetY
                        return androidx.compose.ui.geometry.Rect(left, top, left + drawW, top + drawH)
                    }

                    val rect = computeRectNow(startState)
                    fun toDoc(pt: Offset): Offset {
                        val dx = ((pt.x - rect.left) / max(1f, rect.width)) * startDocW
                        val dy = ((pt.y - rect.top) / max(1f, rect.height)) * startDocH
                        return Offset(dx, dy)
                    }

                    // Hit-test direct on-canvas Crop & Transform handles before falling through to normal drag
                    var activeHandle = ActiveHandleDrag.NONE
                    var initialScaleX = 1f
                    var initialScaleY = 1f
                    var initialRotDeg = 0f
                    var handleCenter = Offset.Zero
                    var startRadius = 1f
                    var startAngleDeg = 0f

                    if (startState.activeTool == EditorTool.CROP) {
                        val cr = startState.cropRectNorm
                        val tl = Offset(rect.left + cr.left * rect.width, rect.top + cr.top * rect.height)
                        val tr = Offset(rect.left + cr.right * rect.width, rect.top + cr.top * rect.height)
                        val bl = Offset(rect.left + cr.left * rect.width, rect.top + cr.bottom * rect.height)
                        val br = Offset(rect.left + cr.right * rect.width, rect.top + cr.bottom * rect.height)
                        val hitR = 48f
                        activeHandle = when {
                            (down.position - tl).getDistance() <= hitR -> ActiveHandleDrag.CROP_TL
                            (down.position - tr).getDistance() <= hitR -> ActiveHandleDrag.CROP_TR
                            (down.position - bl).getDistance() <= hitR -> ActiveHandleDrag.CROP_BL
                            (down.position - br).getDistance() <= hitR -> ActiveHandleDrag.CROP_BR
                            else -> ActiveHandleDrag.NONE
                        }
                    } else if (startState.activeTool == EditorTool.MOVE) {
                        val selLayer = startState.selectedLayer
                        if (selLayer != null && selLayer.visible && !selLayer.locked &&
                            selLayer.type != LayerType.GROUP && selLayer.type != LayerType.ADJUSTMENT
                        ) {
                            val (baseW, baseH) = RenderEngine.estimateLayerBaseSize(selLayer, startDocW, startDocH)
                            val t = selLayer.transform
                            val sx = rect.width / startDocW
                            val sy = rect.height / startDocH
                            val cx = rect.left + (startDocW * 0.5f + t.offsetX) * sx
                            val cy = rect.top + (startDocH * 0.5f + t.offsetY) * sy
                            handleCenter = Offset(cx, cy)
                            val halfW = (baseW * abs(t.scaleX) * 0.5f * sx).coerceAtLeast(24f)
                            val halfH = (baseH * abs(t.scaleY) * 0.5f * sy).coerceAtLeast(24f)
                            val rad = t.rotationDegrees * (PI / 180.0)
                            val cosA = cos(rad).toFloat()
                            val sinA = sin(rad).toFloat()
                            fun rotPt(lx: Float, ly: Float) = Offset(
                                cx + (lx * cosA - ly * sinA),
                                cy + (lx * sinA + ly * cosA)
                            )
                            val corners = listOf(
                                rotPt(-halfW, -halfH),
                                rotPt(halfW, -halfH),
                                rotPt(halfW, halfH),
                                rotPt(-halfW, halfH)
                            )
                            val rotKnob = rotPt(0f, -halfH - 42f)
                            initialScaleX = t.scaleX
                            initialScaleY = t.scaleY
                            initialRotDeg = t.rotationDegrees
                            if ((down.position - rotKnob).getDistance() <= 46f) {
                                activeHandle = ActiveHandleDrag.LAYER_ROTATE
                                startAngleDeg = (atan2(
                                    (down.position.y - handleCenter.y).toDouble(),
                                    (down.position.x - handleCenter.x).toDouble()
                                ) * 180.0 / PI).toFloat()
                            } else if (corners.any { (down.position - it).getDistance() <= 44f }) {
                                activeHandle = ActiveHandleDrag.LAYER_SCALE
                                startRadius = max(18f, (down.position - handleCenter).getDistance())
                            }
                        }
                    }

                    val startDoc = toDoc(down.position)
                    var totalMoved = 0f
                    var wasMultiTouch = false
                    var dragStarted = false
                    var lastPos = down.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            wasMultiTouch = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val live = photoViewModel.uiState.value
                            photoViewModel.updateZoomAndPan(
                                scale = live.zoomScale * zoomChange,
                                panX = live.panOffsetX + panChange.x,
                                panY = live.panOffsetY + panChange.y
                            )
                            pressed.forEach { if (it.positionChanged()) it.consume() }
                        } else if (!wasMultiTouch) {
                            val ch = pressed.first()
                            val cur = ch.position
                            val deltaPx = cur - lastPos
                            totalMoved += hypot(deltaPx.x.toDouble(), deltaPx.y.toDouble()).toFloat()

                            if (activeHandle != ActiveHandleDrag.NONE) {
                                dragStarted = true
                                when (activeHandle) {
                                    ActiveHandleDrag.CROP_TL, ActiveHandleDrag.CROP_TR,
                                    ActiveHandleDrag.CROP_BL, ActiveHandleDrag.CROP_BR -> {
                                        val nx = ((cur.x - rect.left) / max(1f, rect.width)).coerceIn(0f, 1f)
                                        val ny = ((cur.y - rect.top) / max(1f, rect.height)).coerceIn(0f, 1f)
                                        val r = android.graphics.RectF(photoViewModel.uiState.value.cropRectNorm)
                                        val minGap = 0.08f
                                        when (activeHandle) {
                                            ActiveHandleDrag.CROP_TL -> {
                                                r.left = nx.coerceAtMost(r.right - minGap)
                                                r.top = ny.coerceAtMost(r.bottom - minGap)
                                            }
                                            ActiveHandleDrag.CROP_TR -> {
                                                r.right = nx.coerceAtLeast(r.left + minGap)
                                                r.top = ny.coerceAtMost(r.bottom - minGap)
                                            }
                                            ActiveHandleDrag.CROP_BL -> {
                                                r.left = nx.coerceAtMost(r.right - minGap)
                                                r.bottom = ny.coerceAtLeast(r.top + minGap)
                                            }
                                            ActiveHandleDrag.CROP_BR -> {
                                                r.right = nx.coerceAtLeast(r.left + minGap)
                                                r.bottom = ny.coerceAtLeast(r.top + minGap)
                                            }
                                            else -> Unit
                                        }
                                        photoViewModel.updateCropRect(r)
                                    }

                                    ActiveHandleDrag.LAYER_SCALE -> {
                                        val curRadius = max(12f, (cur - handleCenter).getDistance())
                                        val ratio = (curRadius / startRadius).coerceIn(0.15f, 4.0f)
                                        val signX = if (initialScaleX < 0f) -1f else 1f
                                        val signY = if (initialScaleY < 0f) -1f else 1f
                                        val newSX = (abs(initialScaleX) * ratio).coerceIn(0.12f, 4.0f) * signX
                                        val newSY = (abs(initialScaleY) * ratio).coerceIn(0.12f, 4.0f) * signY
                                        photoViewModel.applyLiveTransformHandle(newSX, newSY, initialRotDeg)
                                    }

                                    ActiveHandleDrag.LAYER_ROTATE -> {
                                        val curAngle = (atan2(
                                            (cur.y - handleCenter.y).toDouble(),
                                            (cur.x - handleCenter.x).toDouble()
                                        ) * 180.0 / PI).toFloat()
                                        var nextRot = initialRotDeg + (curAngle - startAngleDeg)
                                        while (nextRot > 180f) nextRot -= 360f
                                        while (nextRot < -180f) nextRot += 360f
                                        photoViewModel.applyLiveTransformHandle(initialScaleX, initialScaleY, nextRot)
                                    }

                                    ActiveHandleDrag.NONE -> Unit
                                }
                            } else if (totalMoved > 6f) {
                                if (!dragStarted) {
                                    dragStarted = true
                                    photoViewModel.onCanvasDragStart(startDoc.x, startDoc.y)
                                }
                                val curDoc = toDoc(cur)
                                val deltaDocX = (deltaPx.x / max(1f, rect.width)) * startDocW
                                val deltaDocY = (deltaPx.y / max(1f, rect.height)) * startDocH
                                photoViewModel.onCanvasDragMove(curDoc.x, curDoc.y, deltaDocX, deltaDocY)
                            }
                            lastPos = cur
                            ch.consume()
                        }
                    }

                    if (!wasMultiTouch) {
                        when (activeHandle) {
                            ActiveHandleDrag.LAYER_SCALE -> photoViewModel.commitDirectTransformHistory("Scale Layer")
                            ActiveHandleDrag.LAYER_ROTATE -> photoViewModel.commitDirectTransformHistory("Rotate Layer")
                            ActiveHandleDrag.CROP_TL, ActiveHandleDrag.CROP_TR,
                            ActiveHandleDrag.CROP_BL, ActiveHandleDrag.CROP_BR -> Unit
                            ActiveHandleDrag.NONE -> {
                                if (dragStarted) {
                                    photoViewModel.onCanvasDragEnd()
                                } else {
                                    photoViewModel.onCanvasTap(startDoc.x, startDoc.y)
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = computeCanvasDrawRect(size.width, size.height, uiState.zoomScale, uiState.panOffsetX, uiState.panOffsetY)

            // 1. Transparent Checkerboard
            val tile = 16f
            val cols = (rect.width / tile).roundToInt().coerceIn(1, 140)
            val rows = (rect.height / tile).roundToInt().coerceIn(1, 140)
            val tileW = rect.width / cols
            val tileH = rect.height / rows
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val col = if ((r + c) % 2 == 0) Color(0xFFD6DCE5) else Color(0xFFAAB4C2)
                    drawRect(
                        color = col,
                        topLeft = Offset(rect.left + c * tileW, rect.top + r * tileH),
                        size = Size(tileW + 0.5f, tileH + 0.5f)
                    )
                }
            }

            // 2. Rendered Multi-Layer Composite
            val bmp = previewBitmap
            if (bmp != null && !bmp.isRecycled) {
                drawImage(
                    image = bmp.asImageBitmap(),
                    dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                    dstSize = IntSize(max(1, rect.width.roundToInt()), max(1, rect.height.roundToInt()))
                )
            }

            // Canvas Border
            drawRect(
                color = Color(0x88FFFFFF),
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                style = Stroke(width = 1.5f)
            )

            // 3. Selection Outline (Marching-ants dashed stroke)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            uiState.selectionMask?.let { sel ->
                val sx = rect.width / max(1f, sel.width.toFloat())
                val sy = rect.height / max(1f, sel.height.toFloat())
                if (sel.outlinePoints.size >= 3) {
                    val path = Path().apply {
                        val first = sel.outlinePoints.first()
                        moveTo(rect.left + first.x * sx, rect.top + first.y * sy)
                        sel.outlinePoints.drop(1).forEach { pt -> lineTo(rect.left + pt.x * sx, rect.top + pt.y * sy) }
                        close()
                    }
                    drawPath(path, Color(0xFF4EDBA9), style = Stroke(width = 3f, pathEffect = dashEffect))
                } else {
                    val b = sel.bounds
                    val topL = Offset(rect.left + b.left * sx, rect.top + b.top * sy)
                    val sz = Size(b.width() * sx, b.height() * sy)
                    if (sel.isEllipse) {
                        drawOval(Color(0xFF4EDBA9), topLeft = topL, size = sz, style = Stroke(width = 3f, pathEffect = dashEffect))
                    } else {
                        drawRect(Color(0xFF4EDBA9), topLeft = topL, size = sz, style = Stroke(width = 3f, pathEffect = dashEffect))
                    }
                }
            }

            // Live Marquee Drag Rect
            uiState.liveDragRect?.let { dr ->
                val sx = rect.width / docW
                val sy = rect.height / docH
                val l = min(dr.left, dr.right) * sx + rect.left
                val t = min(dr.top, dr.bottom) * sy + rect.top
                val w = abs(dr.width()) * sx
                val h = abs(dr.height()) * sy
                drawRect(Color(0xFF4EDBA9), topLeft = Offset(l, t), size = Size(w, h), style = Stroke(width = 2.5f, pathEffect = dashEffect))
            }

            // Live Lasso Path
            if (uiState.liveLassoPoints.size >= 2) {
                val sx = rect.width / docW
                val sy = rect.height / docH
                val p = Path().apply {
                    val f = uiState.liveLassoPoints.first()
                    moveTo(rect.left + f.x * sx, rect.top + f.y * sy)
                    uiState.liveLassoPoints.drop(1).forEach { pt -> lineTo(rect.left + pt.x * sx, rect.top + pt.y * sy) }
                }
                drawPath(p, Color(0xFF4EDBA9), style = Stroke(width = 2.5f, pathEffect = dashEffect))
            }

            // 4. Direct On-Canvas Crop Frame + 4 Draggable Corner Handles
            if (uiState.activeTool == EditorTool.CROP) {
                val cr = uiState.cropRectNorm
                val cl = rect.left + cr.left * rect.width
                val ct = rect.top + cr.top * rect.height
                val cw = cr.width() * rect.width
                val ch = cr.height() * rect.height
                val scrim = Color(0x88000000)
                // Darken outside crop area
                drawRect(scrim, topLeft = Offset(rect.left, rect.top), size = Size(rect.width, max(0f, ct - rect.top)))
                drawRect(scrim, topLeft = Offset(rect.left, ct + ch), size = Size(rect.width, max(0f, rect.bottom - (ct + ch))))
                drawRect(scrim, topLeft = Offset(rect.left, ct), size = Size(max(0f, cl - rect.left), ch))
                drawRect(scrim, topLeft = Offset(cl + cw, ct), size = Size(max(0f, rect.right - (cl + cw)), ch))

                drawRect(Color(0xFFFFB74D), topLeft = Offset(cl, ct), size = Size(cw, ch), style = Stroke(width = 3.5f))
                // Rule-of-thirds guides
                for (i in 1..2) {
                    drawLine(Color(0x99FFB74D), Offset(cl + cw * i / 3f, ct), Offset(cl + cw * i / 3f, ct + ch), strokeWidth = 1.2f)
                    drawLine(Color(0x99FFB74D), Offset(cl, ct + ch * i / 3f), Offset(cl + cw, ct + ch * i / 3f), strokeWidth = 1.2f)
                }
                // 4 Draggable Corner Handles
                val cropCorners = listOf(
                    Offset(cl, ct),
                    Offset(cl + cw, ct),
                    Offset(cl, ct + ch),
                    Offset(cl + cw, ct + ch)
                )
                cropCorners.forEach { pt ->
                    drawCircle(Color(0xFF18222F), radius = 14f, center = pt)
                    drawCircle(Color(0xFFFFB74D), radius = 11f, center = pt)
                    drawCircle(Color.White, radius = 5f, center = pt)
                }
            }

            // 5. Direct On-Canvas Layer Transform Bounding Box + Scale & Rotate Handles (MOVE Tool)
            computeSelectedLayerHandles(rect)?.let { geom ->
                val framePath = Path().apply {
                    moveTo(geom.corners[0].x, geom.corners[0].y)
                    lineTo(geom.corners[1].x, geom.corners[1].y)
                    lineTo(geom.corners[2].x, geom.corners[2].y)
                    lineTo(geom.corners[3].x, geom.corners[3].y)
                    close()
                }
                drawPath(framePath, Color(0xFF4EDBA9), style = Stroke(width = 2.4f))
                // Stem to rotation knob
                drawLine(Color(0xFF4EDBA9), geom.topMid, geom.rotateKnob, strokeWidth = 2.4f)
                // Rotation knob
                drawCircle(Color(0xFF111821), radius = 15f, center = geom.rotateKnob)
                drawCircle(Color(0xFF4EDBA9), radius = 12f, center = geom.rotateKnob)
                drawCircle(Color.White, radius = 4.5f, center = geom.rotateKnob)
                // 4 Scale corner handles
                geom.corners.forEach { corner ->
                    drawCircle(Color(0xFF111821), radius = 12f, center = corner)
                    drawCircle(Color.White, radius = 9f, center = corner)
                    drawCircle(Color(0xFF4EDBA9), radius = 5f, center = corner)
                }
            }

            // 6. Clone Source Crosshair
            if (uiState.activeTool == EditorTool.CLONE_STAMP && uiState.cloneSourcePoint != null) {
                val sp = uiState.cloneSourcePoint
                val cx = rect.left + (sp.x / docW) * rect.width
                val cy = rect.top + (sp.y / docH) * rect.height
                drawCircle(Color(0xFF4EDBA9), radius = 14f, center = Offset(cx, cy), style = Stroke(width = 2.5f))
                drawLine(Color(0xFF4EDBA9), Offset(cx - 20f, cy), Offset(cx + 20f, cy), strokeWidth = 2f)
                drawLine(Color(0xFF4EDBA9), Offset(cx, cy - 20f), Offset(cx, cy + 20f), strokeWidth = 2f)
            }
        }

        // Status pill overlays
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(color = Color(0xBB111821), shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = if (uiState.isEditingLayerMask) "MASK EDIT • ${uiState.activeTool.label}" else uiState.activeTool.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            if (uiState.showBeforePreview) {
                Surface(color = Color(0xDDE94F37), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "BEFORE (ORIGINAL)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (uiState.document.pdfReturnContext != null) {
                Surface(color = Color(0xCC0F7A5A), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "PDF P.${uiState.document.pdfReturnContext.pageNumberOneIndexed}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomToolSettingsBar(
    uiState: PhotoEditorUiState,
    photoViewModel: PhotoStudioViewModel,
    onOpenColorPicker: () -> Unit
) {
    val brush = uiState.brushSettings
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (uiState.activeTool) {
                EditorTool.CROP -> {
                    FilterChip(selected = false, onClick = { photoViewModel.setCropAspectPreset(null, null) }, label = { Text("Free") })
                    FilterChip(selected = false, onClick = { photoViewModel.setCropAspectPreset(1f, 1f) }, label = { Text("1:1") })
                    FilterChip(selected = false, onClick = { photoViewModel.setCropAspectPreset(4f, 5f) }, label = { Text("4:5") })
                    FilterChip(selected = false, onClick = { photoViewModel.setCropAspectPreset(16f, 9f) }, label = { Text("16:9") })
                    Button(
                        onClick = { photoViewModel.applyCrop() },
                        modifier = Modifier.testTag("apply_crop_btn")
                    ) { Text("Apply Crop") }
                }

                EditorTool.MARQUEE, EditorTool.LASSO, EditorTool.MAGIC_WAND -> {
                    if (uiState.activeTool == EditorTool.MARQUEE) {
                        FilterChip(
                            selected = uiState.marqueeEllipseMode,
                            onClick = { photoViewModel.toggleMarqueeShape() },
                            label = { Text(if (uiState.marqueeEllipseMode) "Ellipse" else "Rectangle") }
                        )
                    }
                    if (uiState.activeTool == EditorTool.MAGIC_WAND) {
                        MiniSliderPill("Tol ${brush.tolerance}", brush.tolerance.toFloat(), 5f..110f) { v ->
                            photoViewModel.updateBrushSettings { it.copy(tolerance = v.roundToInt()) }
                        }
                    }
                    Button(
                        onClick = { photoViewModel.removeBackgroundSmart() },
                        modifier = Modifier.testTag("smart_ml_bg_remove_btn")
                    ) { Text("Smart Cutout") }
                    OutlinedButton(
                        onClick = { photoViewModel.removeBackgroundOnSelectedLayer() },
                        modifier = Modifier.testTag("offline_bg_remove_btn")
                    ) { Text("Backdrop BG") }
                    if (uiState.selectionMask != null) {
                        FilterChip(selected = false, onClick = { photoViewModel.invertSelection() }, label = { Text("Invert") })
                        FilterChip(selected = false, onClick = { photoViewModel.eraseSelectedArea() }, label = { Text("Erase Sel") })
                        FilterChip(selected = false, onClick = { photoViewModel.copySelectionToNewLayer() }, label = { Text("To Layer") })
                        FilterChip(selected = false, onClick = { photoViewModel.clearSelection() }, label = { Text("Deselect") })
                    }
                }

                EditorTool.ZOOM -> {
                    OutlinedButton(onClick = { photoViewModel.zoomByStep(0.8f) }) { Text("Zoom -") }
                    OutlinedButton(onClick = { photoViewModel.resetViewport() }) { Text("100%") }
                    OutlinedButton(onClick = { photoViewModel.zoomByStep(1.25f) }) { Text("Zoom +") }
                }

                EditorTool.TEXT -> {
                    Button(onClick = { photoViewModel.addTextLayer("Headline Text") }) { Text("+ Add Text Layer") }
                }

                EditorTool.SHAPE -> {
                    ShapeKind.entries.take(5).forEach { k ->
                        FilterChip(selected = false, onClick = { photoViewModel.addShapeLayer(k) }, label = { Text("+ ${k.label}") })
                    }
                }

                else -> {
                    // Brush, Pencil, Eraser, Clone, Healing, Blur, Sharpen, Smudge, Gradient, Bucket, Move
                    MiniSliderPill("Size ${brush.sizePx.roundToInt()}px", brush.sizePx, 4f..180f) { v ->
                        photoViewModel.updateBrushSettings { it.copy(sizePx = v) }
                    }
                    MiniSliderPill("Hard ${(brush.hardness * 100).roundToInt()}%", brush.hardness, 0.05f..1f) { v ->
                        photoViewModel.updateBrushSettings { it.copy(hardness = v) }
                    }
                    MiniSliderPill("Opac ${(brush.opacity * 100).roundToInt()}%", brush.opacity, 0.05f..1f) { v ->
                        photoViewModel.updateBrushSettings { it.copy(opacity = v) }
                    }
                    MiniSliderPill("Flow ${(brush.flow * 100).roundToInt()}%", brush.flow, 0.1f..1f) { v ->
                        photoViewModel.updateBrushSettings { it.copy(flow = v) }
                    }
                    if (uiState.activeTool == EditorTool.HEALING_BRUSH) {
                        FilterChip(
                            selected = brush.redEyeMode,
                            onClick = { photoViewModel.updateBrushSettings { it.copy(redEyeMode = !it.redEyeMode) } },
                            label = { Text("Red-Eye Fix") }
                        )
                    }
                    if (uiState.activeTool == EditorTool.MOVE) {
                        Button(
                            onClick = { photoViewModel.removeBackgroundSmart() },
                            modifier = Modifier.testTag("quick_smart_cutout_btn")
                        ) { Text("Smart Cutout") }
                        OutlinedButton(
                            onClick = { photoViewModel.removeBackgroundOnSelectedLayer() },
                            modifier = Modifier.testTag("quick_remove_bg_btn")
                        ) { Text("Backdrop BG") }
                    }
                    OutlinedButton(onClick = onOpenColorPicker) { Text("Color") }
                }
            }
        }
    }
}

@Composable
private fun MiniSliderPill(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.width(86.dp).height(28.dp)
        )
    }
}

private fun iconForTool(tool: EditorTool): ImageVector = PhotoEditorToolIcons.forTool(tool)
