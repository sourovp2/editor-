package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bridge.StudioTransferAction
import com.example.data.EphemeralWorkspaceManager
import com.example.data.formatByteSize
import com.example.processing.IndividualSplitPdfItem
import com.example.processing.PdfMetadataReport
import com.example.ui.components.ErrorBanner
import com.example.ui.components.StatChip
import com.example.ui.theme.JetBrainsMono
import com.example.viewmodel.ProcessingUiState
import com.example.viewmodel.WorkspaceUiState
import com.example.viewmodel.WorkspaceViewModel

@Composable
internal fun PdfMetadataPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val clipboardManager = LocalClipboardManager.current
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPdfForMetadata(uri)
    }

    ToolCardContainer(
        title = "Hidden PDF Metadata Inspector",
        description = "Reveal embedded author, timestamps, creator software, PDF engine, and hidden XMP tags locally—or scrub them cleanly."
    ) {
        OutlinedButton(
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_metadata_pdf_button")
        ) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = uiState.metadataSource?.displayName ?: "Select PDF to Inspect Metadata",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (uiState.isInspectingMetadata) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Parsing PDF /Info dictionary & XMP streams locally...", style = MaterialTheme.typography.bodySmall)
            }
        }

        if (uiState.metadataError != null) {
            ErrorBanner(message = uiState.metadataError)
        }

        val report = uiState.metadataReport
        if (report != null) {
            val hasIdentifying = report.detectedIdentifyingFieldsCount > 0
            Surface(
                color = if (hasIdentifying) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                },
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(
                    1.dp,
                    if (hasIdentifying) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metadata_status_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (hasIdentifying) Icons.Outlined.WarningAmber else Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = if (hasIdentifying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (hasIdentifying) {
                                "${report.detectedIdentifyingFieldsCount} hidden metadata field(s) detected"
                            } else {
                                "Clean — No identifying metadata embedded"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "PDF v${report.pdfVersion} • ${report.pageCount} page(s) • ${formatByteSize(report.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Core Hidden Metadata Table
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metadata_fields_card")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    MetadataFieldRow("Author", report.author)
                    MetadataFieldRow("Creation Date", report.creationDateFormatted)
                    MetadataFieldRow("Modified Date", report.modificationDateFormatted)
                    MetadataFieldRow("Creator Software", report.creatorSoftware)
                    MetadataFieldRow("PDF Producer Engine", report.producerEngine)
                    MetadataFieldRow("Title", report.title)
                    MetadataFieldRow("Subject", report.subject)
                    MetadataFieldRow("Keywords", report.keywords)
                    MetadataFieldRow("Encrypted", if (report.isEncrypted) "Yes" else "No")
                    MetadataFieldRow(
                        "Embedded XMP XML",
                        if (report.hasXmpMetadata) "Present (${formatByteSize(report.xmpBytesLength.toLong())})" else "None"
                    )
                    if (report.trapped != null) {
                        MetadataFieldRow("Trapped Flag", report.trapped)
                    }
                    if (report.customFields.isNotEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        Text(
                            text = "CUSTOM HIDDEN PROPERTIES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        report.customFields.forEach { (key, value) ->
                            MetadataFieldRow(key, value)
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { viewModel.runStripPdfMetadata() },
                    enabled = !report.isEncrypted && uiState.processingState !is ProcessingUiState.Running,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scrub_pdf_metadata_button")
                ) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scrub Metadata", maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(formatMetadataReportText(report)))
                        viewModel.notifyMessage("Copied PDF metadata report to clipboard.")
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("copy_metadata_report_button")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Copy", maxLines = 1, softWrap = false)
                }
            }
        } else if (!uiState.isInspectingMetadata) {
            EmptyDropHint("Choose a PDF above to inspect hidden author, dates, software, and XMP streams offline.")
        }
    }
}

