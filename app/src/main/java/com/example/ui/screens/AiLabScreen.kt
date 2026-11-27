package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiDocumentSummary
import com.example.data.EphemeralWorkspaceManager
import com.example.data.formatByteSize
import com.example.ui.components.ErrorBanner
import com.example.ui.components.ModePillBadge
import com.example.ui.components.ProcessedOutputCard
import com.example.ui.icons.StudioIcons
import com.example.ui.theme.JetBrainsMono
import com.example.viewmodel.AiOperationType
import com.example.viewmodel.AiUiState
import com.example.viewmodel.WorkspaceUiState
import com.example.viewmodel.WorkspaceViewModel

@Composable
fun AiLabScreen(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    workspaceManager: EphemeralWorkspaceManager,
    modifier: Modifier = Modifier
) {
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importAiSourceDocument(uri)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importAiSourceDocument(uri)
    }

    var qaInput by remember { mutableStateOf("") }
    var rewriteInstruction by remember { mutableStateOf("Translate cleanly to Spanish preserving structure") }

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
                    text = "Smart AI Lab",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ModePillBadge(isCloudAi = true)
            }
        }

        // Transparent External Processing Disclosure Banner
        item {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = "Explicit consent is requested before any document content is sent to Smart AI. Sessions live strictly in RAM and are wiped when cleared.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Document Selector Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Upload PDF or Document for Smart AI",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { docPicker.launch(arrayOf("application/pdf")) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("ai_upload_pdf_button")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("PDF", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                docPicker.launch(
                                    arrayOf(
                                        "text/plain",
                                        "text/markdown",
                                        "text/csv",
                                        "application/json"
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_pick_document_button")
                        ) {
                            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Text", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_pick_photo_button")
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Photo", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    val source = uiState.aiSourceFile
                    if (source != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = source.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${source.kind.label} • ${formatByteSize(source.sizeBytes)} • Validated locally",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Operation Selector Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AiOperationType.entries) { op ->
                    val chipIcon = when (op) {
                        AiOperationType.SUMMARIZE -> StudioIcons.AiSummarize
                        AiOperationType.QA -> StudioIcons.AiQa
                        AiOperationType.TRANSLATE_REWRITE -> StudioIcons.AiTranslate
                        AiOperationType.EXTRACT_CSV -> StudioIcons.AiExtractCsv
                    }
                    FilterChip(
                        selected = uiState.selectedAiOperation == op,
                        onClick = { viewModel.selectAiOperation(op) },
                        leadingIcon = {
                            Icon(
                                imageVector = chipIcon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(op.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.testTag("ai_op_tab_${op.name.lowercase()}")
                    )
                }
            }
        }

        // Active AI Operation Controls
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = uiState.selectedAiOperation.label,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = uiState.selectedAiOperation.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val isBusy = uiState.aiUiState is AiUiState.Loading ||
                        (uiState.aiUiState is AiUiState.StreamingText && !uiState.aiUiState.isComplete)

                    when (uiState.selectedAiOperation) {
                        AiOperationType.SUMMARIZE -> {
                            Button(
                                onClick = {
                                    viewModel.requestAiOperationConsent(AiOperationType.SUMMARIZE)
                                },
                                enabled = uiState.aiSourceFile != null && !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_run_summarize_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Analyze & Summarize with Smart AI")
                            }
                        }

                        AiOperationType.QA -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf(
                                        "What are the key dates & deadlines?",
                                        "List all monetary amounts or fees.",
                                        "Are there any risks or obligations?"
                                    )
                                ) { suggestion ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { qaInput = suggestion },
                                        label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = qaInput,
                                    onValueChange = { qaInput = it },
                                    label = { Text("Ask a question about this document") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_qa_input")
                                )
                                Button(
                                    onClick = {
                                        val q = qaInput.trim()
                                        if (q.isNotEmpty()) {
                                            viewModel.requestAiOperationConsent(AiOperationType.QA, q)
                                            qaInput = ""
                                        }
                                    },
                                    enabled = uiState.aiSourceFile != null && qaInput.isNotBlank() && !isBusy,
                                    contentPadding = PaddingValues(0.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                    modifier = Modifier
                                        .size(52.dp)
                                        .testTag("ai_send_qa_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Ask Smart AI",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        AiOperationType.TRANSLATE_REWRITE -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf(
                                        "Translate cleanly to Spanish preserving structure",
                                        "Translate cleanly to French preserving structure",
                                        "Translate cleanly to German preserving structure",
                                        "Rewrite as a concise executive brief in English",
                                        "Simplify into plain, everyday language"
                                    )
                                ) { preset ->
                                    FilterChip(
                                        selected = rewriteInstruction == preset,
                                        onClick = { rewriteInstruction = preset },
                                        label = { Text(preset.take(28), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = rewriteInstruction,
                                onValueChange = { rewriteInstruction = it },
                                label = { Text("Translation / Rewrite Instruction") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    viewModel.requestAiOperationConsent(
                                        AiOperationType.TRANSLATE_REWRITE,
                                        rewriteInstruction
                                    )
                                },
                                enabled = uiState.aiSourceFile != null && rewriteInstruction.isNotBlank() && !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_run_translate_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Transform Document with Smart AI")
                            }
                        }

                        AiOperationType.EXTRACT_CSV -> {
                            Button(
                                onClick = {
                                    viewModel.requestAiOperationConsent(AiOperationType.EXTRACT_CSV)
                                },
                                enabled = uiState.aiSourceFile != null && !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_run_csv_button")
                            ) {
                                Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Extract Structured CSV with Smart AI")
                            }
                        }
                    }
                }
            }
        }

        // Ephemeral Q&A History (RAM-only)
        if (uiState.selectedAiOperation == AiOperationType.QA && uiState.qaHistory.isNotEmpty()) {
            items(uiState.qaHistory) { turn ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Q: ${turn.question}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = turn.answer.ifBlank { "Thinking..." },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // AI Result State
        item {
            when (val aiState = uiState.aiUiState) {
                AiUiState.Idle -> Unit
                is AiUiState.Loading -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text(text = aiState.status, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is AiUiState.Error -> {
                    ErrorBanner(message = aiState.message)
                }
                is AiUiState.SummaryReady -> {
                    AiSummaryResultCard(
                        summary = aiState.summary,
                        onExportPdf = {
                            val formatted = buildSummaryExportText(aiState.summary)
                            viewModel.prepareAiTextExport(
                                title = aiState.summary.title,
                                contentText = formatted,
                                asPdf = true
                            )
                        },
                        onExportTxt = {
                            val formatted = buildSummaryExportText(aiState.summary)
                            viewModel.prepareAiTextExport(
                                title = aiState.summary.title,
                                contentText = formatted,
                                asPdf = false,
                                extension = "txt",
                                mimeType = "text/plain"
                            )
                        }
                    )
                }
                is AiUiState.StreamingText -> {
                    if (aiState.outputKind != AiOperationType.QA) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (aiState.outputKind == AiOperationType.EXTRACT_CSV) {
                                            "Extracted CSV Data"
                                        } else {
                                            "Transformed Document"
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    if (!aiState.isComplete) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MaterialTheme.colorScheme.surfaceContainer,
                                            shape = MaterialTheme.shapes.small
                                        )
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = aiState.text,
                                        style = if (aiState.outputKind == AiOperationType.EXTRACT_CSV) {
                                            MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                                        } else {
                                            MaterialTheme.typography.bodyMedium
                                        }
                                    )
                                }

                                if (aiState.isComplete && aiState.text.isNotBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (aiState.outputKind == AiOperationType.EXTRACT_CSV) {
                                            Button(
                                                onClick = {
                                                    viewModel.prepareAiTextExport(
                                                        title = "extracted_table",
                                                        contentText = aiState.text,
                                                        asPdf = false,
                                                        extension = "csv",
                                                        mimeType = "text/csv"
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("prepare_ai_csv_download_button")
                                            ) {
                                                Text("Prepare .CSV Download")
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    val base = uiState.aiSourceFile?.displayName?.substringBeforeLast('.') ?: "ai_document"
                                                    viewModel.prepareAiTextExport(
                                                        title = "${base}_transformed",
                                                        contentText = aiState.text,
                                                        asPdf = true
                                                    )
                                                },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Export PDF", maxLines = 1, softWrap = false)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val base = uiState.aiSourceFile?.displayName?.substringBeforeLast('.') ?: "ai_document"
                                                    viewModel.prepareAiTextExport(
                                                        title = "${base}_transformed",
                                                        contentText = aiState.text,
                                                        asPdf = false,
                                                        extension = "txt",
                                                        mimeType = "text/plain"
                                                    )
                                                },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Export TXT", maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Downloadable file card for AI output when prepared
        if (uiState.aiExportableOutput != null) {
            item {
                ProcessedOutputCard(
                    output = uiState.aiExportableOutput,
                    workspaceManager = workspaceManager,
                    onSaveToUri = { uri -> viewModel.saveOutputToUserUri(uiState.aiExportableOutput, uri) },
                    onSaveToCustomFolder = { viewModel.saveOutputToCustomFolder(uiState.aiExportableOutput) },
                    onShredOutput = { viewModel.shredWorkspace() }
                )
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun AiSummaryResultCard(
    summary: AiDocumentSummary,
    onExportPdf: () -> Unit,
    onExportTxt: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = summary.documentType.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "${summary.readingTimeMinutes} min read",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(text = summary.title, style = MaterialTheme.typography.titleLarge)

            Text(
                text = summary.executiveSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (summary.keyPoints.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Key Insights", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.keyPoints.forEach { point ->
                        Text(
                            text = "• $point",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (summary.actionItems.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Action Items", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.actionItems.forEach { item ->
                        Text(
                            text = "→ $item",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onExportPdf,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_summary_pdf_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export PDF", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onExportTxt,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export TXT", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun buildSummaryExportText(summary: AiDocumentSummary): String = buildString {
    appendLine(summary.title)
    appendLine("Category: ${summary.documentType} | Est. Reading Time: ${summary.readingTimeMinutes} min")
    appendLine()
    appendLine("EXECUTIVE SUMMARY")
    appendLine(summary.executiveSummary)
    if (summary.keyPoints.isNotEmpty()) {
        appendLine()
        appendLine("KEY INSIGHTS")
        summary.keyPoints.forEach { appendLine("- $it") }
    }
    if (summary.actionItems.isNotEmpty()) {
        appendLine()
        appendLine("ACTION ITEMS")
        summary.actionItems.forEach { appendLine("* $it") }
    }
}
