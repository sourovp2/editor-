package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiDocumentSummary
import com.example.ai.GeminiDocumentService
import com.example.data.EphemeralFile
import com.example.data.EphemeralWorkspaceManager
import com.example.data.ImportResult
import com.example.data.PrivacyPreferences
import com.example.data.ThemePreference
import com.example.data.ValidatedFileKind
import com.example.data.formatByteSize
import com.example.photostudio.layer.PdfPageReturnContext
import com.example.processing.DocumentProcessor
import com.example.processing.ExtractedPdfImage
import com.example.processing.ImageExportFormat
import com.example.processing.PageSizeMode
import com.example.processing.PdfInspectionResult
import com.example.processing.PdfMetadataReport
import com.example.processing.PdfTextExtractionResult
import com.example.processing.ProcessedOutput
import com.example.processing.SplitIntoIndividualFilesResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class LocalToolId(
    val title: String,
    val shortTitle: String,
    val subtitle: String
) {
    EXTRACT_TEXT("Extract PDF Text", "Extract", "Read & copy PDF text locally — zero AI"),
    PDF_METADATA("PDF Metadata", "Metadata", "Inspect & scrub author, dates & software"),
    SPLIT_PDF("Split PDF Pages", "Split", "Split into individual PDF files or ranges"),
    MERGE_PDF("Merge PDFs", "Merge", "Combine multiple PDFs in custom order"),
    IMAGES_TO_PDF("Images to PDF", "Img→PDF", "Turn photos into A4, Letter, or Fit PDF"),
    PDF_TO_IMAGES("PDF to Images", "PDF→Img", "Render pages to PNG/JPG or ZIP archive"),
    COMPRESS_WATERMARK("Compress & Stamp", "Optimize", "Reduce size & stamp diagonal watermark"),
    TEXT_TO_PDF("Text / MD to PDF", "Text→PDF", "Typeset notes, Markdown, or CSV to PDF")
}

enum class AiOperationType(val label: String, val description: String) {
    SUMMARIZE("Summary & Insights", "Structured executive brief, key points & action items"),
    QA("Document Q&A", "Ask targeted questions grounded strictly in this document"),
    TRANSLATE_REWRITE("Translate & Rewrite", "Translate language or simplify tone & export as PDF/TXT"),
    EXTRACT_CSV("Extract CSV Table", "Pull tables, receipts, or fields into a downloadable CSV")
}

sealed interface ProcessingUiState {
    data object Idle : ProcessingUiState
    data class Running(val progress: Float, val status: String) : ProcessingUiState
    data class Success(val output: ProcessedOutput) : ProcessingUiState
    data class Error(val message: String) : ProcessingUiState
}

