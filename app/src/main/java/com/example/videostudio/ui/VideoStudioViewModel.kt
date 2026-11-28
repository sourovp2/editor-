package com.example.videostudio.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostudio.ai.AiColorMatchResult
import com.example.videostudio.ai.AiDirectorPlan
import com.example.videostudio.ai.AiGeneratedCaption
import com.example.videostudio.ai.AiViralScript
import com.example.videostudio.ai.VideoAiStudioService
import com.example.videostudio.audio.VideoAudioEngine
import com.example.videostudio.export.VideoTimelineExporter
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.media.VideoMediaProbe
import com.example.videostudio.model.AudioPostSettings
import com.example.videostudio.model.AudioTrackRole
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.ColorCanvasConfig
import com.example.videostudio.model.ColorCanvasPresets
import com.example.videostudio.model.DeviceRuntimeMetrics
import com.example.videostudio.model.ExportBitratePreset
import com.example.videostudio.model.ExportJobStatus
import com.example.videostudio.model.ExportProfile
import com.example.videostudio.model.OverlayCornerShape
import com.example.videostudio.model.OverlayLayerKind
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.PreviewQuality
import com.example.videostudio.model.ProxyJobStatus
import com.example.videostudio.model.ProxyResolution
import com.example.videostudio.model.QualityInspectionReport
import com.example.videostudio.model.QualityIssueReportItem
import com.example.videostudio.model.QualityRepairKind
import com.example.videostudio.model.QualityScanStatus
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.TextAnimationType
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoAudioOverlay
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoOverlayLayer
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoProjectSummary
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.model.VideoVisualEffect
import com.example.videostudio.model.VideoWorkspaceTab
import com.example.videostudio.model.VoiceoverRecorderStatus
import com.example.videostudio.proxy.SmartProxyPerformanceEngine
import com.example.videostudio.render.VideoFrameCompositor
import com.example.videostudio.storage.VideoProjectStore
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String
)

data class VideoAiStudioUiState(
    val isRunningDirector: Boolean = false,
    val directorPlan: AiDirectorPlan? = null,
    val directorError: String? = null,
    val isRunningCaptions: Boolean = false,
    val generatedCaptions: List<AiGeneratedCaption> = emptyList(),
    val captionsError: String? = null,
    val isRunningScript: Boolean = false,
    val viralScript: AiViralScript? = null,
    val scriptError: String? = null,
    val isRunningColorMatch: Boolean = false,
    val colorMatchResult: AiColorMatchResult? = null,
    val colorMatchError: String? = null,
    val isStreamingChat: Boolean = false,
    val chatMessages: List<AiChatMessage> = emptyList(),
    val chatError: String? = null
)

data class VideoStudioUiState(
    val savedProjects: List<VideoProjectSummary> = emptyList(),
    val recoveryProject: VideoProject? = null,
    val activeProject: VideoProject = VideoProject(),
    val selectedClipId: String? = null,
    val selectedOverlayLayerId: String? = null,
    val selectedTextOverlayId: String? = null,
    val activeTab: VideoWorkspaceTab = VideoWorkspaceTab.TIMELINE,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val previewBitmap: Bitmap? = null,
    val previewLoading: Boolean = false,
    val previewSourceLabel: String = "No Clip",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isImporting: Boolean = false,
    val deviceMetrics: DeviceRuntimeMetrics? = null,
    val proxyJobStatus: ProxyJobStatus = ProxyJobStatus(),
    val qualityScanStatus: QualityScanStatus = QualityScanStatus(),
    val inspectionReport: QualityInspectionReport? = null,
    val exportJobStatus: ExportJobStatus = ExportJobStatus(),
    val voiceoverStatus: VoiceoverRecorderStatus = VoiceoverRecorderStatus(),
    val aiState: VideoAiStudioUiState = VideoAiStudioUiState(),
    val relinkTargetClipId: String? = null
)

class VideoStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val store = VideoProjectStore(File(application.filesDir, "videostudio"))
    private val overlaysDir = File(application.filesDir, "videostudio/overlays").apply { mkdirs() }
    private val mediaProbe = VideoMediaProbe(application)
    private val proxyEngine = SmartProxyPerformanceEngine(application, mediaProbe)
    private val qualityInspector = SmartVideoQualityInspector(mediaProbe)
    private val audioEngine = VideoAudioEngine(application)
    private val exporter = VideoTimelineExporter(application)
    private val aiService = VideoAiStudioService()

    private val _uiState = MutableStateFlow(VideoStudioUiState())
    val uiState: StateFlow<VideoStudioUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()

    private var previewJob: Job? = null
    private var voiceoverTickerJob: Job? = null
    private var proxyJob: Job? = null
    private var qualityJob: Job? = null
    private var exportJob: Job? = null
    private var aiJob: Job? = null

    init {
        refreshDashboard()
    }

    fun refreshDashboard() {
        viewModelScope.launch(Dispatchers.IO) {
            val projects = store.listProjects()
            val recovery = store.loadRecoverySnapshot()
            val metrics = proxyEngine.readDeviceRuntimeMetrics()
            _uiState.update {
                it.copy(
                    savedProjects = projects,
                    recoveryProject = recovery,
                    deviceMetrics = metrics
                )
            }
        }
    }

    fun refreshDeviceMetrics() {
        viewModelScope.launch(Dispatchers.IO) {
            val metrics = proxyEngine.readDeviceRuntimeMetrics()
            _uiState.update { it.copy(deviceMetrics = metrics) }
        }
    }

    fun createNewProject(
        name: String = "Video Project ${System.currentTimeMillis() % 1000}",
        targetAspectRatio: TargetAspectRatio = TargetAspectRatio.RATIO_16_9,
        onReady: () -> Unit
    ) {
        stopPlayback()
        undoStack.clear()
        redoStack.clear()
        val metrics = proxyEngine.readDeviceRuntimeMetrics()
        val fresh = VideoProject(
            name = name,
            targetAspectRatio = targetAspectRatio,
            preferredProxyResolution = metrics.tier.defaultProxyResolution
        )
        _uiState.update {
            it.copy(
                activeProject = fresh,
                selectedClipId = null,
                playheadMs = 0L,
                previewBitmap = null,
                previewSourceLabel = "No Clip",
                activeTab = VideoWorkspaceTab.TIMELINE,
                canUndo = false,
                canRedo = false,
                inspectionReport = null,
                exportJobStatus = ExportJobStatus(),
                deviceMetrics = metrics
            )
        }
        onReady()
    }

    fun openSavedProject(projectId: String, onOpened: () -> Unit) {
        stopPlayback()
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = store.loadProject(projectId) ?: return@launch
            val refreshedClips = loaded.clips.map { clip ->
                val exists = clip.isColorCanvas || File(clip.originalPath).exists()
                val proxyValid = !clip.proxyPath.isNullOrBlank() && File(clip.proxyPath).exists()
                clip.copy(
                    mediaAvailable = exists,
                    proxyPath = if (proxyValid) clip.proxyPath else null,
                    proxyResolution = if (proxyValid) clip.proxyResolution else ProxyResolution.ORIGINAL
                )
            }
            val project = loaded.copy(clips = refreshedClips)
            undoStack.clear()
            redoStack.clear()
            val metrics = proxyEngine.readDeviceRuntimeMetrics()
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        activeProject = project,
                        selectedClipId = project.clips.firstOrNull()?.id,
                        playheadMs = 0L,
                        activeTab = VideoWorkspaceTab.TIMELINE,
                        canUndo = false,
                        canRedo = false,
                        inspectionReport = null,
                        exportJobStatus = ExportJobStatus(),
                        deviceMetrics = metrics
                    )
                }
                loadPreviewForPlayhead(0L)
                onOpened()
            }
        }
    }

    fun restoreRecoveryProject(onRestored: () -> Unit) {
        val snapshot = _uiState.value.recoveryProject ?: return
        stopPlayback()
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                activeProject = snapshot,
                selectedClipId = snapshot.clips.firstOrNull()?.id,
                playheadMs = 0L,
                recoveryProject = null,
                activeTab = VideoWorkspaceTab.TIMELINE,
                canUndo = false,
                canRedo = false
            )
        }
        viewModelScope.launch(Dispatchers.IO) { store.clearRecoverySnapshot() }
        loadPreviewForPlayhead(0L)
        _events.tryEmit("Recovered unsaved video project.")
        onRestored()
    }

    fun dismissRecoveryProject() {
        _uiState.update { it.copy(recoveryProject = null) }
        viewModelScope.launch(Dispatchers.IO) { store.clearRecoverySnapshot() }
    }

    fun deleteSavedProject(projectId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            store.deleteProject(projectId)
            refreshDashboard()
        }
        _events.tryEmit("Project deleted from local storage.")
    }

    fun importVideos(uris: List<Uri>, autoOpenEditor: (() -> Unit)? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            val importedClips = mutableListOf<VideoClip>()
            for (uri in uris) {
                val res = mediaProbe.importUriToLocalStorage(uri)
                res.onSuccess { clip -> importedClips.add(clip) }
                    .onFailure { err -> _events.tryEmit("Import skipped: ${err.message}") }
            }
            _uiState.update { it.copy(isImporting = false) }
            if (importedClips.isEmpty()) return@launch

            mutateProject("Imported ${importedClips.size} clip(s)") { proj ->
                proj.copy(clips = proj.clips + importedClips)
            }
            val firstNewId = importedClips.first().id
            _uiState.update { it.copy(selectedClipId = it.selectedClipId ?: firstNewId) }
            loadPreviewForPlayhead(_uiState.value.playheadMs)
            autoOpenEditor?.invoke()

            // Background lightweight filmstrip + waveform enrichment (memory-safe, non-blocking)
            enrichClipsInBackground(importedClips)

            // Auto-proxy trigger if enabled and media exceeds device RAM tier threshold
            val project = _uiState.value.activeProject
            val metrics = withContext(Dispatchers.IO) { proxyEngine.readDeviceRuntimeMetrics() }
            _uiState.update { it.copy(deviceMetrics = metrics) }
            if (project.autoProxyEnabled) {
                val heavyClip = importedClips.firstOrNull { proxyEngine.shouldAutoGenerateProxy(it, metrics) }
                if (heavyClip != null && !_uiState.value.proxyJobStatus.isRunning) {
                    generateProxyForClip(heavyClip.id, project.preferredProxyResolution)
                }
            }
        }
    }

    /**
     * Launches a brand-new video project pre-populated with a Blank / Black / Solid / Multi-Color
     * background screen so users can create status, lyrics, intro, or quote videos without uploading any video.
     */
    fun createNewColorScreenProject(
        presetLabel: String = "Black Screen",
        config: ColorCanvasConfig = ColorCanvasPresets.ALL.first().config,
        targetAspectRatio: TargetAspectRatio = TargetAspectRatio.RATIO_9_16,
        durationMs: Long = 10_000L,
        onReady: () -> Unit
    ) {
        createNewProject(
            name = "$presetLabel Video",
            targetAspectRatio = targetAspectRatio
        ) {
            addColorCanvasClip(config = config, label = presetLabel, durationMs = durationMs)
            onReady()
        }
    }

    /**
     * Adds a procedural Black, Solid, or Multi-Color Gradient screen clip directly onto the V1 timeline.
     */
    fun addColorCanvasClip(
        config: ColorCanvasConfig,
        label: String = "Color Screen",
        durationMs: Long = 5_000L
    ) {
        stopPlayback()
        val project = _uiState.value.activeProject
        val (w, h) = when (project.targetAspectRatio) {
            TargetAspectRatio.RATIO_16_9 -> 1920 to 1080
            TargetAspectRatio.RATIO_9_16 -> 1080 to 1920
            TargetAspectRatio.RATIO_1_1 -> 1080 to 1080
        }
        val safeDuration = durationMs.coerceIn(1_000L, 120_000L)
        val newClip = VideoClip(
            displayName = label.trim().ifBlank { "Color Screen" },
            originalPath = "canvas://color/${UUID.randomUUID()}",
            durationMs = safeDuration,
            trimStartMs = 0L,
            trimEndMs = safeDuration,
            width = w,
            height = h,
            hasAudio = false,
            codecSupported = true,
            mediaAvailable = true,
            colorCanvas = config
        )
        mutateProject("Added $label (${safeDuration / 1000}s) to timeline") { proj ->
            proj.copy(clips = proj.clips + newClip)
        }
        val startOffset = computeClipTimelineStartMs(_uiState.value.activeProject, newClip.id)
        _uiState.update { it.copy(selectedClipId = newClip.id, playheadMs = startOffset) }
        loadPreviewForPlayhead(startOffset)
    }

    /**
     * Live-updates an existing Color Canvas clip's colors, multi-color gradient style, label, or duration.
     */
    fun updateColorCanvasClip(
        clipId: String,
        config: ColorCanvasConfig,
        label: String? = null,
        durationMs: Long? = null
    ) {
        mutateProject(null) { proj ->
            proj.copy(
                clips = proj.clips.map { clip ->
                    if (clip.id == clipId && clip.isColorCanvas) {
                        val safeDur = (durationMs ?: clip.durationMs).coerceIn(1_000L, 120_000L)
                        clip.copy(
                            displayName = label?.trim()?.takeIf { it.isNotBlank() } ?: clip.displayName,
                            durationMs = safeDur,
                            trimStartMs = 0L,
                            trimEndMs = safeDur,
                            colorCanvas = config
                        )
                    } else clip
                }
            )
        }
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    private fun enrichClipsInBackground(clips: List<VideoClip>) {
        viewModelScope.launch(Dispatchers.IO) {
            val metrics = proxyEngine.readDeviceRuntimeMetrics()
            val thumbBudget = metrics.tier.thumbnailCacheBudgetMb.toLong() * 1024L * 1024L
            for (clip in clips) {
                val thumbs = mediaProbe.generateFilmstripThumbnails(clip, count = 6, maxCacheBudgetBytes = thumbBudget)
                val audio = if (clip.hasAudio) {
                    mediaProbe.analyzeAudioWaveformAndWindows(clip.originalPath, targetBars = 36)
                } else null
                _uiState.update { state ->
                    val updatedClips = state.activeProject.clips.map { existing ->
                        if (existing.id == clip.id) {
                            existing.copy(
                                thumbnailPaths = thumbs.ifEmpty { existing.thumbnailPaths },
                                waveformPeaks = audio?.waveformBars ?: existing.waveformPeaks
                            )
                        } else existing
                    }
                    state.copy(activeProject = state.activeProject.copy(clips = updatedClips))
                }
            }
            refreshDeviceMetrics()
        }
    }

    fun selectTab(tab: VideoWorkspaceTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == VideoWorkspaceTab.PROXY_PERF) {
            refreshDeviceMetrics()
        }
    }

    fun selectClip(clipId: String) {
        _uiState.update { it.copy(selectedClipId = clipId) }
        val offset = computeClipTimelineStartMs(_uiState.value.activeProject, clipId)
        seekTo(offset)
    }

    fun selectClipInPlace(clipId: String) {
        _uiState.update { it.copy(selectedClipId = clipId) }
    }

    fun deselectClip() {
        _uiState.update { it.copy(selectedClipId = null) }
    }

    fun seekTo(timelineMs: Long) {
        val maxMs = _uiState.value.activeProject.totalDurationMs.coerceAtLeast(0L)
        val clamped = timelineMs.coerceIn(0L, maxMs)
        _uiState.update { it.copy(playheadMs = clamped) }
        loadPreviewForPlayhead(clamped)
    }

    fun nudgePlayhead(deltaMs: Long) {
        stopPlayback()
        seekTo(_uiState.value.playheadMs + deltaMs)
    }

    fun togglePlayback() {
        if (_uiState.value.isPlaying) {
            stopPlayback()
            return
        }
        val total = _uiState.value.activeProject.totalDurationMs
        if (total <= 0L) return
        if (_uiState.value.playheadMs >= total - 150L) {
            _uiState.update { it.copy(playheadMs = 0L) }
        }
        _uiState.update { it.copy(isPlaying = true) }
    }

    fun onRealtimePlayheadTick(timelineMs: Long) {
        val maxMs = _uiState.value.activeProject.totalDurationMs.coerceAtLeast(0L)
        _uiState.update { it.copy(playheadMs = timelineMs.coerceIn(0L, maxMs)) }
    }

    fun onRealtimePlaybackCompleted() {
        _uiState.update { it.copy(isPlaying = false) }
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    fun stopPlayback() {
        val wasPlaying = _uiState.value.isPlaying
        _uiState.update { it.copy(isPlaying = false) }
        if (wasPlaying) {
            loadPreviewForPlayhead(_uiState.value.playheadMs)
        }
    }

    fun loadPreviewForPlayhead(timelineMs: Long) {
        val project = _uiState.value.activeProject
        val resolved = resolveClipAtTimelineMs(project, timelineMs)
        if (resolved == null) {
            _uiState.update { it.copy(previewBitmap = null, previewSourceLabel = "No Clip") }
            return
        }
        val (clip, clipOffsetMs) = resolved
        if (clip.isColorCanvas && clip.colorCanvas != null) {
            val canvasCfg = clip.colorCanvas
            val maxW = project.previewQuality.maxPreviewWidth.coerceIn(360, 720)
            val ratio = project.targetAspectRatio.ratio
            val prevW = maxW
            val prevH = (maxW / ratio).toInt().coerceIn(240, 960)
            val label = "CANVAS • ${canvasCfg.style.label}"
            previewJob?.cancel()
            previewJob = viewModelScope.launch(Dispatchers.Default) {
                val bmp = VideoFrameCompositor.renderColorCanvasBitmap(
                    config = canvasCfg,
                    width = prevW,
                    height = prevH,
                    timelineMs = timelineMs
                )
                _uiState.update { it.copy(previewBitmap = bmp, previewLoading = false, previewSourceLabel = label) }
            }
            return
        }

        val proxyFilePath = clip.proxyPath
        val usingProxy = project.useProxyForPlayback && !proxyFilePath.isNullOrBlank() && File(proxyFilePath).exists()
        val mediaPath = if (usingProxy && proxyFilePath != null) proxyFilePath else clip.originalPath
        val label = if (usingProxy) "PROXY ${clip.proxyResolution.label}" else "ORIGINAL ${clip.orientedWidth}×${clip.orientedHeight}"

        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _uiState.update { it.copy(previewLoading = true, previewSourceLabel = label) }
            val bmp = mediaProbe.loadPreviewFrame(
                mediaPath = mediaPath,
                offsetMs = clipOffsetMs,
                maxWidth = project.previewQuality.maxPreviewWidth
            )
            _uiState.update { it.copy(previewBitmap = bmp, previewLoading = false, previewSourceLabel = label) }
        }
    }

    // =========================================================================
    // NON-DESTRUCTIVE TIMELINE EDITS + UNDO/REDO
    // =========================================================================

    fun trimClip(clipId: String, newStartMs: Long, newEndMs: Long) {
        mutateProject(null) { proj ->
            proj.copy(
                clips = proj.clips.map { clip ->
                    if (clip.id == clipId) {
                        val safeStart = newStartMs.coerceIn(0L, (clip.durationMs - 200L).coerceAtLeast(0L))
                        val safeEnd = newEndMs.coerceIn(safeStart + 200L, clip.durationMs)
                        clip.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
                    } else clip
                }
            )
        }
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    fun splitSelectedClipAtPlayhead() {
        val project = _uiState.value.activeProject
        val resolved = resolveClipAtTimelineMs(project, _uiState.value.playheadMs) ?: return
        val (clip, offsetMs) = resolved
        if (offsetMs - clip.trimStartMs < 250L || clip.trimEndMs - offsetMs < 250L) {
            _events.tryEmit("Move playhead away from clip edge to split.")
            return
        }
        val firstHalf = clip.copy(trimEndMs = offsetMs)
        val secondHalf = clip.copy(
            id = UUID.randomUUID().toString(),
            displayName = "${clip.displayName} (Part 2)",
            trimStartMs = offsetMs
        )
        mutateProject("Split clip at ${SmartVideoQualityInspector.formatShortTime(offsetMs)}") { proj ->
            val idx = proj.clips.indexOfFirst { it.id == clip.id }
            if (idx < 0) proj else {
                val list = proj.clips.toMutableList()
                list[idx] = firstHalf
                list.add(idx + 1, secondHalf)
                proj.copy(clips = list)
            }
        }
        _uiState.update { it.copy(selectedClipId = secondHalf.id) }
    }

    fun moveClip(clipId: String, delta: Int) {
        val clips = _uiState.value.activeProject.clips
        val idx = clips.indexOfFirst { it.id == clipId }
        val target = idx + delta
        if (idx < 0 || target !in clips.indices) return
        mutateProject(null) { proj ->
            val list = proj.clips.toMutableList()
            val item = list.removeAt(idx)
            list.add(target, item)
            proj.copy(clips = list)
        }
    }

    fun deleteClip(clipId: String) {
        mutateProject("Removed clip from timeline") { proj ->
            proj.copy(clips = proj.clips.filterNot { it.id == clipId })
        }
        val remaining = _uiState.value.activeProject.clips
        _uiState.update {
            it.copy(
                selectedClipId = remaining.firstOrNull()?.id,
                playheadMs = it.playheadMs.coerceIn(0L, _uiState.value.activeProject.totalDurationMs)
            )
        }
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    fun toggleMuteClip(clipId: String) {
        mutateProject(null) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) it.copy(isMuted = !it.isMuted) else it })
        }
    }

    fun toggleMuteAllClips() {
        val clips = _uiState.value.activeProject.clips
        if (clips.isEmpty()) return
        val anyUnmuted = clips.any { !it.isMuted }
        mutateProject(if (anyUnmuted) "Muted original video audio" else "Unmuted original video audio") { proj ->
            proj.copy(clips = proj.clips.map { it.copy(isMuted = anyUnmuted) })
        }
    }

    fun duplicateClip(clipId: String) {
        val clips = _uiState.value.activeProject.clips
        val idx = clips.indexOfFirst { it.id == clipId }
        if (idx < 0) return
        val src = clips[idx]
        val clone = src.copy(
            id = UUID.randomUUID().toString(),
            displayName = "${src.displayName} (Copy)"
        )
        mutateProject("Duplicated clip") { proj ->
            val list = proj.clips.toMutableList()
            list.add((idx + 1).coerceAtMost(list.size), clone)
            proj.copy(clips = list)
        }
        _uiState.update { it.copy(selectedClipId = clone.id) }
    }

    fun trimClipLeftToPlayhead() {
        val project = _uiState.value.activeProject
        val resolved = resolveClipAtTimelineMs(project, _uiState.value.playheadMs) ?: return
        val (clip, sourceOffsetMs) = resolved
        if (sourceOffsetMs <= clip.trimStartMs + 50L || clip.trimEndMs - sourceOffsetMs < 250L) {
            _events.tryEmit("Move playhead inside the clip to trim left.")
            return
        }
        val clipStartTl = computeClipTimelineStartMs(project, clip.id)
        trimClip(clip.id, sourceOffsetMs, clip.trimEndMs)
        seekTo(clipStartTl)
        _events.tryEmit("Trimmed left of playhead")
    }

    fun trimClipRightToPlayhead() {
        val project = _uiState.value.activeProject
        val resolved = resolveClipAtTimelineMs(project, _uiState.value.playheadMs) ?: return
        val (clip, sourceOffsetMs) = resolved
        if (sourceOffsetMs >= clip.trimEndMs - 50L || sourceOffsetMs - clip.trimStartMs < 250L) {
            _events.tryEmit("Move playhead inside the clip to trim right.")
            return
        }
        trimClip(clip.id, clip.trimStartMs, sourceOffsetMs)
        _events.tryEmit("Trimmed right of playhead")
    }

    fun updateTextOverlayPosition(overlayId: String, posXNorm: Float, posYNorm: Float) {
        val clampedX = posXNorm.coerceIn(0.08f, 0.92f)
        val clampedY = posYNorm.coerceIn(0.08f, 0.92f)
        _uiState.update { state ->
            val updated = state.activeProject.textOverlays.map {
                if (it.id == overlayId) it.copy(posXNorm = clampedX, posYNorm = clampedY) else it
            }
            state.copy(activeProject = state.activeProject.copy(textOverlays = updated))
        }
    }

    fun setClipGainDb(clipId: String, gainDb: Float) {
        mutateProject(null) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) it.copy(audioGainDb = gainDb.coerceIn(-18f, 12f)) else it })
        }
    }

    fun renameProject(newName: String) {
        val clean = newName.trim().take(48)
        if (clean.isBlank()) return
        mutateProject(null) { it.copy(name = clean) }
    }

    fun setTargetAspectRatio(ratio: TargetAspectRatio) {
        mutateProject(null) { it.copy(targetAspectRatio = ratio) }
    }

    fun setCanvasFitMode(mode: CanvasFitMode) {
        mutateProject(null) { it.copy(canvasFitMode = mode) }
    }

    fun setExportProfile(profile: ExportProfile) {
        mutateProject(null) { it.copy(exportProfile = profile) }
    }

    fun setExportBitrate(preset: ExportBitratePreset) {
        mutateProject(null) { it.copy(exportBitrate = preset) }
    }

    fun setUniversalReencodeExport(enabled: Boolean) {
        mutateProject(null) { it.copy(universalReencodeExport = enabled) }
    }

    // =========================================================================
    // CREATIVE EDITING: SPEED, TRANSFORM, TRANSITIONS & COLOR GRADING
    // =========================================================================

    fun setClipSpeed(clipId: String, speed: Float) {
        val safe = speed.coerceIn(0.25f, 4.0f)
        mutateProject(null) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) it.copy(speed = safe) else it })
        }
    }

    fun rotateClip90(clipId: String) {
        mutateProject(null) { proj ->
            proj.copy(
                clips = proj.clips.map {
                    if (it.id == clipId) it.copy(extraRotationDegrees = (it.extraRotationDegrees + 90) % 360) else it
                }
            )
        }
    }

    fun toggleClipFlipH(clipId: String) {
        mutateProject(null) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) it.copy(flipHorizontal = !it.flipHorizontal) else it })
        }
    }

    fun toggleClipFlipV(clipId: String) {
        mutateProject(null) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) it.copy(flipVertical = !it.flipVertical) else it })
        }
    }

    fun setClipTransition(clipId: String, type: VideoTransitionType, durationMs: Long) {
        val safeDur = durationMs.coerceIn(200L, 1500L)
        mutateProject(null) { proj ->
            proj.copy(
                clips = proj.clips.map {
                    if (it.id == clipId) it.copy(transitionOut = type, transitionDurationMs = safeDur) else it
                }
            )
        }
    }

    fun updateClipColorGrade(clipId: String, grade: VideoColorGrade) {
        mutateProject(null) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) it.copy(colorGrade = grade) else it })
        }
    }

    // =========================================================================
    // KINEMASTER & FILMORA PRO FX: VISUAL FX, PAN & ZOOM, CHROMA KEY, REVERSE, FREEZE, PIP & STICKERS
    // =========================================================================

    fun setClipVisualEffect(clipId: String, effect: VideoVisualEffect, intensity: Float) {
        val safe = intensity.coerceIn(0.1f, 1f)
        mutateProject(null) { proj ->
            proj.copy(
                clips = proj.clips.map {
                    if (it.id == clipId) it.copy(visualEffect = effect, effectIntensity = safe) else it
                }
            )
        }
    }

    fun setClipPanZoom(clipId: String, preset: PanZoomPreset) {
        mutateProject(null) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == clipId) it.copy(panZoomPreset = preset) else it })
        }
    }

    fun setClipChromaKey(clipId: String, enabled: Boolean, colorArgb: Int, tolerance: Float) {
        val safeTol = tolerance.coerceIn(0.08f, 0.85f)
        mutateProject(null) { proj ->
            proj.copy(
                clips = proj.clips.map {
                    if (it.id == clipId) {
                        it.copy(
                            chromaKeyEnabled = enabled,
                            chromaKeyColorArgb = colorArgb,
                            chromaKeyTolerance = safeTol
                        )
                    } else it
                }
            )
        }
    }

    fun toggleClipReverse(clipId: String) {
        var nowReversed = false
        mutateProject(null) { proj ->
            proj.copy(
                clips = proj.clips.map {
                    if (it.id == clipId) {
                        nowReversed = !it.isReversed
                        it.copy(isReversed = nowReversed)
                    } else it
                }
            )
        }
        loadPreviewForPlayhead(_uiState.value.playheadMs)
        _events.tryEmit(if (nowReversed) "Reverse playback enabled (bakes into MP4 export)." else "Normal playback restored.")
    }

    fun insertFreezeFrameAtPlayhead() {
        val project = _uiState.value.activeProject
        val playhead = _uiState.value.playheadMs
        val resolved = resolveClipAtTimelineMs(project, playhead) ?: run {
            _events.tryEmit("Add a video clip before creating a Freeze Frame.")
            return
        }
        val (clip, offsetMs) = resolved
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = mediaProbe.loadPreviewFrame(
                mediaPath = clip.originalPath,
                offsetMs = offsetMs,
                maxWidth = 1080
            ) ?: run {
                _events.tryEmit("Could not capture current frame for Freeze Frame.")
                return@launch
            }
            val freezeFile = File(overlaysDir, "freeze_${System.currentTimeMillis()}.png")
            runCatching {
                FileOutputStream(freezeFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
            }.onSuccess {
                val total = project.totalDurationMs.coerceAtLeast(2500L)
                val layer = VideoOverlayLayer(
                    kind = OverlayLayerKind.IMAGE,
                    label = "Freeze ${SmartVideoQualityInspector.formatShortTime(playhead)}",
                    imagePath = freezeFile.absolutePath,
                    startMs = playhead.coerceIn(0L, (total - 300L).coerceAtLeast(0L)),
                    durationMs = 2500L.coerceAtMost(total),
                    posXNorm = 0.5f,
                    posYNorm = 0.5f,
                    scale = 1.0f,
                    cornerShape = OverlayCornerShape.RECT
                )
                withContext(Dispatchers.Main) {
                    mutateProject("Inserted 2.5s Freeze Frame at ${SmartVideoQualityInspector.formatShortTime(playhead)}") { proj ->
                        proj.copy(overlayLayers = proj.overlayLayers + layer)
                    }
                    _uiState.update { it.copy(selectedOverlayLayerId = layer.id) }
                }
            }.onFailure { err ->
                _events.tryEmit("Freeze frame failed: ${err.message}")
            }
        }
    }

    fun importPipImageOverlay(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dest = File(overlaysDir, "pip_${UUID.randomUUID()}.png")
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output, bufferSize = 32 * 1024) }
                } ?: error("Cannot read selected image.")
                dest
            }.onSuccess { dest ->
                val playhead = _uiState.value.playheadMs
                val total = _uiState.value.activeProject.totalDurationMs.coerceAtLeast(3000L)
                val layer = VideoOverlayLayer(
                    kind = OverlayLayerKind.IMAGE,
                    label = "PIP Photo",
                    imagePath = dest.absolutePath,
                    startMs = playhead.coerceIn(0L, (total - 500L).coerceAtLeast(0L)),
                    durationMs = 4000L.coerceAtMost(total),
                    posXNorm = 0.72f,
                    posYNorm = 0.28f,
                    scale = 0.44f,
                    cornerShape = OverlayCornerShape.ROUNDED
                )
                withContext(Dispatchers.Main) {
                    mutateProject("Added PIP Photo layer (drag on preview to move)") { proj ->
                        proj.copy(overlayLayers = proj.overlayLayers + layer)
                    }
                    _uiState.update { it.copy(selectedOverlayLayerId = layer.id) }
                }
            }.onFailure { err ->
                _events.tryEmit("PIP photo import failed: ${err.message}")
            }
        }
    }

    fun addStickerOverlay(glyph: String, label: String) {
        val playhead = _uiState.value.playheadMs
        val total = _uiState.value.activeProject.totalDurationMs.coerceAtLeast(3000L)
        val layer = VideoOverlayLayer(
            kind = OverlayLayerKind.STICKER,
            label = label,
            stickerGlyph = glyph,
            startMs = playhead.coerceIn(0L, (total - 500L).coerceAtLeast(0L)),
            durationMs = 3500L.coerceAtMost(total),
            posXNorm = 0.5f,
            posYNorm = 0.35f,
            scale = 0.46f
        )
        mutateProject("Added $label sticker") { proj ->
            proj.copy(overlayLayers = proj.overlayLayers + layer)
        }
        _uiState.update { it.copy(selectedOverlayLayerId = layer.id) }
    }

    fun selectOverlayLayer(id: String) {
        _uiState.update { it.copy(selectedOverlayLayerId = id) }
    }

    fun updateOverlayLayer(updated: VideoOverlayLayer) {
        mutateProject(null) { proj ->
            proj.copy(overlayLayers = proj.overlayLayers.map { if (it.id == updated.id) updated else it })
        }
    }

    fun updateOverlayLayerPosition(layerId: String, posXNorm: Float, posYNorm: Float) {
        val cx = posXNorm.coerceIn(0.06f, 0.94f)
        val cy = posYNorm.coerceIn(0.06f, 0.94f)
        _uiState.update { state ->
            val updated = state.activeProject.overlayLayers.map {
                if (it.id == layerId) it.copy(posXNorm = cx, posYNorm = cy) else it
            }
            state.copy(activeProject = state.activeProject.copy(overlayLayers = updated))
        }
    }

    fun deleteOverlayLayer(id: String) {
        mutateProject("Removed overlay layer") { proj ->
            proj.copy(overlayLayers = proj.overlayLayers.filterNot { it.id == id })
        }
        val remaining = _uiState.value.activeProject.overlayLayers
        _uiState.update { it.copy(selectedOverlayLayerId = remaining.firstOrNull()?.id) }
    }

    // =========================================================================
    // DEDICATED GEMINI AI VIDEO STUDIO (FIREBASE AI LOGIC)
    // =========================================================================

    private suspend fun extractSampleKeyframesForAi(project: VideoProject, maxFrames: Int = 3): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val total = project.totalDurationMs
            if (project.clips.isEmpty() || total <= 0L) return@withContext emptyList()
            val sampleTimes = if (maxFrames == 1) {
                listOf(_uiState.value.playheadMs.coerceIn(0L, total))
            } else {
                listOf(total / 6L, total / 2L, (total * 5L) / 6L).distinct().take(maxFrames)
            }
            sampleTimes.mapNotNull { tlMs ->
                val resolved = resolveClipAtTimelineMs(project, tlMs) ?: return@mapNotNull null
                mediaProbe.loadPreviewFrame(
                    mediaPath = resolved.first.activePlaybackPath(preferProxy = true),
                    offsetMs = resolved.second,
                    maxWidth = 480
                )
            }
        }

    fun runAiDirector(goal: String) {
        val project = _uiState.value.activeProject
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(aiState = it.aiState.copy(isRunningDirector = true, directorError = null))
            }
            val frames = extractSampleKeyframesForAi(project, maxFrames = 3)
            try {
                val plan = aiService.analyzeAndDirectVideo(project, frames, goal)
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningDirector = false, directorPlan = plan, directorError = null))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningDirector = false, directorError = e.message ?: "AI Director failed."))
                }
            } finally {
                frames.forEach { runCatching { it.recycle() } }
            }
        }
    }

    fun applyAiDirectorPlan() {
        val plan = _uiState.value.aiState.directorPlan ?: return
        val total = _uiState.value.activeProject.totalDurationMs.coerceAtLeast(3000L)
        mutateProject("Applied AI Director look to timeline!") { proj ->
            val updatedClips = proj.clips.mapIndexed { idx, clip ->
                clip.copy(
                    colorGrade = clip.colorGrade.copy(preset = plan.recommendedFilter),
                    visualEffect = plan.recommendedVisualEffect,
                    panZoomPreset = plan.recommendedPanZoom,
                    transitionOut = if (idx < proj.clips.lastIndex) plan.recommendedTransition else clip.transitionOut
                )
            }
            val addedTexts = buildList {
                if (plan.hookTitle.isNotBlank()) {
                    add(
                        VideoTextOverlay(
                            text = plan.hookTitle,
                            style = TextOverlayStyle.TITLE,
                            animation = TextAnimationType.POP_SCALE,
                            startMs = 0L,
                            durationMs = 2800L.coerceAtMost(total),
                            posXNorm = 0.5f,
                            posYNorm = 0.24f,
                            fontSizeSp = 24f,
                            textColorArgb = 0xFFFFD54F.toInt(),
                            bgColorArgb = 0xAA0A0E17.toInt()
                        )
                    )
                }
                if (plan.outroCta.isNotBlank() && total >= 3500L) {
                    val ctaDur = 2400L.coerceAtMost(total / 2)
                    add(
                        VideoTextOverlay(
                            text = plan.outroCta,
                            style = TextOverlayStyle.LOWER_THIRD,
                            animation = TextAnimationType.SLIDE_UP,
                            startMs = (total - ctaDur).coerceAtLeast(0L),
                            durationMs = ctaDur,
                            posXNorm = 0.5f,
                            posYNorm = 0.80f,
                            fontSizeSp = 18f,
                            textColorArgb = 0xFFFFFFFF.toInt(),
                            bgColorArgb = 0xCC7B2CBF.toInt()
                        )
                    )
                }
            }
            proj.copy(
                targetAspectRatio = plan.recommendedAspectRatio,
                clips = updatedClips,
                textOverlays = proj.textOverlays + addedTexts
            )
        }
    }

    fun runAiCaptions(languageLabel: String, topicHint: String) {
        val project = _uiState.value.activeProject
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(aiState = it.aiState.copy(isRunningCaptions = true, captionsError = null))
            }
            val frames = extractSampleKeyframesForAi(project, maxFrames = 3)
            try {
                val captions = aiService.generateTimedCaptions(project, frames, languageLabel, topicHint)
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningCaptions = false, generatedCaptions = captions, captionsError = null))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningCaptions = false, captionsError = e.message ?: "AI Captions failed."))
                }
            } finally {
                frames.forEach { runCatching { it.recycle() } }
            }
        }
    }

    fun applyAiCaptionsToTimeline() {
        val caps = _uiState.value.aiState.generatedCaptions
        if (caps.isEmpty()) return
        val overlays = caps.map { c ->
            VideoTextOverlay(
                text = c.text,
                style = TextOverlayStyle.SUBTITLE,
                animation = c.animation,
                startMs = c.startMs,
                durationMs = c.durationMs,
                posXNorm = 0.5f,
                posYNorm = 0.84f,
                fontSizeSp = 18f,
                textColorArgb = 0xFFFFFFFF.toInt(),
                bgColorArgb = 0xB8090C12.toInt()
            )
        }
        mutateProject("Added ${overlays.size} AI timed subtitles to timeline!") { proj ->
            proj.copy(textOverlays = proj.textOverlays + overlays)
        }
        _uiState.update { it.copy(selectedTextOverlayId = overlays.first().id) }
    }

    fun runAiScript(topic: String, languageLabel: String) {
        val aspect = _uiState.value.activeProject.targetAspectRatio
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(aiState = it.aiState.copy(isRunningScript = true, scriptError = null))
            }
            try {
                val script = aiService.generateViralScriptAndHook(topic, languageLabel, aspect)
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningScript = false, viralScript = script, scriptError = null))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningScript = false, scriptError = e.message ?: "AI Script failed."))
                }
            }
        }
    }

    fun applyAiHookToTimeline() {
        val script = _uiState.value.aiState.viralScript ?: return
        val total = _uiState.value.activeProject.totalDurationMs.coerceAtLeast(3000L)
        val hookOverlay = VideoTextOverlay(
            text = script.hookLine,
            style = TextOverlayStyle.TITLE,
            animation = TextAnimationType.POP_SCALE,
            startMs = 0L,
            durationMs = 3000L.coerceAtMost(total),
            posXNorm = 0.5f,
            posYNorm = 0.24f,
            fontSizeSp = 24f,
            textColorArgb = 0xFFFFD54F.toInt(),
            bgColorArgb = 0xB811151E.toInt()
        )
        mutateProject("Added AI Hook Title to timeline!") { proj ->
            proj.copy(textOverlays = proj.textOverlays + hookOverlay)
        }
        _uiState.update { it.copy(selectedTextOverlayId = hookOverlay.id) }
    }

    fun runAiColorMatch(moodPrompt: String) {
        val project = _uiState.value.activeProject
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(aiState = it.aiState.copy(isRunningColorMatch = true, colorMatchError = null))
            }
            val frames = extractSampleKeyframesForAi(project, maxFrames = 1)
            try {
                val res = aiService.matchColorMood(frames.firstOrNull(), moodPrompt)
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningColorMatch = false, colorMatchResult = res, colorMatchError = null))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(aiState = it.aiState.copy(isRunningColorMatch = false, colorMatchError = e.message ?: "AI Color Match failed."))
                }
            } finally {
                frames.forEach { runCatching { it.recycle() } }
            }
        }
    }

    fun applyAiColorMatch() {
        val res = _uiState.value.aiState.colorMatchResult ?: return
        val clips = _uiState.value.activeProject.clips
        if (clips.isEmpty()) {
            _events.tryEmit("Import a video clip first to apply AI Color Grade.")
            return
        }
        val targetId = _uiState.value.selectedClipId ?: clips.first().id
        mutateProject("Applied '${res.lookName}' AI Color Grade!") { proj ->
            proj.copy(
                clips = proj.clips.map {
                    if (it.id == targetId) {
                        it.copy(colorGrade = res.colorGrade, visualEffect = res.visualEffect)
                    } else it
                }
            )
        }
    }

    fun askAiAssistant(question: String) {
        val project = _uiState.value.activeProject
        val userMsg = AiChatMessage(isUser = true, text = question)
        val assistantMsgId = UUID.randomUUID().toString()
        val assistantPlaceholder = AiChatMessage(id = assistantMsgId, isUser = false, text = "")

        _uiState.update {
            it.copy(
                aiState = it.aiState.copy(
                    isStreamingChat = true,
                    chatError = null,
                    chatMessages = it.aiState.chatMessages + userMsg + assistantPlaceholder
                )
            )
        }

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            try {
                aiService.streamEditingAdvice(project, question).collect { partial ->
                    _uiState.update { state ->
                        val updated = state.aiState.chatMessages.map { msg ->
                            if (msg.id == assistantMsgId) msg.copy(text = partial) else msg
                        }
                        state.copy(aiState = state.aiState.copy(chatMessages = updated))
                    }
                }
                _uiState.update { it.copy(aiState = it.aiState.copy(isStreamingChat = false)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    val cleaned = state.aiState.chatMessages.filterNot { it.id == assistantMsgId && it.text.isBlank() }
                    state.copy(
                        aiState = state.aiState.copy(
                            isStreamingChat = false,
                            chatMessages = cleaned,
                            chatError = e.message ?: "AI Assistant error."
                        )
                    )
                }
            }
        }
    }

    // =========================================================================
    // TIMED TEXT, SUBTITLE, LOWER THIRD & WATERMARK OVERLAYS
    // =========================================================================

    fun addTextOverlay(style: TextOverlayStyle) {
        val playhead = _uiState.value.playheadMs
        val total = _uiState.value.activeProject.totalDurationMs.coerceAtLeast(3000L)
        val defaultText = when (style) {
            TextOverlayStyle.TITLE -> "Main Title"
            TextOverlayStyle.SUBTITLE -> "Subtitle caption"
            TextOverlayStyle.LOWER_THIRD -> "Speaker Name • Role"
            TextOverlayStyle.WATERMARK -> "@YourChannel"
        }
        val overlay = VideoTextOverlay(
            text = defaultText,
            style = style,
            startMs = playhead.coerceIn(0L, (total - 500L).coerceAtLeast(0L)),
            durationMs = if (style == TextOverlayStyle.WATERMARK) total else 3000L.coerceAtMost(total),
            posXNorm = if (style == TextOverlayStyle.WATERMARK) 0.80f else 0.5f,
            posYNorm = when (style) {
                TextOverlayStyle.TITLE -> 0.24f
                TextOverlayStyle.SUBTITLE -> 0.84f
                TextOverlayStyle.LOWER_THIRD -> 0.78f
                TextOverlayStyle.WATERMARK -> 0.12f
            },
            fontSizeSp = when (style) {
                TextOverlayStyle.TITLE -> 26f
                TextOverlayStyle.SUBTITLE -> 18f
                TextOverlayStyle.LOWER_THIRD -> 17f
                TextOverlayStyle.WATERMARK -> 14f
            },
            bgColorArgb = when (style) {
                TextOverlayStyle.LOWER_THIRD -> 0xCC1E293B.toInt()
                TextOverlayStyle.WATERMARK -> 0x00000000
                else -> 0x99000000.toInt()
            }
        )
        mutateProject("Added ${style.label} overlay") { proj ->
            proj.copy(textOverlays = proj.textOverlays + overlay)
        }
        _uiState.update { it.copy(selectedTextOverlayId = overlay.id) }
    }

    fun selectTextOverlay(id: String) {
        _uiState.update { it.copy(selectedTextOverlayId = id) }
    }

    fun updateTextOverlay(updated: VideoTextOverlay) {
        mutateProject(null) { proj ->
            proj.copy(textOverlays = proj.textOverlays.map { if (it.id == updated.id) updated else it })
        }
    }

    fun deleteTextOverlay(id: String) {
        mutateProject("Removed text overlay") { proj ->
            proj.copy(textOverlays = proj.textOverlays.filterNot { it.id == id })
        }
        val remaining = _uiState.value.activeProject.textOverlays
        _uiState.update { it.copy(selectedTextOverlayId = remaining.firstOrNull()?.id) }
    }

    // =========================================================================
    // BACKGROUND MUSIC, VOICEOVER RECORDING & OFFLINE AUDIO CLEANUP DSP
    // =========================================================================

    fun importAudioTrack(uri: Uri) {
        viewModelScope.launch {
            audioEngine.importAudioUri(uri, AudioTrackRole.MUSIC).onSuccess { overlay ->
                val anchored = overlay.copy(startTimelineMs = _uiState.value.playheadMs)
                mutateProject("Added music: ${anchored.displayName}") { proj ->
                    proj.copy(audioOverlays = proj.audioOverlays + anchored)
                }
            }.onFailure { err ->
                _events.tryEmit("Audio import failed: ${err.message}")
            }
        }
    }

    fun startVoiceoverRecording() {
        stopPlayback()
        val started = audioEngine.startVoiceoverRecording()
        started.onSuccess {
            val startedAt = System.currentTimeMillis()
            _uiState.update {
                it.copy(voiceoverStatus = VoiceoverRecorderStatus(isRecording = true, elapsedMs = 0L, levelNormalized = 0.08f))
            }
            voiceoverTickerJob?.cancel()
            voiceoverTickerJob = viewModelScope.launch {
                while (isActive && _uiState.value.voiceoverStatus.isRecording) {
                    delay(100L)
                    val elapsed = System.currentTimeMillis() - startedAt
                    val level = audioEngine.readMicLevelNormalized()
                    _uiState.update {
                        it.copy(
                            voiceoverStatus = VoiceoverRecorderStatus(
                                isRecording = true,
                                elapsedMs = elapsed,
                                levelNormalized = level
                            )
                        )
                    }
                }
            }
        }.onFailure { err ->
            _events.tryEmit("Could not start microphone: ${err.message}")
        }
    }

    fun stopVoiceoverRecording() {
        voiceoverTickerJob?.cancel()
        voiceoverTickerJob = null
        val startTl = _uiState.value.playheadMs
        val res = audioEngine.stopVoiceoverRecording(startTimelineMs = startTl)
        _uiState.update { it.copy(voiceoverStatus = VoiceoverRecorderStatus()) }
        res.onSuccess { track ->
            mutateProject("Saved voiceover (${SmartVideoQualityInspector.formatShortTime(track.durationMs)})") { proj ->
                proj.copy(audioOverlays = proj.audioOverlays + track)
            }
        }.onFailure { err ->
            _events.tryEmit("Voiceover save failed: ${err.message}")
        }
    }

    fun cancelVoiceoverRecording() {
        voiceoverTickerJob?.cancel()
        voiceoverTickerJob = null
        audioEngine.stopAndDiscardVoiceover()
        _uiState.update { it.copy(voiceoverStatus = VoiceoverRecorderStatus()) }
        _events.tryEmit("Voiceover discarded.")
    }

    fun updateAudioOverlay(updated: VideoAudioOverlay) {
        mutateProject(null) { proj ->
            proj.copy(audioOverlays = proj.audioOverlays.map { if (it.id == updated.id) updated else it })
        }
    }

    fun deleteAudioOverlay(id: String) {
        mutateProject("Removed audio track") { proj ->
            proj.copy(audioOverlays = proj.audioOverlays.filterNot { it.id == id })
        }
    }

    fun updateAudioPostSettings(settings: AudioPostSettings) {
        mutateProject(null) { proj ->
            proj.copy(audioPostSettings = settings)
        }
    }

    fun setPreferredProxyResolution(res: ProxyResolution) {
        mutateProject(null) { it.copy(preferredProxyResolution = res) }
    }

    fun setPreviewQuality(quality: PreviewQuality) {
        mutateProject(null) { it.copy(previewQuality = quality) }
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    fun setAutoProxyEnabled(enabled: Boolean) {
        mutateProject(null) { it.copy(autoProxyEnabled = enabled) }
    }

    fun setUseProxyForPlayback(enabled: Boolean) {
        mutateProject(null) { it.copy(useProxyForPlayback = enabled) }
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    fun setUseProxyForExport(enabled: Boolean) {
        mutateProject(null) { it.copy(useProxyForExport = enabled) }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        redoStack.addLast(_uiState.value.activeProject)
        _uiState.update {
            it.copy(
                activeProject = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        autosaveRecovery(previous)
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_uiState.value.activeProject)
        _uiState.update {
            it.copy(
                activeProject = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        autosaveRecovery(next)
        loadPreviewForPlayhead(_uiState.value.playheadMs)
    }

    fun saveActiveProject() {
        val project = _uiState.value.activeProject
        viewModelScope.launch(Dispatchers.IO) {
            val saved = store.saveProject(project)
            store.clearRecoverySnapshot()
            val list = store.listProjects()
            _uiState.update {
                it.copy(
                    activeProject = saved,
                    savedProjects = list,
                    recoveryProject = null
                )
            }
            _events.tryEmit("Saved '${saved.name}' locally.")
        }
    }

    // =========================================================================
    // PHASE 1A: SMART PROXY & PERFORMANCE ENGINE ACTIONS
    // =========================================================================

    fun generateProxyForClip(clipId: String, resolution: ProxyResolution) {
        val clip = _uiState.value.activeProject.clips.firstOrNull { it.id == clipId } ?: return
        proxyJob?.cancel()
        proxyJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    proxyJobStatus = ProxyJobStatus(
                        isRunning = true,
                        activeClipId = clip.id,
                        activeClipName = clip.displayName,
                        progress = 0.02f,
                        stageLabel = "Starting ${resolution.label} proxy..."
                    )
                )
            }
            try {
                val res = proxyEngine.generateProxy(clip, resolution) { progress, stage ->
                    _uiState.update {
                        it.copy(
                            proxyJobStatus = it.proxyJobStatus.copy(
                                progress = progress,
                                stageLabel = stage
                            )
                        )
                    }
                }
                res.onSuccess { outcome ->
                    _uiState.update { state ->
                        val updatedClips = state.activeProject.clips.map { c ->
                            if (c.id == outcome.clipId) {
                                c.copy(proxyPath = outcome.proxyFilePath, proxyResolution = outcome.resolution)
                            } else c
                        }
                        val updatedProject = state.activeProject.copy(clips = updatedClips)
                        autosaveRecovery(updatedProject)
                        state.copy(
                            activeProject = updatedProject,
                            proxyJobStatus = ProxyJobStatus(
                                isRunning = false,
                                progress = 1f,
                                lastResultMessage = "Proxy ready (${outcome.outputWidth}×${outcome.outputHeight}, ${formatMb(outcome.outputSizeBytes)})"
                            )
                        )
                    }
                    refreshDeviceMetrics()
                    loadPreviewForPlayhead(_uiState.value.playheadMs)
                    _events.tryEmit("Generated ${resolution.label} proxy for ${clip.displayName}")
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            proxyJobStatus = ProxyJobStatus(
                                isRunning = false,
                                lastResultMessage = err.message ?: "Proxy generation failed",
                                isError = true
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        proxyJobStatus = ProxyJobStatus(
                            isRunning = false,
                            lastResultMessage = "Proxy generation cancelled."
                        )
                    )
                }
            }
        }
    }

    fun generateProxiesForAllClips(resolution: ProxyResolution) {
        val clips = _uiState.value.activeProject.clips.filter { it.mediaAvailable && it.codecSupported }
        if (clips.isEmpty()) {
            _events.tryEmit("Add a video clip before generating proxies.")
            return
        }
        proxyJob?.cancel()
        proxyJob = viewModelScope.launch {
            var completed = 0
            try {
                for (clip in clips) {
                    _uiState.update {
                        it.copy(
                            proxyJobStatus = ProxyJobStatus(
                                isRunning = true,
                                activeClipId = clip.id,
                                activeClipName = clip.displayName,
                                progress = completed.toFloat() / clips.size.toFloat(),
                                stageLabel = "Encoding ${completed + 1}/${clips.size}: ${clip.displayName}"
                            )
                        )
                    }
                    val res = proxyEngine.generateProxy(clip, resolution) { p, stage ->
                        val overall = (completed + p) / clips.size.toFloat()
                        _uiState.update {
                            it.copy(
                                proxyJobStatus = it.proxyJobStatus.copy(
                                    progress = overall,
                                    stageLabel = stage
                                )
                            )
                        }
                    }
                    res.onSuccess { outcome ->
                        completed++
                        _uiState.update { state ->
                            val updatedClips = state.activeProject.clips.map { c ->
                                if (c.id == outcome.clipId) {
                                    c.copy(proxyPath = outcome.proxyFilePath, proxyResolution = outcome.resolution)
                                } else c
                            }
                            val updatedProject = state.activeProject.copy(clips = updatedClips)
                            autosaveRecovery(updatedProject)
                            state.copy(activeProject = updatedProject)
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        proxyJobStatus = ProxyJobStatus(
                            isRunning = false,
                            progress = 1f,
                            lastResultMessage = "Generated $completed/${clips.size} proxies (${resolution.label})."
                        )
                    )
                }
                refreshDeviceMetrics()
                loadPreviewForPlayhead(_uiState.value.playheadMs)
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        proxyJobStatus = ProxyJobStatus(
                            isRunning = false,
                            lastResultMessage = "Batch proxy job cancelled ($completed completed)."
                        )
                    )
                }
            }
        }
    }

    fun cancelProxyJob() {
        proxyJob?.cancel()
        proxyJob = null
    }

    fun clearAllCaches() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = proxyEngine.clearAllCaches()
            _uiState.update { state ->
                val clearedClips = state.activeProject.clips.map {
                    it.copy(proxyPath = null, proxyResolution = ProxyResolution.ORIGINAL, thumbnailPaths = emptyList())
                }
                state.copy(
                    activeProject = state.activeProject.copy(clips = clearedClips),
                    deviceMetrics = proxyEngine.readDeviceRuntimeMetrics()
                )
            }
            _events.tryEmit("Cleared ${formatMb(freed)} of proxy & thumbnail caches. Originals untouched.")
        }
    }

    // =========================================================================
    // PHASE 1B: SMART VIDEO QUALITY INSPECTOR ACTIONS
    // =========================================================================

    fun runQualityInspection() {
        val project = _uiState.value.activeProject
        if (project.clips.isEmpty()) {
            _events.tryEmit("Import at least one video clip to run Quality Inspection.")
            return
        }
        qualityJob?.cancel()
        qualityJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    qualityScanStatus = QualityScanStatus(
                        isRunning = true,
                        progress = 0.02f,
                        stageLabel = "Starting 14-point pre-export inspection..."
                    )
                )
            }
            try {
                val report = qualityInspector.inspectProject(project) { progress, stage, clipName ->
                    _uiState.update {
                        it.copy(
                            qualityScanStatus = QualityScanStatus(
                                isRunning = true,
                                progress = progress,
                                stageLabel = stage,
                                activeClipName = clipName
                            )
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        qualityScanStatus = QualityScanStatus(isRunning = false, progress = 1f),
                        inspectionReport = report
                    )
                }
                val issueMsg = if (report.issues.isEmpty()) {
                    "Quality Check passed — 0 issues detected."
                } else {
                    "Quality Check found ${report.issues.size} issue(s) across ${report.clipsScanned} clip(s)."
                }
                _events.tryEmit(issueMsg)
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(qualityScanStatus = QualityScanStatus(isRunning = false, stageLabel = "Cancelled"))
                }
            }
        }
    }

    fun cancelQualityInspection() {
        qualityJob?.cancel()
        qualityJob = null
    }

    fun jumpToIssue(issue: QualityIssueReportItem) {
        if (issue.clipId != null) {
            _uiState.update { it.copy(selectedClipId = issue.clipId) }
        }
        _uiState.update { it.copy(activeTab = VideoWorkspaceTab.TIMELINE) }
        seekTo(issue.timelineTimestampMs)
    }

    fun requestRelinkForClip(clipId: String) {
        _uiState.update { it.copy(relinkTargetClipId = clipId) }
    }

    fun completeRelinkClip(uri: Uri) {
        val targetId = _uiState.value.relinkTargetClipId ?: return
        _uiState.update { it.copy(relinkTargetClipId = null) }
        viewModelScope.launch {
            val probed = mediaProbe.importUriToLocalStorage(uri).getOrNull() ?: run {
                _events.tryEmit("Failed to relink selected video.")
                return@launch
            }
            mutateProject("Relinked clip media") { proj ->
                proj.copy(
                    clips = proj.clips.map { existing ->
                        if (existing.id == targetId) {
                            probed.copy(id = existing.id)
                        } else existing
                    }
                )
            }
            loadPreviewForPlayhead(_uiState.value.playheadMs)
            runQualityInspection()
        }
    }

    fun applyManualRepair(issue: QualityIssueReportItem) {
        when (issue.repairKind) {
            QualityRepairKind.TRIM_LEADING_ISSUE -> {
                val clipId = issue.clipId ?: return
                val clip = _uiState.value.activeProject.clips.firstOrNull { it.id == clipId } ?: return
                val newStart = (clip.trimStartMs + 500L).coerceAtMost((clip.trimEndMs - 250L).coerceAtLeast(clip.trimStartMs))
                trimClip(clipId, newStart, clip.trimEndMs)
                _events.tryEmit("Trimmed 500ms from start of ${clip.displayName}.")
                runQualityInspection()
            }
            QualityRepairKind.REDUCE_AUDIO_GAIN -> {
                val clipId = issue.clipId ?: return
                val clip = _uiState.value.activeProject.clips.firstOrNull { it.id == clipId } ?: return
                setClipGainDb(clipId, (clip.audioGainDb - 3f).coerceAtLeast(-12f))
                _events.tryEmit("Reduced ${clip.displayName} audio gain by -3 dB.")
                runQualityInspection()
            }
            QualityRepairKind.MATCH_EXPORT_PROFILE -> {
                mutateProject("Matched export settings to original source") { proj ->
                    proj.copy(
                        exportProfile = ExportProfile.ORIGINAL_PASSTHROUGH,
                        useProxyForExport = false
                    )
                }
                runQualityInspection()
            }
            QualityRepairKind.RELINK_MEDIA -> {
                issue.clipId?.let { requestRelinkForClip(it) }
            }
            QualityRepairKind.NONE -> jumpToIssue(issue)
        }
    }

    // =========================================================================
    // REAL LOCAL MP4 EXPORT
    // =========================================================================

    fun exportProjectMp4() {
        val project = _uiState.value.activeProject
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    exportJobStatus = ExportJobStatus(
                        isRunning = true,
                        progress = 0.05f,
                        stageLabel = "Preparing export..."
                    )
                )
            }
            val result = exporter.exportProjectToMp4(project) { progress, stage ->
                _uiState.update {
                    it.copy(exportJobStatus = it.exportJobStatus.copy(progress = progress, stageLabel = stage))
                }
            }
            result.onSuccess { outcome ->
                val modeTag = if (outcome.usedUniversalRenderer) "Universal H.264+AAC" else "Fast Passthrough"
                _uiState.update {
                    it.copy(
                        exportJobStatus = ExportJobStatus(
                            isRunning = false,
                            progress = 1f,
                            stageLabel = if (outcome.usedOriginalMedia) {
                                "$modeTag from ORIGINAL (${formatMb(outcome.fileSizeBytes)})"
                            } else {
                                "$modeTag from PROXY override (${formatMb(outcome.fileSizeBytes)})"
                            },
                            exportedFilePath = outcome.outputFile.absolutePath
                        )
                    )
                }
                _events.tryEmit("MP4 export ready (${formatMb(outcome.fileSizeBytes)}).")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        exportJobStatus = ExportJobStatus(
                            isRunning = false,
                            errorMessage = err.message ?: "Export failed"
                        )
                    )
                }
            }
        }
    }

    fun copyExportedMp4ToUri(destinationUri: Uri) {
        val path = _uiState.value.exportJobStatus.exportedFilePath ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) {
                _events.tryEmit("Exported file is no longer available.")
                return@launch
            }
            runCatching {
                var written = 0L
                getApplication<Application>().contentResolver.openOutputStream(destinationUri, "w")?.use { out ->
                    file.inputStream().use { input ->
                        written = input.copyTo(out, bufferSize = 64 * 1024)
                    }
                    out.flush()
                } ?: error("Cannot write to destination.")
                if (written <= 0L) error("Zero bytes written to destination.")
                written
            }.onSuccess { written ->
                _events.tryEmit("Saved MP4 to device storage (${formatMb(written)}).")
            }.onFailure { err ->
                _events.tryEmit("Save failed: ${err.message}")
            }
        }
    }

    fun saveExportedMp4ToCustomFolder() {
        val path = _uiState.value.exportJobStatus.exportedFilePath ?: return
        val safeBase = _uiState.value.activeProject.name
            .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            .take(36)
            .ifBlank { "pixelforge_video" }
        val fileName = "${safeBase}.mp4"
        viewModelScope.launch {
            val file = File(path)
            val result = com.example.storage.CustomExportFolderManager.saveFileToCustomFolder(
                context = getApplication(),
                sourceFile = file,
                category = com.example.storage.ExportCategory.VIDEO,
                displayName = fileName,
                mimeType = "video/mp4"
            )
            result.onSuccess { saved ->
                _events.tryEmit("Saved MP4 to ${saved.folderDisplayPath} (${formatMb(saved.bytesWritten)}).")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save MP4 to custom folder.")
            }
        }
    }

    fun dismissExportStatus() {
        _uiState.update { it.copy(exportJobStatus = ExportJobStatus()) }
    }

    private fun mutateProject(toastMessage: String?, transform: (VideoProject) -> VideoProject) {
        val current = _uiState.value.activeProject
        val next = transform(current).copy(updatedAtMs = System.currentTimeMillis())
        if (next == current) return
        if (undoStack.size >= 25) undoStack.removeFirst()
        undoStack.addLast(current)
        redoStack.clear()
        _uiState.update {
            it.copy(
                activeProject = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        autosaveRecovery(next)
        if (!toastMessage.isNullOrBlank()) {
            _events.tryEmit(toastMessage)
        }
    }

    private fun autosaveRecovery(project: VideoProject) {
        viewModelScope.launch(Dispatchers.IO) {
            store.saveRecoverySnapshot(project)
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
        voiceoverTickerJob?.cancel()
        audioEngine.stopAndDiscardVoiceover()
        previewJob?.cancel()
        proxyJob?.cancel()
        qualityJob?.cancel()
        exportJob?.cancel()
        aiJob?.cancel()
    }

    companion object {
        fun computeClipTimelineStartMs(project: VideoProject, clipId: String): Long {
            var cursor = 0L
            for (clip in project.clips) {
                if (clip.id == clipId) return cursor
                cursor += clip.effectiveDurationMs
            }
            return 0L
        }

        fun resolveClipAtTimelineMs(project: VideoProject, timelineMs: Long): Pair<VideoClip, Long>? {
            if (project.clips.isEmpty()) return null
            var cursor = 0L
            for (clip in project.clips) {
                val end = cursor + clip.effectiveDurationMs
                if (timelineMs <= end || clip == project.clips.last()) {
                    val localOffset = (timelineMs - cursor).coerceIn(0L, clip.effectiveDurationMs)
                    val scaledDelta = (localOffset * clip.safeSpeed).toLong()
                    val sourceOffset = if (clip.isReversed) {
                        (clip.trimEndMs - scaledDelta).coerceIn(clip.trimStartMs, clip.trimEndMs)
                    } else {
                        (clip.trimStartMs + scaledDelta).coerceIn(clip.trimStartMs, clip.trimEndMs)
                    }
                    return Pair(clip, sourceOffset)
                }
                cursor = end
            }
            return null
        }

        fun formatMb(bytes: Long): String {
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb < 0.1) "${bytes / 1024L} KB" else String.format("%.1f MB", mb)
        }
    }
}
