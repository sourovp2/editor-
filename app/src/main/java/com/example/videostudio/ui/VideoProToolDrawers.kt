package com.example.videostudio.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.AudioPostSettings
import com.example.videostudio.model.AudioTrackRole
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.OverlayCornerShape
import com.example.videostudio.model.OverlayLayerKind
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.TextAnimationType
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoAudioOverlay
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoOverlayLayer
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.model.VideoVisualEffect
import com.example.videostudio.model.VoiceEffectPreset

enum class ProEditorToolTray(val title: String) {
    NONE(""),
    AI_STUDIO("AI Video Studio"),
    COLOR_CANVAS("Black & Multi-Color Screen"),
    LAYERS("PIP Photo & Stickers"),
    EFFECTS("Visual Effects (FX)"),
    PAN_ZOOM("Pan & Zoom (Ken Burns)"),
    CHROMA_KEY("Chroma Key (Green Screen)"),
    TRIM("Trim & Cut"),
    SPEED("Speed"),
    FILTER("Cinema Filters & LUTs"),
    ADJUST("Color Adjust & Vignette"),
    TRANSFORM("Transform & Order"),
    TRANSITION("Clip Transition"),
    VOLUME("Clip Volume"),
    RATIO("Canvas Ratio & BG"),
    TEXT("Text & Animated Captions"),
    AUDIO("Audio, Voiceover & Voice FX"),
    PROXY("Smart Proxy & RAM"),
    INSPECTOR("Quality Inspector")
}

// =========================================================================
// CONTEXTUAL FILMORA / CAPCUT BOTTOM ICON DOCK
// =========================================================================

