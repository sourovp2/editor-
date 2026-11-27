package com.example.photostudio.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bridge.StudioTransferAction
import com.example.photostudio.export.PhotoExportFormat
import com.example.photostudio.layer.PhotoDocument
import com.example.storage.CustomExportFolderManager
import com.example.storage.ExportCategory
import com.example.ui.components.CustomExportFolderSelectorCard
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoExportDialog(
    document: PhotoDocument,
    photoViewModel: PhotoStudioViewModel,
    onTransferAction: (StudioTransferAction) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val folderConfig by CustomExportFolderManager.observeConfig(context).collectAsStateWithLifecycle()
    var selectedFormat by remember { mutableStateOf(PhotoExportFormat.PNG) }
    var quality by remember { mutableFloatStateOf(92f) }
    var preserveTransparency by remember { mutableStateOf(true) }
    var widthText by remember(document.canvasWidth) { mutableStateOf(document.canvasWidth.toString()) }
    var heightText by remember(document.canvasHeight) { mutableStateOf(document.canvasHeight.toString()) }

    val safeBase = remember(document.name) {
        document.name.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").ifBlank { "pixelforge_design" }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            val w = widthText.toIntOrNull()?.coerceIn(32, 4096) ?: document.canvasWidth
            val h = heightText.toIntOrNull()?.coerceIn(32, 4096) ?: document.canvasHeight
            photoViewModel.exportToUserUri(
                format = selectedFormat,
                quality = quality.roundToInt(),
                exportWidth = w,
                exportHeight = h,
                preserveTransparency = preserveTransparency,
                targetUri = uri
            )
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export & PDF Studio Bridge") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Export Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PhotoExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.extension.uppercase()) },
                            modifier = Modifier.testTag("export_format_${fmt.extension}")
                        )
                    }
                }
                Text(
                    text = if (selectedFormat == PhotoExportFormat.PFS) {
                        "Saves all editable layers, masks, blend modes, and adjustments inside a native .pfs project archive."
                    } else {
                        "Flattened raster image (${selectedFormat.label}). Keep your editable layers by saving the project or exporting .pfs."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (selectedFormat != PhotoExportFormat.PFS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = widthText,
                            onValueChange = { widthText = it.filter { c -> c.isDigit() } },
                            label = { Text("Width px") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { heightText = it.filter { c -> c.isDigit() } },
                            label = { Text("Height px") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (selectedFormat.supportsQuality) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Compression Quality", style = MaterialTheme.typography.labelMedium)
                            Text("${quality.roundToInt()}%", fontWeight = FontWeight.Bold)
                        }
                        Slider(value = quality, onValueChange = { quality = it }, valueRange = 30f..100f)
                    }
                }

                if (selectedFormat.supportsTransparency && selectedFormat != PhotoExportFormat.PFS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Preserve Alpha Transparency", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = preserveTransparency, onCheckedChange = { preserveTransparency = it })
                    }
                }

                if (selectedFormat != PhotoExportFormat.PFS) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_clean_exif_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GppGood,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Privacy-Clean Export: Zero EXIF, GPS, or camera tags written.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                CustomExportFolderSelectorCard(
                    compact = true,
                    highlightCategory = ExportCategory.PHOTO
                )

                if (folderConfig.isConfigured) {
                    Button(
                        onClick = {
                            val w = widthText.toIntOrNull()?.coerceIn(32, 4096) ?: document.canvasWidth
                            val h = heightText.toIntOrNull()?.coerceIn(32, 4096) ?: document.canvasHeight
                            photoViewModel.exportToCustomFolder(
                                format = selectedFormat,
                                quality = quality.roundToInt(),
                                exportWidth = w,
                                exportHeight = h,
                                preserveTransparency = preserveTransparency,
                                suggestedFileName = "${safeBase}.${selectedFormat.extension}"
                            )
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("photo_export_save_custom_folder_btn")
                    ) {
                        Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save to Custom Folder")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { saveLauncher.launch("${safeBase}.${selectedFormat.extension}") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_export_save_device_btn")
                    ) {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (folderConfig.isConfigured) "Save As..." else "Save File")
                    }
                    OutlinedButton(
                        onClick = {
                            val w = widthText.toIntOrNull()?.coerceIn(32, 4096) ?: document.canvasWidth
                            val h = heightText.toIntOrNull()?.coerceIn(32, 4096) ?: document.canvasHeight
                            photoViewModel.exportToTempFile(
                                format = selectedFormat,
                                quality = quality.roundToInt(),
                                exportWidth = w,
                                exportHeight = h,
                                preserveTransparency = preserveTransparency
                            ) { _, shareUri, fileName ->
                                runCatching {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = selectedFormat.mimeType
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        clipData = android.content.ClipData.newRawUri(fileName, shareUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share $fileName"))
                                }
                            }
                        },
                        modifier = Modifier.testTag("photo_export_share_btn")
                    ) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }

                HorizontalDivider()

                // PDF Studio Integration Workflows C, D, and E
                Text(
                    text = "Send to PDF Studio",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary
                )

                val pdfReturn = document.pdfReturnContext
                if (pdfReturn != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Opened from ${pdfReturn.sourcePdfDisplayName} (Page ${pdfReturn.pageNumberOneIndexed})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Original PDF will NOT be overwritten. Exports a brand-new PDF copy with this edited flattened page.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    photoViewModel.exportToTempFile(
                                        format = PhotoExportFormat.PNG,
                                        quality = 100,
                                        exportWidth = document.canvasWidth,
                                        exportHeight = document.canvasHeight,
                                        preserveTransparency = false
                                    ) { file, _, _ ->
                                        onTransferAction(
                                            StudioTransferAction.ApplyEditedPageToNewPdfCopy(
                                                editedImageFile = file,
                                                returnContext = pdfReturn,
                                                replaceTargetPage = true
                                            )
                                        )
                                        onDismiss()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bridge_replace_pdf_page_btn")
                            ) {
                                Icon(Icons.Outlined.PictureAsPdf, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Replace Page ${pdfReturn.pageNumberOneIndexed} in New PDF Copy")
                            }
                            OutlinedButton(
                                onClick = {
                                    photoViewModel.exportToTempFile(
                                        format = PhotoExportFormat.PNG,
                                        quality = 100,
                                        exportWidth = document.canvasWidth,
                                        exportHeight = document.canvasHeight,
                                        preserveTransparency = false
                                    ) { file, _, _ ->
                                        onTransferAction(
                                            StudioTransferAction.ApplyEditedPageToNewPdfCopy(
                                                editedImageFile = file,
                                                returnContext = pdfReturn,
                                                replaceTargetPage = false
                                            )
                                        )
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bridge_insert_after_pdf_page_btn")
                            ) {
                                Text("Insert After Page ${pdfReturn.pageNumberOneIndexed} in New Copy")
                            }
                        }
                    }
                }

                // Workflow C: Insert exported image into PDF Studio Images-to-PDF queue
                OutlinedButton(
                    onClick = {
                        photoViewModel.exportToTempFile(
                            format = PhotoExportFormat.PNG,
                            quality = 100,
                            exportWidth = document.canvasWidth,
                            exportHeight = document.canvasHeight,
                            preserveTransparency = preserveTransparency
                        ) { file, _, fileName ->
                            onTransferAction(
                                StudioTransferAction.InsertImageIntoPdfStudio(
                                    imageFile = file,
                                    displayName = fileName
                                )
                            )
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_insert_into_pdf_studio_btn")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Insert Image into PDF Studio Queue")
                }

                // Workflow D: Immediately create a new PDF from this PNG design
                Button(
                    onClick = {
                        photoViewModel.exportToTempFile(
                            format = PhotoExportFormat.PNG,
                            quality = 100,
                            exportWidth = document.canvasWidth,
                            exportHeight = document.canvasHeight,
                            preserveTransparency = false
                        ) { file, _, fileName ->
                            onTransferAction(
                                StudioTransferAction.CreateNewPdfFromPhotoImage(
                                    imageFile = file,
                                    displayName = fileName
                                )
                            )
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_create_new_pdf_btn")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create New PDF from Design")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
