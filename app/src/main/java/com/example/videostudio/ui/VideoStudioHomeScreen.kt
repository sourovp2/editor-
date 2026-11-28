package com.example.videostudio.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.icons.StudioIconBadge
import com.example.ui.icons.StudioIconBadgeSize
import com.example.ui.icons.StudioIcons
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.ColorCanvasPresets
import com.example.videostudio.model.DeviceRuntimeMetrics
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.VideoProjectSummary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VideoStudioHomeScreen(
    videoViewModel: VideoStudioViewModel,
    onOpenEditor: () -> Unit,
    onBackHome: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBackHome != null) {
        BackHandler(onBack = onBackHome)
    }
    val state by videoViewModel.uiState.collectAsStateWithLifecycle()
    var selectedStartRatio by remember { mutableStateOf(TargetAspectRatio.RATIO_9_16) }

    LaunchedEffect(Unit) {
        videoViewModel.refreshDashboard()
    }

    // Zero-permission Android Photo Picker for videos
    val photoPickerVideos = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) {
            videoViewModel.createNewProject(targetAspectRatio = selectedStartRatio) {
                videoViewModel.importVideos(uris, autoOpenEditor = onOpenEditor)
            }
        }
    }

    // SAF video document picker fallback
    val documentVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            videoViewModel.createNewProject(targetAspectRatio = selectedStartRatio) {
                videoViewModel.importVideos(uris, autoOpenEditor = onOpenEditor)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBackHome != null) {
                    IconButton(
                        onClick = onBackHome,
                        modifier = Modifier.testTag("video_home_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Home"
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Video Studio Pro",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Multi-Track Filmstrip Editor • Filters • Music • Text • 1080p MP4",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Crash recovery banner if an unsaved session exists
        val recovery = state.recoveryProject
        if (recovery != null && recovery.clips.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Recover Unsaved Session",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "${recovery.name} • ${recovery.clips.size} clip(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        TextButton(onClick = { videoViewModel.dismissRecoveryProject() }) {
                            Text("Discard")
                        }
                        Button(
                            onClick = { videoViewModel.restoreRecoveryProject(onOpenEditor) },
                            modifier = Modifier.testTag("video_recover_session_btn")
                        ) {
                            Text("Restore")
                        }
                    }
                }
            }
        }

        // Hero KineMaster / Filmora-style Creator Launch Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, Color(0x55FF3B5C)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF10131C), Color(0xFF1E142B), Color(0xFF2B1224))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StudioIconBadge(
                                icon = StudioIcons.VideoStudioBrand,
                                containerColor = Color(0x33FF3B5C),
                                iconTint = Color(0xFFFF6B81),
                                size = StudioIconBadgeSize.Large
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PRO MULTI-TRACK STUDIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFF6B81),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Create New Video",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Filmstrip scrubbing, drag-to-trim, transitions, speed, filters, voiceover & 1080p MP4 export.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFC5CDDF)
                                )
                            }
                        }

                        // KineMaster-style Aspect Ratio Quick-Start Selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TargetAspectRatio.entries.forEach { ratio ->
                                val isSel = selectedStartRatio == ratio
                                Surface(
                                    onClick = { selectedStartRatio = ratio },
                                    color = if (isSel) Color(0xFFFF3B5C) else Color(0xFF1A2030),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSel) Color(0xFFFF889E) else Color(0xFF333F59)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                                    ) {
                                        Text(
                                            text = ratio.label.substringBefore(' '),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = when (ratio) {
                                                TargetAspectRatio.RATIO_16_9 -> "YouTube"
                                                TargetAspectRatio.RATIO_9_16 -> "Reels / Short"
                                                TargetAspectRatio.RATIO_1_1 -> "Square"
                                            },
                                            fontSize = 9.sp,
                                            color = if (isSel) Color(0xFFFFE5EA) else Color(0xFF9EAAC2),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (state.isImporting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFFFF3B5C)
                                )
                                Text(
                                    text = "Loading video frames & audio waveforms...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    photoPickerVideos.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFF3B5C),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("video_import_gallery_btn")
                            ) {
                                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Project", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    documentVideoPicker.launch(arrayOf("video/*"))
                                },
                                border = BorderStroke(1.dp, Color(0x88FF6B81)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("video_import_files_btn")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("From Files", maxLines = 1, softWrap = false)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    videoViewModel.createNewColorScreenProject(
                                        presetLabel = "Black Screen",
                                        config = ColorCanvasPresets.ALL.first().config,
                                        targetAspectRatio = selectedStartRatio,
                                        durationMs = 10_000L,
                                        onReady = onOpenEditor
                                    )
                                },
                                border = BorderStroke(1.dp, Color(0x8838BDF8)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0xCC090D16),
                                    contentColor = Color(0xFFBAE6FD)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("video_new_black_screen_btn")
                            ) {
                                Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Black Screen", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val multiPreset = ColorCanvasPresets.ALL.first { it.id == "neon_cyber" }
                                    videoViewModel.createNewColorScreenProject(
                                        presetLabel = multiPreset.label,
                                        config = multiPreset.config,
                                        targetAspectRatio = selectedStartRatio,
                                        durationMs = 10_000L,
                                        onReady = onOpenEditor
                                    )
                                },
                                border = BorderStroke(1.dp, Color(0x88D946EF)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0x552E1065),
                                    contentColor = Color(0xFFF5D0FE)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("video_new_multicolor_screen_btn")
                            ) {
                                Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Multi-Color BG", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                videoViewModel.createNewProject(
                                    targetAspectRatio = selectedStartRatio,
                                    onReady = onOpenEditor
                                )
                            },
                            border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD5DEF0)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("video_new_blank_project_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Blank Timeline")
                        }
                    }
                }
            }
        }

        // Device RAM / Thermal / Cache Performance Card
        state.deviceMetrics?.let { metrics ->
            item {
                DevicePerformanceOverviewCard(
                    metrics = metrics,
                    onClearCaches = { videoViewModel.clearAllCaches() }
                )
            }
        }

        // Saved Projects Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Local Video Projects (${state.savedProjects.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Device Local Only",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        if (state.savedProjects.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No saved video projects yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Import any video from your gallery or files to start editing with smart proxies and pre-export quality checks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.savedProjects, key = { it.id }) { summary ->
                SavedVideoProjectCard(
                    summary = summary,
                    onOpen = { videoViewModel.openSavedProject(summary.id, onOpenEditor) },
                    onDelete = { videoViewModel.deleteSavedProject(summary.id) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun DevicePerformanceOverviewCard(
    metrics: DeviceRuntimeMetrics,
    onClearCaches: () -> Unit
) {
    val totalCacheBytes = metrics.proxyCacheBytes + metrics.thumbnailCacheBytes
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Device Performance Tier: ${metrics.tier.label}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "RAM: ${metrics.availableRamMb} MB free / ${metrics.totalRamMb} MB • Thermal: ${metrics.thermalState.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Cache: ${VideoStudioViewModel.formatMb(totalCacheBytes)} (${metrics.activeProxyCount} proxies)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onClearCaches,
                    enabled = totalCacheBytes > 0L,
                    modifier = Modifier.testTag("video_home_clear_cache_btn")
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clean Cache")
                }
            }
        }
    }
}

@Composable
private fun SavedVideoProjectCard(
    summary: VideoProjectSummary,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(summary.updatedAtMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(summary.updatedAtMs))
    }
    val thumbBitmap = remember(summary.thumbnailPath) {
        summary.thumbnailPath?.takeIf { File(it).exists() }?.let {
            runCatching { BitmapFactory.decodeFile(it) }.getOrNull()
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onOpen)
            .testTag("video_saved_project_${summary.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MovieCreation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = summary.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${summary.clipCount} clip(s) • ${SmartVideoQualityInspector.formatShortTime(summary.totalDurationMs)} • $dateLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete project",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
