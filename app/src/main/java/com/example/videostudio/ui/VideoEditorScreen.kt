package com.example.videostudio.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.videostudio.model.ExportBitratePreset
import com.example.videostudio.model.ExportProfile
import java.io.File

private val ProCinemaDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF3B5C),
    onPrimary = Color.White,
    secondary = Color(0xFF00E5FF),
    onSecondary = Color(0xFF041318),
    tertiary = Color(0xFFFFC107),
    background = Color(0xFF090B10),
    surface = Color(0xFF121621),
    surfaceVariant = Color(0xFF1B2233),
    onBackground = Color(0xFFF2F5FA),
    onSurface = Color(0xFFF2F5FA),
    onSurfaceVariant = Color(0xFF9EAAC2),
    outlineVariant = Color(0xFF293349)
)

@Composable
fun VideoEditorScreen(
    videoViewModel: VideoStudioViewModel,
    onBackToVideoHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by videoViewModel.uiState.collectAsStateWithLifecycle()

    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var activeTray by remember { mutableStateOf(ProEditorToolTray.NONE) }

    BackHandler {
        when {
            isFullscreen -> isFullscreen = false
            activeTray != ProEditorToolTray.NONE -> activeTray = ProEditorToolTray.NONE
            state.selectedClipId != null -> videoViewModel.deselectClip()
            else -> {
                videoViewModel.stopPlayback()
                onBackToVideoHome()
            }
        }
    }

    val addVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) videoViewModel.importVideos(uris)
    }

    val pipImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) videoViewModel.importPipImageOverlay(uri)
    }

    val relinkVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) videoViewModel.completeRelinkClip(uri)
    }

    val saveMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        if (uri != null) videoViewModel.copyExportedMp4ToUri(uri)
    }

    LaunchedEffect(state.relinkTargetClipId) {
        if (state.relinkTargetClipId != null) {
            relinkVideoPicker.launch(arrayOf("video/*"))
        }
    }

    val clips = state.activeProject.clips
    val selectedClip = clips.firstOrNull { it.id == state.selectedClipId } ?: clips.firstOrNull()
    val selectedClipIdx = clips.indexOfFirst { it.id == selectedClip?.id }

    MaterialTheme(colorScheme = ProCinemaDarkColorScheme) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF090B10))
        ) {
            // =========================================================
            // 1. SLIM CINEMA TOP BAR (Back | Name | Ratio | Save | Export)
            // =========================================================
            if (!isFullscreen) {
                Surface(
                    color = Color(0xFF0E121B),
                    border = BorderStroke(0.5.dp, Color(0xFF1F2738)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                videoViewModel.stopPlayback()
                                onBackToVideoHome()
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("video_editor_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Video Studio",
                                tint = Color.White
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showRenameDialog = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = state.activeProject.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${state.activeProject.exportProfile.label} • ${state.activeProject.targetAspectRatio.label}",
                                fontSize = 10.sp,
                                color = Color(0xFF8C98B2),
                                maxLines = 1
                            )
                        }

                        // Dedicated Separate AI Video Studio Glowing Pill
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF7C3AED), Color(0xFFC026D3))
                                    )
                                )
                                .clickable {
                                    activeTray = if (activeTray == ProEditorToolTray.AI_STUDIO) ProEditorToolTray.NONE else ProEditorToolTray.AI_STUDIO
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("video_editor_ai_studio_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Open AI Video Studio",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "AI",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }

                        // Quick Aspect Ratio Pill (tap to open Ratio tray)
                        Surface(
                            onClick = {
                                activeTray = if (activeTray == ProEditorToolTray.RATIO) ProEditorToolTray.NONE else ProEditorToolTray.RATIO
                            },
                            color = Color(0xFF1A2131),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFF2D384F))
                        ) {
                            Text(
                                text = state.activeProject.targetAspectRatio.label.substringBefore(' '),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00E5FF),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                            )
                        }

                        IconButton(
                            onClick = { videoViewModel.saveActiveProject() },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("video_editor_save_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = "Save Project",
                                tint = Color(0xFFD5DEF0),
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        // Filmora / KineMaster Signature Gradient Export Button
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFFF3B5C), Color(0xFFFF6B35))
                                    )
                                )
                                .clickable {
                                    videoViewModel.stopPlayback()
                                    showExportDialog = true
                                }
                                .padding(horizontal = 13.dp, vertical = 7.dp)
                                .testTag("video_editor_export_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileUpload,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Export",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // =========================================================
            // 2. LARGE CINEMA PREVIEW MONITOR + TRANSPORT BAR
            // =========================================================
            VideoRealtimePreviewPlayer(
                state = state,
                onTogglePlay = { videoViewModel.togglePlayback() },
                onSeek = { videoViewModel.seekTo(it) },
                onNudge = { videoViewModel.nudgePlayhead(it) },
                onPlayheadTick = { videoViewModel.onRealtimePlayheadTick(it) },
                onPlaybackCompleted = { videoViewModel.onRealtimePlaybackCompleted() },
                onAddClip = {
                    addVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                },
                onOpenColorCanvas = {
                    activeTray = ProEditorToolTray.COLOR_CANVAS
                },
                onUndo = { videoViewModel.undo() },
                onRedo = { videoViewModel.redo() },
                isFullscreen = isFullscreen,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                onSelectTextOverlay = { id ->
                    videoViewModel.selectTextOverlay(id)
                    activeTray = ProEditorToolTray.TEXT
                },
                onDragTextOverlay = { id, nx, ny ->
                    videoViewModel.updateTextOverlayPosition(id, nx, ny)
                },
                onSelectOverlayLayer = { id ->
                    videoViewModel.selectOverlayLayer(id)
                    activeTray = ProEditorToolTray.LAYERS
                },
                onDragOverlayLayer = { id, nx, ny ->
                    videoViewModel.updateOverlayLayerPosition(id, nx, ny)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(
                        if (isFullscreen) 1f
                        else if (activeTray == ProEditorToolTray.AI_STUDIO) 0.34f
                        else if (activeTray == ProEditorToolTray.NONE) 0.48f
                        else 0.42f
                    )
            )

            // =========================================================
            // 3. PERSISTENT MULTI-TRACK FILMSTRIP TIMELINE OR PRO TRAY
            // =========================================================
            if (!isFullscreen) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(
                            if (activeTray == ProEditorToolTray.AI_STUDIO) 0.66f
                            else if (activeTray == ProEditorToolTray.NONE) 0.52f
                            else 0.58f
                        )
                        .background(Color(0xFF11151E))
                ) {
                    AnimatedContent(
                        targetState = activeTray,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "pro_editor_lower_workspace"
                    ) { tray ->
                        if (tray == ProEditorToolTray.NONE) {
                            VideoProTimeline(
                                state = state,
                                onSeek = { videoViewModel.seekTo(it) },
                                onSelectClip = { clipId ->
                                    videoViewModel.selectClipInPlace(clipId)
                                },
                                onDeselectClip = {
                                    videoViewModel.deselectClip()
                                },
                                onTrimClip = { id, s, e -> videoViewModel.trimClip(id, s, e) },
                                onOpenTransitionForClip = { clipId ->
                                    videoViewModel.selectClipInPlace(clipId)
                                    activeTray = ProEditorToolTray.TRANSITION
                                },
                                onSelectOverlayLayer = { id ->
                                    videoViewModel.selectOverlayLayer(id)
                                    activeTray = ProEditorToolTray.LAYERS
                                },
                                onOpenLayersQuick = {
                                    activeTray = ProEditorToolTray.LAYERS
                                },
                                onSelectTextOverlay = { id ->
                                    videoViewModel.selectTextOverlay(id)
                                    activeTray = ProEditorToolTray.TEXT
                                },
                                onAddTextQuick = {
                                    activeTray = ProEditorToolTray.TEXT
                                },
                                onOpenAudioQuick = {
                                    activeTray = ProEditorToolTray.AUDIO
                                },
                                onAddClip = {
                                    addVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                },
                                onOpenColorCanvas = {
                                    activeTray = ProEditorToolTray.COLOR_CANVAS
                                },
                                onToggleMuteAllOriginal = { videoViewModel.toggleMuteAllClips() },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                ProToolTrayHeader(
                                    title = tray.title,
                                    subtitle = when (tray) {
                                        ProEditorToolTray.AI_STUDIO -> "Gemini AI • Powered for Video Studio"
                                        ProEditorToolTray.COLOR_CANVAS -> "Create Black, Solid or Multi-Color Video Without Footage"
                                        else -> selectedClip?.displayName
                                    },
                                    onClose = { activeTray = ProEditorToolTray.NONE }
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    when (tray) {
                                        ProEditorToolTray.AI_STUDIO -> VideoAiStudioPanel(
                                            state = state,
                                            onRunDirector = { videoViewModel.runAiDirector(it) },
                                            onApplyDirectorPlan = { videoViewModel.applyAiDirectorPlan() },
                                            onRunCaptions = { lang, hint -> videoViewModel.runAiCaptions(lang, hint) },
                                            onApplyCaptions = { videoViewModel.applyAiCaptionsToTimeline() },
                                            onRunScript = { topic, lang -> videoViewModel.runAiScript(topic, lang) },
                                            onApplyHookToTimeline = { videoViewModel.applyAiHookToTimeline() },
                                            onRunColorMatch = { videoViewModel.runAiColorMatch(it) },
                                            onApplyColorMatch = { videoViewModel.applyAiColorMatch() },
                                            onAskAssistant = { videoViewModel.askAiAssistant(it) }
                                        )

                                        ProEditorToolTray.COLOR_CANVAS -> ColorCanvasProTray(
                                            selectedClip = selectedClip,
                                            onAddColorCanvas = { cfg, label, durMs ->
                                                videoViewModel.addColorCanvasClip(cfg, label, durMs)
                                            },
                                            onUpdateSelectedColorCanvas = { id, cfg, label, durMs ->
                                                videoViewModel.updateColorCanvasClip(id, cfg, label, durMs)
                                            }
                                        )

                                        ProEditorToolTray.LAYERS -> LayersProTray(
                                            state = state,
                                            onPickPipImage = {
                                                pipImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            },
                                            onAddSticker = { glyph, label -> videoViewModel.addStickerOverlay(glyph, label) },
                                            onSelectLayer = { videoViewModel.selectOverlayLayer(it) },
                                            onUpdateLayer = { videoViewModel.updateOverlayLayer(it) },
                                            onDeleteLayer = { videoViewModel.deleteOverlayLayer(it) }
                                        )

                                        ProEditorToolTray.EFFECTS -> EffectsProTray(
                                            clip = selectedClip,
                                            onEffectChange = { id, fx, intensity ->
                                                videoViewModel.setClipVisualEffect(id, fx, intensity)
                                            }
                                        )

                                        ProEditorToolTray.PAN_ZOOM -> PanZoomProTray(
                                            clip = selectedClip,
                                            onPanZoomChange = { id, preset -> videoViewModel.setClipPanZoom(id, preset) }
                                        )

                                        ProEditorToolTray.CHROMA_KEY -> ChromaKeyProTray(
                                            clip = selectedClip,
                                            onChromaChange = { id, en, col, tol ->
                                                videoViewModel.setClipChromaKey(id, en, col, tol)
                                            }
                                        )

                                        ProEditorToolTray.TRIM -> TrimProTray(
                                            clip = selectedClip,
                                            onTrimClip = { id, s, e -> videoViewModel.trimClip(id, s, e) },
                                            onSplitAtPlayhead = { videoViewModel.splitSelectedClipAtPlayhead() },
                                            onTrimLeftToPlayhead = { videoViewModel.trimClipLeftToPlayhead() },
                                            onTrimRightToPlayhead = { videoViewModel.trimClipRightToPlayhead() }
                                        )

                                        ProEditorToolTray.SPEED -> SpeedProTray(
                                            clip = selectedClip,
                                            onSpeedChange = { id, sp -> videoViewModel.setClipSpeed(id, sp) }
                                        )

                                        ProEditorToolTray.FILTER -> FilterProTray(
                                            clip = selectedClip,
                                            onColorGradeChange = { id, g -> videoViewModel.updateClipColorGrade(id, g) }
                                        )

                                        ProEditorToolTray.ADJUST -> AdjustProTray(
                                            clip = selectedClip,
                                            onColorGradeChange = { id, g -> videoViewModel.updateClipColorGrade(id, g) }
                                        )

                                        ProEditorToolTray.TRANSFORM -> TransformProTray(
                                            clip = selectedClip,
                                            clipIndex = selectedClipIdx,
                                            totalClips = clips.size,
                                            onRotate90 = { videoViewModel.rotateClip90(it) },
                                            onFlipH = { videoViewModel.toggleClipFlipH(it) },
                                            onFlipV = { videoViewModel.toggleClipFlipV(it) },
                                            onMoveClip = { id, delta -> videoViewModel.moveClip(id, delta) }
                                        )

                                        ProEditorToolTray.TRANSITION -> TransitionProTray(
                                            clip = selectedClip,
                                            onTransitionChange = { id, t, d -> videoViewModel.setClipTransition(id, t, d) }
                                        )

                                        ProEditorToolTray.VOLUME -> VolumeProTray(
                                            clip = selectedClip,
                                            onToggleMute = { videoViewModel.toggleMuteClip(it) },
                                            onGainChange = { id, db -> videoViewModel.setClipGainDb(id, db) }
                                        )

                                        ProEditorToolTray.RATIO -> RatioProTray(
                                            state = state,
                                            onAspectRatioChange = { videoViewModel.setTargetAspectRatio(it) },
                                            onCanvasFitChange = { videoViewModel.setCanvasFitMode(it) }
                                        )

                                        ProEditorToolTray.TEXT -> TextProTray(
                                            state = state,
                                            onAddTextOverlay = { videoViewModel.addTextOverlay(it) },
                                            onSelectTextOverlay = { videoViewModel.selectTextOverlay(it) },
                                            onUpdateTextOverlay = { videoViewModel.updateTextOverlay(it) },
                                            onDeleteTextOverlay = { videoViewModel.deleteTextOverlay(it) }
                                        )

                                        ProEditorToolTray.AUDIO -> AudioProTray(
                                            state = state,
                                            onImportMusic = { videoViewModel.importAudioTrack(it) },
                                            onStartVoiceover = { videoViewModel.startVoiceoverRecording() },
                                            onStopVoiceover = { videoViewModel.stopVoiceoverRecording() },
                                            onCancelVoiceover = { videoViewModel.cancelVoiceoverRecording() },
                                            onUpdateAudioOverlay = { videoViewModel.updateAudioOverlay(it) },
                                            onDeleteAudioOverlay = { videoViewModel.deleteAudioOverlay(it) },
                                            onUpdateAudioPost = { videoViewModel.updateAudioPostSettings(it) }
                                        )

                                        ProEditorToolTray.PROXY -> SmartProxyPerformancePanel(
                                            state = state,
                                            onSelectProxyRes = { videoViewModel.setPreferredProxyResolution(it) },
                                            onSelectPreviewQuality = { videoViewModel.setPreviewQuality(it) },
                                            onToggleAutoProxy = { videoViewModel.setAutoProxyEnabled(it) },
                                            onToggleUseProxyPlayback = { videoViewModel.setUseProxyForPlayback(it) },
                                            onToggleUseProxyExport = { videoViewModel.setUseProxyForExport(it) },
                                            onGenerateProxyForClip = { clipId, res -> videoViewModel.generateProxyForClip(clipId, res) },
                                            onGenerateAllProxies = { res -> videoViewModel.generateProxiesForAllClips(res) },
                                            onCancelProxyJob = { videoViewModel.cancelProxyJob() },
                                            onRefreshMetrics = { videoViewModel.refreshDeviceMetrics() },
                                            onClearCaches = { videoViewModel.clearAllCaches() }
                                        )

                                        ProEditorToolTray.INSPECTOR -> SmartQualityInspectorPanel(
                                            state = state,
                                            onRunInspection = { videoViewModel.runQualityInspection() },
                                            onCancelInspection = { videoViewModel.cancelQualityInspection() },
                                            onJumpToIssue = {
                                                videoViewModel.jumpToIssue(it)
                                                activeTray = ProEditorToolTray.NONE
                                            },
                                            onApplyRepair = { videoViewModel.applyManualRepair(it) }
                                        )

                                        ProEditorToolTray.NONE -> Unit
                                    }
                                }
                            }
                        }
                    }
                }

                // =========================================================
                // 4. CONTEXTUAL FILMORA / KINEMASTER BOTTOM ICON DOCK
                // =========================================================
                ProBottomToolDock(
                    hasClips = clips.isNotEmpty(),
                    clipSelected = state.selectedClipId != null,
                    isSelectedClipReversed = selectedClip?.isReversed == true,
                    activeTray = activeTray,
                    onEnterClipEdit = {
                        val firstId = state.selectedClipId ?: clips.firstOrNull()?.id
                        if (firstId != null) videoViewModel.selectClipInPlace(firstId)
                    },
                    onExitClipEdit = {
                        activeTray = ProEditorToolTray.NONE
                        videoViewModel.deselectClip()
                    },
                    onOpenTray = { tray ->
                        if (tray == ProEditorToolTray.PROXY) videoViewModel.refreshDeviceMetrics()
                        activeTray = if (activeTray == tray) ProEditorToolTray.NONE else tray
                    },
                    onSplitAtPlayhead = { videoViewModel.splitSelectedClipAtPlayhead() },
                    onTrimLeftToPlayhead = { videoViewModel.trimClipLeftToPlayhead() },
                    onTrimRightToPlayhead = { videoViewModel.trimClipRightToPlayhead() },
                    onToggleReverseSelectedClip = {
                        selectedClip?.let { videoViewModel.toggleClipReverse(it.id) }
                    },
                    onFreezeFrameAtPlayhead = { videoViewModel.insertFreezeFrameAtPlayhead() },
                    onDuplicateSelectedClip = {
                        selectedClip?.let { videoViewModel.duplicateClip(it.id) }
                    },
                    onDeleteSelectedClip = {
                        selectedClip?.let { videoViewModel.deleteClip(it.id) }
                    }
                )
            }
        }

        // Rename Dialog
        if (showRenameDialog) {
            var draft by remember(state.activeProject.name) { mutableStateOf(state.activeProject.name) }
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                title = { Text("Rename Video Project") },
                text = {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        label = { Text("Project Name") }
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        videoViewModel.renameProject(draft)
                        showRenameDialog = false
                    }) { Text("Rename") }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
                }
            )
        }

        // Dark Cinema Export Dialog
        if (showExportDialog) {
            VideoExportDialog(
                state = state,
                onSelectProfile = { videoViewModel.setExportProfile(it) },
                onSelectBitrate = { videoViewModel.setExportBitrate(it) },
                onToggleUniversalReencode = { videoViewModel.setUniversalReencodeExport(it) },
                onStartExport = { videoViewModel.exportProjectMp4() },
                onSaveToCustomFolder = { videoViewModel.saveExportedMp4ToCustomFolder() },
                onSaveToDevice = {
                    val safe = state.activeProject.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "video" }
                    saveMp4Launcher.launch("${safe}.mp4")
                },
                onShareExport = { path ->
                    runCatching {
                        val file = File(path)
                        if (file.exists()) {
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.ephemeral.fileprovider", file)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                clipData = android.content.ClipData.newRawUri(file.name, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Exported MP4"))
                        }
                    }
                },
                onDismiss = {
                    videoViewModel.dismissExportStatus()
                    showExportDialog = false
                }
            )
        }
    }
}