@Composable
fun ProBottomToolDock(
    hasClips: Boolean,
    clipSelected: Boolean,
    isSelectedClipReversed: Boolean,
    activeTray: ProEditorToolTray,
    onEnterClipEdit: () -> Unit,
    onExitClipEdit: () -> Unit,
    onOpenTray: (ProEditorToolTray) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onTrimLeftToPlayhead: () -> Unit,
    onTrimRightToPlayhead: () -> Unit,
    onToggleReverseSelectedClip: () -> Unit,
    onFreezeFrameAtPlayhead: () -> Unit,
    onDuplicateSelectedClip: () -> Unit,
    onDeleteSelectedClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF131823),
        border = BorderStroke(0.5.dp, Color(0xFF232C3F)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (clipSelected && hasClips) {
                // Contextual Clip-Editing Sub-Dock (KineMaster / Filmora complete suite)
                DockToolButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "Back",
                    selected = false,
                    accent = Color(0xFF9EAAC2),
                    testTag = "dock_clip_back",
                    onClick = onExitClipEdit
                )
                DockToolButton(
                    icon = Icons.Rounded.Palette,
                    label = "Color BG",
                    selected = activeTray == ProEditorToolTray.COLOR_CANVAS,
                    accent = Color(0xFF38BDF8),
                    testTag = "dock_clip_color_bg",
                    onClick = { onOpenTray(ProEditorToolTray.COLOR_CANVAS) }
                )
                DockToolButton(
                    icon = Icons.Rounded.ContentCut,
                    label = "Split",
                    selected = false,
                    accent = Color(0xFFFFC107),
                    testTag = "timeline_split_btn",
                    onClick = onSplitAtPlayhead
                )
                DockToolButton(
                    icon = Icons.Rounded.ChevronLeft,
                    label = "Trim L",
                    selected = false,
                    testTag = "dock_trim_left",
                    onClick = onTrimLeftToPlayhead
                )
                DockToolButton(
                    icon = Icons.Rounded.ChevronRight,
                    label = "Trim R",
                    selected = false,
                    testTag = "dock_trim_right",
                    onClick = onTrimRightToPlayhead
                )
                DockToolButton(
                    icon = Icons.Rounded.Speed,
                    label = "Speed",
                    selected = activeTray == ProEditorToolTray.SPEED,
                    testTag = "dock_speed",
                    onClick = { onOpenTray(ProEditorToolTray.SPEED) }
                )
                DockToolButton(
                    icon = Icons.Rounded.FastRewind,
                    label = "Reverse",
                    selected = isSelectedClipReversed,
                    accent = Color(0xFFEC4899),
                    testTag = "dock_reverse",
                    onClick = onToggleReverseSelectedClip
                )
                DockToolButton(
                    icon = Icons.Rounded.PauseCircleOutline,
                    label = "Freeze",
                    selected = false,
                    accent = Color(0xFF38BDF8),
                    testTag = "dock_freeze",
                    onClick = onFreezeFrameAtPlayhead
                )
                DockToolButton(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "FX",
                    selected = activeTray == ProEditorToolTray.EFFECTS,
                    accent = Color(0xFFC084FC),
                    testTag = "dock_fx",
                    onClick = { onOpenTray(ProEditorToolTray.EFFECTS) }
                )
                DockToolButton(
                    icon = Icons.Rounded.ZoomOutMap,
                    label = "Pan/Zoom",
                    selected = activeTray == ProEditorToolTray.PAN_ZOOM,
                    accent = Color(0xFF38BDF8),
                    testTag = "dock_pan_zoom",
                    onClick = { onOpenTray(ProEditorToolTray.PAN_ZOOM) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Colorize,
                    label = "Chroma",
                    selected = activeTray == ProEditorToolTray.CHROMA_KEY,
                    accent = Color(0xFF10B981),
                    testTag = "dock_chroma_key",
                    onClick = { onOpenTray(ProEditorToolTray.CHROMA_KEY) }
                )
                DockToolButton(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    label = "Volume",
                    selected = activeTray == ProEditorToolTray.VOLUME,
                    testTag = "dock_volume",
                    onClick = { onOpenTray(ProEditorToolTray.VOLUME) }
                )
                DockToolButton(
                    icon = Icons.Rounded.AutoFixHigh,
                    label = "Filter",
                    selected = activeTray == ProEditorToolTray.FILTER,
                    testTag = "dock_filter",
                    onClick = { onOpenTray(ProEditorToolTray.FILTER) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Tune,
                    label = "Adjust",
                    selected = activeTray == ProEditorToolTray.ADJUST,
                    testTag = "dock_adjust",
                    onClick = { onOpenTray(ProEditorToolTray.ADJUST) }
                )
                DockToolButton(
                    icon = Icons.AutoMirrored.Rounded.RotateRight,
                    label = "Rotate",
                    selected = activeTray == ProEditorToolTray.TRANSFORM,
                    testTag = "dock_transform",
                    onClick = { onOpenTray(ProEditorToolTray.TRANSFORM) }
                )
                DockToolButton(
                    icon = Icons.Rounded.CompareArrows,
                    label = "Transition",
                    selected = activeTray == ProEditorToolTray.TRANSITION,
                    testTag = "dock_transition",
                    onClick = { onOpenTray(ProEditorToolTray.TRANSITION) }
                )
                DockToolButton(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Duplicate",
                    selected = false,
                    testTag = "dock_duplicate",
                    onClick = onDuplicateSelectedClip
                )
                DockToolButton(
                    icon = Icons.Rounded.Delete,
                    label = "Delete",
                    selected = false,
                    accent = Color(0xFFFF5A79),
                    testTag = "dock_delete",
                    onClick = onDeleteSelectedClip
                )
            } else {
                // Main Root Editor Dock (Dedicated AI Studio + Black/Color Screen + KineMaster / Filmora tools)
                DockToolButton(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "AI Studio",
                    selected = activeTray == ProEditorToolTray.AI_STUDIO,
                    accent = Color(0xFFD946EF),
                    testTag = "dock_ai_studio",
                    onClick = { onOpenTray(ProEditorToolTray.AI_STUDIO) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Palette,
                    label = "Color BG",
                    selected = activeTray == ProEditorToolTray.COLOR_CANVAS,
                    accent = Color(0xFF38BDF8),
                    testTag = "dock_main_color_bg",
                    onClick = { onOpenTray(ProEditorToolTray.COLOR_CANVAS) }
                )
                DockToolButton(
                    icon = Icons.Rounded.ContentCut,
                    label = "Edit",
                    selected = activeTray == ProEditorToolTray.TRIM,
                    enabled = hasClips,
                    accent = Color(0xFFFFC107),
                    testTag = "dock_main_edit",
                    onClick = onEnterClipEdit
                )
                DockToolButton(
                    icon = Icons.Rounded.Layers,
                    label = "Layer",
                    selected = activeTray == ProEditorToolTray.LAYERS,
                    accent = Color(0xFF38BDF8),
                    testTag = "dock_main_layers",
                    onClick = { onOpenTray(ProEditorToolTray.LAYERS) }
                )
                DockToolButton(
                    icon = Icons.Rounded.MusicNote,
                    label = "Audio",
                    selected = activeTray == ProEditorToolTray.AUDIO,
                    accent = Color(0xFF2DD4BF),
                    testTag = "video_tab_audio",
                    onClick = { onOpenTray(ProEditorToolTray.AUDIO) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Title,
                    label = "Text",
                    selected = activeTray == ProEditorToolTray.TEXT,
                    accent = Color(0xFFC084FC),
                    testTag = "video_tab_text",
                    onClick = { onOpenTray(ProEditorToolTray.TEXT) }
                )
                DockToolButton(
                    icon = Icons.Rounded.AutoFixHigh,
                    label = "FX",
                    selected = activeTray == ProEditorToolTray.EFFECTS,
                    enabled = hasClips,
                    accent = Color(0xFFA855F7),
                    testTag = "dock_main_fx",
                    onClick = { onOpenTray(ProEditorToolTray.EFFECTS) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Palette,
                    label = "Filter",
                    selected = activeTray == ProEditorToolTray.FILTER,
                    enabled = hasClips,
                    testTag = "video_tab_edit_fx",
                    onClick = { onOpenTray(ProEditorToolTray.FILTER) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Tune,
                    label = "Adjust",
                    selected = activeTray == ProEditorToolTray.ADJUST,
                    enabled = hasClips,
                    testTag = "dock_main_adjust",
                    onClick = { onOpenTray(ProEditorToolTray.ADJUST) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Colorize,
                    label = "Chroma",
                    selected = activeTray == ProEditorToolTray.CHROMA_KEY,
                    enabled = hasClips,
                    accent = Color(0xFF10B981),
                    testTag = "dock_main_chroma",
                    onClick = { onOpenTray(ProEditorToolTray.CHROMA_KEY) }
                )
                DockToolButton(
                    icon = Icons.Rounded.AspectRatio,
                    label = "Ratio",
                    selected = activeTray == ProEditorToolTray.RATIO,
                    testTag = "dock_main_ratio",
                    onClick = { onOpenTray(ProEditorToolTray.RATIO) }
                )
                DockToolButton(
                    icon = Icons.Rounded.Memory,
                    label = "Proxy",
                    selected = activeTray == ProEditorToolTray.PROXY,
                    testTag = "video_tab_proxy_perf",
                    onClick = { onOpenTray(ProEditorToolTray.PROXY) }
                )
                DockToolButton(
                    icon = Icons.Rounded.HealthAndSafety,
                    label = "Inspect",
                    selected = activeTray == ProEditorToolTray.INSPECTOR,
                    testTag = "video_tab_quality_inspector",
                    onClick = { onOpenTray(ProEditorToolTray.INSPECTOR) }
                )
            }
        }
    }
}

@Composable
private fun DockToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    accent: Color = Color(0xFF00E5FF),
    testTag: String,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> Color(0xFF454E63)
        selected -> accent
        else -> Color(0xFFD8E0F0)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1
        )
    }
}

// =========================================================================
// COMPACT DARK PRO TOOL TRAY CONTAINER (KEEPS PREVIEW LIVE ABOVE!)
// =========================================================================

@Composable
fun ProToolTrayHeader(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF171D2A))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    color = Color(0xFF8C98B2),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            onClick = onClose,
            shape = CircleShape,
            color = Color(0xFF252E42),
            modifier = Modifier
                .size(30.dp)
                .testTag("pro_tray_done_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Done",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun FilterProTray(
    clip: VideoClip?,
    onColorGradeChange: (String, VideoColorGrade) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select or add a video clip first to apply color filters.")
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            VideoFilterPreset.entries.forEach { preset ->
                val selected = clip.colorGrade.preset == preset
                val swatchColors = when (preset) {
                    VideoFilterPreset.NONE -> listOf(Color(0xFF2D3548), Color(0xFF1F2636))
                    VideoFilterPreset.CINEMATIC -> listOf(Color(0xFF0F4C5C), Color(0xFFE36414))
                    VideoFilterPreset.WARM_SUNSET -> listOf(Color(0xFFFF7B00), Color(0xFF8E24AA))
                    VideoFilterPreset.COOL_BLUE -> listOf(Color(0xFF0077B6), Color(0xFF00B4D8))
                    VideoFilterPreset.VINTAGE_FILM -> listOf(Color(0xFFA47148), Color(0xFF583101))
                    VideoFilterPreset.VIVID -> listOf(Color(0xFFFF006E), Color(0xFF3A86FF))
                    VideoFilterPreset.NOIR_BW -> listOf(Color(0xFF6B7280), Color(0xFF111827))
                    VideoFilterPreset.TEAL_ORANGE -> listOf(Color(0xFF00A8B5), Color(0xFFFF6B35))
                    VideoFilterPreset.GOLDEN_HOUR -> listOf(Color(0xFFFFB703), Color(0xFFFB8500))
                    VideoFilterPreset.CYBER_NEON -> listOf(Color(0xFFD946EF), Color(0xFF06B6D4))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onColorGradeChange(clip.id, clip.colorGrade.copy(preset = preset))
                        }
                        .testTag("fx_filter_${preset.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(swatchColors))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color(0xFFFFC107) else Color(0xFF354057),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Surface(color = Color(0xCC000000), shape = CircleShape, modifier = Modifier.size(22.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    Text(
                        text = preset.label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFFFFC107) else Color(0xFFC2CCE0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun AdjustProTray(
    clip: VideoClip?,
    onColorGradeChange: (String, VideoColorGrade) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select or add a video clip first to adjust exposure & color.")
        return
    }
    var selectedParam by remember { mutableIntStateOf(0) }
    val params = listOf(
        Triple("Brightness", Icons.Rounded.Brightness6, clip.colorGrade.brightness),
        Triple("Contrast", Icons.Rounded.Contrast, clip.colorGrade.contrast),
        Triple("Saturation", Icons.Rounded.Palette, clip.colorGrade.saturation),
        Triple("Temp", Icons.Rounded.Thermostat, clip.colorGrade.temperature),
        Triple("Vignette", Icons.Rounded.Vignette, clip.colorGrade.vignette)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val grade = clip.colorGrade
        val (label, valueText, currentVal, range) = when (selectedParam) {
            0 -> Quad("Brightness", "${(grade.brightness * 100).toInt()}%", grade.brightness, -0.45f..0.45f)
            1 -> Quad("Contrast", "${(grade.contrast * 100).toInt()}%", grade.contrast, 0.5f..1.75f)
            2 -> Quad("Saturation", "${(grade.saturation * 100).toInt()}%", grade.saturation, 0f..2f)
            3 -> Quad("Temperature", "${(grade.temperature * 100).toInt()}", grade.temperature, -1f..1f)
            else -> Quad("Vignette", "${(grade.vignette * 100).toInt()}%", grade.vignette, 0f..1f)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("$label: $valueText", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            TextButton(
                onClick = { onColorGradeChange(clip.id, VideoColorGrade(preset = clip.colorGrade.preset)) },
                modifier = Modifier.testTag("fx_grade_reset_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset", fontSize = 11.sp, color = Color(0xFF00E5FF))
            }
        }

        Slider(
            value = currentVal,
            onValueChange = { v ->
                val updated = when (selectedParam) {
                    0 -> grade.copy(brightness = v)
                    1 -> grade.copy(contrast = v)
                    2 -> grade.copy(saturation = v)
                    3 -> grade.copy(temperature = v)
                    else -> grade.copy(vignette = v)
                }
                onColorGradeChange(clip.id, updated)
            },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFFFC107),
                activeTrackColor = Color(0xFFFFC107),
                inactiveTrackColor = Color(0xFF2B3448)
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            params.forEachIndexed { idx, (name, icon, _) ->
                val active = selectedParam == idx
                Surface(
                    onClick = { selectedParam = idx },
                    color = if (active) Color(0xFF2A3246) else Color(0xFF171D2B),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (active) Color(0xFFFFC107) else Color(0xFF273145))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = if (active) Color(0xFFFFC107) else Color(0xFF9EABC4), modifier = Modifier.size(15.dp))
                        Text(name, fontSize = 11.sp, color = if (active) Color.White else Color(0xFFB4C0D6))
                    }
                }
            }
        }
    }
}