data class EphemeralQaTurn(
    val question: String,
    val answer: String,
    val isStreaming: Boolean = false
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data class Loading(val status: String) : AiUiState
    data class SummaryReady(val summary: AiDocumentSummary) : AiUiState
    data class StreamingText(val text: String, val isComplete: Boolean, val outputKind: AiOperationType) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class PendingAiConsent(
    val operation: AiOperationType,
    val sourceFile: EphemeralFile,
    val userPromptOrInstruction: String,
    val payloadDisclosure: String
)

data class WorkspaceUiState(
    val selectedLocalTool: LocalToolId = LocalToolId.EXTRACT_TEXT,
    val selectedAiOperation: AiOperationType = AiOperationType.SUMMARIZE,
    val retentionMinutes: Int = PrivacyPreferences.DEFAULT_RETENTION_MINUTES,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val workspaceFileCount: Int = 0,
    val workspaceTotalBytes: Long = 0L,
    val workspaceDiskFiles: List<File> = emptyList(),
    val secondsUntilAutoWipe: Int? = null,
    // On-device PDF text extraction state (RAM only)
    val extractTextSource: EphemeralFile? = null,
    val extractedPdfText: PdfTextExtractionResult? = null,
    val isExtractingText: Boolean = false,
    val extractTextProgress: Float = 0f,
    val extractTextStatus: String = "",
    val extractTextError: String? = null,
    // Hidden PDF metadata inspector state (RAM only)
    val metadataSource: EphemeralFile? = null,
    val metadataReport: PdfMetadataReport? = null,
    val isInspectingMetadata: Boolean = false,
    val metadataError: String? = null,
    // Merge PDF queue
    val mergeQueue: List<EphemeralFile> = emptyList(),
    // Split PDF state
    val splitSource: EphemeralFile? = null,
    val splitInspection: PdfInspectionResult? = null,
    val splitSelectedPages: Set<Int> = emptySet(),
    val isInspectingSplit: Boolean = false,
    val individualSplitResult: SplitIntoIndividualFilesResult? = null,
    val extractedPdfImages: List<ExtractedPdfImage> = emptyList(),
    val isExtractingPdfImages: Boolean = false,
    // Images to PDF queue
    val imageQueue: List<EphemeralFile> = emptyList(),
    // PDF to Images source
    val pdfToImgSource: EphemeralFile? = null,
    val pdfToImgPageCount: Int? = null,
    // Compress & Watermark source
    val compressSource: EphemeralFile? = null,
    val compressPageCount: Int? = null,
    // Text to PDF editor
    val textTitle: String = "",
    val textBody: String = "",
    val importedTextFileName: String? = null,
    // Shared local processing result
    val processingState: ProcessingUiState = ProcessingUiState.Idle,
    // AI Lab ephemeral state (RAM only — never persisted)
    val aiSourceFile: EphemeralFile? = null,
    val pendingAiConsent: PendingAiConsent? = null,
    val aiUiState: AiUiState = AiUiState.Idle,
    val qaHistory: List<EphemeralQaTurn> = emptyList(),
    val aiExportableOutput: ProcessedOutput? = null
)

class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {

    val workspaceManager = EphemeralWorkspaceManager(application.applicationContext)
    private val preferences = PrivacyPreferences(application.applicationContext)
    private val processor = DocumentProcessor()
    private val geminiService = GeminiDocumentService()

    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var activeProcessingJob: Job? = null
    private var activeAiJob: Job? = null
    private var lastWorkspaceActivityMillis: Long = 0L

    init {
        observePreferences()
        refreshWorkspaceStats()
        startAutoWipeTicker()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferences.retentionMinutesFlow.collect { minutes ->
                _uiState.update { it.copy(retentionMinutes = minutes) }
                sweepIfExpired()
            }
        }
        viewModelScope.launch {
            preferences.themePreferenceFlow.collect { theme ->
                _uiState.update { it.copy(themePreference = theme) }
            }
        }
    }

    private fun startAutoWipeTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val state = _uiState.value
                val retentionMin = state.retentionMinutes
                val hasTempFiles = state.workspaceFileCount > 0 || state.aiSourceFile != null || state.qaHistory.isNotEmpty()
                if (!hasTempFiles || retentionMin <= 0 || lastWorkspaceActivityMillis == 0L) {
                    if (state.secondsUntilAutoWipe != null) {
                        _uiState.update { it.copy(secondsUntilAutoWipe = null) }
                    }
                    continue
                }
                val expiryAt = lastWorkspaceActivityMillis + (retentionMin * 60_000L)
                val remainingSec = ((expiryAt - System.currentTimeMillis()) / 1_000L).toInt()
                if (remainingSec <= 0) {
                    shredWorkspace(automatic = true)
                } else {
                    _uiState.update { it.copy(secondsUntilAutoWipe = remainingSec) }
                }
            }
        }
    }

    fun sweepIfExpired() {
        viewModelScope.launch {
            val minutes = _uiState.value.retentionMinutes
            val report = workspaceManager.sweepExpiredFiles(minutes)
            if (report.filesDeleted > 0) {
                pruneMissingReferences()
                _events.tryEmit("Auto-cleared ${report.filesDeleted} expired temporary file(s).")
            }
            refreshWorkspaceStats()
        }
    }

    fun onAppBackgrounded() {
        if (_uiState.value.retentionMinutes == PrivacyPreferences.RETENTION_ON_EXIT) {
            shredWorkspace(automatic = true)
        }
    }

    fun selectLocalTool(tool: LocalToolId) {
        _uiState.update {
            it.copy(
                selectedLocalTool = tool,
                processingState = ProcessingUiState.Idle
            )
        }
    }

    fun selectAiOperation(operation: AiOperationType) {
        _uiState.update {
            it.copy(
                selectedAiOperation = operation,
                aiUiState = if (operation == AiOperationType.QA) it.aiUiState else AiUiState.Idle
            )
        }
    }

    fun setRetentionMinutes(minutes: Int) {
        viewModelScope.launch {
            preferences.setRetentionMinutes(minutes)
            if (lastWorkspaceActivityMillis > 0L) {
                touchWorkspaceActivity()
            }
            val label = if (minutes == 0) "Clear immediately on app exit" else "Auto-wipe after $minutes minutes"
            _events.tryEmit("Retention updated: $label")
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            preferences.setThemePreference(preference)
        }
    }

    // region Local Imports & Tool Actions

    fun importPdfForTextExtraction(uri: Uri) {
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.PDF))) {
                is ImportResult.Invalid -> _events.tryEmit(result.reason)
                is ImportResult.Success -> {
                    touchWorkspaceActivity()
                    _uiState.update {
                        it.copy(
                            extractTextSource = result.file,
                            extractedPdfText = null,
                            isExtractingText = true,
                            extractTextProgress = 0.05f,
                            extractTextStatus = "Validating PDF structure locally...",
                            extractTextError = null,
                            processingState = ProcessingUiState.Idle
                        )
                    }
                    refreshWorkspaceStats()
                    try {
                        val extracted = processor.extractPdfText(
                            context = getApplication(),
                            file = result.file.file,
                            displayName = result.file.displayName
                        ) { progress, status ->
                            _uiState.update {
                                it.copy(
                                    extractTextProgress = progress,
                                    extractTextStatus = status
                                )
                            }
                        }
                        touchWorkspaceActivity()
                        _uiState.update {
                            it.copy(
                                extractedPdfText = extracted,
                                isExtractingText = false,
                                extractTextProgress = 1f,
                                extractTextStatus = "",
                                extractTextError = null
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                isExtractingText = false,
                                extractTextError = e.localizedMessage ?: "Failed to extract text from PDF."
                            )
                        }
                    }
                }
            }
        }
    }

    fun exportExtractedTextAsTxt() {
        val extracted = _uiState.value.extractedPdfText ?: return
        if (!extracted.hasSelectableText) {
            _events.tryEmit("No selectable text available to export.")
            return
        }
        viewModelScope.launch {
            try {
                val baseName = extracted.fileName.substringBeforeLast('.')
                val outFile = workspaceManager.createTempExportFile("${baseName}_text", "txt")
                outFile.writeText(extracted.fullText, Charsets.UTF_8)
                val output = ProcessedOutput(
                    suggestedFileName = "${baseName}_extracted.txt",
                    mimeType = "text/plain",
                    file = outFile,
                    outputSizeBytes = outFile.length(),
                    inputSizeBytes = _uiState.value.extractTextSource?.sizeBytes ?: 0L,
                    pageCount = extracted.pageCount,
                    summaryNote = "Extracted ${extracted.wordCount} words across ${extracted.pageCount} page(s) offline."
                )
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Failed to prepare TXT export.")
            }
        }
    }

    fun notifyMessage(message: String) {
        _events.tryEmit(message)
    }

    fun importPdfForMetadata(uri: Uri) {
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.PDF))) {
                is ImportResult.Invalid -> _events.tryEmit(result.reason)
                is ImportResult.Success -> {
                    touchWorkspaceActivity()
                    _uiState.update {
                        it.copy(
                            metadataSource = result.file,
                            metadataReport = null,
                            isInspectingMetadata = true,
                            metadataError = null,
                            processingState = ProcessingUiState.Idle
                        )
                    }
                    refreshWorkspaceStats()
                    try {
                        val report = processor.parsePdfMetadata(
                            context = getApplication(),
                            file = result.file.file,
                            displayName = result.file.displayName
                        )
                        _uiState.update {
                            it.copy(
                                metadataReport = report,
                                isInspectingMetadata = false,
                                metadataError = null
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                isInspectingMetadata = false,
                                metadataError = e.localizedMessage ?: "Failed to parse PDF metadata."
                            )
                        }
                    }
                }
            }
        }
    }

    fun runStripPdfMetadata() {
        val source = _uiState.value.metadataSource ?: return
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(processingState = ProcessingUiState.Running(0.35f, "Scrubbing hidden PDF metadata locally..."))
            }
            try {
                val baseName = source.displayName.substringBeforeLast('.')
                val outFile = workspaceManager.createTempExportFile("${baseName}_scrubbed", "pdf")
                val output = processor.stripPdfMetadata(
                    context = getApplication(),
                    inputFile = source.file,
                    baseDisplayName = source.displayName,
                    outputFile = outFile
                )
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "Metadata scrub failed."))
                }
            }
        }
    }

    fun runSplitIntoIndividualFiles() {
        val source = _uiState.value.splitSource ?: return
        val pages = _uiState.value.splitSelectedPages.sorted()
        if (pages.isEmpty()) {
            _events.tryEmit("Select at least one page to split.")
            return
        }
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    individualSplitResult = null,
                    processingState = ProcessingUiState.Running(0.05f, "Splitting PDF into individual files...")
                )
            }
            try {
                val baseName = source.displayName.substringBeforeLast('.')
                val zipFile = workspaceManager.createTempExportFile("${baseName}_split_pdfs", "zip")
                val splitResult = processor.splitPdfIntoIndividualFiles(
                    context = getApplication(),
                    inputFile = source.file,
                    baseDisplayName = source.displayName,
                    selectedPagesOneIndexed = pages,
                    outputDir = workspaceManager.exportsDir,
                    zipOutputFile = zipFile
                ) { progress, status ->
                    _uiState.update { it.copy(processingState = ProcessingUiState.Running(progress, status)) }
                }
                touchWorkspaceActivity()
                _uiState.update {
                    it.copy(
                        individualSplitResult = splitResult,
                        processingState = ProcessingUiState.Idle
                    )
                }
                refreshWorkspaceStats()
                _events.tryEmit("Split into ${splitResult.items.size} individual PDF file(s) locally.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "PDF split failed."))
                }
            }
        }
    }

    fun saveFileToUserUri(file: File, suggestedName: String, targetUri: Uri) {
        viewModelScope.launch {
            val result = workspaceManager.exportToUserUri(file, targetUri)
            result.onSuccess { written ->
                _events.tryEmit("Saved $suggestedName (${formatByteSize(written)}).")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save file.")
            }
        }
    }

    fun importMergePdfs(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<EphemeralFile>()
            val errors = mutableListOf<String>()
            uris.forEach { uri ->
                when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.PDF))) {
                    is ImportResult.Success -> added.add(result.file)
                    is ImportResult.Invalid -> errors.add(result.reason)
                }
            }
            if (added.isNotEmpty()) {
                touchWorkspaceActivity()
                _uiState.update {
                    it.copy(
                        mergeQueue = it.mergeQueue + added,
                        processingState = ProcessingUiState.Idle
                    )
                }
                refreshWorkspaceStats()
            }
            if (errors.isNotEmpty()) {
                _events.tryEmit(errors.first())
            }
        }
    }

    fun moveMergeItem(index: Int, delta: Int) {
        _uiState.update { state ->
            val target = index + delta
            if (index !in state.mergeQueue.indices || target !in state.mergeQueue.indices) return@update state
            val mutable = state.mergeQueue.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            state.copy(mergeQueue = mutable)
        }
    }

    fun removeMergeItem(id: String) {
        val target = _uiState.value.mergeQueue.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            workspaceManager.deleteSingleFile(target.file)
            _uiState.update { it.copy(mergeQueue = it.mergeQueue.filterNot { f -> f.id == id }) }
            refreshWorkspaceStats()
        }
    }

    fun runMergePdfs() {
        val queue = _uiState.value.mergeQueue
        if (queue.size < 2) {
            _events.tryEmit("Add at least 2 PDF files to merge.")
            return
        }
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(processingState = ProcessingUiState.Running(0.05f, "Preparing PDFs...")) }
            try {
                val outFile = workspaceManager.createTempExportFile("merged_document", "pdf")
                val output = processor.mergePdfs(
                    inputFiles = queue.map { it.file },
                    outputFile = outFile
                ) { progress, status ->
                    _uiState.update { it.copy(processingState = ProcessingUiState.Running(progress, status)) }
                }
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "PDF merge failed."))
                }
            }
        }
    }

    fun importSplitPdf(uri: Uri) {
        viewModelScope.launch {
            when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.PDF))) {
                is ImportResult.Invalid -> _events.tryEmit(result.reason)
                is ImportResult.Success -> {
                    recycleSplitThumbnails()
                    touchWorkspaceActivity()
                    _uiState.update {
                        it.copy(
                            splitSource = result.file,
                            splitInspection = null,
                            splitSelectedPages = emptySet(),
                            individualSplitResult = null,
                            extractedPdfImages = emptyList(),
                            isExtractingPdfImages = false,
                            isInspectingSplit = true,
                            processingState = ProcessingUiState.Idle
                        )
                    }
                    refreshWorkspaceStats()
                    try {
                        val inspection = processor.inspectPdf(result.file.file)
                        val defaultPages = (1..inspection.pageCount).toSet()
                        _uiState.update {
                            it.copy(
                                splitInspection = inspection,
                                splitSelectedPages = defaultPages,
                                isInspectingSplit = false
                            )
                        }
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                isInspectingSplit = false,
                                processingState = ProcessingUiState.Error(
                                    e.localizedMessage ?: "Could not render PDF pages."
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun toggleSplitPage(pageNumber: Int) {
        _uiState.update { state ->
            val updated = if (pageNumber in state.splitSelectedPages) {
                state.splitSelectedPages - pageNumber
            } else {
                state.splitSelectedPages + pageNumber
            }
            state.copy(splitSelectedPages = updated)
        }
    }

    fun applySplitRangeSpec(spec: String) {
        val maxPage = _uiState.value.splitInspection?.pageCount ?: return
        val parsed = processor.parsePageSelection(spec, maxPage)
        if (parsed.isEmpty()) {
            _events.tryEmit("Enter valid pages between 1 and $maxPage (e.g., 1-3, 5).")
            return
        }
        _uiState.update { it.copy(splitSelectedPages = parsed.toSet()) }
    }

    fun runSplitPdf() {
        val source = _uiState.value.splitSource ?: return
        val pages = _uiState.value.splitSelectedPages.sorted()
        if (pages.isEmpty()) {
            _events.tryEmit("Select at least one page to extract.")
            return
        }
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(processingState = ProcessingUiState.Running(0.05f, "Extracting pages...")) }
            try {
                val baseName = source.displayName.substringBeforeLast('.')
                val outFile = workspaceManager.createTempExportFile("${baseName}_extract", "pdf")
                val output = processor.splitPdf(
                    inputFile = source.file,
                    selectedPagesOneIndexed = pages,
                    outputFile = outFile
                ) { progress, status ->
                    _uiState.update { it.copy(processingState = ProcessingUiState.Running(progress, status)) }
                }
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "Page extraction failed."))
                }
            }
        }
    }

    fun importImagesForPdf(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<EphemeralFile>()
            val errors = mutableListOf<String>()
            uris.forEach { uri ->
                when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.IMAGE))) {
                    is ImportResult.Success -> added.add(result.file)
                    is ImportResult.Invalid -> errors.add(result.reason)
                }
            }
            if (added.isNotEmpty()) {
                touchWorkspaceActivity()
                _uiState.update {
                    it.copy(
                        imageQueue = it.imageQueue + added,
                        processingState = ProcessingUiState.Idle
                    )
                }
                refreshWorkspaceStats()
            }
            if (errors.isNotEmpty()) {
                _events.tryEmit(errors.first())
            }
        }
    }

    fun removeImageQueueItem(id: String) {
        val target = _uiState.value.imageQueue.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            workspaceManager.deleteSingleFile(target.file)
            _uiState.update { it.copy(imageQueue = it.imageQueue.filterNot { f -> f.id == id }) }
            refreshWorkspaceStats()
        }
    }

    fun runImagesToPdf(pageSizeMode: PageSizeMode, marginPt: Int) {
        val images = _uiState.value.imageQueue
        if (images.isEmpty()) {
            _events.tryEmit("Pick at least one photo first.")
            return
        }
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(processingState = ProcessingUiState.Running(0.05f, "Building PDF...")) }
            try {
                val outFile = workspaceManager.createTempExportFile("images_bundle", "pdf")
                val output = processor.imagesToPdf(
                    imageFiles = images.map { it.file },
                    pageSizeMode = pageSizeMode,
                    marginPt = marginPt,
                    outputFile = outFile
                ) { progress, status ->
                    _uiState.update { it.copy(processingState = ProcessingUiState.Running(progress, status)) }
                }
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "Images to PDF failed."))
                }
            }
        }
    }

    fun importPdfForImages(uri: Uri) {
        viewModelScope.launch {
            when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.PDF))) {
                is ImportResult.Invalid -> _events.tryEmit(result.reason)
                is ImportResult.Success -> {
                    touchWorkspaceActivity()
                    val count = runCatching { processor.inspectPdf(result.file.file, maxThumbnails = 1).pageCount }.getOrNull()
                    _uiState.update {
                        it.copy(
                            pdfToImgSource = result.file,
                            pdfToImgPageCount = count,
                            processingState = ProcessingUiState.Idle
                        )
                    }
                    refreshWorkspaceStats()
                }
            }
        }
    }

    fun runPdfToImages(format: ImageExportFormat, dpi: Int) {
        val source = _uiState.value.pdfToImgSource ?: return
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(processingState = ProcessingUiState.Running(0.05f, "Rendering PDF pages...")) }
            try {
                val isSingle = (_uiState.value.pdfToImgPageCount ?: 2) == 1
                val ext = if (isSingle) format.ext else "zip"
                val baseName = source.displayName.substringBeforeLast('.')
                val outFile = workspaceManager.createTempExportFile("${baseName}_pages", ext)
                val output = processor.pdfToImages(
                    inputFile = source.file,
                    format = format,
                    dpi = dpi,
                    outputFile = outFile
                ) { progress, status ->
                    _uiState.update { it.copy(processingState = ProcessingUiState.Running(progress, status)) }
                }
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "PDF to Images failed."))
                }
            }
        }
    }

    fun importPdfForCompress(uri: Uri) {
        viewModelScope.launch {
            when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.PDF))) {
                is ImportResult.Invalid -> _events.tryEmit(result.reason)
                is ImportResult.Success -> {
                    touchWorkspaceActivity()
                    val count = runCatching { processor.inspectPdf(result.file.file, maxThumbnails = 1).pageCount }.getOrNull()
                    _uiState.update {
                        it.copy(
                            compressSource = result.file,
                            compressPageCount = count,
                            processingState = ProcessingUiState.Idle
                        )
                    }
                    refreshWorkspaceStats()
                }
            }
        }
    }

    fun runCompressAndWatermark(
        jpegQuality: Int,
        scaleFactor: Float,
        watermarkText: String,
        watermarkOpacity: Float
    ) {
        val source = _uiState.value.compressSource ?: return
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(processingState = ProcessingUiState.Running(0.05f, "Optimizing PDF...")) }
            try {
                val baseName = source.displayName.substringBeforeLast('.')
                val outFile = workspaceManager.createTempExportFile("${baseName}_processed", "pdf")
                val output = processor.compressAndWatermarkPdf(
                    inputFile = source.file,
                    jpegQuality = jpegQuality,
                    scaleFactor = scaleFactor,
                    watermarkText = watermarkText,
                    watermarkOpacity = watermarkOpacity,
                    outputFile = outFile
                ) { progress, status ->
                    _uiState.update { it.copy(processingState = ProcessingUiState.Running(progress, status)) }
                }
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "PDF optimization failed."))
                }
            }
        }
    }

    fun updateTextDraft(title: String? = null, body: String? = null) {
        _uiState.update {
            it.copy(
                textTitle = title ?: it.textTitle,
                textBody = body ?: it.textBody
            )
        }
    }

    fun importTextDocumentForPdf(uri: Uri) {
        viewModelScope.launch {
            when (val result = workspaceManager.validateAndImportUri(uri, setOf(ValidatedFileKind.TEXT))) {
                is ImportResult.Invalid -> _events.tryEmit(result.reason)
                is ImportResult.Success -> {
                    touchWorkspaceActivity()
                    val text = runCatching { processor.readTextDocument(result.file.file) }.getOrElse { "" }
                    _uiState.update {
                        it.copy(
                            textTitle = result.file.displayName.substringBeforeLast('.'),
                            textBody = text,
                            importedTextFileName = result.file.displayName,
                            processingState = ProcessingUiState.Idle
                        )
                    }
                    refreshWorkspaceStats()
                }
            }
        }
    }

    fun runTextToPdf(fontSizeSp: Float, pageSizeMode: PageSizeMode) {
        val state = _uiState.value
        if (state.textBody.isBlank()) {
            _events.tryEmit("Type or import text content first.")
            return
        }
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(processingState = ProcessingUiState.Running(0.1f, "Typesetting PDF...")) }
            try {
                val outFile = workspaceManager.createTempExportFile(
                    state.textTitle.ifBlank { "notes_document" },
                    "pdf"
                )
                val output = processor.textToPdf(
                    documentTitle = state.textTitle,
                    bodyText = state.textBody,
                    fontSizeSp = fontSizeSp,
                    pageSizeMode = pageSizeMode,
                    outputFile = outFile
                ) { progress, status ->
                    _uiState.update { it.copy(processingState = ProcessingUiState.Running(progress, status)) }
                }
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "Text to PDF failed."))
                }
            }
        }
    }

    // endregion

    // region PDF <-> PixelForge Photo Studio Bridge Workflows (A, B, C, D, E)

    /** Workflow A: Extract embedded raster images from the loaded PDF so user can open any in Photo Studio. */
    fun extractEmbeddedImagesFromSplitPdf() {
        val source = _uiState.value.splitSource ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingPdfImages = true, extractedPdfImages = emptyList()) }
            try {
                val images = processor.extractEmbeddedImagesFromPdf(
                    context = getApplication(),
                    pdfFile = source.file,
                    outputDir = workspaceManager.exportsDir
                )
                touchWorkspaceActivity()
                _uiState.update { it.copy(extractedPdfImages = images, isExtractingPdfImages = false) }
                refreshWorkspaceStats()
                if (images.isEmpty()) {
                    _events.tryEmit("No embedded raster images found in this PDF. You can still open any page as an image in Photo Studio.")
                } else {
                    _events.tryEmit("Extracted ${images.size} embedded image(s). Tap any to edit in Photo Studio.")
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isExtractingPdfImages = false) }
                _events.tryEmit(e.localizedMessage ?: "Failed to extract embedded images.")
            }
        }
    }

    /** Workflows B & E: Render a specific PDF page as high-DPI flattened PNG and return it with PdfPageReturnContext. */
    fun preparePdfPageForPhotoStudio(
        pageNumberOneIndexed: Int,
        onReady: (File, String, PdfPageReturnContext) -> Unit
    ) {
        val source = _uiState.value.splitSource ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(processingState = ProcessingUiState.Running(0.4f, "Rendering PDF page $pageNumberOneIndexed for Photo Studio..."))
            }
            try {
                val cleanBase = source.displayName.substringBeforeLast('.').ifBlank { "pdf_doc" }
                val outFile = workspaceManager.createTempExportFile("${cleanBase}_p${pageNumberOneIndexed}", "png")
                processor.renderSinglePdfPageToPng(
                    pdfFile = source.file,
                    pageNumberOneIndexed = pageNumberOneIndexed,
                    outputFile = outFile,
                    dpi = 220
                )
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Idle) }
                refreshWorkspaceStats()
                val ctx = PdfPageReturnContext(
                    sourcePdfFile = source.file,
                    sourcePdfDisplayName = source.displayName,
                    pageNumberOneIndexed = pageNumberOneIndexed,
                    isFlattenedPageImage = true
                )
                onReady(outFile, "${cleanBase}_page_${pageNumberOneIndexed}.png", ctx)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "Failed to render PDF page."))
                }
            }
        }
    }

    /** Workflows C & D: Receive an exported image from Photo Studio into PDF Studio's Images-to-PDF queue or immediately generate a new PDF. */
    fun receiveImageFromPhotoStudio(
        imageFile: File,
        displayName: String,
        createPdfImmediately: Boolean
    ) {
        viewModelScope.launch {
            try {
                val copied = File(workspaceManager.importsDir, "photo_bridge_${System.currentTimeMillis()}.png")
                imageFile.copyTo(copied, overwrite = true)
                val ephemeral = EphemeralFile(
                    displayName = displayName,
                    file = copied,
                    kind = ValidatedFileKind.IMAGE,
                    mimeType = "image/png",
                    sizeBytes = copied.length()
                )
                touchWorkspaceActivity()
                _uiState.update { state ->
                    state.copy(
                        selectedLocalTool = LocalToolId.IMAGES_TO_PDF,
                        imageQueue = if (createPdfImmediately) listOf(ephemeral) else state.imageQueue + ephemeral,
                        processingState = ProcessingUiState.Idle
                    )
                }
                refreshWorkspaceStats()
                if (createPdfImmediately) {
                    runImagesToPdf(pageSizeMode = PageSizeMode.FIT_IMAGE, marginPt = 16)
                } else {
                    _events.tryEmit("Added \"$displayName\" to Images-to-PDF queue.")
                }
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Failed to import image from Photo Studio.")
            }
        }
    }

    /** Workflow E: Replace page N or insert after page N in a NEW PDF copy without overwriting the original PDF. */
    fun applyEditedPageToNewPdfCopy(
        editedImageFile: File,
        returnContext: PdfPageReturnContext,
        replaceTargetPage: Boolean
    ) {
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedLocalTool = LocalToolId.SPLIT_PDF,
                    processingState = ProcessingUiState.Running(
                        0.45f,
                        if (replaceTargetPage) {
                            "Replacing page ${returnContext.pageNumberOneIndexed} in new PDF copy..."
                        } else {
                            "Inserting edited page after page ${returnContext.pageNumberOneIndexed} in new PDF copy..."
                        }
                    )
                )
            }
            try {
                val cleanBase = returnContext.sourcePdfDisplayName.substringBeforeLast('.').ifBlank { "document" }
                val outFile = workspaceManager.createTempExportFile("${cleanBase}_edited_copy", "pdf")
                val output = processor.replaceOrInsertImagePageInPdf(
                    context = getApplication(),
                    originalPdfFile = returnContext.sourcePdfFile,
                    baseDisplayName = returnContext.sourcePdfDisplayName,
                    editedImageFile = editedImageFile,
                    targetPageOneIndexed = returnContext.pageNumberOneIndexed,
                    replacePage = replaceTargetPage,
                    outputFile = outFile
                )
                touchWorkspaceActivity()
                _uiState.update { it.copy(processingState = ProcessingUiState.Success(output)) }
                refreshWorkspaceStats()
                _events.tryEmit("Created new PDF copy with edited page. Original PDF untouched.")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(processingState = ProcessingUiState.Error(e.localizedMessage ?: "Failed to update PDF copy."))
                }
            }
        }
    }

    // endregion

    // region Optional Explicit-Consent Smart AI Lab

    fun importAiSourceDocument(uri: Uri) {
        viewModelScope.launch {
            val allowed = setOf(ValidatedFileKind.PDF, ValidatedFileKind.IMAGE, ValidatedFileKind.TEXT)
            when (val result = workspaceManager.validateAndImportUri(uri, allowed)) {
                is ImportResult.Invalid -> _events.tryEmit(result.reason)
                is ImportResult.Success -> {
                    touchWorkspaceActivity()
                    _uiState.update {
                        it.copy(
                            aiSourceFile = result.file,
                            aiUiState = AiUiState.Idle,
                            qaHistory = emptyList(),
                            aiExportableOutput = null
                        )
                    }
                    refreshWorkspaceStats()
                }
            }
        }
    }

    /**
     * Mandatory explicit consent gate before any document bytes can leave the device.
     */
    fun requestAiOperationConsent(operation: AiOperationType, userPromptOrInstruction: String = "") {
        val source = _uiState.value.aiSourceFile
        if (source == null) {
            _events.tryEmit("Select a PDF, image, or text document first.")
            return
        }
        if (operation == AiOperationType.QA && userPromptOrInstruction.isBlank()) {
            _events.tryEmit("Enter a question to ask about the document.")
            return
        }
        val disclosure = when (source.kind) {
            ValidatedFileKind.PDF ->
                "The extracted text (or up to 6 rendered page images if scanned) of PDF \"${source.displayName}\" (${formatByteSize(source.sizeBytes)}) will be transmitted over encrypted HTTPS to Smart AI for one-time processing."
            ValidatedFileKind.IMAGE ->
                "A compressed copy of image \"${source.displayName}\" (${formatByteSize(source.sizeBytes)}) will be transmitted over encrypted HTTPS to Smart AI for one-time processing."
            ValidatedFileKind.TEXT ->
                "The text content of \"${source.displayName}\" (${formatByteSize(source.sizeBytes)}) will be transmitted over encrypted HTTPS to Smart AI for one-time processing."
        }
        _uiState.update {
            it.copy(
                pendingAiConsent = PendingAiConsent(
                    operation = operation,
                    sourceFile = source,
                    userPromptOrInstruction = userPromptOrInstruction,
                    payloadDisclosure = disclosure
                )
            )
        }
    }

    fun dismissAiConsent() {
        _uiState.update { it.copy(pendingAiConsent = null) }
    }

    fun confirmAndExecutePendingAiOperation() {
        val pending = _uiState.value.pendingAiConsent ?: return
        _uiState.update { it.copy(pendingAiConsent = null) }

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            val bitmapsToRecycle = mutableListOf<Bitmap>()
            try {
                _uiState.update {
                    it.copy(
                        aiUiState = AiUiState.Loading("Preparing document payload locally..."),
                        aiExportableOutput = null
                    )
                }

                var textContent: String? = null
                var totalPageCount: Int? = null
                when (pending.sourceFile.kind) {
                    ValidatedFileKind.TEXT -> {
                        textContent = processor.readTextDocument(pending.sourceFile.file)
                    }
                    ValidatedFileKind.IMAGE -> {
                        bitmapsToRecycle.add(processor.loadBitmapForAi(pending.sourceFile.file))
                    }
                    ValidatedFileKind.PDF -> {
                        // Prefer local PDFBox text extraction across all pages; fall back to vision pages for scanned PDFs
                        val extracted = runCatching {
                            processor.extractPdfText(
                                context = getApplication(),
                                file = pending.sourceFile.file,
                                displayName = pending.sourceFile.displayName,
                                onProgress = { _, _ -> }
                            )
                        }.getOrNull()

                        if (extracted != null && extracted.hasSelectableText && extracted.fullText.length >= 40) {
                            totalPageCount = extracted.pageCount
                            textContent = if (extracted.fullText.length > 48_000) {
                                extracted.fullText.take(48_000) + "\n\n[Truncated at 48,000 chars for payload efficiency]"
                            } else {
                                extracted.fullText
                            }
                        } else {
                            val (total, pages) = processor.renderPdfPagesForAi(pending.sourceFile.file, maxPages = 6)
                            totalPageCount = total
                            bitmapsToRecycle.addAll(pages)
                        }
                    }
                }

                touchWorkspaceActivity()

                when (pending.operation) {
                    AiOperationType.SUMMARIZE -> {
                        _uiState.update { it.copy(aiUiState = AiUiState.Loading("Smart AI is analyzing your document...")) }
                        val summary = geminiService.summarizeDocument(
                            fileName = pending.sourceFile.displayName,
                            textContent = textContent,
                            pageBitmaps = bitmapsToRecycle,
                            totalPageCount = totalPageCount
                        )
                        _uiState.update { it.copy(aiUiState = AiUiState.SummaryReady(summary)) }
                    }

                    AiOperationType.QA -> {
                        val question = pending.userPromptOrInstruction.trim()
                        _uiState.update { state ->
                            state.copy(
                                aiUiState = AiUiState.StreamingText("", isComplete = false, outputKind = AiOperationType.QA),
                                qaHistory = state.qaHistory + EphemeralQaTurn(question = question, answer = "", isStreaming = true)
                            )
                        }
                        var latestAnswer = ""
                        geminiService.streamDocumentQuestion(
                            fileName = pending.sourceFile.displayName,
                            question = question,
                            textContent = textContent,
                            pageBitmaps = bitmapsToRecycle
                        ).collect { partial ->
                            latestAnswer = partial
                            _uiState.update { state ->
                                val updatedHistory = state.qaHistory.dropLast(1) + EphemeralQaTurn(
                                    question = question,
                                    answer = partial,
                                    isStreaming = true
                                )
                                state.copy(
                                    qaHistory = updatedHistory,
                                    aiUiState = AiUiState.StreamingText(partial, isComplete = false, outputKind = AiOperationType.QA)
                                )
                            }
                        }
                        _uiState.update { state ->
                            val finalized = state.qaHistory.dropLast(1) + EphemeralQaTurn(
                                question = question,
                                answer = latestAnswer,
                                isStreaming = false
                            )
                            state.copy(
                                qaHistory = finalized,
                                aiUiState = AiUiState.StreamingText(latestAnswer, isComplete = true, outputKind = AiOperationType.QA)
                            )
                        }
                    }

                    AiOperationType.TRANSLATE_REWRITE -> {
                        val instruction = pending.userPromptOrInstruction.ifBlank {
                            "Rewrite clearly in concise plain English preserving every fact."
                        }
                        _uiState.update { it.copy(aiUiState = AiUiState.Loading("Streaming Smart AI output...")) }
                        var latest = ""
                        geminiService.streamTranslateOrRewrite(
                            fileName = pending.sourceFile.displayName,
                            instruction = instruction,
                            textContent = textContent,
                            pageBitmaps = bitmapsToRecycle
                        ).collect { partial ->
                            latest = partial
                            _uiState.update {
                                it.copy(
                                    aiUiState = AiUiState.StreamingText(
                                        text = partial,
                                        isComplete = false,
                                        outputKind = AiOperationType.TRANSLATE_REWRITE
                                    )
                                )
                            }
                        }
                        _uiState.update {
                            it.copy(
                                aiUiState = AiUiState.StreamingText(
                                    text = latest,
                                    isComplete = true,
                                    outputKind = AiOperationType.TRANSLATE_REWRITE
                                )
                            )
                        }
                    }

                    AiOperationType.EXTRACT_CSV -> {
                        _uiState.update { it.copy(aiUiState = AiUiState.Loading("Extracting structured CSV rows...")) }
                        val csv = geminiService.extractCsvTable(
                            fileName = pending.sourceFile.displayName,
                            textContent = textContent,
                            pageBitmaps = bitmapsToRecycle
                        )
                        _uiState.update {
                            it.copy(
                                aiUiState = AiUiState.StreamingText(
                                    text = csv,
                                    isComplete = true,
                                    outputKind = AiOperationType.EXTRACT_CSV
                                )
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aiUiState = AiUiState.Error(
                            e.localizedMessage ?: "Smart AI processing failed."
                        )
                    )
                }
            } finally {
                bitmapsToRecycle.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun prepareAiTextExport(
        title: String,
        contentText: String,
        asPdf: Boolean,
        extension: String = "txt",
        mimeType: String = "text/plain"
    ) {
        viewModelScope.launch {
            try {
                if (asPdf) {
                    val outFile = workspaceManager.createTempExportFile(title, "pdf")
                    val output = processor.textToPdf(
                        documentTitle = title,
                        bodyText = contentText,
                        fontSizeSp = 11.5f,
                        pageSizeMode = PageSizeMode.A4,
                        outputFile = outFile,
                        onProgress = { _, _ -> }
                    )
                    touchWorkspaceActivity()
                    _uiState.update { it.copy(aiExportableOutput = output) }
                } else {
                    val outFile = workspaceManager.createTempExportFile(title, extension)
                    outFile.writeText(contentText, Charsets.UTF_8)
                    val safeSlug = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "ai_output" }
                    val output = ProcessedOutput(
                        suggestedFileName = "$safeSlug.$extension",
                        mimeType = mimeType,
                        file = outFile,
                        outputSizeBytes = outFile.length(),
                        inputSizeBytes = contentText.toByteArray().size.toLong(),
                        pageCount = 1,
                        summaryNote = "Prepared downloadable .$extension file locally."
                    )
                    touchWorkspaceActivity()
                    _uiState.update { it.copy(aiExportableOutput = output) }
                }
                refreshWorkspaceStats()
                _events.tryEmit("Downloadable file ready! Tap Save File to download.")
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Failed to prepare export file.")
            }
        }
    }

    // endregion

    // region Export & Workspace Shredding

    fun saveOutputToUserUri(output: ProcessedOutput, targetUri: Uri) {
        viewModelScope.launch {
            val result = workspaceManager.exportToUserUri(output.file, targetUri)
            result.onSuccess { written ->
                _events.tryEmit("Saved ${output.suggestedFileName} (${formatByteSize(written)}).")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save file.")
            }
        }
    }

    fun saveOutputToCustomFolder(output: ProcessedOutput) {
        viewModelScope.launch {
            val result = com.example.storage.CustomExportFolderManager.saveFileToCustomFolder(
                context = getApplication(),
                sourceFile = output.file,
                category = com.example.storage.ExportCategory.PDF,
                displayName = output.suggestedFileName,
                mimeType = output.mimeType
            )
            result.onSuccess { saved ->
                _events.tryEmit("Saved to ${saved.folderDisplayPath} (${formatByteSize(saved.bytesWritten)}).")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save to custom folder.")
            }
        }
    }

    fun saveSingleFileToCustomFolder(file: File, suggestedName: String, mimeType: String = "application/pdf") {
        viewModelScope.launch {
            val result = com.example.storage.CustomExportFolderManager.saveFileToCustomFolder(
                context = getApplication(),
                sourceFile = file,
                category = com.example.storage.ExportCategory.PDF,
                displayName = suggestedName,
                mimeType = mimeType
            )
            result.onSuccess { saved ->
                _events.tryEmit("Saved to ${saved.folderDisplayPath}.")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save to custom folder.")
            }
        }
    }

    fun saveSplitItemsToCustomFolder(items: List<com.example.processing.IndividualSplitPdfItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            var savedCount = 0
            var lastFolder = ""
            for (item in items) {
                val res = com.example.storage.CustomExportFolderManager.saveFileToCustomFolder(
                    context = getApplication(),
                    sourceFile = item.file,
                    category = com.example.storage.ExportCategory.PDF,
                    displayName = item.suggestedFileName,
                    mimeType = "application/pdf"
                )
                res.onSuccess { saved ->
                    savedCount++
                    lastFolder = saved.folderDisplayPath.substringBeforeLast('/')
                }
            }
            if (savedCount > 0) {
                _events.tryEmit("Saved $savedCount/${items.size} PDFs to $lastFolder.")
            } else {
                _events.tryEmit("Choose a custom export folder first to save all split PDFs.")
            }
        }
    }

    fun dismissProcessingResult() {
        val current = _uiState.value.processingState
        if (current is ProcessingUiState.Success) {
            viewModelScope.launch {
                workspaceManager.deleteSingleFile(current.output.file)
                _uiState.update { it.copy(processingState = ProcessingUiState.Idle) }
                refreshWorkspaceStats()
            }
        } else {
            _uiState.update { it.copy(processingState = ProcessingUiState.Idle) }
        }
    }

    fun shredWorkspace(automatic: Boolean = false) {
        activeProcessingJob?.cancel()
        activeAiJob?.cancel()
        viewModelScope.launch {
            recycleSplitThumbnails()
            val report = workspaceManager.clearAllWorkspaceFiles()
            lastWorkspaceActivityMillis = 0L
            _uiState.update { state ->
                state.copy(
                    extractTextSource = null,
                    extractedPdfText = null,
                    isExtractingText = false,
                    extractTextProgress = 0f,
                    extractTextStatus = "",
                    extractTextError = null,
                    metadataSource = null,
                    metadataReport = null,
                    isInspectingMetadata = false,
                    metadataError = null,
                    mergeQueue = emptyList(),
                    splitSource = null,
                    splitInspection = null,
                    splitSelectedPages = emptySet(),
                    isInspectingSplit = false,
                    individualSplitResult = null,
                    extractedPdfImages = emptyList(),
                    isExtractingPdfImages = false,
                    imageQueue = emptyList(),
                    pdfToImgSource = null,
                    pdfToImgPageCount = null,
                    compressSource = null,
                    compressPageCount = null,
                    textTitle = "",
                    textBody = "",
                    importedTextFileName = null,
                    processingState = ProcessingUiState.Idle,
                    aiSourceFile = null,
                    pendingAiConsent = null,
                    aiUiState = AiUiState.Idle,
                    qaHistory = emptyList(),
                    aiExportableOutput = null,
                    secondsUntilAutoWipe = null
                )
            }
            refreshWorkspaceStats()
            val prefix = if (automatic) "Auto-retention expired:" else "Workspace shredded:"
            val detail = if (report.filesDeleted > 0) {
                "$prefix deleted ${report.filesDeleted} temporary file(s) (${formatByteSize(report.bytesFreed)} freed)."
            } else {
                "$prefix memory & ephemeral workspace cleared."
            }
            _events.tryEmit(detail)
        }
    }

    fun refreshWorkspaceStats() {
        val files = workspaceManager.listAllTempFiles()
        val bytes = files.sumOf { it.length() }
        _uiState.update {
            it.copy(
                workspaceFileCount = files.size,
                workspaceTotalBytes = bytes,
                workspaceDiskFiles = files.sortedByDescending { f -> f.lastModified() }
            )
        }
    }

    private fun pruneMissingReferences() {
        _uiState.update { state ->
            state.copy(
                extractTextSource = state.extractTextSource?.takeIf { it.file.exists() },
                metadataSource = state.metadataSource?.takeIf { it.file.exists() },
                mergeQueue = state.mergeQueue.filter { it.file.exists() },
                imageQueue = state.imageQueue.filter { it.file.exists() },
                splitSource = state.splitSource?.takeIf { it.file.exists() },
                pdfToImgSource = state.pdfToImgSource?.takeIf { it.file.exists() },
                compressSource = state.compressSource?.takeIf { it.file.exists() },
                aiSourceFile = state.aiSourceFile?.takeIf { it.file.exists() }
            )
        }
    }

    private fun touchWorkspaceActivity() {
        lastWorkspaceActivityMillis = System.currentTimeMillis()
        val minutes = _uiState.value.retentionMinutes
        if (minutes > 0) {
            _uiState.update { it.copy(secondsUntilAutoWipe = minutes * 60) }
        }
    }

    private fun recycleSplitThumbnails() {
        _uiState.value.splitInspection?.thumbnails?.forEach { thumb ->
            if (!thumb.bitmap.isRecycled) thumb.bitmap.recycle()
        }
    }

    override fun onCleared() {
        recycleSplitThumbnails()
        super.onCleared()
    }
}