@Composable
private fun VideoExportDialog(
    state: VideoStudioUiState,
    onSelectProfile: (ExportProfile) -> Unit,
    onSelectBitrate: (ExportBitratePreset) -> Unit,
    onToggleUniversalReencode: (Boolean) -> Unit,
    onStartExport: () -> Unit,
    onSaveToCustomFolder: () -> Unit,
    onSaveToDevice: () -> Unit,
    onShareExport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val folderConfig by com.example.storage.CustomExportFolderManager
        .observeConfig(context)
        .collectAsStateWithLifecycle()
    val exportStatus = state.exportJobStatus
    val project = state.activeProject
    AlertDialog(
        onDismissRequest = { if (!exportStatus.isRunning) onDismiss() },
        title = { Text("Export Cinema MP4", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                com.example.ui.components.CustomExportFolderSelectorCard(
                    compact = true,
                    highlightCategory = com.example.storage.ExportCategory.VIDEO
                )

                Text(
                    text = if (project.useProxyForExport) {
                        "Warning: Proxy Export Override is ON. Output will use low-resolution proxies."
                    } else {
                        "Export reads original full-quality footage (proxies remain preview-only)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (project.useProxyForExport) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Universal Re-Encode (H.264+AAC)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (project.requiresReencodeForEffects) {
                                "Bakes aspect ratio, speed, filters, transitions, text & audio DSP for all phones."
                            } else {
                                "Fast Passthrough available (no filters/text/mixed resolutions)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = project.universalReencodeExport,
                        onCheckedChange = onToggleUniversalReencode,
                        enabled = !exportStatus.isRunning,
                        modifier = Modifier.testTag("video_export_universal_switch")
                    )
                }

                Text("Output Resolution (${project.targetAspectRatio.label})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    ExportProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = project.exportProfile == profile,
                            onClick = { onSelectProfile(profile) },
                            label = { Text(profile.label) }
                        )
                    }
                }

                Text("Bitrate / Quality", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    ExportBitratePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = project.exportBitrate == preset,
                            onClick = { onSelectBitrate(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }

                if (exportStatus.isRunning) {
                    LinearProgressIndicator(
                        progress = { exportStatus.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(exportStatus.stageLabel, style = MaterialTheme.typography.labelSmall)
                } else if (exportStatus.exportedFilePath != null) {
                    Text(
                        text = exportStatus.stageLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF2DD4BF),
                        fontWeight = FontWeight.SemiBold
                    )
                    if (folderConfig.isConfigured) {
                        Button(
                            onClick = onSaveToCustomFolder,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B5C), contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("video_export_save_custom_folder_btn")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save MP4 to Custom Folder")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onSaveToDevice, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (folderConfig.isConfigured) "Save As..." else "Save MP4")
                        }
                        OutlinedButton(
                            onClick = { onShareExport(exportStatus.exportedFilePath) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                } else if (exportStatus.errorMessage != null) {
                    Text(
                        text = exportStatus.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            if (exportStatus.exportedFilePath == null) {
                Button(
                    onClick = onStartExport,
                    enabled = !exportStatus.isRunning && state.activeProject.clips.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B5C), contentColor = Color.White),
                    modifier = Modifier.testTag("video_confirm_export_btn")
                ) {
                    Text(if (exportStatus.isRunning) "Exporting..." else "Render MP4")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !exportStatus.isRunning) {
                Text("Close")
            }
        }
    )
}