private data class Quad(val label: String, val valueText: String, val value: Float, val range: ClosedFloatingPointRange<Float>)

@Composable
fun SpeedProTray(
    clip: VideoClip?,
    onSpeedChange: (String, Float) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select a clip to adjust slow-mo or fast-forward speed.")
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Playback Speed", fontSize = 12.sp, color = Color(0xFF9EAAC2))
            Text(
                text = "${String.format("%.2f", clip.safeSpeed)}x  •  ${SmartVideoQualityInspector.formatShortTime(clip.effectiveDurationMs)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00E5FF)
            )
        }

        val presets = listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            presets.forEach { sp ->
                val sel = kotlin.math.abs(clip.safeSpeed - sp) < 0.05f
                DarkPillChip(
                    label = "${if (sp == sp.toInt().toFloat()) sp.toInt() else sp}x",
                    selected = sel,
                    testTag = "fx_speed_${(sp * 100).toInt()}",
                    onClick = { onSpeedChange(clip.id, sp) }
                )
            }
        }

        Slider(
            value = clip.safeSpeed,
            onValueChange = { onSpeedChange(clip.id, it) },
            valueRange = 0.25f..4.0f,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF00E5FF),
                activeTrackColor = Color(0xFF00E5FF),
                inactiveTrackColor = Color(0xFF2B3448)
            ),
            modifier = Modifier.testTag("fx_speed_slider")
        )
    }
}

