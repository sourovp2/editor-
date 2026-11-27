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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.AudioPostSettings
import com.example.videostudio.model.AudioTrackRole
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoAudioOverlay
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType

// =========================================================================
// TAB 2: EDIT & FX (Canvas Fit, Speed, Transform, Transitions, Color Filters)
// =========================================================================

@Composable
fun EditAndEffectsPanel(
    state: VideoStudioUiState,
    onAspectRatioChange: (TargetAspectRatio) -> Unit,
    onCanvasFitChange: (CanvasFitMode) -> Unit,
    onSpeedChange: (String, Float) -> Unit,
    onRotate90: (String) -> Unit,
    onFlipH: (String) -> Unit,
    onFlipV: (String) -> Unit,
    onTransitionChange: (String, VideoTransitionType, Long) -> Unit,
    onColorGradeChange: (String, VideoColorGrade) -> Unit
) {
    val clips = state.activeProject.clips
    val clip = clips.firstOrNull { it.id == state.selectedClipId } ?: clips.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Canvas Aspect Ratio & Background Fit (Reels / YouTube / Square)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Canvas Ratio & Background", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    TargetAspectRatio.entries.forEach { ratio ->
                        FilterChip(
                            selected = state.activeProject.targetAspectRatio == ratio,
                            onClick = { onAspectRatioChange(ratio) },
                            label = { Text(ratio.label) },
                            modifier = Modifier.testTag("fx_aspect_${ratio.name.lowercase()}")
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CanvasFitMode.entries.forEach { fit ->
                        FilterChip(
                            selected = state.activeProject.canvasFitMode == fit,
                            onClick = { onCanvasFitChange(fit) },
                            label = { Text(fit.label) },
                            modifier = Modifier.testTag("fx_fit_${fit.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (clip == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Import a video clip in the Timeline tab to adjust speed, rotate/flip, transitions, and color filters.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp)
                )
            }
            return
        }

        // 2. Speed & Transform Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speed & Transform", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${String.format("%.2f", clip.safeSpeed)}x • ${clip.extraRotationDegrees}°",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val speedPresets = listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 4.0f)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    speedPresets.forEach { sp ->
                        FilterChip(
                            selected = kotlin.math.abs(clip.safeSpeed - sp) < 0.05f,
                            onClick = { onSpeedChange(clip.id, sp) },
                            label = { Text("${if (sp == sp.toInt().toFloat()) sp.toInt() else sp}x") },
                            modifier = Modifier.testTag("fx_speed_${(sp * 100).toInt()}")
                        )
                    }
                }

                Slider(
                    value = clip.safeSpeed,
                    onValueChange = { onSpeedChange(clip.id, it) },
                    valueRange = 0.25f..4.0f,
                    modifier = Modifier.testTag("fx_speed_slider")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onRotate90(clip.id) },
                        modifier = Modifier.weight(1f).testTag("fx_rotate_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rotate 90°", maxLines = 1)
                    }
                    FilterChip(
                        selected = clip.flipHorizontal,
                        onClick = { onFlipH(clip.id) },
                        label = { Text("Flip H") },
                        leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("fx_flip_h_btn")
                    )
                    FilterChip(
                        selected = clip.flipVertical,
                        onClick = { onFlipV(clip.id) },
                        label = { Text("Flip V") },
                        modifier = Modifier.testTag("fx_flip_v_btn")
                    )
                }
            }
        }

        // 3. Clip Out-Transition Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Clip Out-Transition", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    VideoTransitionType.entries.forEach { tr ->
                        FilterChip(
                            selected = clip.transitionOut == tr,
                            onClick = { onTransitionChange(clip.id, tr, clip.transitionDurationMs) },
                            label = { Text(tr.label) },
                            modifier = Modifier.testTag("fx_trans_${tr.name.lowercase()}")
                        )
                    }
                }
                if (clip.transitionOut != VideoTransitionType.NONE) {
                    LabeledSliderRow(
                        label = "Duration",
                        valueText = "${clip.transitionDurationMs} ms",
                        value = clip.transitionDurationMs.toFloat(),
                        valueRange = 200f..1500f,
                        onValueChange = { onTransitionChange(clip.id, clip.transitionOut, it.toLong()) }
                    )
                }
            }
        }

        // 4. Color Filters & Lightweight Grading Card
        val grade = clip.colorGrade
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Color Filter & Grade", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (!grade.isIdentity) {
                        TextButton(
                            onClick = { onColorGradeChange(clip.id, VideoColorGrade()) },
                            modifier = Modifier.testTag("fx_reset_grade_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    VideoFilterPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = grade.preset == preset,
                            onClick = { onColorGradeChange(clip.id, grade.copy(preset = preset)) },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("fx_preset_${preset.name.lowercase()}")
                        )
                    }
                }

                LabeledSliderRow(
                    label = "Brightness",
                    valueText = String.format("%+.0f%%", grade.brightness * 100f),
                    value = grade.brightness,
                    valueRange = -0.45f..0.45f,
                    onValueChange = { onColorGradeChange(clip.id, grade.copy(brightness = it)) }
                )
                LabeledSliderRow(
                    label = "Contrast",
                    valueText = String.format("%.2fx", grade.contrast),
                    value = grade.contrast,
                    valueRange = 0.5f..1.75f,
                    onValueChange = { onColorGradeChange(clip.id, grade.copy(contrast = it)) }
                )
                LabeledSliderRow(
                    label = "Saturation",
                    valueText = String.format("%.0f%%", grade.saturation * 100f),
                    value = grade.saturation,
                    valueRange = 0f..2.0f,
                    onValueChange = { onColorGradeChange(clip.id, grade.copy(saturation = it)) }
                )
                LabeledSliderRow(
                    label = "Warmth",
                    valueText = String.format("%+.0f", grade.temperature * 100f),
                    value = grade.temperature,
                    valueRange = -1f..1f,
                    onValueChange = { onColorGradeChange(clip.id, grade.copy(temperature = it)) }
                )
            }
        }
    }
}

