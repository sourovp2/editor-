package com.example.videostudio.ui

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.ExportBitratePreset
import com.example.videostudio.model.ExportProfile
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoWorkspaceTab
import java.io.File

@Composable
fun VideoEditorScreen(
    videoViewModel: VideoStudioViewModel,
    onBackToVideoHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        videoViewModel.stopPlayback()
        onBackToVideoHome()
    }

    val context = LocalContext.current
    val state by videoViewModel.uiState.collectAsStateWithLifecycle()
    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val addVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) videoViewModel.importVideos(uris)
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            videoViewModel.stopPlayback()
                            onBackToVideoHome()
                        },
                        modifier = Modifier.testTag("video_editor_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Video Studio")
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
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.activeProject.clips.size} clips • ${SmartVideoQualityInspector.formatShortTime(state.activeProject.totalDurationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { videoViewModel.undo() },
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("video_editor_undo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = { videoViewModel.redo() },
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("video_editor_redo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    IconButton(
                        onClick = { videoViewModel.saveActiveProject() },
                        modifier = Modifier.testTag("video_editor_save_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save Project")
                    }
                    FilledTonalButton(
                        onClick = { showExportDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("video_editor_export_btn")
                    ) {
                        Text("Export", maxLines = 1)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Real-Time Hardware Video + Synced Audio Preview Viewport + Transport Bar
            VideoRealtimePreviewPlayer(
                state = state,
                onTogglePlay = { videoViewModel.togglePlayback() },
                onSeek = { videoViewModel.seekTo(it) },
                onPlayheadTick = { videoViewModel.onRealtimePlayheadTick(it) },
                onPlaybackCompleted = { videoViewModel.onRealtimePlaybackCompleted() },
                onAddClip = {
                    addVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
            )

            // 6-Tab Scrollable Video Workspace Switcher
            ScrollableTabRow(
                selectedTabIndex = state.activeTab.ordinal,
                edgePadding = 8.dp
            ) {
                VideoWorkspaceTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { videoViewModel.selectTab(tab) },
                        text = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("video_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Active Tool Panel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (state.activeTab) {
                    VideoWorkspaceTab.TIMELINE -> TimelineWorkspacePanel(
                        state = state,
                        onAddClip = {
                            addVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        onSelectClip = { videoViewModel.selectClip(it) },
                        onSplitAtPlayhead = { videoViewModel.splitSelectedClipAtPlayhead() },
                        onTrimClip = { id, s, e -> videoViewModel.trimClip(id, s, e) },
                        onMoveClip = { id, d -> videoViewModel.moveClip(id, d) },
                        onDeleteClip = { videoViewModel.deleteClip(it) },
                        onToggleMute = { videoViewModel.toggleMuteClip(it) },
                        onGainChange = { id, db -> videoViewModel.setClipGainDb(id, db) },
                        onAspectRatioChange = { videoViewModel.setTargetAspectRatio(it) }
                    )

                    VideoWorkspaceTab.EDIT_FX -> EditAndEffectsPanel(
                        state = state,
                        onAspectRatioChange = { videoViewModel.setTargetAspectRatio(it) },
                        onCanvasFitChange = { videoViewModel.setCanvasFitMode(it) },
                        onSpeedChange = { id, sp -> videoViewModel.setClipSpeed(id, sp) },
                        onRotate90 = { videoViewModel.rotateClip90(it) },
                        onFlipH = { videoViewModel.toggleClipFlipH(it) },
                        onFlipV = { videoViewModel.toggleClipFlipV(it) },
                        onTransitionChange = { id, type, dur -> videoViewModel.setClipTransition(id, type, dur) },
                        onColorGradeChange = { id, grade -> videoViewModel.updateClipColorGrade(id, grade) }
                    )

                    VideoWorkspaceTab.TEXT -> TextOverlayPanel(
                        state = state,
                        onAddTextOverlay = { videoViewModel.addTextOverlay(it) },
                        onSelectTextOverlay = { videoViewModel.selectTextOverlay(it) },
                        onUpdateTextOverlay = { videoViewModel.updateTextOverlay(it) },
                        onDeleteTextOverlay = { videoViewModel.deleteTextOverlay(it) }
                    )

                    VideoWorkspaceTab.AUDIO -> AudioStudioPanel(
                        state = state,
                        onImportMusic = { videoViewModel.importAudioTrack(it) },
                        onStartVoiceover = { videoViewModel.startVoiceoverRecording() },
                        onStopVoiceover = { videoViewModel.stopVoiceoverRecording() },
                        onCancelVoiceover = { videoViewModel.cancelVoiceoverRecording() },
                        onUpdateAudioOverlay = { videoViewModel.updateAudioOverlay(it) },
                        onDeleteAudioOverlay = { videoViewModel.deleteAudioOverlay(it) },
                        onUpdateAudioPost = { videoViewModel.updateAudioPostSettings(it) }
                    )

                    VideoWorkspaceTab.PROXY_PERF -> SmartProxyPerformancePanel(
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

                    VideoWorkspaceTab.QUALITY_INSPECTOR -> SmartQualityInspectorPanel(
                        state = state,
                        onRunInspection = { videoViewModel.runQualityInspection() },
                        onCancelInspection = { videoViewModel.cancelQualityInspection() },
                        onJumpToIssue = { videoViewModel.jumpToIssue(it) },
                        onApplyRepair = { videoViewModel.applyManualRepair(it) }
                    )
                }
            }
        }
    }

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


@Composable
private fun TimelineWorkspacePanel(
    state: VideoStudioUiState,
    onAddClip: () -> Unit,
    onSelectClip: (String) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onTrimClip: (String, Long, Long) -> Unit,
    onMoveClip: (String, Int) -> Unit,
    onDeleteClip: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onGainChange: (String, Float) -> Unit,
    onAspectRatioChange: (TargetAspectRatio) -> Unit
) {
    val clips = state.activeProject.clips
    val selectedClip = clips.firstOrNull { it.id == state.selectedClipId } ?: clips.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Quick Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onAddClip,
                modifier = Modifier.testTag("timeline_add_clip_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Clip")
            }
            OutlinedButton(
                onClick = onSplitAtPlayhead,
                enabled = clips.isNotEmpty(),
                modifier = Modifier.testTag("timeline_split_btn")
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Split at Playhead")
            }
        }

        // Video & Audio Multi-Track Strip
        Text(
            text = "Video + Audio Timeline (${clips.size} clip${if (clips.size == 1) "" else "s"})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        if (clips.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tap 'Add Clip' to import videos. All edits are non-destructive and never alter your original files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(clips, key = { _, c -> c.id }) { index, clip ->
                    val isSelected = clip.id == selectedClip?.id
                    TimelineClipTrackCard(
                        index = index,
                        clip = clip,
                        isSelected = isSelected,
                        onClick = { onSelectClip(clip.id) }
                    )
                }
            }
        }

        // Selected Clip Controls (Non-Destructive Trim, Order, Audio Gain & Mute)
        if (selectedClip != null) {
            SelectedClipInspectorCard(
                clip = selectedClip,
                clipIndex = clips.indexOfFirst { it.id == selectedClip.id },
                totalClips = clips.size,
                onTrim = { s, e -> onTrimClip(selectedClip.id, s, e) },
                onMoveLeft = { onMoveClip(selectedClip.id, -1) },
                onMoveRight = { onMoveClip(selectedClip.id, 1) },
                onToggleMute = { onToggleMute(selectedClip.id) },
                onGainChange = { onGainChange(selectedClip.id, it) },
                onDelete = { onDeleteClip(selectedClip.id) }
            )
        }

        // Project Aspect Ratio Target
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Sequence Target Aspect Ratio",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetAspectRatio.entries.forEach { ratio ->
                    FilterChip(
                        selected = state.activeProject.targetAspectRatio == ratio,
                        onClick = { onAspectRatioChange(ratio) },
                        label = { Text(ratio.label, maxLines = 1) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineClipTrackCard(
    index: Int,
    clip: VideoClip,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val thumbBmp = remember(clip.thumbnailPaths.firstOrNull()) {
        clip.thumbnailPaths.firstOrNull()?.takeIf { File(it).exists() }?.let {
            runCatching { BitmapFactory.decodeFile(it) }.getOrNull()
        }
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .width(172.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("timeline_clip_$index")
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Video Track Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1B1F2A))
            ) {
                if (thumbBmp != null) {
                    Image(
                        bitmap = thumbBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    color = Color(0xAA000000),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                ) {
                    Text(
                        text = SmartVideoQualityInspector.formatShortTime(clip.effectiveDurationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
                if (!clip.proxyPath.isNullOrBlank()) {
                    Surface(
                        color = Color(0xCC1E7A5A),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = clip.proxyResolution.label.substringBefore(' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            // Audio Waveform Track Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (clip.isMuted) Color(0x22EF5350) else Color(0x224EDBA9))
            ) {
                if (clip.waveformPeaks.isNotEmpty() && !clip.isMuted) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp)) {
                        val barCount = clip.waveformPeaks.size
                        val stepX = size.width / barCount.coerceAtLeast(1)
                        val midY = size.height / 2f
                        clip.waveformPeaks.forEachIndexed { i, amp ->
                            val halfH = (amp * midY).coerceAtLeast(1.5f)
                            val x = i * stepX + stepX / 2f
                            drawLine(
                                color = Color(0xFF4EDBA9),
                                start = Offset(x, midY - halfH),
                                end = Offset(x, midY + halfH),
                                strokeWidth = (stepX * 0.55f).coerceAtLeast(1.5f)
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (clip.isMuted) "Muted" else if (clip.hasAudio) "Audio track" else "No audio",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Text(
                text = clip.displayName,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SelectedClipInspectorCard(
    clip: VideoClip,
    clipIndex: Int,
    totalClips: Int,
    onTrim: (Long, Long) -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onToggleMute: () -> Unit,
    onGainChange: (Float) -> Unit,
    onDelete: () -> Unit
) {
    var trimRange by remember(clip.id, clip.trimStartMs, clip.trimEndMs) {
        mutableStateOf(clip.trimStartMs.toFloat()..clip.trimEndMs.toFloat())
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = clip.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${clip.orientedWidth}×${clip.orientedHeight} • ${clip.frameRate.toInt()}fps • ${clip.videoMime}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onMoveLeft, enabled = clipIndex > 0) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Move clip left")
                    }
                    IconButton(onClick = onMoveRight, enabled = clipIndex in 0 until totalClips - 1) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Move clip right")
                    }
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (clip.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (clip.isMuted) "Unmute clip" else "Mute clip"
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete clip", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Non-Destructive Trim In / Out RangeSlider
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Trim In: ${SmartVideoQualityInspector.formatShortTime(trimRange.start.toLong())}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "Trim Out: ${SmartVideoQualityInspector.formatShortTime(trimRange.endInclusive.toLong())}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                RangeSlider(
                    value = trimRange,
                    onValueChange = { trimRange = it },
                    onValueChangeFinished = {
                        onTrim(trimRange.start.toLong(), trimRange.endInclusive.toLong())
                    },
                    valueRange = 0f..clip.durationMs.toFloat().coerceAtLeast(250f)
                )
            }

            if (clip.hasAudio && !clip.isMuted) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Gain: ${String.format("%+.1f dB", clip.audioGainDb)}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(86.dp)
                    )
                    Slider(
                        value = clip.audioGainDb,
                        onValueChange = onGainChange,
                        valueRange = -12f..6f,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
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
        title = { Text("Export Timeline MP4") },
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
                        "Export reads original full-quality media (proxies remain preview-only)."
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
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (folderConfig.isConfigured) {
                        Button(
                            onClick = onSaveToCustomFolder,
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