@Composable
fun TransformProTray(
    clip: VideoClip?,
    clipIndex: Int,
    totalClips: Int,
    onRotate90: (String) -> Unit,
    onFlipH: (String) -> Unit,
    onFlipV: (String) -> Unit,
    onMoveClip: (String, Int) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select a clip to rotate, mirror, or reorder.")
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DarkActionTile(
                icon = Icons.AutoMirrored.Rounded.RotateRight,
                label = "Rotate (${clip.extraRotationDegrees}°)",
                selected = clip.extraRotationDegrees != 0,
                modifier = Modifier.weight(1f).testTag("fx_rotate_btn"),
                onClick = { onRotate90(clip.id) }
            )
            DarkActionTile(
                icon = Icons.Rounded.Flip,
                label = "Mirror H",
                selected = clip.flipHorizontal,
                modifier = Modifier.weight(1f).testTag("fx_flip_h_btn"),
                onClick = { onFlipH(clip.id) }
            )
            DarkActionTile(
                icon = Icons.Rounded.Flip,
                label = "Flip V",
                selected = clip.flipVertical,
                modifier = Modifier.weight(1f).testTag("fx_flip_v_btn"),
                onClick = { onFlipV(clip.id) }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DarkActionTile(
                icon = Icons.Rounded.ChevronLeft,
                label = "Move Earlier",
                selected = false,
                enabled = clipIndex > 0,
                modifier = Modifier.weight(1f),
                onClick = { onMoveClip(clip.id, -1) }
            )
            DarkActionTile(
                icon = Icons.Rounded.ChevronRight,
                label = "Move Later",
                selected = false,
                enabled = clipIndex in 0 until totalClips - 1,
                modifier = Modifier.weight(1f),
                onClick = { onMoveClip(clip.id, 1) }
            )
        }
    }
}

@Composable
fun TransitionProTray(
    clip: VideoClip?,
    onTransitionChange: (String, VideoTransitionType, Long) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select a clip to add a smooth transition into the next clip.")
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            VideoTransitionType.entries.forEach { tr ->
                DarkPillChip(
                    label = tr.label,
                    selected = clip.transitionOut == tr,
                    testTag = "fx_trans_${tr.name.lowercase()}",
                    onClick = { onTransitionChange(clip.id, tr, clip.transitionDurationMs) }
                )
            }
        }
        if (clip.transitionOut != VideoTransitionType.NONE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Transition Duration", fontSize = 11.sp, color = Color(0xFF9EAAC2))
                Text("${String.format("%.1f", clip.transitionDurationMs / 1000f)}s", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF))
            }
            Slider(
                value = clip.transitionDurationMs.toFloat(),
                onValueChange = { onTransitionChange(clip.id, clip.transitionOut, it.toLong()) },
                valueRange = 200f..1500f,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF00E5FF),
                    activeTrackColor = Color(0xFF00E5FF),
                    inactiveTrackColor = Color(0xFF2B3448)
                )
            )
        }
    }
}