// =========================================================================
// TAB 3: TEXT, SUBTITLES & WATERMARK OVERLAYS (Bengali + English Unicode)
// =========================================================================

@Composable
fun TextOverlayPanel(
    state: VideoStudioUiState,
    onAddTextOverlay: (TextOverlayStyle) -> Unit,
    onSelectTextOverlay: (String) -> Unit,
    onUpdateTextOverlay: (VideoTextOverlay) -> Unit,
    onDeleteTextOverlay: (String) -> Unit
) {
    val overlays = state.activeProject.textOverlays
    val selected = overlays.firstOrNull { it.id == state.selectedTextOverlayId } ?: overlays.firstOrNull()
    val maxTimelineMs = state.activeProject.totalDurationMs.coerceAtLeast(3000L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Add Buttons
        Text("Add Timed Overlay (Bengali & English supported)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            TextOverlayStyle.entries.forEach { style ->
                FilledTonalButton(
                    onClick = { onAddTextOverlay(style) },
                    modifier = Modifier.testTag("text_add_${style.name.lowercase()}")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(style.label)
                }
            }
        }

        if (overlays.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "No titles or subtitles yet. Tap a button above to place a timed text overlay at the current playhead.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            return
        }

        // Overlay Selector Strip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            overlays.forEach { item ->
                FilterChip(
                    selected = item.id == selected?.id,
                    onClick = { onSelectTextOverlay(item.id) },
                    label = {
                        Text(
                            text = "${item.style.label}: ${item.text.take(14)}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        // Active Overlay Editor Card
        if (selected != null) {
            val palette = listOf(
                0xFFFFFFFF.toInt(),
                0xFFFFE047.toInt(),
                0xFF4EDBA9.toInt(),
                0xFF56C2FF.toInt(),
                0xFFFF7A90.toInt(),
                0xFF10141C.toInt()
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Edit ${selected.style.label}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        IconButton(
                            onClick = { onDeleteTextOverlay(selected.id) },
                            modifier = Modifier.testTag("text_delete_btn")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete overlay", tint = MaterialTheme.colorScheme.error)
                        }
                    }

                    OutlinedTextField(
                        value = selected.text,
                        onValueChange = { onUpdateTextOverlay(selected.copy(text = it)) },
                        label = { Text("Caption / Title Text") },
                        placeholder = { Text("বাংলা বা English টেক্সট লিখুন...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("text_overlay_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Color", style = MaterialTheme.typography.labelMedium)
                        palette.forEach { argb ->
                            val isSelectedColor = selected.textColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (isSelectedColor) 2.5.dp else 1.dp,
                                        color = if (isSelectedColor) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { onUpdateTextOverlay(selected.copy(textColorArgb = argb)) }
                            )
                        }
                    }

                    LabeledSliderRow(
                        label = "Start",
                        valueText = SmartVideoQualityInspector.formatShortTime(selected.startMs),
                        value = selected.startMs.toFloat().coerceIn(0f, maxTimelineMs.toFloat()),
                        valueRange = 0f..maxTimelineMs.toFloat(),
                        onValueChange = { onUpdateTextOverlay(selected.copy(startMs = it.toLong())) }
                    )
                    LabeledSliderRow(
                        label = "Duration",
                        valueText = SmartVideoQualityInspector.formatShortTime(selected.durationMs),
                        value = selected.durationMs.toFloat().coerceIn(400f, maxTimelineMs.toFloat().coerceAtLeast(1000f)),
                        valueRange = 400f..maxTimelineMs.toFloat().coerceAtLeast(1000f),
                        onValueChange = { onUpdateTextOverlay(selected.copy(durationMs = it.toLong())) }
                    )
                    LabeledSliderRow(
                        label = "Font Size",
                        valueText = "${selected.fontSizeSp.toInt()} sp",
                        value = selected.fontSizeSp,
                        valueRange = 12f..36f,
                        onValueChange = { onUpdateTextOverlay(selected.copy(fontSizeSp = it)) }
                    )
                    LabeledSliderRow(
                        label = "Horizontal",
                        valueText = "${(selected.posXNorm * 100).toInt()}%",
                        value = selected.posXNorm,
                        valueRange = 0.1f..0.9f,
                        onValueChange = { onUpdateTextOverlay(selected.copy(posXNorm = it)) }
                    )
                    LabeledSliderRow(
                        label = "Vertical",
                        valueText = "${(selected.posYNorm * 100).toInt()}%",
                        value = selected.posYNorm,
                        valueRange = 0.1f..0.92f,
                        onValueChange = { onUpdateTextOverlay(selected.copy(posYNorm = it)) }
                    )
                }
            }
        }
    }
}

// =========================================================================
// TAB 4: BACKGROUND MUSIC, LIVE VOICEOVER & OFFLINE AUDIO CLEANUP DSP
// =========================================================================

@Composable
fun AudioStudioPanel(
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
    var micPermissionDenied by remember { mutableStateOf(false) }

    val musicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportMusic(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            onStartVoiceover()
        } else {
            micPermissionDenied = true
        }
    }

    val recorder = state.voiceoverStatus
    val audioTracks = state.activeProject.audioOverlays
    val dsp = state.activeProject.audioPostSettings
    val maxTimelineMs = state.activeProject.totalDurationMs.coerceAtLeast(3000L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Add Music / Record Voiceover Row
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = { musicPicker.launch(arrayOf("audio/*")) },
                enabled = !recorder.isRecording,
                modifier = Modifier.weight(1f).testTag("audio_import_music_btn")
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Music", maxLines = 1)
            }
            Button(
                onClick = {
                    if (recorder.isRecording) {
                        onStopVoiceover()
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            onStartVoiceover()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                colors = if (recorder.isRecording) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.weight(1f).testTag("audio_record_voiceover_btn")
            ) {
                Icon(
                    imageVector = if (recorder.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (recorder.isRecording) "Stop & Save" else "Voiceover", maxLines = 1)
            }
        }

        if (micPermissionDenied) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Microphone permission is required only for recording voiceovers. You can still import music files anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Live Recording Status Banner
        if (recorder.isRecording) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recording Voiceover • ${SmartVideoQualityInspector.formatShortTime(recorder.elapsedMs)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        TextButton(onClick = onCancelVoiceover) { Text("Discard") }
                    }
                    LinearProgressIndicator(
                        progress = { recorder.levelNormalized.coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Offline Audio Cleanup DSP Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Offline Audio Cleanup & Mastering", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                LabeledSliderRow(
                    label = "Noise Reduce",
                    valueText = "${(dsp.noiseReduction * 100).toInt()}%",
                    value = dsp.noiseReduction,
                    valueRange = 0f..1f,
                    onValueChange = { onUpdateAudioPost(dsp.copy(noiseReduction = it)) }
                )
                LabeledSliderRow(
                    label = "Voice Clarity",
                    valueText = "${(dsp.voiceClarity * 100).toInt()}%",
                    value = dsp.voiceClarity,
                    valueRange = 0f..1f,
                    onValueChange = { onUpdateAudioPost(dsp.copy(voiceClarity = it)) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Loudness Normalization", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Balances volume to -14 LUFS with anti-clip soft limiter during export",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dsp.autoNormalize,
                        onCheckedChange = { onUpdateAudioPost(dsp.copy(autoNormalize = it)) },
                        modifier = Modifier.testTag("audio_auto_normalize_switch")
                    )
                }
            }
        }

        // 3. Added Music & Voiceover Tracks
        Text("Audio Overlay Tracks (${audioTracks.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (audioTracks.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Add background music or record a voiceover to mix with your video audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            audioTracks.forEach { track ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${if (track.role == AudioTrackRole.MUSIC) "Music" else "Voice"} • ${track.displayName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Start ${SmartVideoQualityInspector.formatShortTime(track.startTimelineMs)} • Len ${SmartVideoQualityInspector.formatShortTime(track.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = { onUpdateAudioOverlay(track.copy(isMuted = !track.isMuted)) }) {
                                    Icon(
                                        imageVector = if (track.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = if (track.isMuted) "Unmute track" else "Mute track"
                                    )
                                }
                                IconButton(onClick = { onDeleteAudioOverlay(track.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete track", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        LabeledSliderRow(
                            label = "Volume",
                            valueText = "${(track.volume * 100).toInt()}%",
                            value = track.volume,
                            valueRange = 0f..1.5f,
                            onValueChange = { onUpdateAudioOverlay(track.copy(volume = it)) }
                        )
                        LabeledSliderRow(
                            label = "Start Time",
                            valueText = SmartVideoQualityInspector.formatShortTime(track.startTimelineMs),
                            value = track.startTimelineMs.toFloat().coerceIn(0f, maxTimelineMs.toFloat()),
                            valueRange = 0f..maxTimelineMs.toFloat(),
                            onValueChange = { onUpdateAudioOverlay(track.copy(startTimelineMs = it.toLong())) }
                        )
                        LabeledSliderRow(
                            label = "Fade In/Out",
                            valueText = "${track.fadeInMs}ms",
                            value = track.fadeInMs.toFloat().coerceIn(0f, 3000f),
                            valueRange = 0f..3000f,
                            onValueChange = { ms ->
                                onUpdateAudioOverlay(track.copy(fadeInMs = ms.toLong(), fadeOutMs = ms.toLong()))
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(86.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp)
        )
    }
}
