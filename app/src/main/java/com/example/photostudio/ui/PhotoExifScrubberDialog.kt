package com.example.photostudio.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.photostudio.export.PhotoExifReport

@Composable
fun PhotoExifScrubberDialog(
    sourceUri: Uri,
    report: PhotoExifReport,
    onSaveScrubbedCopy: (sourceUri: Uri, targetUri: Uri) -> Unit,
    onOpenCleanInEditor: (sourceUri: Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val cleanBase = report.fileName.substringBeforeLast('.')
        .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        .ifBlank { "photo" }

    val saveCleanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { targetUri ->
        if (targetUri != null) {
            onSaveScrubbedCopy(sourceUri, targetUri)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (report.hasSensitiveMetadata) Icons.Outlined.WarningAmber else Icons.Outlined.GppGood,
                    contentDescription = null,
                    tint = if (report.hasGpsLocation) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                )
                Text("Photo EXIF Privacy Inspector")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Privacy Status Banner
                val bannerContainer = when {
                    report.hasGpsLocation -> MaterialTheme.colorScheme.errorContainer
                    report.hasSensitiveMetadata -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
                val bannerContent = when {
                    report.hasGpsLocation -> MaterialTheme.colorScheme.onErrorContainer
                    report.hasSensitiveMetadata -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                }
                Surface(
                    color = bannerContainer,
                    contentColor = bannerContent,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exif_status_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when {
                                report.hasGpsLocation -> "GPS Location & EXIF Metadata Found"
                                report.hasSensitiveMetadata -> "${report.detectedIdentifyingTags} Camera / EXIF Tags Detected"
                                else -> "Clean Photo — No Sensitive EXIF Found"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                report.hasGpsLocation -> "This image contains exact GPS coordinates (${report.formattedGps()}). Scrub before sharing publicly."
                                report.hasSensitiveMetadata -> "Hidden device, timestamp, or editing tags are embedded in this image."
                                else -> "No GPS coordinates or camera identifiers were detected in this photo."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // File & Dimensions
                ExifInfoRow("File Name", report.fileName)
                ExifInfoRow("Dimensions", "${report.width} × ${report.height} px")
                ExifInfoRow("Orientation", report.orientationLabel)

                HorizontalDivider()

                // GPS Row Highlight
                report.formattedGps()?.let { gps ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text("Embedded GPS Coordinates", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                Text(gps, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                ExifInfoRow("Camera Make", report.cameraMake ?: "Not present")
                ExifInfoRow("Camera Model", report.cameraModel ?: "Not present")
                ExifInfoRow("Captured Date", report.dateTimeOriginal ?: "Not present")
                ExifInfoRow(
                    "Exposure / Lens",
                    listOfNotNull(report.fNumber, report.exposureTime?.let { "${it}s" }, report.isoSpeed, report.focalLength)
                        .joinToString(" • ")
                        .ifBlank { "Not present" }
                )
                ExifInfoRow("Software Tag", report.software ?: "Not present")

                HorizontalDivider()

                Button(
                    onClick = { saveCleanLauncher.launch("${cleanBase}_clean.jpg") },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exif_save_scrubbed_btn")
                ) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scrub All EXIF & Save Clean Copy")
                }

                OutlinedButton(
                    onClick = {
                        onOpenCleanInEditor(sourceUri)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exif_open_clean_editor_btn")
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Clean Copy in Photo Editor")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ExifInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}
