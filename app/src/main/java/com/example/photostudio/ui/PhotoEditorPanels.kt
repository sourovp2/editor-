package com.example.photostudio.ui

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Rotate90DegreesCcw
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FontDownload
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.photostudio.adjustment.ColorAdjustments
import com.example.photostudio.adjustment.RgbHistogram
import com.example.photostudio.filter.FilterPreset
import com.example.photostudio.layer.LayerType
import com.example.photostudio.layer.PhotoBlendMode
import com.example.photostudio.layer.PhotoLayer
import com.example.photostudio.layer.ShapeKind
import com.example.photostudio.layer.TextFontOption
import kotlin.math.roundToInt

private val StudioColorSwatches = listOf(
    0xFFFFFFFF.toInt(), 0xFF111821.toInt(), 0xFF3E4CE0.toInt(), 0xFF0F7A5A.toInt(),
    0xFF4EDBA9.toInt(), 0xFFE94F37.toInt(), 0xFFFFB74D.toInt(), 0xFF9C27B0.toInt(),
    0xFF00ACC1.toInt(), 0xFFFF4081.toInt(), 0xFF8BC34A.toInt(), 0xFF795548.toInt()
)

@Composable
fun PhotoInspectorContent(
    uiState: PhotoEditorUiState,
    histogram: RgbHistogram,
    photoViewModel: PhotoStudioViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // 5-Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            InspectorTab.entries.forEach { tab ->
                val selected = uiState.activeInspectorTab == tab
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { photoViewModel.selectInspectorTab(tab) }
                        .testTag("inspector_tab_${tab.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (uiState.activeInspectorTab) {
                InspectorTab.LAYERS -> LayersInspectorTab(uiState, photoViewModel)
                InspectorTab.PROPERTIES -> PropertiesInspectorTab(uiState, photoViewModel)
                InspectorTab.ADJUSTMENTS -> AdjustmentsInspectorTab(uiState, histogram, photoViewModel)
                InspectorTab.FILTERS -> FiltersInspectorTab(uiState, photoViewModel)
                InspectorTab.HISTORY -> HistoryInspectorTab(uiState, photoViewModel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayersInspectorTab(
    uiState: PhotoEditorUiState,
    photoViewModel: PhotoStudioViewModel
) {
    val addImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) photoViewModel.addImageLayerFromUri(uri)
    }

    var renameLayerTarget by remember { mutableStateOf<PhotoLayer?>(null) }
    var blendMenuExpanded by remember { mutableStateOf(false) }

    renameLayerTarget?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameLayerTarget = null },
            title = { Text("Rename Layer") },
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
                    photoViewModel.renameLayer(target.id, draft)
                    renameLayerTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameLayerTarget = null }) { Text("Cancel") } }
        )
    }

    // Add Layer Strip
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CompactActionPill("+ Raster", Icons.Outlined.Add, "add_raster_layer_btn") { photoViewModel.addRasterLayer() }
        CompactActionPill("+ Image", Icons.Outlined.AddPhotoAlternate, "add_image_layer_btn") {
            addImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        CompactActionPill("+ Text", Icons.Outlined.TextFields, "add_text_layer_btn") { photoViewModel.addTextLayer() }
        CompactActionPill("+ Shape", Icons.Outlined.Layers, "add_shape_layer_btn") { photoViewModel.addShapeLayer() }
        CompactActionPill("+ Adjust", Icons.Outlined.Tune, "add_adj_layer_btn") { photoViewModel.addAdjustmentLayer() }
        CompactActionPill("+ Group", Icons.Outlined.CreateNewFolder, "add_group_layer_btn") { photoViewModel.addGroupLayer() }
    }

    // Selected Layer Controls (Opacity, Blend Mode, Mask, Clipping Mask)
    val selected = uiState.selectedLayer
    if (selected != null) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selected.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { renameLayerTarget = selected }
                    )
                    Box {
                        OutlinedButton(
                            onClick = { blendMenuExpanded = true },
                            modifier = Modifier.testTag("layer_blend_mode_btn")
                        ) {
                            Text(selected.blendMode.label, style = MaterialTheme.typography.labelSmall)
                        }
                        DropdownMenu(expanded = blendMenuExpanded, onDismissRequest = { blendMenuExpanded = false }) {
                            PhotoBlendMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode.label) },
                                    onClick = {
                                        blendMenuExpanded = false
                                        photoViewModel.setLayerBlendMode(selected.id, mode)
                                    }
                                )
                            }
                        }
                    }
                }

                LabeledSliderRow(
                    label = "Opacity",
                    valueText = "${(selected.opacity * 100).roundToInt()}%",
                    value = selected.opacity,
                    range = 0f..1f,
                    onChange = { photoViewModel.setLayerOpacity(selected.id, it, commitHistory = false) },
                    onChangeFinished = { photoViewModel.setLayerOpacity(selected.id, selected.opacity, commitHistory = true) }
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selected.hasMask && uiState.isEditingLayerMask,
                        onClick = { photoViewModel.addOrToggleLayerMask(selected.id) },
                        label = {
                            Text(
                                when {
                                    !selected.hasMask -> "Add Mask"
                                    uiState.isEditingLayerMask -> "Editing Mask"
                                    else -> "Edit Mask"
                                }
                            )
                        }
                    )
                    if (selected.hasMask) {
                        FilterChip(
                            selected = selected.maskInverted,
                            onClick = { photoViewModel.invertLayerMask(selected.id) },
                            label = { Text("Invert Mask") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { photoViewModel.removeLayerMask(selected.id) },
                            label = { Text("Del Mask") }
                        )
                    }
                    FilterChip(
                        selected = selected.isClippingMask,
                        onClick = { photoViewModel.toggleLayerClippingMask(selected.id) },
                        label = { Text("Clip Mask") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { photoViewModel.duplicateSelectedLayer() },
                        label = { Text("Duplicate") }
                    )
                }
            }
        }
    }

    // Layer Stack (Topmost layer shown first, Photoshop convention)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        uiState.document.layers.asReversed().forEach { layer ->
            val isSel = layer.id == uiState.selectedLayerId
            Surface(
                color = if (isSel) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = if (isSel) 1.5.dp else 1.dp,
                    color = if (isSel) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { photoViewModel.selectLayer(layer.id) }
                    .testTag("layer_row_${layer.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = { photoViewModel.toggleLayerVisibility(layer.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = "Toggle visibility",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = (if (layer.isClippingMask) "↳ " else "") + layer.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(layer.type.label)
                                append(" • ${layer.blendMode.label} • ${(layer.opacity * 100).roundToInt()}%")
                                if (layer.hasMask) append(" • Mask")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { photoViewModel.moveLayerOrder(layer.id, true) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move layer up", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { photoViewModel.moveLayerOrder(layer.id, false) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move layer down", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { photoViewModel.toggleLayerLock(layer.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (layer.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            contentDescription = "Lock layer",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { photoViewModel.deleteLayer(layer.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete layer", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PropertiesInspectorTab(
    uiState: PhotoEditorUiState,
    photoViewModel: PhotoStudioViewModel
) {
    val selected = uiState.selectedLayer
    var canvasW by remember(uiState.document.canvasWidth) { mutableStateOf(uiState.document.canvasWidth.toString()) }
    var canvasH by remember(uiState.document.canvasHeight) { mutableStateOf(uiState.document.canvasHeight.toString()) }

    // Canvas Resize
    Text("Canvas Dimensions", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = canvasW,
            onValueChange = { canvasW = it.filter { c -> c.isDigit() } },
            label = { Text("W") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = canvasH,
            onValueChange = { canvasH = it.filter { c -> c.isDigit() } },
            label = { Text("H") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Button(onClick = {
            val nw = canvasW.toIntOrNull() ?: uiState.document.canvasWidth
            val nh = canvasH.toIntOrNull() ?: uiState.document.canvasHeight
            photoViewModel.resizeCanvas(nw, nh)
        }) { Text("Resize") }
    }

    if (selected != null) {
        HorizontalDivider()
        Text("Transform, Rotate, Flip & Perspective", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactActionPill("Rot -90°", Icons.Outlined.Rotate90DegreesCcw, "rot_ccw_btn") { photoViewModel.rotateSelectedLayer90(false) }
            CompactActionPill("Rot +90°", Icons.Outlined.Rotate90DegreesCw, "rot_cw_btn") { photoViewModel.rotateSelectedLayer90(true) }
            CompactActionPill("Flip H", Icons.Outlined.Flip, "flip_h_btn") { photoViewModel.flipSelectedLayer(true) }
            CompactActionPill("Flip V", Icons.Outlined.Flip, "flip_v_btn") { photoViewModel.flipSelectedLayer(false) }
            CompactActionPill("Reset", Icons.Outlined.Refresh, "reset_tf_btn") {
                photoViewModel.updateSelectedTransform(true) { com.example.photostudio.layer.LayerTransform() }
            }
        }

        val t = selected.transform
        LabeledSliderRow("Scale", "${(kotlin.math.abs(t.scaleX) * 100).roundToInt()}%", kotlin.math.abs(t.scaleX), 0.15f..3f, { s ->
            val sxSign = if (t.scaleX < 0) -1f else 1f
            val sySign = if (t.scaleY < 0) -1f else 1f
            photoViewModel.updateSelectedTransform(false) { it.copy(scaleX = s * sxSign, scaleY = s * sySign) }
        }) { photoViewModel.updateSelectedTransform(true) { it } }

        LabeledSliderRow("Rotation", "${t.rotationDegrees.roundToInt()}°", t.rotationDegrees, -180f..180f, { r ->
            photoViewModel.updateSelectedTransform(false) { it.copy(rotationDegrees = r) }
        }) { photoViewModel.updateSelectedTransform(true) { it } }

        LabeledSliderRow("Perspective V", "${(t.perspectiveTopInset * 100).roundToInt()}%", t.perspectiveTopInset, -0.35f..0.35f, { p ->
            photoViewModel.updateSelectedTransform(false) { it.copy(perspectiveTopInset = p) }
        }) { photoViewModel.updateSelectedTransform(true) { it } }

        LabeledSliderRow("Perspective H", "${(t.perspectiveSideInset * 100).roundToInt()}%", t.perspectiveSideInset, -0.35f..0.35f, { p ->
            photoViewModel.updateSelectedTransform(false) { it.copy(perspectiveSideInset = p) }
        }) { photoViewModel.updateSelectedTransform(true) { it } }

        if (selected.type == LayerType.RASTER) {
            HorizontalDivider()
            Text("Subject Isolation (100% On-Device)", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactActionPill("Smart ML Cutout", Icons.Outlined.AutoFixHigh, "props_smart_cutout_btn") {
                    photoViewModel.removeBackgroundSmart()
                }
                CompactActionPill("Backdrop Cutout", Icons.Outlined.Tune, "props_backdrop_cutout_btn") {
                    photoViewModel.removeBackgroundOnSelectedLayer()
                }
            }
        }

        // Text Layer Controls (including Custom .TTF/.OTF Font Importer & Bengali/Unicode support)
        if (selected.type == LayerType.TEXT && selected.textSpec != null) {
            val spec = selected.textSpec
            val importedFonts by photoViewModel.importedFonts.collectAsStateWithLifecycle()
            val fontImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) photoViewModel.importCustomFontUri(uri)
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Text Layer Style", style = MaterialTheme.typography.titleSmall)
                CompactActionPill("+ Import .TTF/.OTF", Icons.Outlined.FontDownload, "import_custom_font_btn") {
                    fontImportLauncher.launch(arrayOf("*/*"))
                }
            }
            OutlinedTextField(
                value = spec.text,
                onValueChange = { txt -> photoViewModel.updateSelectedTextSpec(false) { it.copy(text = txt) } },
                label = { Text("Text Content (English / বাংলা / Unicode)") },
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextFontOption.entries.forEach { font ->
                    FilterChip(
                        selected = spec.customFontPath == null && spec.fontOption == font,
                        onClick = {
                            photoViewModel.updateSelectedTextSpec(true) {
                                it.copy(fontOption = font, customFontPath = null, customFontName = null)
                            }
                        },
                        label = { Text(font.label) }
                    )
                }
                importedFonts.forEach { cf ->
                    val isSelected = spec.customFontPath == cf.filePath
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            photoViewModel.updateSelectedTextSpec(true) {
                                it.copy(customFontPath = cf.filePath, customFontName = cf.displayName)
                            }
                        },
                        label = { Text(cf.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove font",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        if (isSelected) {
                                            photoViewModel.updateSelectedTextSpec(false) {
                                                it.copy(customFontPath = null, customFontName = null)
                                            }
                                        }
                                        photoViewModel.deleteCustomFont(cf.id)
                                    }
                            )
                        }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = spec.isBold, onClick = { photoViewModel.updateSelectedTextSpec(true) { it.copy(isBold = !it.isBold) } }, label = { Text("Bold") })
                FilterChip(selected = spec.isItalic, onClick = { photoViewModel.updateSelectedTextSpec(true) { it.copy(isItalic = !it.isItalic) } }, label = { Text("Italic") })
            }
            LabeledSliderRow("Font Size", "${spec.fontSizePx.roundToInt()}px", spec.fontSizePx, 18f..220f, { v ->
                photoViewModel.updateSelectedTextSpec(false) { it.copy(fontSizePx = v) }
            }) { photoViewModel.updateSelectedTextSpec(true) { it } }
            LabeledSliderRow("Outline", "${spec.outlineWidthPx.roundToInt()}px", spec.outlineWidthPx, 0f..16f, { v ->
                photoViewModel.updateSelectedTextSpec(false) { it.copy(outlineWidthPx = v) }
            }) { photoViewModel.updateSelectedTextSpec(true) { it } }
            LabeledSliderRow("Shadow", "${spec.shadowRadiusPx.roundToInt()}px", spec.shadowRadiusPx, 0f..24f, { v ->
                photoViewModel.updateSelectedTextSpec(false) { it.copy(shadowRadiusPx = v) }
            }) { photoViewModel.updateSelectedTextSpec(true) { it } }
            ColorSwatchRow("Text Color", spec.textColor) { col ->
                photoViewModel.updateSelectedTextSpec(true) { it.copy(textColor = col) }
            }
        }

        // Shape Layer Controls
        if (selected.type == LayerType.SHAPE && selected.shapeSpec != null) {
            val spec = selected.shapeSpec
            HorizontalDivider()
            Text("Shape & Sticker Style", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ShapeKind.entries.forEach { kind ->
                    FilterChip(
                        selected = spec.shapeKind == kind,
                        onClick = { photoViewModel.updateSelectedShapeSpec(true) { it.copy(shapeKind = kind) } },
                        label = { Text(kind.label) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Gradient Fill", style = MaterialTheme.typography.bodySmall)
                Switch(checked = spec.useGradient, onCheckedChange = { g ->
                    photoViewModel.updateSelectedShapeSpec(true) { it.copy(useGradient = g) }
                })
            }
            LabeledSliderRow("Width", "${spec.widthPx.roundToInt()}px", spec.widthPx, 40f..1200f, { v ->
                photoViewModel.updateSelectedShapeSpec(false) { it.copy(widthPx = v) }
            }) { photoViewModel.updateSelectedShapeSpec(true) { it } }
            LabeledSliderRow("Height", "${spec.heightPx.roundToInt()}px", spec.heightPx, 40f..1200f, { v ->
                photoViewModel.updateSelectedShapeSpec(false) { it.copy(heightPx = v) }
            }) { photoViewModel.updateSelectedShapeSpec(true) { it } }
            LabeledSliderRow("Stroke", "${spec.strokeWidthPx.roundToInt()}px", spec.strokeWidthPx, 0f..24f, { v ->
                photoViewModel.updateSelectedShapeSpec(false) { it.copy(strokeWidthPx = v) }
            }) { photoViewModel.updateSelectedShapeSpec(true) { it } }
            ColorSwatchRow("Fill Color", spec.fillColor) { col ->
                photoViewModel.updateSelectedShapeSpec(true) { it.copy(fillColor = col) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdjustmentsInspectorTab(
    uiState: PhotoEditorUiState,
    histogram: RgbHistogram,
    photoViewModel: PhotoStudioViewModel
) {
    val presets by photoViewModel.colorPresets.collectAsStateWithLifecycle()
    var showSavePresetDialog by remember { mutableStateOf(false) }

    if (showSavePresetDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Color Grade Preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name (e.g. Sunset Teal)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        photoViewModel.saveCurrentAsColorPreset(presetName)
                        showSavePresetDialog = false
                    },
                    modifier = Modifier.testTag("confirm_save_preset_btn")
                ) { Text("Save Preset") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") }
            }
        )
    }

    val activeAdj = if (uiState.selectedLayer?.type == LayerType.ADJUSTMENT) {
        uiState.selectedLayer?.adjustmentSpec ?: ColorAdjustments()
    } else {
        uiState.document.globalAdjustments
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (uiState.selectedLayer?.type == LayerType.ADJUSTMENT) "Adjustment Layer" else "Global Color Grade",
            style = MaterialTheme.typography.titleSmall
        )
        TextButton(onClick = { photoViewModel.resetAdjustments() }) { Text("Reset All") }
    }

    // Live RGB + Luma Histogram
    RgbHistogramChart(histogram = histogram, modifier = Modifier.fillMaxWidth().height(72.dp))

    // Color Grade Presets (Built-in + Saved Custom Presets)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Color Presets (LUTs)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        CompactActionPill("+ Save Grade", Icons.Outlined.BookmarkAdd, "save_color_preset_btn") {
            showSavePresetDialog = true
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        presets.forEach { preset ->
            FilterChip(
                selected = false,
                onClick = { photoViewModel.applyColorPreset(preset) },
                label = { Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = if (!preset.isBuiltIn) {
                    {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Delete preset",
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { photoViewModel.deleteCustomColorPreset(preset.id) }
                        )
                    }
                } else null,
                modifier = Modifier.testTag("color_preset_chip_${preset.id}")
            )
        }
    }
    HorizontalDivider()

    @Composable
    fun adjSlider(
        label: String,
        v: Float,
        range: ClosedFloatingPointRange<Float>,
        fmt: (Float) -> String,
        setter: (ColorAdjustments, Float) -> ColorAdjustments
    ) {
        LabeledSliderRow(
            label = label,
            valueText = fmt(v),
            value = v,
            range = range,
            onChange = { nv -> photoViewModel.updateAdjustments(false) { setter(it, nv) } },
            onChangeFinished = { photoViewModel.updateAdjustments(true) { it } }
        )
    }

    val pct: (Float) -> String = { "${(it * 100).roundToInt()}" }

    Text("Light & Tone", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    adjSlider("Brightness", activeAdj.brightness, -1f..1f, pct) { a, v -> a.copy(brightness = v) }
    adjSlider("Contrast", activeAdj.contrast, -1f..1f, pct) { a, v -> a.copy(contrast = v) }
    adjSlider("Exposure", activeAdj.exposure, -2f..2f, { String.format("%.2f EV", it) }) { a, v -> a.copy(exposure = v) }
    adjSlider("Highlights", activeAdj.highlights, -1f..1f, pct) { a, v -> a.copy(highlights = v) }
    adjSlider("Shadows", activeAdj.shadows, -1f..1f, pct) { a, v -> a.copy(shadows = v) }
    adjSlider("Whites", activeAdj.whites, -1f..1f, pct) { a, v -> a.copy(whites = v) }
    adjSlider("Blacks", activeAdj.blacks, -1f..1f, pct) { a, v -> a.copy(blacks = v) }
    adjSlider("Gamma", activeAdj.gamma, 0.35f..2.4f, { String.format("%.2f", it) }) { a, v -> a.copy(gamma = v) }

    Text("Color & White Balance", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    adjSlider("Saturation", activeAdj.saturation, -1f..1f, pct) { a, v -> a.copy(saturation = v) }
    adjSlider("Vibrance", activeAdj.vibrance, -1f..1f, pct) { a, v -> a.copy(vibrance = v) }
    adjSlider("Temperature", activeAdj.temperature, -1f..1f, pct) { a, v -> a.copy(temperature = v) }
    adjSlider("Tint", activeAdj.tint, -1f..1f, pct) { a, v -> a.copy(tint = v) }

    Text("Levels & RGB Curves", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    adjSlider("Levels Black", activeAdj.levelsBlack, 0f..0.45f, pct) { a, v -> a.copy(levelsBlack = v) }
    adjSlider("Levels Mid", activeAdj.levelsMid, 0.35f..2.2f, { String.format("%.2f", it) }) { a, v -> a.copy(levelsMid = v) }
    adjSlider("Levels White", activeAdj.levelsWhite, 0.55f..1f, pct) { a, v -> a.copy(levelsWhite = v) }
    adjSlider("Curve Shadows", activeAdj.curveShadow, -0.5f..0.5f, pct) { a, v -> a.copy(curveShadow = v) }
    adjSlider("Curve Midtones", activeAdj.curveMidtone, -0.5f..0.5f, pct) { a, v -> a.copy(curveMidtone = v) }
    adjSlider("Curve Highlights", activeAdj.curveHighlight, -0.5f..0.5f, pct) { a, v -> a.copy(curveHighlight = v) }

    Text("HSL & Color Balance", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    adjSlider("HSL Hue", activeAdj.hslHueShift, -180f..180f, { "${it.roundToInt()}°" }) { a, v -> a.copy(hslHueShift = v) }
    adjSlider("HSL Saturation", activeAdj.hslSaturation, -1f..1f, pct) { a, v -> a.copy(hslSaturation = v) }
    adjSlider("HSL Lightness", activeAdj.hslLightness, -0.5f..0.5f, pct) { a, v -> a.copy(hslLightness = v) }
    adjSlider("Balance Red", activeAdj.colorBalanceRed, -0.5f..0.5f, pct) { a, v -> a.copy(colorBalanceRed = v) }
    adjSlider("Balance Green", activeAdj.colorBalanceGreen, -0.5f..0.5f, pct) { a, v -> a.copy(colorBalanceGreen = v) }
    adjSlider("Balance Blue", activeAdj.colorBalanceBlue, -0.5f..0.5f, pct) { a, v -> a.copy(colorBalanceBlue = v) }

    Text("Optics & Texture", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    adjSlider("Vignette", activeAdj.vignette, 0f..1f, pct) { a, v -> a.copy(vignette = v) }
    adjSlider("Film Grain", activeAdj.grain, 0f..1f, pct) { a, v -> a.copy(grain = v) }
    adjSlider("Noise Reduction", activeAdj.noiseReduction, 0f..1f, pct) { a, v -> a.copy(noiseReduction = v) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersInspectorTab(
    uiState: PhotoEditorUiState,
    photoViewModel: PhotoStudioViewModel
) {
    val active = uiState.document.activeFilter
    Text("17 Real-Time Filters & Effects", style = MaterialTheme.typography.titleSmall)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterPreset.entries.forEach { preset ->
            FilterChip(
                selected = active.preset == preset,
                onClick = { photoViewModel.updateFilter(active.copy(preset = preset), commitHistory = true) },
                label = { Text(preset.label) },
                modifier = Modifier.testTag("filter_chip_${preset.name.lowercase()}")
            )
        }
    }

    if (active.preset != FilterPreset.NONE) {
        HorizontalDivider()
        LabeledSliderRow(
            label = "Intensity",
            valueText = "${(active.intensity * 100).roundToInt()}%",
            value = active.intensity,
            range = 0.05f..1f,
            onChange = { photoViewModel.updateFilter(active.copy(intensity = it), commitHistory = false) },
            onChangeFinished = { photoViewModel.updateFilter(active, commitHistory = true) }
        )
        LabeledSliderRow(
            label = "Radius / Scale",
            valueText = "${active.radius.roundToInt()}px",
            value = active.radius,
            range = 1f..28f,
            onChange = { photoViewModel.updateFilter(active.copy(radius = it), commitHistory = false) },
            onChangeFinished = { photoViewModel.updateFilter(active, commitHistory = true) }
        )
    }
}

@Composable
private fun HistoryInspectorTab(
    uiState: PhotoEditorUiState,
    photoViewModel: PhotoStudioViewModel
) {
    Text("Edit History Timeline", style = MaterialTheme.typography.titleSmall)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        uiState.historyEntries.forEach { (index, label) ->
            val isCurrent = index == uiState.historyCursor
            Surface(
                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(
                    1.dp,
                    if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { photoViewModel.jumpToHistory(index) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = "#${index + 1}  $label",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    if (isCurrent) {
                        Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun RgbHistogramChart(histogram: RgbHistogram, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xFF121822),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(72.dp).padding(6.dp)) {
            val bins = histogram.lumaBins.size
            if (bins < 2) return@Canvas
            val stepX = size.width / (bins - 1).toFloat()

            fun drawSeries(values: FloatArray, color: Color) {
                val path = Path()
                values.forEachIndexed { idx, v ->
                    val x = idx * stepX
                    val y = size.height * (1f - v.coerceIn(0f, 1f))
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = color, style = Stroke(width = 2f, cap = StrokeCap.Round))
            }

            drawSeries(histogram.redBins, Color(0xCCFF5252))
            drawSeries(histogram.greenBins, Color(0xCC4CAF50))
            drawSeries(histogram.blueBins, Color(0xCC448AFF))
            drawSeries(histogram.lumaBins, Color(0xAAFFFFFF))
        }
    }
}

@Composable
private fun CompactActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onChangeFinished: () -> Unit = {}
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            modifier = Modifier.height(30.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchRow(
    title: String,
    selectedColor: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StudioColorSwatches.forEach { argb ->
                val isSel = argb == selectedColor
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (isSel) 2.5.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                        .clickable { onSelect(argb) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioColorPickerDialog(
    initialColor: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit
) {
    val initHsv = remember(initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColor, it) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var value by remember { mutableFloatStateOf(initHsv[2]) }
    val previewColor = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Color Picker") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(previewColor))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                )
                LabeledSliderRow("Hue", "${hue.roundToInt()}°", hue, 0f..360f, { hue = it })
                LabeledSliderRow("Saturation", "${(sat * 100).roundToInt()}%", sat, 0f..1f, { sat = it })
                LabeledSliderRow("Brightness", "${(value * 100).roundToInt()}%", value, 0f..1f, { value = it })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioColorSwatches.forEach { sw ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(sw))
                                .border(1.dp, Color.Gray, CircleShape)
                                .clickable {
                                    val arr = FloatArray(3)
                                    AndroidColor.colorToHSV(sw, arr)
                                    hue = arr[0]; sat = arr[1]; value = arr[2]
                                }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onPick(previewColor) }) { Text("Apply Color") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