@Composable
fun VolumeProTray(
    clip: VideoClip?,
    onToggleMute: (String) -> Unit,
    onGainChange: (String, Float) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select a clip to adjust its audio level.")
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (clip.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = if (clip.isMuted) Color(0xFFFF5A79) else Color(0xFF2DD4BF)
                )
                Text(
                    text = if (clip.isMuted) "Clip Audio Muted" else "Gain: ${String.format("%+.1f dB", clip.audioGainDb)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            DarkPillChip(
                label = if (clip.isMuted) "Unmute" else "Mute",
                selected = clip.isMuted,
                onClick = { onToggleMute(clip.id) }
            )
        }
        Slider(
            value = clip.audioGainDb,
            onValueChange = { onGainChange(clip.id, it) },
            enabled = !clip.isMuted,
            valueRange = -18f..12f,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF2DD4BF),
                activeTrackColor = Color(0xFF2DD4BF),
                inactiveTrackColor = Color(0xFF2B3448)
            )
        )
    }
}

@Composable
fun RatioProTray(
    state: VideoStudioUiState,
    onAspectRatioChange: (TargetAspectRatio) -> Unit,
    onCanvasFitChange: (CanvasFitMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Frame Aspect Ratio", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9EAAC2))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            TargetAspectRatio.entries.forEach { ratio ->
                DarkPillChip(
                    label = ratio.label,
                    selected = state.activeProject.targetAspectRatio == ratio,
                    testTag = "fx_aspect_${ratio.name.lowercase()}",
                    onClick = { onAspectRatioChange(ratio) }
                )
            }
        }
        Text("Background Fit", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9EAAC2))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CanvasFitMode.entries.forEach { fit ->
                DarkPillChip(
                    label = fit.label,
                    selected = state.activeProject.canvasFitMode == fit,
                    testTag = "fx_fit_${fit.name.lowercase()}",
                    onClick = { onCanvasFitChange(fit) }
                )
            }
        }
    }
}

@Composable
fun TrimProTray(
    clip: VideoClip?,
    onTrimClip: (String, Long, Long) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onTrimLeftToPlayhead: () -> Unit,
    onTrimRightToPlayhead: () -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select a clip to trim or split.")
        return
    }
    var range by remember(clip.id, clip.trimStartMs, clip.trimEndMs) {
        mutableStateOf(clip.trimStartMs.toFloat()..clip.trimEndMs.toFloat())
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DarkPillChip("Trim Left", false, onClick = onTrimLeftToPlayhead)
            DarkPillChip("Split Here", true, onClick = onSplitAtPlayhead)
            DarkPillChip("Trim Right", false, onClick = onTrimRightToPlayhead)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("In: ${SmartVideoQualityInspector.formatShortTime(range.start.toLong())}", fontSize = 11.sp, color = Color(0xFFFFC107))
            Text("Out: ${SmartVideoQualityInspector.formatShortTime(range.endInclusive.toLong())}", fontSize = 11.sp, color = Color(0xFFFFC107))
        }
        RangeSlider(
            value = range,
            onValueChange = { range = it },
            onValueChangeFinished = { onTrimClip(clip.id, range.start.toLong(), range.endInclusive.toLong()) },
            valueRange = 0f..clip.durationMs.toFloat().coerceAtLeast(250f)
        )
    }
}

@Composable
fun TextProTray(
    state: VideoStudioUiState,
    onAddTextOverlay: (TextOverlayStyle) -> Unit,
    onSelectTextOverlay: (String) -> Unit,
    onUpdateTextOverlay: (VideoTextOverlay) -> Unit,
    onDeleteTextOverlay: (String) -> Unit
) {
    val overlays = state.activeProject.textOverlays
    val selected = overlays.firstOrNull { it.id == state.selectedTextOverlayId } ?: overlays.firstOrNull()
    val totalMs = state.activeProject.totalDurationMs.coerceAtLeast(3000L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            TextOverlayStyle.entries.forEach { style ->
                DarkPillChip(
                    label = "+ ${style.label}",
                    selected = false,
                    testTag = "text_add_${style.name.lowercase()}",
                    onClick = { onAddTextOverlay(style) }
                )
            }
        }

        if (overlays.isEmpty()) {
            Text(
                text = "Tap a style above to add Bengali / English titles or subtitles. Drag text directly on the preview to reposition!",
                fontSize = 12.sp,
                color = Color(0xFF9EAAC2)
            )
            return
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            overlays.forEach { ov ->
                DarkPillChip(
                    label = ov.text.take(14).ifBlank { "Text" },
                    selected = ov.id == selected?.id,
                    onClick = { onSelectTextOverlay(ov.id) }
                )
            }
        }

        if (selected != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = selected.text,
                    onValueChange = { onUpdateTextOverlay(selected.copy(text = it)) },
                    placeholder = { Text("Enter text (বাংলা / English)", color = Color(0xFF6B7791), fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFFFC107),
                        unfocusedBorderColor = Color(0xFF2D374D),
                        focusedContainerColor = Color(0xFF171D2A),
                        unfocusedContainerColor = Color(0xFF171D2A)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("text_overlay_input")
                )
                IconButton(
                    onClick = { onDeleteTextOverlay(selected.id) },
                    modifier = Modifier.testTag("text_delete_btn")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete text", tint = Color(0xFFFF5A79))
                }
            }

            // Color Swatches + Size
            val colors = listOf(
                0xFFFFFFFF.toInt(),
                0xFFFFD54F.toInt(),
                0xFF4EDBA9.toInt(),
                0xFF38BDF8.toInt(),
                0xFFFF5252.toInt(),
                0xFFFF80AB.toInt(),
                0xFF000000.toInt()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                colors.forEach { argb ->
                    val isSel = selected.textColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(if (isSel) 2.5.dp else 1.dp, if (isSel) Color(0xFF00E5FF) else Color(0xFF47546E), CircleShape)
                            .clickable { onUpdateTextOverlay(selected.copy(textColorArgb = argb)) }
                    )
                }
                Spacer(Modifier.weight(1f))
                Text("${selected.fontSizeSp.toInt()}sp", fontSize = 11.sp, color = Color(0xFF9EAAC2))
            }

            Slider(
                value = selected.fontSizeSp,
                onValueChange = { onUpdateTextOverlay(selected.copy(fontSizeSp = it)) },
                valueRange = 14f..48f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFFC084FC), activeTrackColor = Color(0xFFC084FC))
            )

            Text("Text Animation", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9EAAC2))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                TextAnimationType.entries.forEach { anim ->
                    DarkPillChip(
                        label = anim.label,
                        selected = selected.animation == anim,
                        testTag = "text_anim_${anim.name.lowercase()}",
                        onClick = { onUpdateTextOverlay(selected.copy(animation = anim)) }
                    )
                }
            }

            Text(
                text = "Start: ${SmartVideoQualityInspector.formatShortTime(selected.startMs)} • Duration: ${String.format("%.1f", selected.durationMs / 1000f)}s  (Drag on preview to move)",
                fontSize = 10.sp,
                color = Color(0xFF8C98B2)
            )
            Slider(
                value = selected.durationMs.toFloat(),
                onValueChange = { onUpdateTextOverlay(selected.copy(durationMs = it.toLong())) },
                valueRange = 500f..totalMs.toFloat().coerceAtLeast(1500f),
                colors = SliderDefaults.colors(thumbColor = Color(0xFFFFC107), activeTrackColor = Color(0xFFFFC107))
            )
        }
    }
}

