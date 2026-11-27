package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bridge.StudioTransferAction
import com.example.data.EphemeralWorkspaceManager
import com.example.data.formatByteSize
import com.example.processing.ImageExportFormat
import com.example.processing.PageSizeMode
import com.example.ui.components.ErrorBanner
import com.example.ui.components.ModePillBadge
import com.example.ui.components.ProcessedOutputCard
import com.example.ui.components.ProcessingProgressCard
import com.example.ui.components.StatChip
import com.example.ui.icons.StudioIcons
import com.example.ui.theme.JetBrainsMono
import com.example.viewmodel.LocalToolId
import com.example.viewmodel.ProcessingUiState
import com.example.viewmodel.WorkspaceUiState
import com.example.viewmodel.WorkspaceViewModel

@Composable
fun LocalToolsScreen(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    workspaceManager: EphemeralWorkspaceManager,
    onTransferAction: (StudioTransferAction) -> Unit = {},
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Local Workbench",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ModePillBadge(isCloudAi = false)
            }
        }

        // Tool Switcher Ribbon
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(LocalToolId.entries) { tool ->
                    val selected = uiState.selectedLocalTool == tool
                    val chipIcon = when (tool) {
                        LocalToolId.EXTRACT_TEXT -> StudioIcons.PdfExtractText
                        LocalToolId.PDF_METADATA -> StudioIcons.PdfMetadata
                        LocalToolId.SPLIT_PDF -> StudioIcons.PdfSplit
                        LocalToolId.MERGE_PDF -> StudioIcons.PdfMerge
                        LocalToolId.IMAGES_TO_PDF -> StudioIcons.PdfImagesToPdf
                        LocalToolId.PDF_TO_IMAGES -> StudioIcons.PdfToImages
                        LocalToolId.COMPRESS_WATERMARK -> StudioIcons.PdfCompress
                        LocalToolId.TEXT_TO_PDF -> StudioIcons.PdfTextToPdf
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectLocalTool(tool) },
                        leadingIcon = {
                            Icon(
                                imageVector = chipIcon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(tool.shortTitle) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.testTag("tool_tab_${tool.name.lowercase()}")
                    )
                }
            }
        }

        // Active Tool Panel
        item {
            when (uiState.selectedLocalTool) {
                LocalToolId.EXTRACT_TEXT -> ExtractPdfTextPanel(uiState, viewModel)
                LocalToolId.PDF_METADATA -> PdfMetadataPanel(uiState, viewModel)
                LocalToolId.SPLIT_PDF -> SplitPdfPanel(uiState, viewModel, workspaceManager, onTransferAction)
                LocalToolId.MERGE_PDF -> MergePdfPanel(uiState, viewModel)
                LocalToolId.IMAGES_TO_PDF -> ImagesToPdfPanel(uiState, viewModel)
                LocalToolId.PDF_TO_IMAGES -> PdfToImagesPanel(uiState, viewModel)
                LocalToolId.COMPRESS_WATERMARK -> CompressWatermarkPanel(uiState, viewModel)
                LocalToolId.TEXT_TO_PDF -> TextToPdfPanel(uiState, viewModel)
            }
        }

        // Shared Local Processing Feedback / Downloadable Result
        item {
            when (val proc = uiState.processingState) {
                ProcessingUiState.Idle -> Unit
                is ProcessingUiState.Running -> {
                    ProcessingProgressCard(progress = proc.progress, status = proc.status)
                }
                is ProcessingUiState.Error -> {
                    ErrorBanner(
                        message = proc.message,
                        onDismiss = { viewModel.dismissProcessingResult() }
                    )
                }
                is ProcessingUiState.Success -> {
                    ProcessedOutputCard(
                        output = proc.output,
                        workspaceManager = workspaceManager,
                        onSaveToUri = { uri -> viewModel.saveOutputToUserUri(proc.output, uri) },
                        onSaveToCustomFolder = { viewModel.saveOutputToCustomFolder(proc.output) },
                        onShredOutput = { viewModel.dismissProcessingResult() }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
internal fun ToolCardContainer(
    title: String,
    description: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

@Composable
private fun ExtractPdfTextPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val clipboardManager = LocalClipboardManager.current
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPdfForTextExtraction(uri)
    }

    var viewByPage by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    ToolCardContainer(
        title = "Extract PDF Text (Offline)",
        description = "Select any PDF document to extract its embedded text locally via PDFBox-Android and copy instantly — zero AI or network calls."
    ) {
        OutlinedButton(
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_extract_text_pdf_button")
        ) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = uiState.extractTextSource?.displayName ?: "Select PDF Document",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (uiState.isExtractingText) {
            ProcessingProgressCard(
                progress = uiState.extractTextProgress,
                status = uiState.extractTextStatus
            )
        }

        if (uiState.extractTextError != null) {
            ErrorBanner(message = uiState.extractTextError)
        }

        val extracted = uiState.extractedPdfText
        if (extracted != null) {
            if (!extracted.hasSelectableText) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "No Embedded Text Layer Found",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Inspected ${extracted.pageCount} page(s) locally. This PDF appears to contain scanned images rather than selectable digital text.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Quick document stats
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatChip(label = "Pages", value = "${extracted.pageCount}")
                    StatChip(label = "Words", value = "${extracted.wordCount}")
                    StatChip(label = "Chars", value = "${extracted.charCount}")
                }

                // Instant Copy All + Export .TXT buttons
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(extracted.fullText))
                            viewModel.notifyMessage(
                                "Copied ${extracted.wordCount} words (${extracted.charCount} chars) to clipboard."
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_all_extracted_text_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy All Text", maxLines = 1, softWrap = false)
                    }

                    OutlinedButton(
                        onClick = { viewModel.exportExtractedTextAsTxt() },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("export_extracted_txt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(".TXT", maxLines = 1, softWrap = false)
                    }
                }

                // View mode chips + Search filter
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !viewByPage,
                        onClick = { viewByPage = false },
                        label = { Text("Full Document") },
                        modifier = Modifier.testTag("extract_mode_full")
                    )
                    FilterChip(
                        selected = viewByPage,
                        onClick = { viewByPage = true },
                        label = { Text("By Page (${extracted.pageCount})") },
                        modifier = Modifier.testTag("extract_mode_pages")
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Filter extracted text") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("extract_text_search_input")
                )

                val trimmedQuery = searchQuery.trim()
                if (!viewByPage) {
                    val displayedText = remember(extracted.fullText, trimmedQuery) {
                        if (trimmedQuery.isEmpty()) {
                            extracted.fullText
                        } else {
                            extracted.fullText
                                .lines()
                                .filter { it.contains(trimmedQuery, ignoreCase = true) }
                                .joinToString("\n")
                                .ifBlank { "No lines match \"$trimmedQuery\"." }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extracted_full_text_box")
                    ) {
                        SelectionContainer {
                            Text(
                                text = displayedText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                } else {
                    val filteredPages = remember(extracted.pages, trimmedQuery) {
                        if (trimmedQuery.isEmpty()) {
                            extracted.pages
                        } else {
                            extracted.pages.filter { it.text.contains(trimmedQuery, ignoreCase = true) }
                        }
                    }

                    if (filteredPages.isEmpty()) {
                        EmptyDropHint("No pages match \"$trimmedQuery\".")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filteredPages.forEach { page ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Page ${page.pageNumber} • ${page.text.length} chars",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.secondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                            IconButton(
                                                onClick = {
                                                    clipboardManager.setText(AnnotatedString(page.text))
                                                    viewModel.notifyMessage("Copied Page ${page.pageNumber} to clipboard.")
                                                },
                                                enabled = page.text.isNotBlank(),
                                                modifier = Modifier.testTag("copy_page_${page.pageNumber}_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ContentCopy,
                                                    contentDescription = "Copy page ${page.pageNumber} text",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        SelectionContainer {
                                            Text(
                                                text = page.text.ifBlank { "[No selectable text on this page]" },
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                                color = if (page.text.isNotBlank()) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (!uiState.isExtractingText) {
            EmptyDropHint("Choose a PDF above to extract and copy its text 100% locally on your device.")
        }
    }
}

@Composable
private fun MergePdfPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importMergePdfs(uris)
    }

    ToolCardContainer(
        title = "Merge Multiple PDFs",
        description = "Select 2 or more PDFs, arrange their order, and combine them into one downloadable PDF on-device."
    ) {
        OutlinedButton(
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_merge_pdfs_button")
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add PDF Documents")
        }

        if (uiState.mergeQueue.isEmpty()) {
            EmptyDropHint("No PDFs queued yet. Add 2 or more files to merge locally.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.mergeQueue.forEachIndexed { idx, file ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.width(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatByteSize(file.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { viewModel.moveMergeItem(idx, -1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { viewModel.moveMergeItem(idx, +1) },
                                enabled = idx < uiState.mergeQueue.lastIndex,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { viewModel.removeMergeItem(file.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove PDF", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { viewModel.runMergePdfs() },
            enabled = uiState.mergeQueue.size >= 2 && uiState.processingState !is ProcessingUiState.Running,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("execute_merge_pdf_button")
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Merge ${uiState.mergeQueue.size} PDFs Locally")
        }
    }
}

@Composable
private fun ImagesToPdfPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        viewModel.importImagesForPdf(uris)
    }

    var pageSizeMode by remember { mutableStateOf(PageSizeMode.A4) }
    var marginPt by remember { mutableIntStateOf(24) }

    ToolCardContainer(
        title = "Images to PDF",
        description = "Uses Android's zero-permission Photo Picker to assemble photos into a clean multi-page PDF locally."
    ) {
        OutlinedButton(
            onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_images_for_pdf_button")
        ) {
            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Pick Images (${uiState.imageQueue.size} selected)")
        }

        if (uiState.imageQueue.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                uiState.imageQueue.forEachIndexed { idx, img ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${img.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatByteSize(img.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = { viewModel.removeImageQueueItem(img.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove image", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        } else {
            EmptyDropHint("No photos selected yet. Tap Pick Images above.")
        }

        Text("Page Size", style = MaterialTheme.typography.titleSmall)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            PageSizeMode.entries.forEach { mode ->
                FilterChip(
                    selected = pageSizeMode == mode,
                    onClick = { pageSizeMode = mode },
                    label = {
                        Text(
                            when (mode) {
                                PageSizeMode.A4 -> "A4"
                                PageSizeMode.LETTER -> "Letter"
                                PageSizeMode.FIT_IMAGE -> "Fit Photo"
                            }
                        )
                    }
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Page Margin", style = MaterialTheme.typography.titleSmall)
            Text("${marginPt} pt", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = marginPt.toFloat(),
            onValueChange = { marginPt = it.toInt() },
            valueRange = 0f..56f
        )

        Button(
            onClick = { viewModel.runImagesToPdf(pageSizeMode, marginPt) },
            enabled = uiState.imageQueue.isNotEmpty() && uiState.processingState !is ProcessingUiState.Running,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("execute_images_to_pdf_button")
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Create PDF Locally")
        }
    }
}

@Composable
private fun PdfToImagesPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPdfForImages(uri)
    }

    var format by remember { mutableStateOf(ImageExportFormat.PNG) }
    var dpi by remember { mutableIntStateOf(150) }

    ToolCardContainer(
        title = "PDF to Images (PNG / JPEG / ZIP)",
        description = "Renders every PDF page on-device. Multi-page PDFs export as a ready-to-download ZIP archive."
    ) {
        OutlinedButton(
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_pdf_to_img_button")
        ) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(uiState.pdfToImgSource?.displayName ?: "Choose PDF Document")
        }

        if (uiState.pdfToImgSource != null) {
            Text(
                text = "${uiState.pdfToImgPageCount ?: "?"} page(s) • ${formatByteSize(uiState.pdfToImgSource.sizeBytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Text("Image Format", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ImageExportFormat.entries.forEach { option ->
                FilterChip(
                    selected = format == option,
                    onClick = { format = option },
                    label = { Text(option.label) }
                )
            }
        }

        Text("Render Resolution", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(150 to "Standard (150 DPI)", 220 to "Sharp (220 DPI)").forEach { (value, label) ->
                FilterChip(
                    selected = dpi == value,
                    onClick = { dpi = value },
                    label = { Text(label) }
                )
            }
        }

        Button(
            onClick = { viewModel.runPdfToImages(format, dpi) },
            enabled = uiState.pdfToImgSource != null && uiState.processingState !is ProcessingUiState.Running,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("execute_pdf_to_img_button")
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            val count = uiState.pdfToImgPageCount ?: 0
            Text(if (count == 1) "Render Page to ${format.ext.uppercase()}" else "Render All Pages to ZIP")
        }
    }
}

@Composable
private fun CompressWatermarkPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPdfForCompress(uri)
    }

    var jpegQuality by remember { mutableFloatStateOf(72f) }
    var scaleFactor by remember { mutableFloatStateOf(1.4f) }
    var watermarkText by remember { mutableStateOf("") }
    var watermarkOpacity by remember { mutableFloatStateOf(0.22f) }

    ToolCardContainer(
        title = "Compress & Stamp Watermark",
        description = "Re-encode PDF pages at custom compression & resolution, and optionally stamp a diagonal watermark."
    ) {
        OutlinedButton(
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_compress_pdf_button")
        ) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(uiState.compressSource?.displayName ?: "Choose PDF Document")
        }

        if (uiState.compressSource != null) {
            Text(
                text = "Original: ${formatByteSize(uiState.compressSource.sizeBytes)} • ${uiState.compressPageCount ?: "?"} page(s)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Compression Quality", style = MaterialTheme.typography.titleSmall)
            Text("${jpegQuality.toInt()}%", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = jpegQuality,
            onValueChange = { jpegQuality = it },
            valueRange = 35f..92f
        )

        Text("Render Scale", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1.0f to "Compact 1.0×", 1.4f to "Balanced 1.4×", 1.8f to "High 1.8×").forEach { (factor, label) ->
                FilterChip(
                    selected = scaleFactor == factor,
                    onClick = { scaleFactor = factor },
                    label = { Text(label) }
                )
            }
        }

        OutlinedTextField(
            value = watermarkText,
            onValueChange = { watermarkText = it },
            label = { Text("Optional Diagonal Watermark") },
            placeholder = { Text("e.g. CONFIDENTIAL or DRAFT") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("CONFIDENTIAL", "DRAFT", "DO NOT DISTRIBUTE", "COPY")) { preset ->
                FilterChip(
                    selected = watermarkText == preset,
                    onClick = { watermarkText = if (watermarkText == preset) "" else preset },
                    label = { Text(preset) }
                )
            }
        }

        if (watermarkText.isNotBlank()) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Watermark Opacity", style = MaterialTheme.typography.titleSmall)
                Text("${(watermarkOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = watermarkOpacity,
                onValueChange = { watermarkOpacity = it },
                valueRange = 0.08f..0.48f
            )
        }

        Button(
            onClick = {
                viewModel.runCompressAndWatermark(
                    jpegQuality = jpegQuality.toInt(),
                    scaleFactor = scaleFactor,
                    watermarkText = watermarkText,
                    watermarkOpacity = watermarkOpacity
                )
            },
            enabled = uiState.compressSource != null && uiState.processingState !is ProcessingUiState.Running,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("execute_compress_pdf_button")
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Process & Generate PDF")
        }
    }
}

@Composable
private fun TextToPdfPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val textPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importTextDocumentForPdf(uri)
    }

    var fontSize by remember { mutableFloatStateOf(11.5f) }
    var pageSizeMode by remember { mutableStateOf(PageSizeMode.A4) }

    ToolCardContainer(
        title = "Text / Markdown / CSV to PDF",
        description = "Import a text document or compose ephemeral notes below, then typeset cleanly into a paginated PDF."
    ) {
        OutlinedButton(
            onClick = {
                textPicker.launch(arrayOf("text/plain", "text/markdown", "text/csv", "application/json", "*/*"))
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_text_for_pdf_button")
        ) {
            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(uiState.importedTextFileName ?: "Import .TXT / .MD / .CSV File")
        }

        OutlinedTextField(
            value = uiState.textTitle,
            onValueChange = { viewModel.updateTextDraft(title = it) },
            label = { Text("Document Title (Header)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("text_to_pdf_title_input")
        )

        OutlinedTextField(
            value = uiState.textBody,
            onValueChange = { viewModel.updateTextDraft(body = it) },
            label = { Text("Document Body (Ephemeral RAM only)") },
            placeholder = { Text("Paste or type text, Markdown notes, meeting minutes, or CSV...") },
            minLines = 5,
            maxLines = 10,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("text_to_pdf_body_input")
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(PageSizeMode.A4, PageSizeMode.LETTER).forEach { mode ->
                FilterChip(
                    selected = pageSizeMode == mode,
                    onClick = { pageSizeMode = mode },
                    label = { Text(if (mode == PageSizeMode.A4) "A4" else "US Letter") }
                )
            }
            Spacer(Modifier.weight(1f))
            Text("${fontSize.toInt()} pt", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = fontSize,
            onValueChange = { fontSize = it },
            valueRange = 9f..16f
        )

        Button(
            onClick = { viewModel.runTextToPdf(fontSize, pageSizeMode) },
            enabled = uiState.textBody.isNotBlank() && uiState.processingState !is ProcessingUiState.Running,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("execute_text_to_pdf_button")
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Generate Paginated PDF")
        }
    }
}

@Composable
internal fun EmptyDropHint(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}