@Composable
private fun MetadataFieldRow(label: String, value: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(126.dp)
        )
        Text(
            text = value ?: "— Not present",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (value != null) JetBrainsMono else MaterialTheme.typography.bodySmall.fontFamily
            ),
            color = if (value != null) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            },
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatMetadataReportText(r: PdfMetadataReport): String = buildString {
    appendLine("PDF Metadata Report: ${r.fileName}")
    appendLine("PDF Version: ${r.pdfVersion} | Pages: ${r.pageCount} | Size: ${formatByteSize(r.fileSizeBytes)}")
    appendLine("Author: ${r.author ?: "Not present"}")
    appendLine("Creation Date: ${r.creationDateFormatted ?: "Not present"}")
    appendLine("Modified Date: ${r.modificationDateFormatted ?: "Not present"}")
    appendLine("Creator Software: ${r.creatorSoftware ?: "Not present"}")
    appendLine("PDF Producer Engine: ${r.producerEngine ?: "Not present"}")
    appendLine("Title: ${r.title ?: "Not present"}")
    appendLine("Subject: ${r.subject ?: "Not present"}")
    appendLine("Keywords: ${r.keywords ?: "Not present"}")
    appendLine("Embedded XMP XML: ${if (r.hasXmpMetadata) "Present (${r.xmpBytesLength} bytes)" else "None"}")
    if (r.customFields.isNotEmpty()) {
        appendLine("Custom Properties:")
        r.customFields.forEach { (k, v) -> appendLine("  $k: $v") }
    }
}

