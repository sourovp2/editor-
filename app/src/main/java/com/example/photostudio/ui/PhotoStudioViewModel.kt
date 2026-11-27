package com.example.photostudio.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.photostudio.adjustment.AdjustmentEngine
import com.example.photostudio.adjustment.ColorAdjustments
import com.example.photostudio.adjustment.RgbHistogram
import com.example.photostudio.drawing.BrushSettings
import com.example.photostudio.drawing.DrawingEngine
import com.example.photostudio.drawing.EditorTool
import com.example.photostudio.export.PhotoExifEngine
import com.example.photostudio.export.PhotoExifReport
import com.example.photostudio.export.PhotoExportEngine
import com.example.photostudio.export.PhotoExportFormat
import com.example.photostudio.filter.FilterConfig
import com.example.photostudio.filter.FilterEngine
import com.example.photostudio.filter.FilterPreset
import com.example.photostudio.layer.LayerTransform
import com.example.photostudio.layer.LayerType
import com.example.photostudio.layer.PdfPageReturnContext
import com.example.photostudio.layer.PhotoBlendMode
import com.example.photostudio.layer.PhotoDocument
import com.example.photostudio.layer.PhotoLayer
import com.example.photostudio.layer.ShapeKind
import com.example.photostudio.layer.ShapeLayerSpec
import com.example.photostudio.layer.TextFontOption
import com.example.photostudio.layer.TextLayerSpec
import com.example.photostudio.render.HistoryManager
import com.example.photostudio.render.RenderEngine
import com.example.photostudio.selection.SelectionEngine
import com.example.photostudio.selection.SelectionMask
import com.example.photostudio.selection.SmartSubjectRemover
import com.example.photostudio.storage.ColorGradePreset
import com.example.photostudio.storage.CustomFontEntry
import com.example.photostudio.storage.PhotoProjectEntity
import com.example.photostudio.storage.PhotoProjectRepository
import com.example.photostudio.storage.PhotoStudioExtrasStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class InspectorTab(val label: String) {
    LAYERS("Layers"),
    PROPERTIES("Properties"),
    ADJUSTMENTS("Adjust"),
    FILTERS("Filters"),
    HISTORY("History")
}

data class PhotoTemplate(
    val id: String,
    val title: String,
    val category: String,
    val width: Int,
    val height: Int,
    val bgStartColor: Int,
    val bgEndColor: Int,
    val accentColor: Int,
    val headline: String,
    val subtitle: String
)

val DefaultPhotoTemplates = listOf(
    PhotoTemplate(
        id = "social_square",
        title = "Social Square",
        category = "1080×1080",
        width = 1080,
        height = 1080,
        bgStartColor = 0xFF18222F.toInt(),
        bgEndColor = 0xFF283E58.toInt(),
        accentColor = 0xFF4EDBA9.toInt(),
        headline = "PIXELFORGE",
        subtitle = "Bold Modern Announcement"
    ),
    PhotoTemplate(
        id = "story_vertical",
        title = "Vertical Story",
        category = "1080×1920",
        width = 1080,
        height = 1920,
        bgStartColor = 0xFF1A1E36.toInt(),
        bgEndColor = 0xFF3E4CE0.toInt(),
        accentColor = 0xFFFFB74D.toInt(),
        headline = "NEW DROP",
        subtitle = "Swipe up for details"
    ),
    PhotoTemplate(
        id = "yt_thumb",
        title = "Widescreen Banner",
        category = "1280×720",
        width = 1280,
        height = 720,
        bgStartColor = 0xFF0F2027.toInt(),
        bgEndColor = 0xFF203A43.toInt(),
        accentColor = 0xFFE94F37.toInt(),
        headline = "STUDIO GUIDE",
        subtitle = "Pro Workflow in 5 Minutes"
    ),
    PhotoTemplate(
        id = "a4_poster",
        title = "Print Flyer A4",
        category = "1240×1754",
        width = 1240,
        height = 1754,
        bgStartColor = 0xFFF7F5EF.toInt(),
        bgEndColor = 0xFFE6E1D3.toInt(),
        accentColor = 0xFF0F7A5A.toInt(),
        headline = "EXHIBITION",
        subtitle = "Saturday • Main Gallery"
    ),
    PhotoTemplate(
        id = "business_card",
        title = "Business Card",
        category = "1050×600",
        width = 1050,
        height = 600,
        bgStartColor = 0xFF121821.toInt(),
        bgEndColor = 0xFF1E2B3B.toInt(),
        accentColor = 0xFF4EDBA9.toInt(),
        headline = "ALEX RIVERA",
        subtitle = "Creative Director • Studio"
    )
)

data class PhotoEditorUiState(
    val document: PhotoDocument = PhotoDocument(),
    val selectedLayerId: String? = null,
    val activeTool: EditorTool = EditorTool.MOVE,
    val brushSettings: BrushSettings = BrushSettings(),
    val activeInspectorTab: InspectorTab = InspectorTab.LAYERS,
    val isInspectorExpanded: Boolean = true,
    val isEditingLayerMask: Boolean = false,
    val marqueeEllipseMode: Boolean = false,
    val selectionMask: SelectionMask? = null,
    val liveLassoPoints: List<PointF> = emptyList(),
    val liveDragRect: RectF? = null,
    val cropRectNorm: RectF = RectF(0.08f, 0.08f, 0.92f, 0.92f),
    val cloneSourcePoint: PointF? = null,
    val zoomScale: Float = 1f,
    val panOffsetX: Float = 0f,
    val panOffsetY: Float = 0f,
    val showBeforePreview: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val historyEntries: List<Pair<Int, String>> = emptyList(),
    val historyCursor: Int = 0,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val hasCrashRecovery: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val documentRevision: Long = 0L
) {
    val selectedLayer: PhotoLayer?
        get() = document.layers.firstOrNull { it.id == selectedLayerId }
}

/**
 * 100% Offline PixelForge Photo Studio ViewModel.
 * Zero Firebase, zero auth, zero cloud upload, zero analytics.
 * Manages Room local project metadata, `.pfs` archives, non-destructive layer rendering,
 * 20 editing tools, 19 color adjustments, 17 filters, and bounded undo/redo history.
 */
class PhotoStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PhotoProjectRepository(application.applicationContext)
    private val extrasStore = PhotoStudioExtrasStore(application.applicationContext)
    private val history = HistoryManager(maxEntries = 18)

    val savedProjects: StateFlow<List<PhotoProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _colorPresets = MutableStateFlow(PhotoStudioExtrasStore.BuiltInColorPresets)
    val colorPresets: StateFlow<List<ColorGradePreset>> = _colorPresets.asStateFlow()

    private val _importedFonts = MutableStateFlow<List<CustomFontEntry>>(emptyList())
    val importedFonts: StateFlow<List<CustomFontEntry>> = _importedFonts.asStateFlow()

    private val _exifInspection = MutableStateFlow<Pair<Uri, PhotoExifReport>?>(null)
    val exifInspection: StateFlow<Pair<Uri, PhotoExifReport>?> = _exifInspection.asStateFlow()

    private val _uiState = MutableStateFlow(
        PhotoEditorUiState(hasCrashRecovery = repository.hasCrashRecoverySession())
    )
    val uiState: StateFlow<PhotoEditorUiState> = _uiState.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val _histogram = MutableStateFlow(RgbHistogram.EMPTY)
    val histogram: StateFlow<RgbHistogram> = _histogram.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var renderJob: Job? = null
    private var autosaveJob: Job? = null
    private var activeStrokeOffset: PointF? = null
    private var gradientStartPoint: PointF? = null
    private var lastStrokePoint: PointF? = null

    init {
        viewModelScope.launch {
            _colorPresets.value = extrasStore.loadAllColorPresets()
            _importedFonts.value = extrasStore.listImportedFonts()
        }
    }

    private val exportCacheDir: File
        get() = File(getApplication<Application>().cacheDir, "pixelforge_exports").apply {
            if (!exists()) mkdirs()
        }

    // region Project Creation, Import, Open, Templates & Management

    fun refreshCrashRecoveryFlag() {
        _uiState.update { it.copy(hasCrashRecovery = repository.hasCrashRecoverySession()) }
    }

    fun createBlankCanvas(
        name: String = "Untitled Canvas",
        width: Int = 1080,
        height: Int = 1080,
        backgroundColor: Int? = Color.WHITE,
        onOpened: () -> Unit = {}
    ) {
        val safeW = width.coerceIn(64, 3840)
        val safeH = height.coerceIn(64, 3840)
        val baseBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        if (backgroundColor != null) {
            baseBmp.eraseColor(backgroundColor)
        }
        val bgLayer = PhotoLayer(
            name = if (backgroundColor == null) "Transparent Layer" else "Background",
            type = LayerType.RASTER,
            rasterBitmap = baseBmp
        )
        val doc = PhotoDocument(
            name = name.ifBlank { "Untitled Canvas" },
            canvasWidth = safeW,
            canvasHeight = safeH,
            layers = listOf(bgLayer)
        )
        loadDocumentIntoEditor(doc, initialLabel = "New Blank Canvas")
        onOpened()
    }

    fun createFromTemplate(template: PhotoTemplate, onOpened: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.Default) {
            val bg = Bitmap.createBitmap(template.width, template.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bg)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, template.width.toFloat(), template.height.toFloat(),
                    template.bgStartColor, template.bgEndColor, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, template.width.toFloat(), template.height.toFloat(), paint)

            val isLightBg = template.id == "a4_poster"
            val textColor = if (isLightBg) 0xFF18222F.toInt() else Color.WHITE

            val bgLayer = PhotoLayer(name = "Backdrop Gradient", type = LayerType.RASTER, rasterBitmap = bg)
            val accentShape = PhotoLayer(
                name = "Accent Card",
                type = LayerType.SHAPE,
                opacity = 0.92f,
                shapeSpec = ShapeLayerSpec(
                    shapeKind = ShapeKind.ROUNDED_RECT,
                    widthPx = template.width * 0.72f,
                    heightPx = template.height * 0.14f,
                    fillColor = template.accentColor,
                    strokeWidthPx = 0f
                ),
                transform = LayerTransform(offsetY = template.height * 0.16f)
            )
            val headlineLayer = PhotoLayer(
                name = "Headline Text",
                type = LayerType.TEXT,
                textSpec = TextLayerSpec(
                    text = template.headline,
                    fontOption = TextFontOption.CONDENSED,
                    fontSizePx = (min(template.width, template.height) * 0.11f).coerceIn(48f, 136f),
                    textColor = textColor,
                    isBold = true,
                    shadowRadiusPx = if (isLightBg) 0f else 8f
                ),
                transform = LayerTransform(offsetY = -template.height * 0.06f)
            )
            val subLayer = PhotoLayer(
                name = "Subtitle Text",
                type = LayerType.TEXT,
                textSpec = TextLayerSpec(
                    text = template.subtitle,
                    fontOption = TextFontOption.SANS,
                    fontSizePx = (min(template.width, template.height) * 0.045f).coerceIn(24f, 64f),
                    textColor = if (isLightBg) Color.WHITE else 0xFF111821.toInt(),
                    isBold = true,
                    shadowRadiusPx = 0f
                ),
                transform = LayerTransform(offsetY = template.height * 0.16f)
            )

            val doc = PhotoDocument(
                name = template.title,
                canvasWidth = template.width,
                canvasHeight = template.height,
                layers = listOf(bgLayer, accentShape, headlineLayer, subLayer)
            )
            withContext(Dispatchers.Main) {
                loadDocumentIntoEditor(doc, initialLabel = "Template: ${template.title}")
                onOpened()
            }
        }
    }

    fun openImageUri(uri: Uri, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Decoding image locally...") }
            try {
                val displayName = queryUriDisplayName(uri) ?: "Imported Photo"
                val bmp = PhotoExportEngine.decodeImportedImage(getApplication(), uri, displayName, maxDimension = 2200)
                val baseLayer = PhotoLayer(name = "Photo Layer", type = LayerType.RASTER, rasterBitmap = bmp)
                val doc = PhotoDocument(
                    name = displayName.substringBeforeLast('.').ifBlank { "Imported Photo" },
                    canvasWidth = bmp.width,
                    canvasHeight = bmp.height,
                    layers = listOf(baseLayer)
                )
                loadDocumentIntoEditor(doc, initialLabel = "Open Image")
                onOpened()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
                _events.tryEmit(e.localizedMessage ?: "Failed to import image.")
            }
        }
    }

    fun addImageLayerFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Importing image layer...") }
            try {
                val displayName = queryUriDisplayName(uri) ?: "Image Layer"
                val doc = _uiState.value.document
                val bmp = PhotoExportEngine.decodeImportedImage(getApplication(), uri, displayName, maxDimension = 1800)
                val fitScale = min(
                    doc.canvasWidth.toFloat() / max(1, bmp.width),
                    doc.canvasHeight.toFloat() / max(1, bmp.height)
                ).coerceAtMost(1f)
                val newLayer = PhotoLayer(
                    name = displayName.substringBeforeLast('.').take(24).ifBlank { "Overlay Image" },
                    type = LayerType.RASTER,
                    rasterBitmap = bmp,
                    transform = LayerTransform(scaleX = fitScale, scaleY = fitScale)
                )
                commitDocumentChange(
                    newDoc = doc.copy(layers = doc.layers + newLayer),
                    historyLabel = "Import Image Layer",
                    selectLayerId = newLayer.id
                )
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Could not import overlay image.")
            } finally {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            }
        }
    }

    /** Workflows A, B, and E entry point from PDF Studio. */
    fun openBridgedImageFromPdfStudio(
        imageFile: File,
        displayName: String,
        pdfReturnContext: PdfPageReturnContext? = null,
        onOpened: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Loading image from PDF Studio...") }
            try {
                val bmp = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(imageFile.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true)
                } ?: error("Failed to decode transferred image.")
                val baseLayer = PhotoLayer(
                    name = if (pdfReturnContext != null) "PDF Page ${pdfReturnContext.pageNumberOneIndexed}" else "PDF Extracted Image",
                    type = LayerType.RASTER,
                    rasterBitmap = bmp
                )
                val doc = PhotoDocument(
                    name = displayName.substringBeforeLast('.').ifBlank { "PDF Image Edit" },
                    canvasWidth = bmp.width,
                    canvasHeight = bmp.height,
                    layers = listOf(baseLayer),
                    pdfReturnContext = pdfReturnContext
                )
                loadDocumentIntoEditor(doc, initialLabel = "Opened from PDF Studio")
                onOpened()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
                _events.tryEmit(e.localizedMessage ?: "Failed to open image from PDF Studio.")
            }
        }
    }

    fun openSavedProject(projectId: String, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Loading .pfs project...") }
            try {
                val doc = repository.loadProject(projectId)
                loadDocumentIntoEditor(doc, initialLabel = "Loaded Project")
                onOpened()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
                _events.tryEmit(e.localizedMessage ?: "Failed to open saved project.")
            }
        }
    }

    fun importPfsProjectUri(uri: Uri, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Importing .pfs archive...") }
            try {
                val doc = repository.importProjectFromUserUri(uri)
                loadDocumentIntoEditor(doc, initialLabel = "Imported .pfs Project")
                _events.tryEmit("Imported editable project \"${doc.name}\".")
                onOpened()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
                _events.tryEmit(e.localizedMessage ?: "Invalid or corrupted .pfs file.")
            }
        }
    }

    fun restoreCrashRecovery(onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Restoring autosaved session...") }
            val recovered = repository.loadCrashRecovery()
            if (recovered != null) {
                loadDocumentIntoEditor(recovered, initialLabel = "Recovered Session")
                _events.tryEmit("Restored autosaved session \"${recovered.name}\".")
                onOpened()
            } else {
                repository.clearCrashRecovery()
                _uiState.update { it.copy(isBusy = false, hasCrashRecovery = false) }
                _events.tryEmit("No valid recovery session found.")
            }
        }
    }

    fun discardCrashRecovery() {
        repository.clearCrashRecovery()
        _uiState.update { it.copy(hasCrashRecovery = false) }
    }

    fun saveCurrentProject(originTag: String = "Photo Studio") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Saving project locally...") }
            try {
                val entity = repository.saveProject(_uiState.value.document, originTag = originTag)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        hasUnsavedChanges = false,
                        hasCrashRecovery = false
                    )
                }
                _events.tryEmit("Saved \"${entity.name}\" locally (${entity.layerCount} layers).")
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
                _events.tryEmit(e.localizedMessage ?: "Failed to save project.")
            }
        }
    }

    fun duplicateSavedProject(projectId: String) {
        viewModelScope.launch {
            runCatching { repository.duplicateProject(projectId) }
                .onSuccess { _events.tryEmit("Duplicated project as \"${it.name}\".") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Duplicate failed.") }
        }
    }

    fun renameSavedProject(projectId: String, newName: String) {
        viewModelScope.launch {
            runCatching { repository.renameProject(projectId, newName) }
                .onSuccess { _events.tryEmit("Renamed project to \"$newName\".") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Rename failed.") }
        }
    }

    fun deleteSavedProject(projectId: String) {
        viewModelScope.launch {
            runCatching { repository.deleteProject(projectId) }
                .onSuccess { _events.tryEmit("Deleted project from local storage.") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun renameCurrentDocument(newName: String) {
        val clean = newName.trim().ifBlank { return }
        _uiState.update {
            it.copy(
                document = it.document.copy(name = clean),
                hasUnsavedChanges = true
            )
        }
    }

    private fun loadDocumentIntoEditor(doc: PhotoDocument, initialLabel: String) {
        history.reset(doc, initialLabel)
        val topSelectable = doc.layers.lastOrNull()?.id
        _uiState.update {
            it.copy(
                document = doc,
                selectedLayerId = topSelectable,
                activeTool = EditorTool.MOVE,
                isEditingLayerMask = false,
                selectionMask = null,
                liveLassoPoints = emptyList(),
                liveDragRect = null,
                cropRectNorm = RectF(0.08f, 0.08f, 0.92f, 0.92f),
                cloneSourcePoint = null,
                zoomScale = 1f,
                panOffsetX = 0f,
                panOffsetY = 0f,
                showBeforePreview = false,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                historyEntries = history.listLabels(),
                historyCursor = history.currentIndex,
                isBusy = false,
                busyMessage = "",
                hasUnsavedChanges = false,
                documentRevision = it.documentRevision + 1
            )
        }
        schedulePreviewRender(immediate = true)
    }

    // endregion

    // region Tool, Viewport, Undo/Redo & Inspector State

    fun selectTool(tool: EditorTool) {
        _uiState.update {
            it.copy(
                activeTool = tool,
                liveLassoPoints = emptyList(),
                liveDragRect = null
            )
        }
    }

    fun selectInspectorTab(tab: InspectorTab) {
        _uiState.update { it.copy(activeInspectorTab = tab, isInspectorExpanded = true) }
    }

    fun toggleInspectorExpanded() {
        _uiState.update { it.copy(isInspectorExpanded = !it.isInspectorExpanded) }
    }

    fun updateBrushSettings(transform: (BrushSettings) -> BrushSettings) {
        _uiState.update { it.copy(brushSettings = transform(it.brushSettings)) }
    }

    fun swapPrimarySecondaryColors() {
        _uiState.update { state ->
            val b = state.brushSettings
            state.copy(brushSettings = b.copy(primaryColor = b.secondaryColor, secondaryColor = b.primaryColor))
        }
    }

    fun toggleMarqueeShape() {
        _uiState.update { it.copy(marqueeEllipseMode = !it.marqueeEllipseMode) }
    }

    fun toggleBeforeAfterPreview() {
        _uiState.update { it.copy(showBeforePreview = !it.showBeforePreview) }
        schedulePreviewRender(immediate = true)
    }

    fun updateZoomAndPan(scale: Float, panX: Float, panY: Float) {
        _uiState.update {
            it.copy(
                zoomScale = scale.coerceIn(0.35f, 6.0f),
                panOffsetX = panX,
                panOffsetY = panY
            )
        }
    }

    fun zoomByStep(factor: Float) {
        _uiState.update {
            it.copy(zoomScale = (it.zoomScale * factor).coerceIn(0.35f, 6.0f))
        }
    }

    fun resetViewport() {
        _uiState.update { it.copy(zoomScale = 1f, panOffsetX = 0f, panOffsetY = 0f) }
    }

    fun undo() {
        val prev = history.undo() ?: return
        applyHistorySnapshot(prev)
    }

    fun redo() {
        val next = history.redo() ?: return
        applyHistorySnapshot(next)
    }

    fun jumpToHistory(index: Int) {
        val snap = history.jumpTo(index) ?: return
        applyHistorySnapshot(snap)
    }

    private fun applyHistorySnapshot(snapshot: PhotoDocument) {
        _uiState.update { state ->
            val validSelection = if (snapshot.layers.any { it.id == state.selectedLayerId }) {
                state.selectedLayerId
            } else {
                snapshot.layers.lastOrNull()?.id
            }
            state.copy(
                document = snapshot,
                selectedLayerId = validSelection,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                historyEntries = history.listLabels(),
                historyCursor = history.currentIndex,
                hasUnsavedChanges = true,
                documentRevision = state.documentRevision + 1
            )
        }
        schedulePreviewRender(immediate = true)
        scheduleCrashAutosave()
    }

    // endregion

    // region Professional Layer Management

    fun selectLayer(layerId: String) {
        _uiState.update { state ->
            val target = state.document.layers.firstOrNull { it.id == layerId }
            state.copy(
                selectedLayerId = layerId,
                isEditingLayerMask = state.isEditingLayerMask && (target?.hasMask == true)
            )
        }
    }

    fun addRasterLayer(name: String? = null) {
        val doc = _uiState.value.document
        val bmp = Bitmap.createBitmap(doc.canvasWidth, doc.canvasHeight, Bitmap.Config.ARGB_8888)
        val layer = PhotoLayer(
            name = name ?: "Layer ${doc.layers.size + 1}",
            type = LayerType.RASTER,
            rasterBitmap = bmp
        )
        commitDocumentChange(doc.copy(layers = doc.layers + layer), "Add Raster Layer", selectLayerId = layer.id)
    }

    fun addTextLayer(text: String = "New Headline") {
        val doc = _uiState.value.document
        val layer = PhotoLayer(
            name = "Text: ${text.take(14)}",
            type = LayerType.TEXT,
            textSpec = TextLayerSpec(
                text = text,
                fontSizePx = (min(doc.canvasWidth, doc.canvasHeight) * 0.085f).coerceIn(36f, 120f),
                textColor = _uiState.value.brushSettings.primaryColor
            )
        )
        commitDocumentChange(doc.copy(layers = doc.layers + layer), "Add Text Layer", selectLayerId = layer.id)
        _uiState.update { it.copy(activeInspectorTab = InspectorTab.PROPERTIES) }
    }

    fun addShapeLayer(kind: ShapeKind = ShapeKind.ROUNDED_RECT) {
        val doc = _uiState.value.document
        val sizeBase = min(doc.canvasWidth, doc.canvasHeight) * 0.34f
        val layer = PhotoLayer(
            name = "${kind.label} Shape",
            type = LayerType.SHAPE,
            shapeSpec = ShapeLayerSpec(
                shapeKind = kind,
                widthPx = sizeBase,
                heightPx = if (kind == ShapeKind.CIRCLE || kind == ShapeKind.STAR || kind == ShapeKind.STICKER_BADGE) sizeBase else sizeBase * 0.68f,
                fillColor = _uiState.value.brushSettings.primaryColor,
                gradientEndColor = _uiState.value.brushSettings.secondaryColor
            )
        )
        commitDocumentChange(doc.copy(layers = doc.layers + layer), "Add ${kind.label}", selectLayerId = layer.id)
        _uiState.update { it.copy(activeInspectorTab = InspectorTab.PROPERTIES) }
    }

    fun addAdjustmentLayer() {
        val doc = _uiState.value.document
        val layer = PhotoLayer(
            name = "Adjustment ${doc.layers.count { it.type == LayerType.ADJUSTMENT } + 1}",
            type = LayerType.ADJUSTMENT,
            adjustmentSpec = ColorAdjustments(contrast = 0.14f, vibrance = 0.18f)
        )
        commitDocumentChange(doc.copy(layers = doc.layers + layer), "Add Adjustment Layer", selectLayerId = layer.id)
        _uiState.update { it.copy(activeInspectorTab = InspectorTab.ADJUSTMENTS) }
    }

    fun addGroupLayer() {
        val doc = _uiState.value.document
        val group = PhotoLayer(
            name = "Group ${doc.layers.count { it.type == LayerType.GROUP } + 1}",
            type = LayerType.GROUP
        )
        val selId = _uiState.value.selectedLayerId
        val updated = doc.layers.map { layer ->
            if (layer.id == selId && layer.type != LayerType.GROUP) layer.copy(parentGroupId = group.id) else layer
        } + group
        commitDocumentChange(doc.copy(layers = updated), "Create Layer Group", selectLayerId = group.id)
    }

    fun duplicateSelectedLayer() {
        val state = _uiState.value
        val idx = state.document.layers.indexOfFirst { it.id == state.selectedLayerId }
        if (idx < 0) return
        val src = state.document.layers[idx]
        val copy = src.deepCopyForHistory().copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name} Copy",
            transform = src.transform.copy(offsetX = src.transform.offsetX + 24f, offsetY = src.transform.offsetY + 24f)
        )
        val mutable = state.document.layers.toMutableList()
        mutable.add(idx + 1, copy)
        commitDocumentChange(state.document.copy(layers = mutable), "Duplicate Layer", selectLayerId = copy.id)
    }

    fun deleteLayer(layerId: String) {
        val doc = _uiState.value.document
        if (doc.layers.size <= 1) {
            _events.tryEmit("Document must keep at least one layer.")
            return
        }
        val remaining = doc.layers.filterNot { it.id == layerId }.map { l ->
            if (l.parentGroupId == layerId) l.copy(parentGroupId = null) else l
        }
        commitDocumentChange(doc.copy(layers = remaining), "Delete Layer", selectLayerId = remaining.lastOrNull()?.id)
    }

    fun renameLayer(layerId: String, newName: String) {
        val clean = newName.trim().ifBlank { return }
        updateLayerById(layerId, "Rename Layer") { it.copy(name = clean) }
    }

    fun moveLayerOrder(layerId: String, moveUpInStack: Boolean) {
        val doc = _uiState.value.document
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        if (idx < 0) return
        val target = if (moveUpInStack) idx + 1 else idx - 1
        if (target !in doc.layers.indices) return
        val mutable = doc.layers.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(target, item)
        commitDocumentChange(doc.copy(layers = mutable), "Reorder Layer", selectLayerId = layerId)
    }

    fun toggleLayerVisibility(layerId: String) {
        updateLayerById(layerId, "Toggle Visibility") { it.copy(visible = !it.visible) }
    }

    fun toggleLayerLock(layerId: String) {
        updateLayerById(layerId, "Toggle Lock") { it.copy(locked = !it.locked) }
    }

    fun setLayerOpacity(layerId: String, opacity: Float, commitHistory: Boolean = false) {
        updateLayerById(layerId, if (commitHistory) "Layer Opacity" else null) {
            it.copy(opacity = opacity.coerceIn(0f, 1f))
        }
    }

    fun setLayerBlendMode(layerId: String, mode: PhotoBlendMode) {
        updateLayerById(layerId, "Blend: ${mode.label}") { it.copy(blendMode = mode) }
    }

    fun toggleLayerClippingMask(layerId: String) {
        updateLayerById(layerId, "Toggle Clipping Mask") { it.copy(isClippingMask = !it.isClippingMask) }
    }

    fun addOrToggleLayerMask(layerId: String) {
        val doc = _uiState.value.document
        val target = doc.layers.firstOrNull { it.id == layerId } ?: return
        if (!target.hasMask) {
            val maskBmp = Bitmap.createBitmap(doc.canvasWidth, doc.canvasHeight, Bitmap.Config.ARGB_8888)
            maskBmp.eraseColor(Color.WHITE)
            updateLayerById(layerId, "Add Layer Mask") {
                it.copy(hasMask = true, maskBitmap = maskBmp, maskInverted = false)
            }
            _uiState.update { it.copy(isEditingLayerMask = true) }
            _events.tryEmit("Layer mask created. Paint with Eraser to hide or Brush to reveal.")
        } else {
            _uiState.update { it.copy(isEditingLayerMask = !it.isEditingLayerMask) }
        }
    }

    fun invertLayerMask(layerId: String) {
        updateLayerById(layerId, "Invert Mask") { it.copy(maskInverted = !it.maskInverted) }
    }

    fun removeLayerMask(layerId: String) {
        updateLayerById(layerId, "Remove Mask") { it.copy(hasMask = false, maskBitmap = null, maskInverted = false) }
        _uiState.update { it.copy(isEditingLayerMask = false) }
    }

    fun updateSelectedTextSpec(commitHistory: Boolean = false, transform: (TextLayerSpec) -> TextLayerSpec) {
        val layer = _uiState.value.selectedLayer ?: return
        if (layer.type != LayerType.TEXT || layer.textSpec == null) return
        updateLayerById(layer.id, if (commitHistory) "Edit Text" else null) {
            it.copy(textSpec = transform(it.textSpec!!))
        }
    }

    fun updateSelectedShapeSpec(commitHistory: Boolean = false, transform: (ShapeLayerSpec) -> ShapeLayerSpec) {
        val layer = _uiState.value.selectedLayer ?: return
        if (layer.type != LayerType.SHAPE || layer.shapeSpec == null) return
        updateLayerById(layer.id, if (commitHistory) "Edit Shape" else null) {
            it.copy(shapeSpec = transform(it.shapeSpec!!))
        }
    }

    fun updateSelectedTransform(commitHistory: Boolean = false, transform: (LayerTransform) -> LayerTransform) {
        val layer = _uiState.value.selectedLayer ?: return
        if (layer.locked) {
            _events.tryEmit("Layer \"${layer.name}\" is locked.")
            return
        }
        updateLayerById(layer.id, if (commitHistory) "Transform Layer" else null) {
            it.copy(transform = transform(it.transform))
        }
    }

    fun rotateSelectedLayer90(clockwise: Boolean) {
        updateSelectedTransform(commitHistory = true) { t ->
            t.copy(rotationDegrees = (t.rotationDegrees + if (clockwise) 90f else -90f) % 360f)
        }
    }

    fun flipSelectedLayer(horizontal: Boolean) {
        updateSelectedTransform(commitHistory = true) { t ->
            if (horizontal) t.copy(scaleX = -t.scaleX) else t.copy(scaleY = -t.scaleY)
        }
    }

    // endregion

    // region Interactive Canvas Gestures (All 20 Tools)

    fun onCanvasTap(docX: Float, docY: Float) {
        val state = _uiState.value
        val doc = state.document
        val x = docX.coerceIn(0f, doc.canvasWidth - 1f)
        val y = docY.coerceIn(0f, doc.canvasHeight - 1f)

        when (state.activeTool) {
            EditorTool.EYEDROPPER -> {
                viewModelScope.launch(Dispatchers.Default) {
                    val comp = RenderEngine.renderComposite(doc, maxDimension = 1024)
                    val sx = (x / doc.canvasWidth * comp.width).roundToInt()
                    val sy = (y / doc.canvasHeight * comp.height).roundToInt()
                    val sampled = DrawingEngine.sampleColorAt(comp, sx, sy)
                    comp.recycle()
                    withContext(Dispatchers.Main) {
                        _uiState.update { it.copy(brushSettings = it.brushSettings.copy(primaryColor = sampled)) }
                        _events.tryEmit("Sampled color #${Integer.toHexString(sampled).uppercase().takeLast(6)}")
                    }
                }
            }

            EditorTool.MAGIC_WAND -> {
                val layer = state.selectedLayer
                val bmp = layer?.rasterBitmap
                if (bmp == null) {
                    _events.tryEmit("Select a raster layer to use Magic Wand.")
                    return
                }
                viewModelScope.launch(Dispatchers.Default) {
                    val lx = (x / doc.canvasWidth * bmp.width).roundToInt()
                    val ly = (y / doc.canvasHeight * bmp.height).roundToInt()
                    val mask = SelectionEngine.magicWandSelect(bmp, lx, ly, state.brushSettings.tolerance)
                    withContext(Dispatchers.Main) {
                        _uiState.update { it.copy(selectionMask = mask) }
                        _events.tryEmit("Selected ${mask.selectedPixelCount} pixels.")
                    }
                }
            }

            EditorTool.PAINT_BUCKET -> {
                val layer = ensureEditableRasterLayer() ?: return
                val bmp = layer.rasterBitmap ?: return
                viewModelScope.launch(Dispatchers.Default) {
                    val copy = bmp.copy(Bitmap.Config.ARGB_8888, true)
                    val lx = (x / doc.canvasWidth * copy.width).roundToInt()
                    val ly = (y / doc.canvasHeight * copy.height).roundToInt()
                    DrawingEngine.floodFillBucket(
                        target = copy,
                        seedX = lx,
                        seedY = ly,
                        fillColor = state.brushSettings.primaryColor,
                        tolerance = state.brushSettings.tolerance,
                        selection = state.selectionMask
                    )
                    withContext(Dispatchers.Main) {
                        updateLayerById(layer.id, "Paint Bucket Fill") { it.copy(rasterBitmap = copy) }
                    }
                }
            }

            EditorTool.CLONE_STAMP -> {
                _uiState.update { it.copy(cloneSourcePoint = PointF(x, y)) }
                _events.tryEmit("Clone source set at (${x.roundToInt()}, ${y.roundToInt()}). Now drag to clone.")
            }

            EditorTool.HEALING_BRUSH -> {
                val layer = ensureEditableRasterLayer() ?: return
                val bmp = layer.rasterBitmap ?: return
                val copy = bmp.copy(Bitmap.Config.ARGB_8888, true)
                val sx = x / doc.canvasWidth * copy.width
                val sy = y / doc.canvasHeight * copy.height
                if (state.brushSettings.redEyeMode) {
                    DrawingEngine.applyRedEyeAtPoint(copy, sx, sy, state.brushSettings.sizePx * 0.6f, state.selectionMask)
                    updateLayerById(layer.id, "Red-Eye Removal") { it.copy(rasterBitmap = copy) }
                } else {
                    DrawingEngine.drawStrokeSegment(
                        target = copy,
                        tool = EditorTool.HEALING_BRUSH,
                        from = PointF(sx, sy),
                        to = PointF(sx + 1f, sy + 1f),
                        settings = state.brushSettings,
                        selection = state.selectionMask
                    )
                    updateLayerById(layer.id, "Spot Healing") { it.copy(rasterBitmap = copy) }
                }
            }

            EditorTool.TEXT -> addTextLayer("Tap Properties to Edit")
            EditorTool.SHAPE -> addShapeLayer(ShapeKind.ROUNDED_RECT)
            EditorTool.ZOOM -> zoomByStep(1.25f)
            else -> Unit
        }
    }

    fun onCanvasDragStart(docX: Float, docY: Float) {
        val state = _uiState.value
        val p = PointF(docX, docY)
        lastStrokePoint = p

        when (state.activeTool) {
            EditorTool.MARQUEE -> {
                _uiState.update { it.copy(liveDragRect = RectF(docX, docY, docX, docY)) }
            }
            EditorTool.LASSO -> {
                _uiState.update { it.copy(liveLassoPoints = listOf(p)) }
            }
            EditorTool.GRADIENT -> {
                gradientStartPoint = p
            }
            EditorTool.CLONE_STAMP -> {
                val src = state.cloneSourcePoint
                activeStrokeOffset = if (src != null) PointF(src.x - docX, src.y - docY) else PointF(-state.brushSettings.sizePx * 1.8f, 0f)
                prepareLiveDrawingCopy()
            }
            EditorTool.BRUSH, EditorTool.PENCIL, EditorTool.ERASER,
            EditorTool.HEALING_BRUSH, EditorTool.BLUR_BRUSH, EditorTool.SHARPEN_BRUSH, EditorTool.SMUDGE -> {
                prepareLiveDrawingCopy()
            }
            else -> Unit
        }
    }

    private fun prepareLiveDrawingCopy() {
        val state = _uiState.value
        val layer = ensureEditableRasterLayer() ?: return
        if (state.isEditingLayerMask && layer.hasMask && layer.maskBitmap != null) {
            val fresh = layer.maskBitmap.copy(Bitmap.Config.ARGB_8888, true)
            updateLayerById(layer.id, commitHistoryLabel = null) { it.copy(maskBitmap = fresh) }
        } else if (layer.rasterBitmap != null) {
            val fresh = layer.rasterBitmap.copy(Bitmap.Config.ARGB_8888, true)
            updateLayerById(layer.id, commitHistoryLabel = null) { it.copy(rasterBitmap = fresh) }
        }
    }

    fun onCanvasDragMove(docX: Float, docY: Float, deltaDocX: Float, deltaDocY: Float) {
        val state = _uiState.value
        val doc = state.document
        val prev = lastStrokePoint ?: PointF(docX - deltaDocX, docY - deltaDocY)
        val curr = PointF(docX, docY)
        lastStrokePoint = curr

        when (state.activeTool) {
            EditorTool.MOVE -> {
                val layer = state.selectedLayer ?: return
                if (layer.locked) return
                updateLayerById(layer.id, commitHistoryLabel = null) {
                    it.copy(
                        transform = it.transform.copy(
                            offsetX = it.transform.offsetX + deltaDocX,
                            offsetY = it.transform.offsetY + deltaDocY
                        )
                    )
                }
            }

            EditorTool.MARQUEE -> {
                val startRect = state.liveDragRect ?: RectF(prev.x, prev.y, docX, docY)
                _uiState.update { it.copy(liveDragRect = RectF(startRect.left, startRect.top, docX, docY)) }
            }

            EditorTool.LASSO -> {
                _uiState.update { it.copy(liveLassoPoints = it.liveLassoPoints + curr) }
            }

            EditorTool.CROP -> {
                val r = RectF(state.cropRectNorm)
                val dxN = deltaDocX / max(1, doc.canvasWidth)
                val dyN = deltaDocY / max(1, doc.canvasHeight)
                val w = r.width()
                val h = r.height()
                val newLeft = (r.left + dxN).coerceIn(0f, 1f - w)
                val newTop = (r.top + dyN).coerceIn(0f, 1f - h)
                _uiState.update { it.copy(cropRectNorm = RectF(newLeft, newTop, newLeft + w, newTop + h)) }
            }

            EditorTool.BRUSH, EditorTool.PENCIL, EditorTool.ERASER,
            EditorTool.CLONE_STAMP, EditorTool.HEALING_BRUSH,
            EditorTool.BLUR_BRUSH, EditorTool.SHARPEN_BRUSH, EditorTool.SMUDGE -> {
                val layer = state.selectedLayer ?: return
                if (layer.locked || layer.type != LayerType.RASTER) return
                val editingMask = state.isEditingLayerMask && layer.hasMask && layer.maskBitmap != null
                val targetBmp = if (editingMask) layer.maskBitmap else layer.rasterBitmap
                if (targetBmp == null || targetBmp.isRecycled) return

                val sx = targetBmp.width.toFloat() / max(1, doc.canvasWidth)
                val sy = targetBmp.height.toFloat() / max(1, doc.canvasHeight)
                DrawingEngine.drawStrokeSegment(
                    target = targetBmp,
                    tool = state.activeTool,
                    from = PointF(prev.x * sx, prev.y * sy),
                    to = PointF(curr.x * sx, curr.y * sy),
                    settings = state.brushSettings,
                    cloneOffset = activeStrokeOffset?.let { PointF(it.x * sx, it.y * sy) },
                    selection = state.selectionMask,
                    isEditingMask = editingMask
                )
                _uiState.update { it.copy(documentRevision = it.documentRevision + 1) }
                schedulePreviewRender(immediate = false)
            }

            EditorTool.HAND -> {
                _uiState.update {
                    it.copy(
                        panOffsetX = it.panOffsetX + deltaDocX * 0.45f,
                        panOffsetY = it.panOffsetY + deltaDocY * 0.45f
                    )
                }
            }

            else -> Unit
        }
    }

    fun onCanvasDragEnd() {
        val state = _uiState.value
        val doc = state.document
        when (state.activeTool) {
            EditorTool.MOVE -> {
                history.push(doc, "Move Layer")
                syncHistoryUi()
                scheduleCrashAutosave()
            }

            EditorTool.MARQUEE -> {
                val raw = state.liveDragRect
                if (raw != null && abs(raw.width()) > 8f && abs(raw.height()) > 8f) {
                    val norm = RectF(
                        min(raw.left, raw.right),
                        min(raw.top, raw.bottom),
                        max(raw.left, raw.right),
                        max(raw.top, raw.bottom)
                    )
                    val mask = SelectionEngine.createMarqueeSelection(
                        doc.canvasWidth,
                        doc.canvasHeight,
                        norm,
                        isEllipse = state.marqueeEllipseMode
                    )
                    _uiState.update { it.copy(selectionMask = mask, liveDragRect = null) }
                } else {
                    _uiState.update { it.copy(liveDragRect = null) }
                }
            }

            EditorTool.LASSO -> {
                val pts = state.liveLassoPoints
                if (pts.size >= 3) {
                    val mask = SelectionEngine.createLassoSelection(doc.canvasWidth, doc.canvasHeight, pts)
                    _uiState.update { it.copy(selectionMask = mask, liveLassoPoints = emptyList()) }
                } else {
                    _uiState.update { it.copy(liveLassoPoints = emptyList()) }
                }
            }

            EditorTool.GRADIENT -> {
                val start = gradientStartPoint
                val end = lastStrokePoint
                val layer = ensureEditableRasterLayer()
                if (start != null && end != null && layer?.rasterBitmap != null) {
                    val copy = layer.rasterBitmap.copy(Bitmap.Config.ARGB_8888, true)
                    val sx = copy.width.toFloat() / max(1, doc.canvasWidth)
                    val sy = copy.height.toFloat() / max(1, doc.canvasHeight)
                    DrawingEngine.applyGradientFill(
                        target = copy,
                        start = PointF(start.x * sx, start.y * sy),
                        end = PointF(end.x * sx, end.y * sy),
                        startColor = state.brushSettings.primaryColor,
                        endColor = state.brushSettings.secondaryColor,
                        opacity = state.brushSettings.opacity,
                        selection = state.selectionMask
                    )
                    updateLayerById(layer.id, "Gradient Fill") { it.copy(rasterBitmap = copy) }
                }
            }

            EditorTool.BRUSH, EditorTool.PENCIL, EditorTool.ERASER,
            EditorTool.CLONE_STAMP, EditorTool.HEALING_BRUSH,
            EditorTool.BLUR_BRUSH, EditorTool.SHARPEN_BRUSH, EditorTool.SMUDGE -> {
                history.push(doc, state.activeTool.label)
                syncHistoryUi()
                schedulePreviewRender(immediate = true)
                scheduleCrashAutosave()
            }

            else -> Unit
        }
        lastStrokePoint = null
        gradientStartPoint = null
        activeStrokeOffset = null
    }

    // endregion

    // region Selection, Crop, Resize, Background Removal, Adjustments & Filters

    fun clearSelection() {
        _uiState.update { it.copy(selectionMask = null, liveLassoPoints = emptyList(), liveDragRect = null) }
    }

    fun invertSelection() {
        val sel = _uiState.value.selectionMask ?: return
        _uiState.update { it.copy(selectionMask = SelectionEngine.invertSelection(sel)) }
    }

    fun eraseSelectedArea() {
        val sel = _uiState.value.selectionMask ?: return
        val layer = ensureEditableRasterLayer() ?: return
        val bmp = layer.rasterBitmap ?: return
        val erased = SelectionEngine.eraseSelectedPixels(bmp, sel)
        updateLayerById(layer.id, "Erase Selection") { it.copy(rasterBitmap = erased) }
    }

    fun copySelectionToNewLayer() {
        val sel = _uiState.value.selectionMask ?: return
        val layer = _uiState.value.selectedLayer ?: return
        val bmp = layer.rasterBitmap ?: return
        val extracted = SelectionEngine.extractSelectedPixels(bmp, sel)
        val newLayer = PhotoLayer(name = "${layer.name} Cutout", type = LayerType.RASTER, rasterBitmap = extracted)
        val doc = _uiState.value.document
        commitDocumentChange(doc.copy(layers = doc.layers + newLayer), "Selection to Layer", selectLayerId = newLayer.id)
    }

    fun removeBackgroundSmart() {
        val layer = ensureEditableRasterLayer() ?: return
        val bmp = layer.rasterBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Running on-device ML subject cutout...") }
            val result = SmartSubjectRemover.removeBackgroundSmart(
                source = bmp,
                fallbackSensitivity = _uiState.value.brushSettings.tolerance.coerceIn(22, 70)
            )
            updateLayerById(layer.id, result.methodLabel) { it.copy(rasterBitmap = result.bitmap) }
            _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            _events.tryEmit("${result.methodLabel} applied to \"${layer.name}\".")
        }
    }

    fun removeBackgroundOnSelectedLayer() {
        val layer = ensureEditableRasterLayer() ?: return
        val bmp = layer.rasterBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Removing backdrop offline...") }
            val cutout = withContext(Dispatchers.Default) {
                SelectionEngine.removeBackgroundOffline(bmp, sensitivity = _uiState.value.brushSettings.tolerance.coerceIn(20, 70))
            }
            updateLayerById(layer.id, "Backdrop Cutout") { it.copy(rasterBitmap = cutout) }
            _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            _events.tryEmit("Backdrop removed locally on \"${layer.name}\".")
        }
    }

    fun applyLiveTransformHandle(scaleX: Float, scaleY: Float, rotationDegrees: Float) {
        val layer = _uiState.value.selectedLayer ?: return
        if (layer.locked) return
        updateLayerById(layer.id, commitHistoryLabel = null) {
            it.copy(
                transform = it.transform.copy(
                    scaleX = scaleX.coerceIn(-4f, 4f),
                    scaleY = scaleY.coerceIn(-4f, 4f),
                    rotationDegrees = rotationDegrees
                )
            )
        }
    }

    fun commitDirectTransformHistory(label: String = "Transform Layer") {
        val doc = _uiState.value.document
        history.push(doc, label)
        syncHistoryUi()
        schedulePreviewRender(immediate = true)
        scheduleCrashAutosave()
    }

    fun updateCropRect(rect: RectF) {
        _uiState.update { it.copy(cropRectNorm = rect) }
    }

    fun setCropAspectPreset(ratioW: Float?, ratioH: Float?) {
        if (ratioW == null || ratioH == null) {
            _uiState.update { it.copy(cropRectNorm = RectF(0.06f, 0.06f, 0.94f, 0.94f)) }
            return
        }
        val doc = _uiState.value.document
        val docAspect = doc.canvasWidth.toFloat() / max(1, doc.canvasHeight).toFloat()
        val targetAspect = ratioW / ratioH
        val normW: Float
        val normH: Float
        if (targetAspect > docAspect) {
            normW = 0.9f
            normH = (normW * docAspect / targetAspect).coerceIn(0.15f, 0.9f)
        } else {
            normH = 0.9f
            normW = (normH * targetAspect / docAspect).coerceIn(0.15f, 0.9f)
        }
        val l = (1f - normW) * 0.5f
        val t = (1f - normH) * 0.5f
        _uiState.update { it.copy(cropRectNorm = RectF(l, t, l + normW, t + normH)) }
    }

    fun applyCrop() {
        val state = _uiState.value
        val cropped = RenderEngine.cropDocument(state.document, state.cropRectNorm)
        commitDocumentChange(cropped, "Crop Canvas (${cropped.canvasWidth}×${cropped.canvasHeight})")
        _uiState.update { it.copy(cropRectNorm = RectF(0.08f, 0.08f, 0.92f, 0.92f), activeTool = EditorTool.MOVE) }
        _events.tryEmit("Cropped canvas to ${cropped.canvasWidth}×${cropped.canvasHeight}px.")
    }

    fun resizeCanvas(newWidth: Int, newHeight: Int) {
        val resized = RenderEngine.resizeDocument(_uiState.value.document, newWidth, newHeight)
        commitDocumentChange(resized, "Resize Canvas (${resized.canvasWidth}×${resized.canvasHeight})")
        _events.tryEmit("Resized canvas to ${resized.canvasWidth}×${resized.canvasHeight}px.")
    }

    fun updateAdjustments(commitHistory: Boolean = false, transform: (ColorAdjustments) -> ColorAdjustments) {
        val state = _uiState.value
        val sel = state.selectedLayer
        if (sel != null && sel.type == LayerType.ADJUSTMENT) {
            updateLayerById(sel.id, if (commitHistory) "Adjustment Layer" else null) {
                it.copy(adjustmentSpec = transform(it.adjustmentSpec ?: ColorAdjustments()))
            }
        } else {
            val updated = state.document.copy(globalAdjustments = transform(state.document.globalAdjustments))
            if (commitHistory) {
                commitDocumentChange(updated, "Color Adjustments")
            } else {
                _uiState.update { it.copy(document = updated, hasUnsavedChanges = true, documentRevision = it.documentRevision + 1) }
                schedulePreviewRender(immediate = false)
            }
        }
    }

    fun resetAdjustments() {
        updateAdjustments(commitHistory = true) { ColorAdjustments() }
    }

    fun updateFilter(config: FilterConfig, commitHistory: Boolean = false) {
        val updated = _uiState.value.document.copy(activeFilter = config)
        if (commitHistory) {
            commitDocumentChange(updated, "Filter: ${config.preset.label}")
        } else {
            _uiState.update { it.copy(document = updated, hasUnsavedChanges = true, documentRevision = it.documentRevision + 1) }
            schedulePreviewRender(immediate = false)
        }
    }

    // region Color Grade Presets (LUTs), Custom Fonts & EXIF Privacy Scrubber

    fun applyColorPreset(preset: ColorGradePreset) {
        val state = _uiState.value
        val sel = state.selectedLayer
        val updatedDoc = if (sel != null && sel.type == LayerType.ADJUSTMENT) {
            state.document.copy(
                layers = state.document.layers.map {
                    if (it.id == sel.id) it.copy(adjustmentSpec = preset.adjustments) else it
                },
                activeFilter = preset.filter
            )
        } else {
            state.document.copy(
                globalAdjustments = preset.adjustments,
                activeFilter = preset.filter
            )
        }
        commitDocumentChange(updatedDoc, "Preset: ${preset.name}")
        _events.tryEmit("Applied color preset \"${preset.name}\".")
    }

    fun saveCurrentAsColorPreset(name: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val adj = if (state.selectedLayer?.type == LayerType.ADJUSTMENT) {
                state.selectedLayer?.adjustmentSpec ?: state.document.globalAdjustments
            } else {
                state.document.globalAdjustments
            }
            val saved = extrasStore.saveCustomPreset(name, adj, state.document.activeFilter)
            _colorPresets.value = extrasStore.loadAllColorPresets()
            _events.tryEmit("Saved preset \"${saved.name}\" locally.")
        }
    }

    fun deleteCustomColorPreset(presetId: String) {
        viewModelScope.launch {
            _colorPresets.value = extrasStore.deleteCustomPreset(presetId)
            _events.tryEmit("Deleted custom preset.")
        }
    }

    fun importCustomFontUri(uri: Uri) {
        viewModelScope.launch {
            runCatching { extrasStore.importFontFromUri(uri) }
                .onSuccess { entry ->
                    _importedFonts.value = extrasStore.listImportedFonts()
                    val sel = _uiState.value.selectedLayer
                    if (sel != null && sel.type == LayerType.TEXT && sel.textSpec != null) {
                        updateSelectedTextSpec(commitHistory = true) {
                            it.copy(customFontPath = entry.filePath, customFontName = entry.displayName)
                        }
                    }
                    _events.tryEmit("Imported custom font \"${entry.displayName}\".")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to import .ttf/.otf font.")
                }
        }
    }

    fun deleteCustomFont(fontId: String) {
        viewModelScope.launch {
            _importedFonts.value = extrasStore.deleteImportedFont(fontId)
            _events.tryEmit("Removed custom font.")
        }
    }

    fun inspectPhotoExifUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Inspecting EXIF & GPS metadata...") }
            try {
                val report = PhotoExifEngine.inspectFromUri(getApplication(), uri)
                _exifInspection.value = uri to report
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Failed to read EXIF metadata.")
            } finally {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            }
        }
    }

    fun dismissExifInspector() {
        _exifInspection.value = null
    }

    fun scrubExifToUserUri(sourceUri: Uri, targetUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Scrubbing EXIF & GPS metadata...") }
            try {
                val bytes = PhotoExifEngine.scrubExifFromUriToTargetUri(getApplication(), sourceUri, targetUri)
                _events.tryEmit("Saved clean metadata-free photo (${bytes / 1024} KB).")
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "EXIF scrubbing failed.")
            } finally {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            }
        }
    }

    fun openScrubbedPhotoInEditor(sourceUri: Uri, onOpened: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Cleaning EXIF & loading photo...") }
            try {
                val displayName = queryUriDisplayName(sourceUri) ?: "Clean Photo"
                val cleanFile = File(exportCacheDir, "scrubbed_${System.currentTimeMillis()}.jpg")
                PhotoExifEngine.scrubExifFromUriToFile(getApplication(), sourceUri, cleanFile)
                val bmp = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(cleanFile.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true)
                } ?: error("Could not decode scrubbed photo.")
                runCatching { cleanFile.delete() }
                val baseLayer = PhotoLayer(name = "Clean Photo Layer", type = LayerType.RASTER, rasterBitmap = bmp)
                val doc = PhotoDocument(
                    name = "${displayName.substringBeforeLast('.').ifBlank { "Photo" }}_clean",
                    canvasWidth = bmp.width,
                    canvasHeight = bmp.height,
                    layers = listOf(baseLayer)
                )
                loadDocumentIntoEditor(doc, initialLabel = "Open Clean Photo (No EXIF)")
                _events.tryEmit("Opened EXIF-scrubbed clean photo in editor.")
                onOpened()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
                _events.tryEmit(e.localizedMessage ?: "Failed to open clean photo.")
            }
        }
    }

    // endregion

    // endregion

    // region Export & Bridge Transfers to PDF Studio

    fun exportToUserUri(
        format: PhotoExportFormat,
        quality: Int,
        exportWidth: Int,
        exportHeight: Int,
        preserveTransparency: Boolean,
        targetUri: Uri
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Exporting ${format.label}...") }
            try {
                val doc = _uiState.value.document
                val bytesWritten = if (format == PhotoExportFormat.PFS) {
                    repository.exportProjectToUserUri(doc, targetUri)
                } else {
                    val bmp = renderExportBitmap(doc, exportWidth, exportHeight)
                    try {
                        PhotoExportEngine.writeBitmapToUri(
                            context = getApplication(),
                            bitmap = bmp,
                            format = format,
                            quality = quality,
                            preserveTransparency = preserveTransparency,
                            targetUri = targetUri
                        )
                    } finally {
                        bmp.recycle()
                    }
                }
                _events.tryEmit("Exported ${format.extension.uppercase()} (${bytesWritten / 1024} KB).")
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Export failed.")
            } finally {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            }
        }
    }

    fun exportToCustomFolder(
        format: PhotoExportFormat,
        quality: Int,
        exportWidth: Int,
        exportHeight: Int,
        preserveTransparency: Boolean,
        suggestedFileName: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Exporting ${format.label} to custom folder...") }
            try {
                val doc = _uiState.value.document
                val targetResult = com.example.storage.CustomExportFolderManager.createDocumentInCustomFolder(
                    context = getApplication(),
                    category = com.example.storage.ExportCategory.PHOTO,
                    fileName = suggestedFileName,
                    mimeType = format.mimeType
                )
                val target = targetResult.getOrThrow()
                val bytesWritten = try {
                    val written = if (format == PhotoExportFormat.PFS) {
                        repository.exportProjectToUserUri(doc, target.documentUri)
                    } else {
                        val bmp = renderExportBitmap(doc, exportWidth, exportHeight)
                        try {
                            PhotoExportEngine.writeBitmapToUri(
                                context = getApplication(),
                                bitmap = bmp,
                                format = format,
                                quality = quality,
                                preserveTransparency = preserveTransparency,
                                targetUri = target.documentUri
                            )
                        } finally {
                            bmp.recycle()
                        }
                    }
                    if (written <= 0L) error("Export wrote zero bytes.")
                    written
                } catch (writeErr: Throwable) {
                    runCatching {
                        android.provider.DocumentsContract.deleteDocument(
                            getApplication<Application>().contentResolver,
                            target.documentUri
                        )
                    }
                    throw writeErr
                }
                _events.tryEmit("Saved to ${target.finalDisplayPath} (${bytesWritten / 1024} KB).")
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Export to custom folder failed.")
            } finally {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            }
        }
    }

    fun exportToTempFile(
        format: PhotoExportFormat,
        quality: Int,
        exportWidth: Int,
        exportHeight: Int,
        preserveTransparency: Boolean,
        onReady: (File, Uri, String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Rendering ${format.extension.uppercase()}...") }
            try {
                val doc = _uiState.value.document
                val safeName = doc.name.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").ifBlank { "pixelforge_export" }
                val outFile = File(exportCacheDir, "${safeName}_${System.currentTimeMillis()}.${format.extension}")
                if (format == PhotoExportFormat.PFS) {
                    com.example.photostudio.storage.PfsProjectSerializer.saveToPfsFile(doc, outFile)
                } else {
                    val bmp = renderExportBitmap(doc, exportWidth, exportHeight)
                    try {
                        PhotoExportEngine.encodeBitmapToFile(
                            bitmap = bmp,
                            format = format,
                            quality = quality,
                            preserveTransparency = preserveTransparency,
                            outputFile = outFile
                        )
                    } finally {
                        bmp.recycle()
                    }
                }
                val authority = "${getApplication<Application>().packageName}.ephemeral.fileprovider"
                val shareUri = FileProvider.getUriForFile(getApplication(), authority, outFile)
                onReady(outFile, shareUri, "${safeName}.${format.extension}")
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Export preparation failed.")
            } finally {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            }
        }
    }

    private suspend fun renderExportBitmap(doc: PhotoDocument, exportWidth: Int, exportHeight: Int): Bitmap =
        withContext(Dispatchers.Default) {
            val full = RenderEngine.renderComposite(doc, maxDimension = null, applyGlobalAdjustmentsAndFilter = true)
            val targetW = exportWidth.coerceIn(32, 4096)
            val targetH = exportHeight.coerceIn(32, 4096)
            if (full.width == targetW && full.height == targetH) {
                full
            } else {
                val scaled = Bitmap.createScaledBitmap(full, targetW, targetH, true)
                full.recycle()
                scaled
            }
        }

    // endregion

    // region Internal Helpers

    private fun ensureEditableRasterLayer(): PhotoLayer? {
        val state = _uiState.value
        val sel = state.selectedLayer
        if (sel != null && sel.locked) {
            _events.tryEmit("Layer \"${sel.name}\" is locked. Unlock it in Layers to edit.")
            return null
        }
        if (sel != null && sel.type == LayerType.RASTER && sel.rasterBitmap != null) return sel
        val fallback = state.document.layers.lastOrNull { it.type == LayerType.RASTER && !it.locked && it.rasterBitmap != null }
        if (fallback != null) {
            _uiState.update { it.copy(selectedLayerId = fallback.id) }
            return fallback
        }
        _events.tryEmit("Add or select an unlocked Raster layer to use this tool.")
        return null
    }

    private fun updateLayerById(
        layerId: String,
        commitHistoryLabel: String?,
        transform: (PhotoLayer) -> PhotoLayer
    ) {
        val doc = _uiState.value.document
        val updatedLayers = doc.layers.map { if (it.id == layerId) transform(it) else it }
        val newDoc = doc.copy(layers = updatedLayers)
        if (commitHistoryLabel != null) {
            commitDocumentChange(newDoc, commitHistoryLabel)
        } else {
            _uiState.update {
                it.copy(
                    document = newDoc,
                    hasUnsavedChanges = true,
                    documentRevision = it.documentRevision + 1
                )
            }
            schedulePreviewRender(immediate = false)
        }
    }

    private fun commitDocumentChange(
        newDoc: PhotoDocument,
        historyLabel: String,
        selectLayerId: String? = null
    ) {
        history.push(newDoc, historyLabel)
        _uiState.update { state ->
            state.copy(
                document = newDoc,
                selectedLayerId = selectLayerId ?: state.selectedLayerId,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                historyEntries = history.listLabels(),
                historyCursor = history.currentIndex,
                hasUnsavedChanges = true,
                documentRevision = state.documentRevision + 1
            )
        }
        schedulePreviewRender(immediate = true)
        scheduleCrashAutosave()
    }

    private fun syncHistoryUi() {
        _uiState.update {
            it.copy(
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                historyEntries = history.listLabels(),
                historyCursor = history.currentIndex,
                hasUnsavedChanges = true
            )
        }
    }

    private fun schedulePreviewRender(immediate: Boolean) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(28L)
            val state = _uiState.value
            val doc = state.document
            val showBefore = state.showBeforePreview
            val (rendered, hist) = withContext(Dispatchers.Default) {
                val bmp = RenderEngine.renderComposite(
                    document = doc,
                    maxDimension = 960,
                    applyGlobalAdjustmentsAndFilter = !showBefore
                )
                val h = AdjustmentEngine.computeRgbHistogram(bmp)
                bmp to h
            }
            _previewBitmap.value = rendered
            _histogram.value = hist
        }
    }

    private fun scheduleCrashAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(2_200L)
            val doc = _uiState.value.document
            if (doc.layers.isNotEmpty()) {
                repository.saveAutosaveRecovery(doc)
            }
        }
    }

    private fun queryUriDisplayName(uri: Uri): String? {
        return getApplication<Application>().contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx) else null
            } else null
        }
    }

    // endregion
}