@Composable
fun AudioProTray(
    state: VideoStudioUiState,
    onImportMusic: (android.net.Uri) -> Unit,
    onStartVoiceover: () -> Unit,
    onStopVoiceover: () -> Unit,
    onCancelVoiceover: () -> Unit,
    onUpdateAudioOverlay: (VideoAudioOverlay) -> Unit,
    onDeleteAudioOverlay: (String) -> Unit,
    onUpdateAudioPost: (AudioPostSettings) -> Unit
) {
    val context = LocalContext.current
    val vo = state.voiceoverStatus
    val post = state.activeProject.audioPostSettings

    val musicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportMusic(uri) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onStartVoiceover() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Music + Voiceover quick action buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { musicPicker.launch(arrayOf("audio/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF144943), contentColor = Color(0xFF7DF9E2)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("audio_import_music_btn")
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Music", fontSize = 12.sp, maxLines = 1)
            }
            if (!vo.isRecording) {
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) onStartVoiceover() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B5C), contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audio_record_voiceover_btn")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Voiceover", fontSize = 12.sp, maxLines = 1)
                }
            } else {
                Button(
                    onClick = onStopVoiceover,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B5C), contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audio_stop_voiceover_btn")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop (${SmartVideoQualityInspector.formatShortTime(vo.elapsedMs)})", fontSize = 12.sp, maxLines = 1)
                }
                IconButton(onClick = onCancelVoiceover) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel recording", tint = Color(0xFFFF889E))
                }
            }
        }

        if (vo.isRecording) {
            LinearProgressIndicator(
                progress = { vo.levelNormalized },
                color = Color(0xFFFF3B5C),
                trackColor = Color(0xFF283044),
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
            )
        }

        // Imported / Recorded Audio Tracks
        state.activeProject.audioOverlays.forEach { track ->
            Surface(
                color = Color(0xFF182030),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFF28354D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (track.role == AudioTrackRole.VOICEOVER) Icons.Rounded.Mic else Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = Color(0xFF2DD4BF),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = track.displayName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onUpdateAudioOverlay(track.copy(isMuted = !track.isMuted)) }, modifier = Modifier.size(28.dp)) {
                            Icon(
                                if (track.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Toggle mute",
                                tint = if (track.isMuted) Color(0xFFFF5A79) else Color(0xFFB6C2D9),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteAudioOverlay(track.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete track", tint = Color(0xFFFF5A79), modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Vol ${(track.volume * 100).toInt()}%", fontSize = 10.sp, color = Color(0xFF9EAAC2), modifier = Modifier.width(52.dp))
                        Slider(
                            value = track.volume,
                            onValueChange = { onUpdateAudioOverlay(track.copy(volume = it)) },
                            valueRange = 0f..1.5f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Offline Pro Audio DSP Strip
        Surface(
            color = Color(0xFF161C29),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFF253047)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Auto Loudness Normalize (-14 LUFS)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Switch(
                        checked = post.autoNormalize,
                        onCheckedChange = { onUpdateAudioPost(post.copy(autoNormalize = it)) },
                        modifier = Modifier.testTag("audio_dsp_normalize_switch")
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Denoise ${(post.noiseReduction * 100).toInt()}%", fontSize = 10.sp, color = Color(0xFF9EAAC2), modifier = Modifier.width(74.dp))
                    Slider(
                        value = post.noiseReduction,
                        onValueChange = { onUpdateAudioPost(post.copy(noiseReduction = it)) },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Voice Boost ${(post.voiceClarity * 100).toInt()}%", fontSize = 10.sp, color = Color(0xFF9EAAC2), modifier = Modifier.width(74.dp))
                    Slider(
                        value = post.voiceClarity,
                        onValueChange = { onUpdateAudioPost(post.copy(voiceClarity = it)) },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Voice Changer FX", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9EAAC2))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    VoiceEffectPreset.entries.forEach { preset ->
                        DarkPillChip(
                            label = preset.label,
                            selected = post.voiceEffect == preset,
                            testTag = "audio_voice_fx_${preset.name.lowercase()}",
                            onClick = { onUpdateAudioPost(post.copy(voiceEffect = preset)) }
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// NEW KINEMASTER / FILMORA PRO TRAYS: LAYERS (PIP/STICKERS), FX, PAN & ZOOM, CHROMA KEY
// =========================================================================

@Composable
fun LayersProTray(
    state: VideoStudioUiState,
    onPickPipImage: () -> Unit,
    onAddSticker: (String, String) -> Unit,
    onSelectLayer: (String) -> Unit,
    onUpdateLayer: (VideoOverlayLayer) -> Unit,
    onDeleteLayer: (String) -> Unit
) {
    val layers = state.activeProject.overlayLayers
    val selected = layers.firstOrNull { it.id == state.selectedOverlayLayerId } ?: layers.firstOrNull()
    val totalMs = state.activeProject.totalDurationMs.coerceAtLeast(3000L)

    val stickers = listOf(
        "🔥" to "Fire",
        "❤️" to "Heart",
        "😂" to "Laugh",
        "⭐" to "Star",
        "🎉" to "Party",
        "🎬" to "Action",
        "💥" to "Boom",
        "👑" to "Crown",
        "🔔" to "Subscribe",
        "👍" to "Like",
        "⚡" to "Flash",
        "🎵" to "Music"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onPickPipImage,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7), contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("layers_add_pip_photo_btn")
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("+ PIP Photo / Logo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text("or tap Sticker:", fontSize = 11.sp, color = Color(0xFF9EAAC2))
        }

        // Quick Stickers / Emoji Strip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            stickers.forEach { (glyph, label) ->
                Surface(
                    onClick = { onAddSticker(glyph, label) },
                    color = Color(0xFF1A2234),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF2E3A54)),
                    modifier = Modifier.testTag("layer_sticker_${label.lowercase()}")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(glyph, fontSize = 20.sp)
                        Text(label, fontSize = 9.sp, color = Color(0xFF9EAAC2))
                    }
                }
            }
        }

        if (layers.isEmpty()) {
            Text(
                text = "Add a PIP photo, channel logo, or sticker above. Drag directly on the preview monitor to place anywhere!",
                fontSize = 11.sp,
                color = Color(0xFF8C98B2)
            )
            return
        }

        // Active Layers Selector Row
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            layers.forEach { layer ->
                DarkPillChip(
                    label = if (layer.kind == OverlayLayerKind.STICKER) "${layer.stickerGlyph} ${layer.label}" else layer.label,
                    selected = layer.id == selected?.id,
                    onClick = { onSelectLayer(layer.id) }
                )
            }
        }

        if (selected != null) {
            Surface(
                color = Color(0xFF161D2B),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFF28344B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${selected.label} • Drag on preview to move",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        IconButton(
                            onClick = { onDeleteLayer(selected.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete layer", tint = Color(0xFFFF5A79), modifier = Modifier.size(16.dp))
                        }
                    }

                    if (selected.kind == OverlayLayerKind.IMAGE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OverlayCornerShape.entries.forEach { shape ->
                                DarkPillChip(
                                    label = shape.label,
                                    selected = selected.cornerShape == shape,
                                    onClick = { onUpdateLayer(selected.copy(cornerShape = shape)) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Layer Chroma Key (Remove Green BG)", fontSize = 11.sp, color = Color(0xFF9EAAC2))
                            Switch(
                                checked = selected.chromaKeyEnabled,
                                onCheckedChange = { onUpdateLayer(selected.copy(chromaKeyEnabled = it)) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Size ${(selected.scale * 100).toInt()}%", fontSize = 10.sp, color = Color(0xFF9EAAC2), modifier = Modifier.width(66.dp))
                        Slider(
                            value = selected.scale,
                            onValueChange = { onUpdateLayer(selected.copy(scale = it)) },
                            valueRange = 0.15f..1.35f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Rotate ${selected.rotationDeg.toInt()}°", fontSize = 10.sp, color = Color(0xFF9EAAC2), modifier = Modifier.width(66.dp))
                        Slider(
                            value = selected.rotationDeg,
                            onValueChange = { onUpdateLayer(selected.copy(rotationDeg = it)) },
                            valueRange = -180f..180f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Opacity ${(selected.opacity * 100).toInt()}%", fontSize = 10.sp, color = Color(0xFF9EAAC2), modifier = Modifier.width(66.dp))
                        Slider(
                            value = selected.opacity,
                            onValueChange = { onUpdateLayer(selected.copy(opacity = it)) },
                            valueRange = 0.15f..1f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Dur ${String.format("%.1f", selected.durationMs / 1000f)}s", fontSize = 10.sp, color = Color(0xFF9EAAC2), modifier = Modifier.width(66.dp))
                        Slider(
                            value = selected.durationMs.toFloat(),
                            onValueChange = { onUpdateLayer(selected.copy(durationMs = it.toLong())) },
                            valueRange = 500f..totalMs.toFloat().coerceAtLeast(1500f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EffectsProTray(
    clip: VideoClip?,
    onEffectChange: (String, VideoVisualEffect, Float) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select or add a video clip first to apply Visual Effects.")
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            VideoVisualEffect.entries.forEach { fx ->
                val selected = clip.visualEffect == fx
                val colors = when (fx) {
                    VideoVisualEffect.NONE -> listOf(Color(0xFF2D3548), Color(0xFF1F2636))
                    VideoVisualEffect.GLITCH_RGB -> listOf(Color(0xFFFF006E), Color(0xFF00F0FF))
                    VideoVisualEffect.RETRO_VHS -> listOf(Color(0xFFD97706), Color(0xFF451A03))
                    VideoVisualEffect.PIXEL_MOSAIC -> listOf(Color(0xFF6366F1), Color(0xFF312E81))
                    VideoVisualEffect.DREAMY_BLOOM -> listOf(Color(0xFFF472B6), Color(0xFFFDE68A))
                    VideoVisualEffect.MIRROR_SPLIT -> listOf(Color(0xFF0EA5E9), Color(0xFF1E3A8A))
                    VideoVisualEffect.VIGNETTE_DARK -> listOf(Color(0xFF475569), Color(0xFF020617))
                    VideoVisualEffect.FLASH_BEAT -> listOf(Color(0xFFFAFAFA), Color(0xFF9333EA))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onEffectChange(clip.id, fx, clip.effectIntensity) }
                        .testTag("fx_visual_${fx.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(colors))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color(0xFFC084FC) else Color(0xFF354057),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = fx.label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFFE0B4FF) else Color(0xFFC2CCE0),
                        maxLines = 1
                    )
                }
            }
        }
        if (clip.visualEffect != VideoVisualEffect.NONE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Effect Intensity", fontSize = 11.sp, color = Color(0xFF9EAAC2))
                Text("${(clip.effectIntensity * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC084FC))
            }
            Slider(
                value = clip.effectIntensity,
                onValueChange = { onEffectChange(clip.id, clip.visualEffect, it) },
                valueRange = 0.15f..1f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFFC084FC), activeTrackColor = Color(0xFFC084FC))
            )
        }
    }
}

@Composable
fun PanZoomProTray(
    clip: VideoClip?,
    onPanZoomChange: (String, PanZoomPreset) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select a clip to apply smooth Ken Burns Pan & Zoom camera motion.")
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Smoothly animate camera framing across the clip (KineMaster Pan & Zoom).",
            fontSize = 11.sp,
            color = Color(0xFF9EAAC2)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            PanZoomPreset.entries.forEach { preset ->
                DarkPillChip(
                    label = preset.label,
                    selected = clip.panZoomPreset == preset,
                    testTag = "fx_panzoom_${preset.name.lowercase()}",
                    onClick = { onPanZoomChange(clip.id, preset) }
                )
            }
        }
    }
}

@Composable
fun ChromaKeyProTray(
    clip: VideoClip?,
    onChromaChange: (String, Boolean, Int, Float) -> Unit
) {
    if (clip == null) {
        EmptyTrayMessage("Select a video clip to enable Green / Blue Screen Chroma Key removal.")
        return
    }
    val keyPresets = listOf(
        "Green Screen" to 0xFF00FF00.toInt(),
        "Studio Green" to 0xFF00B140.toInt(),
        "Blue Screen" to 0xFF0047BB.toInt(),
        "White BG" to 0xFFFFFFFF.toInt(),
        "Black BG" to 0xFF000000.toInt()
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Enable Chroma Key", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Removes key background color during render & export", fontSize = 10.sp, color = Color(0xFF9EAAC2))
            }
            Switch(
                checked = clip.chromaKeyEnabled,
                onCheckedChange = { onChromaChange(clip.id, it, clip.chromaKeyColorArgb, clip.chromaKeyTolerance) },
                modifier = Modifier.testTag("chroma_enable_switch")
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            keyPresets.forEach { (name, argb) ->
                val isSel = clip.chromaKeyColorArgb == argb
                Surface(
                    onClick = { onChromaChange(clip.id, true, argb, clip.chromaKeyTolerance) },
                    color = if (isSel) Color(0xFF23304A) else Color(0xFF171D2B),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) Color(0xFF10B981) else Color(0xFF2E3A54))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                        )
                        Text(name, fontSize = 11.sp, color = Color.White)
                    }
                }
            }
        }

        if (clip.chromaKeyEnabled) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Key Tolerance / Feathering", fontSize = 11.sp, color = Color(0xFF9EAAC2))
                Text("${(clip.chromaKeyTolerance * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
            }
            Slider(
                value = clip.chromaKeyTolerance,
                onValueChange = { onChromaChange(clip.id, true, clip.chromaKeyColorArgb, it) },
                valueRange = 0.10f..0.80f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFF10B981), activeTrackColor = Color(0xFF10B981))
            )
        }
    }
}

@Composable
internal fun DarkPillChip(
    label: String,
    selected: Boolean,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) Color(0xFFFFC107) else Color(0xFF1A2130),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (selected) Color(0xFFFFD54F) else Color(0xFF2D384F)),
        modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFF140F00) else Color(0xFFD5DDF0),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun DarkActionTile(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = if (selected) Color(0x2800E5FF) else Color(0xFF19202F),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) Color(0xFF00E5FF) else Color(0xFF2B354B)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (!enabled) Color(0xFF4A5368) else if (selected) Color(0xFF00E5FF) else Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (!enabled) Color(0xFF4A5368) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyTrayMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, fontSize = 12.sp, color = Color(0xFF8C98B2))
    }
}