@Composable
internal fun SplitPdfPanel(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    workspaceManager: EphemeralWorkspaceManager,
    onTransferAction: (StudioTransferAction) -> Unit = {}
) {
    val context = LocalContext.current
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importSplitPdf(uri)
    }

    // Track which individual split PDF the user is currently saving via SAF
    var pendingSaveItem by remember { mutableStateOf<IndividualSplitPdfItem?>(null) }
    val saveIndividualPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val item = pendingSaveItem
        if (uri != null && item != null) {
            viewModel.saveFileToUserUri(item.file, item.suggestedFileName, uri)
        }
        pendingSaveItem = null
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val zipOutput = uiState.individualSplitResult?.zipArchiveOutput
        if (uri != null && zipOutput != null) {
            viewModel.saveOutputToUserUri(zipOutput, uri)
        }
    }

    var splitIntoSeparateFiles by remember { mutableStateOf(true) }
    var rangeInput by remember { mutableStateOf("") }

    ToolCardContainer(
        title = "Split Multi-Page PDF",
        description = "Losslessly split a PDF into individual single-page PDF files (save each page separately or as a ZIP) or extract chosen pages into one PDF."
    ) {
        OutlinedButton(
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_split_pdf_button")
        ) {
            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = uiState.splitSource?.displayName ?: "Choose Multi-Page PDF",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Split Mode Toggle
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = splitIntoSeparateFiles,
                onClick = { splitIntoSeparateFiles = true },
                label = { Text("1 File / Page", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("split_mode_individual")
            )
            FilterChip(
                selected = !splitIntoSeparateFiles,
                onClick = { splitIntoSeparateFiles = false },
                label = { Text("Single PDF", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("split_mode_combined")
            )
        }

        if (uiState.isInspectingSplit) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Rendering page thumbnails on-device...", style = MaterialTheme.typography.bodySmall)
            }
        }

        val inspection = uiState.splitInspection
        if (inspection != null) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${inspection.pageCount} pages • ${inspection.firstPageWidthPt}×${inspection.firstPageHeightPt} pt",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${uiState.splitSelectedPages.size} selected",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = rangeInput,
                    onValueChange = { rangeInput = it },
                    label = { Text("Page range (e.g. 1-3, 5)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { viewModel.applySplitRangeSpec(rangeInput) }
                ) {
                    Text("Apply")
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(inspection.thumbnails, key = { it.pageNumberOneIndexed }) { thumb ->
                    val isSelected = thumb.pageNumberOneIndexed in uiState.splitSelectedPages
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .clip(MaterialTheme.shapes.small)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                shape = MaterialTheme.shapes.small
                            )
                            .clickable { viewModel.toggleSplitPage(thumb.pageNumberOneIndexed) }
                    ) {
                        Column {
                            if (!thumb.bitmap.isRecycled) {
                                Image(
                                    bitmap = thumb.bitmap.asImageBitmap(),
                                    contentDescription = "Page ${thumb.pageNumberOneIndexed}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.75f)
                                        .background(Color.White)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    )
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "P.${thumb.pageNumberOneIndexed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (splitIntoSeparateFiles) {
                        viewModel.runSplitIntoIndividualFiles()
                    } else {
                        viewModel.runSplitPdf()
                    }
                },
                enabled = uiState.splitSelectedPages.isNotEmpty() && uiState.processingState !is ProcessingUiState.Running,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("execute_split_pdf_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (splitIntoSeparateFiles) {
                        "Split into ${uiState.splitSelectedPages.size} Individual PDF File(s)"
                    } else {
                        "Extract ${uiState.splitSelectedPages.size} Page(s) into One PDF"
                    }
                )
            }

            // PDF Studio -> PixelForge Photo Studio Bridge (Workflows A, B, and E)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoFilter,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Edit in PixelForge Photo Studio",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Open a rendered page or embedded raster image in Photo Studio. Returning an edited page always creates a new PDF copy.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val firstSelectedPage = uiState.splitSelectedPages.minOrNull() ?: 1
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                viewModel.preparePdfPageForPhotoStudio(firstSelectedPage) { file, name, ctx ->
                                    onTransferAction(
                                        StudioTransferAction.OpenImageInPhotoStudio(
                                            imageFile = file,
                                            displayName = name,
                                            pdfReturnContext = ctx
                                        )
                                    )
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bridge_edit_pdf_page_in_photo_btn")
                        ) {
                            Icon(Icons.Outlined.PhotoFilter, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Edit Page $firstSelectedPage", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = { viewModel.extractEmbeddedImagesFromSplitPdf() },
                            enabled = !uiState.isExtractingPdfImages,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bridge_extract_pdf_images_btn")
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (uiState.isExtractingPdfImages) "Scanning..." else "Extract Images",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (uiState.extractedPdfImages.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Embedded Images (${uiState.extractedPdfImages.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            uiState.extractedPdfImages.forEach { img ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Page ${img.pageNumber} • Image #${img.index}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "${img.width}×${img.height}px • ${formatByteSize(img.sizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onTransferAction(
                                                    StudioTransferAction.OpenImageInPhotoStudio(
                                                        imageFile = img.file,
                                                        displayName = "pdf_p${img.pageNumber}_img_${img.index}.png",
                                                        pdfReturnContext = null
                                                    )
                                                )
                                            },
                                            modifier = Modifier.testTag("open_embedded_img_${img.index}_btn")
                                        ) {
                                            Text("Open in Photo Studio", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Individual Split PDF Files Result List
        val splitResult = uiState.individualSplitResult
        if (splitResult != null) {
            val splitFolderConfig by com.example.storage.CustomExportFolderManager
                .observeConfig(context)
                .collectAsStateWithLifecycle()

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Generated Individual PDFs",
                    style = MaterialTheme.typography.titleMedium
                )
                StatChip(label = "Files", value = "${splitResult.items.size}")
            }

            com.example.ui.components.CustomExportFolderSelectorCard(
                compact = true,
                highlightCategory = com.example.storage.ExportCategory.PDF
            )

            if (splitFolderConfig.isConfigured) {
                Button(
                    onClick = { viewModel.saveSplitItemsToCustomFolder(splitResult.items) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_all_split_custom_folder_button")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save All ${splitResult.items.size} PDFs to Custom Folder")
                }
            }

            Button(
                onClick = { saveZipLauncher.launch(splitResult.zipArchiveOutput.suggestedFileName) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (splitFolderConfig.isConfigured) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    contentColor = if (splitFolderConfig.isConfigured) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondary
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("download_all_split_zip_button")
            ) {
                Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save All ${splitResult.items.size} PDFs as ZIP (${formatByteSize(splitResult.zipArchiveOutput.outputSizeBytes)})")
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                splitResult.items.forEach { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.suggestedFileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Page ${item.pageNumber} • ${formatByteSize(item.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (splitFolderConfig.isConfigured) {
                                        viewModel.saveSingleFileToCustomFolder(item.file, item.suggestedFileName)
                                    } else {
                                        pendingSaveItem = item
                                        saveIndividualPdfLauncher.launch(item.suggestedFileName)
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("save_split_page_${item.pageNumber}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = "Save ${item.suggestedFileName}",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    runCatching {
                                        val shareUri = workspaceManager.getShareableUri(item.file)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            clipData = android.content.ClipData.newRawUri(item.suggestedFileName, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(sendIntent, "Share ${item.suggestedFileName}")
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("share_split_page_${item.pageNumber}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share ${item.suggestedFileName}",
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
