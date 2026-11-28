package com.example.videostudio.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videostudio.model.AudioTrackRole
import com.example.videostudio.model.CanvasBackgroundStyle
import com.example.videostudio.model.OverlayLayerKind
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.VideoAudioOverlay
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoOverlayLayer
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.model.VideoVisualEffect
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * KineMaster / Filmora / CapCut-style continuous multi-track filmstrip timeline.
 * - Fixed center coral-red playhead needle with live ruler & bidirectional scrub sync.
 * - Continuous multi-frame video filmstrip with draggable golden trim handles.
 * - Inline clickable transition pills between every pair of clips.
 * - Stacked Text (T) & Audio/Music/Voiceover (♪) tracks aligned to exact millisecond offsets.
 */
@Composable
fun VideoProTimeline(
    state: VideoStudioUiState,
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
    onDeselectClip: () -> Unit,
    onTrimClip: (String, Long, Long) -> Unit,
    onOpenTransitionForClip: (String) -> Unit,
    onSelectOverlayLayer: (String) -> Unit,
    onOpenLayersQuick: () -> Unit,
    onSelectTextOverlay: (String) -> Unit,
    onAddTextQuick: () -> Unit,
    onOpenAudioQuick: () -> Unit,
    onAddClip: () -> Unit,
    onOpenColorCanvas: () -> Unit,
    onToggleMuteAllOriginal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject
    val clips = project.clips
    val totalMs = project.totalDurationMs.coerceAtLeast(1000L)
    val density = LocalDensity.current

    // Zoom scale in dp per second (44dp/sec default = crisp KineMaster density)
    var dpPerSec by remember { mutableFloatStateOf(46f) }
    val pxPerSec = with(density) { dpPerSec.dp.toPx() }.coerceAtLeast(1f)
    val scrollState = rememberScrollState()

    val latestIsPlaying by rememberUpdatedState(state.isPlaying)
    val latestPlayheadMs by rememberUpdatedState(state.playheadMs)
    val latestTotalMs by rememberUpdatedState(project.totalDurationMs)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestPxPerSec by rememberUpdatedState(pxPerSec)

    // User horizontal drag/scroll -> scrubs playhead in real time
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (scrollPx, isUserScrolling) ->
                if (isUserScrolling && !latestIsPlaying && latestTotalMs > 0L) {
                    val targetMs = ((scrollPx.toFloat() / latestPxPerSec) * 1000f)
                        .toLong()
                        .coerceIn(0L, latestTotalMs)
                    if (abs(targetMs - latestPlayheadMs) >= 24L) {
                        latestOnSeek(targetMs)
                    }
                }
            }
    }

    // Playback / button nudge / seek -> smoothly syncs timeline scroll under fixed center playhead
    LaunchedEffect(state.playheadMs, pxPerSec, state.isPlaying) {
        if (!scrollState.isScrollInProgress) {
            val targetPx = ((state.playheadMs / 1000f) * pxPerSec).roundToInt().coerceAtLeast(0)
            if (abs(scrollState.value - targetPx) > 2) {
                scrollState.scrollTo(targetPx)
            }
        }
    }

    val allOriginalMuted = clips.isNotEmpty() && clips.all { it.isMuted }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF11151E))
    ) {
        // Slim Timeline Header: Track Info + Zoom Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141925))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "TIMELINE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = Color(0xFF7D89A3)
                )
                Text(
                    text = "${clips.size} clip${if (clips.size == 1) "" else "s"} • ${project.overlayLayers.size} layer • ${project.textOverlays.size} text • ${project.audioOverlays.size} audio",
                    fontSize = 10.sp,
                    color = Color(0xFF5D6880)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { dpPerSec = (dpPerSec - 12f).coerceAtLeast(24f) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomOut,
                        contentDescription = "Zoom out timeline",
                        tint = Color(0xFF9EAAC2),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "${((dpPerSec / 46f) * 100).roundToInt()}%",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF9EAAC2)
                )
                IconButton(
                    onClick = { dpPerSec = (dpPerSec + 12f).coerceAtMost(110f) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = "Zoom in timeline",
                        tint = Color(0xFF9EAAC2),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Main Scrollable Multi-Track Canvas with Fixed Center Playhead
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onDeselectClip
                )
        ) {
            val viewportWidth = maxWidth
            val halfViewport = viewportWidth / 2f
            val totalTrackWidthDp = ((totalMs / 1000f) * dpPerSec).dp.coerceAtLeast(180.dp)

            // Horizontally scrolling multi-track bed
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(scrollState)
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = halfViewport, end = halfViewport)
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 1. Timecode Ruler Row
                    TimecodeRulerStrip(
                        totalMs = totalMs,
                        dpPerSec = dpPerSec,
                        widthDp = totalTrackWidthDp + 80.dp
                    )

                    // 2. V1 Continuous Video Filmstrip Track + Inline Transitions + End "+" Button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(60.dp)
                    ) {
                        if (clips.isEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = onAddClip,
                                    color = Color(0xFF1A2130),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF2E384F)),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .width(142.dp)
                                        .testTag("timeline_add_clip_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = Color(0xFFFF3B5C),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Add Video",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFDCE3F2)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onOpenColorCanvas,
                                    color = Color(0xFF131D2D),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF2C4D6E)),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .width(156.dp)
                                        .testTag("timeline_add_color_bg_empty_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Palette,
                                            contentDescription = null,
                                            tint = Color(0xFF38BDF8),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Black / Color BG",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFBAE6FD)
                                        )
                                    }
                                }
                            }
                        } else {
                            clips.forEachIndexed { idx, clip ->
                                val isSelected = clip.id == state.selectedClipId
                                val clipWidthDp = ((clip.effectiveDurationMs / 1000f) * dpPerSec).dp.coerceAtLeast(58.dp)

                                FilmstripVideoClipBlock(
                                    index = idx,
                                    clip = clip,
                                    widthDp = clipWidthDp,
                                    dpPerSec = dpPerSec,
                                    isSelected = isSelected,
                                    onClick = { onSelectClip(clip.id) },
                                    onTrim = { newStart, newEnd -> onTrimClip(clip.id, newStart, newEnd) }
                                )

                                // Transition Junction Pill between clip[idx] and clip[idx + 1]
                                if (idx < clips.lastIndex) {
                                    val hasTransition = clip.transitionOut != VideoTransitionType.NONE
                                    Surface(
                                        onClick = { onOpenTransitionForClip(clip.id) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (hasTransition) Color(0xFF00C2DF) else Color(0xFF242C3D),
                                        border = BorderStroke(
                                            1.dp,
                                            if (hasTransition) Color(0xFF9AF3FF) else Color(0xFF424E68)
                                        ),
                                        modifier = Modifier
                                            .padding(horizontal = 2.dp)
                                            .size(24.dp)
                                            .testTag("timeline_transition_$idx")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.CompareArrows,
                                                contentDescription = "Edit transition",
                                                tint = if (hasTransition) Color(0xFF07131A) else Color(0xFFD5DEF0),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Inline "+" Add Media Square + Color BG Square at end of V1 track
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                onClick = onAddClip,
                                color = Color(0xFF1F2636),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, Color(0xFF39445E)),
                                modifier = Modifier
                                    .size(width = 44.dp, height = 52.dp)
                                    .testTag("timeline_add_clip_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add more video clips",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                onClick = onOpenColorCanvas,
                                color = Color(0xFF152236),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                                modifier = Modifier
                                    .size(width = 48.dp, height = 52.dp)
                                    .testTag("timeline_add_color_bg_btn")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = "Add Black or Multi-Color Screen",
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "BG",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFBAE6FD)
                                    )
                                }
                            }
                        }
                    }

                    // 2B. L PIP Photo / Sticker Overlay Track
                    Box(
                        modifier = Modifier
                            .width(totalTrackWidthDp + 80.dp)
                            .height(26.dp)
                    ) {
                        if (project.overlayLayers.isEmpty()) {
                            Surface(
                                onClick = onOpenLayersQuick,
                                color = Color(0xFF14202C),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, Color(0xFF223C52)),
                                modifier = Modifier
                                    .height(24.dp)
                                    .testTag("timeline_quick_add_layer_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Layers,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "+ Add PIP Photo / Sticker Layer",
                                        fontSize = 10.sp,
                                        color = Color(0xFF9CD4F5),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {
                            project.overlayLayers.forEach { layer ->
                                val offsetDp = ((layer.startMs / 1000f) * dpPerSec).dp
                                val widthDp = ((layer.durationMs / 1000f) * dpPerSec).dp.coerceAtLeast(62.dp)
                                val isSel = layer.id == state.selectedOverlayLayerId
                                OverlayLayerTrackPill(
                                    layer = layer,
                                    isSelected = isSel,
                                    modifier = Modifier
                                        .offset(x = offsetDp)
                                        .width(widthDp)
                                        .height(24.dp),
                                    onClick = { onSelectOverlayLayer(layer.id) }
                                )
                            }
                        }
                    }

                    // 3. T Text / Subtitle Overlay Track
                    Box(
                        modifier = Modifier
                            .width(totalTrackWidthDp + 80.dp)
                            .height(28.dp)
                    ) {
                        if (project.textOverlays.isEmpty()) {
                            Surface(
                                onClick = onAddTextQuick,
                                color = Color(0xFF181D2B),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, Color(0xFF283146)),
                                modifier = Modifier
                                    .height(26.dp)
                                    .testTag("timeline_quick_add_text_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Title,
                                        contentDescription = null,
                                        tint = Color(0xFFB388FF),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "+ Add Text / Subtitle",
                                        fontSize = 11.sp,
                                        color = Color(0xFFB7C2D9),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {
                            project.textOverlays.forEach { overlay ->
                                val offsetDp = ((overlay.startMs / 1000f) * dpPerSec).dp
                                val widthDp = ((overlay.durationMs / 1000f) * dpPerSec).dp.coerceAtLeast(62.dp)
                                val isSel = overlay.id == state.selectedTextOverlayId
                                TextTrackPill(
                                    overlay = overlay,
                                    isSelected = isSel,
                                    modifier = Modifier
                                        .offset(x = offsetDp)
                                        .width(widthDp)
                                        .height(26.dp),
                                    onClick = { onSelectTextOverlay(overlay.id) }
                                )
                            }
                        }
                    }

                    // 4. ♪ Audio / Music / Voiceover Track
                    Box(
                        modifier = Modifier
                            .width(totalTrackWidthDp + 80.dp)
                            .height(30.dp)
                    ) {
                        if (project.audioOverlays.isEmpty()) {
                            Surface(
                                onClick = onOpenAudioQuick,
                                color = Color(0xFF152224),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, Color(0xFF234042)),
                                modifier = Modifier
                                    .height(28.dp)
                                    .testTag("timeline_quick_add_audio_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color(0xFF34E2B6),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "+ Add Music or Voiceover",
                                        fontSize = 11.sp,
                                        color = Color(0xFFA7DCD0),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {
                            project.audioOverlays.forEach { track ->
                                val offsetDp = ((track.startTimelineMs / 1000f) * dpPerSec).dp
                                val widthDp = ((track.durationMs / 1000f) * dpPerSec).dp.coerceAtLeast(72.dp)
                                AudioTrackPill(
                                    track = track,
                                    modifier = Modifier
                                        .offset(x = offsetDp)
                                        .width(widthDp)
                                        .height(28.dp),
                                    onClick = onOpenAudioQuick
                                )
                            }
                        }
                    }
                }
            }

            // Left Sticky Mute Original Audio Pill (CapCut / Filmora signature control!)
            if (clips.isNotEmpty()) {
                Surface(
                    onClick = onToggleMuteAllOriginal,
                    color = Color(0xE6141925),
                    shape = RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp),
                    border = BorderStroke(1.dp, Color(0xFF2B354B)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 34.dp)
                        .testTag("timeline_mute_original_btn")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (allOriginalMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (allOriginalMuted) "Unmute clip audio" else "Mute clip audio",
                            tint = if (allOriginalMuted) Color(0xFFFF5A79) else Color(0xFFD5DEF0),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (allOriginalMuted) "Muted" else "Audio",
                            fontSize = 8.sp,
                            color = if (allOriginalMuted) Color(0xFFFF889E) else Color(0xFF9EAAC2)
                        )
                    }
                }
            }

            // Fixed Center Coral-Red Playhead Needle (KineMaster / Filmora Icon)
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxHeight()
                    .width(14.dp)
            ) {
                val cx = size.width / 2f
                // Subtle red aura
                drawLine(
                    color = Color(0x44FF3B5C),
                    start = Offset(cx, 10f),
                    end = Offset(cx, size.height),
                    strokeWidth = 6f
                )
                // Crisp center needle
                drawLine(
                    color = Color(0xFFFF3B5C),
                    start = Offset(cx, 8f),
                    end = Offset(cx, size.height),
                    strokeWidth = 2.4f
                )
                // Top diamond / shield cap
                val head = Path().apply {
                    moveTo(cx - 6f, 0f)
                    lineTo(cx + 6f, 0f)
                    lineTo(cx + 6f, 7f)
                    lineTo(cx, 13f)
                    lineTo(cx - 6f, 7f)
                    close()
                }
                drawPath(head, color = Color(0xFFFF3B5C))
            }
        }
    }
}

@Composable
private fun TimecodeRulerStrip(
    totalMs: Long,
    dpPerSec: Float,
    widthDp: Dp
) {
    val totalSec = ceil(totalMs / 1000.0).toInt().coerceAtLeast(4)
    val majorStepSec = when {
        dpPerSec >= 65f -> 1
        dpPerSec >= 35f -> 2
        else -> 5
    }

    Box(
        modifier = Modifier
            .width(widthDp)
            .height(22.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pxPerSec = dpPerSec.dp.toPx()
            val maxSec = totalSec + 2
            for (s in 0..maxSec) {
                val x = s * pxPerSec
                val isMajor = s % majorStepSec == 0
                drawLine(
                    color = if (isMajor) Color(0xFF64718C) else Color(0xFF333D52),
                    start = Offset(x, if (isMajor) size.height - 9f else size.height - 5f),
                    end = Offset(x, size.height),
                    strokeWidth = if (isMajor) 1.6f else 1f
                )
            }
            // Bottom hairline
            drawLine(
                color = Color(0xFF20283A),
                start = Offset(0f, size.height - 0.5f),
                end = Offset(size.width, size.height - 0.5f),
                strokeWidth = 1f
            )
        }
        for (s in 0..totalSec step majorStepSec) {
            val min = s / 60
            val sec = s % 60
            Text(
                text = String.format("%02d:%02d", min, sec),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF7D89A3),
                modifier = Modifier.offset(x = (s * dpPerSec + 2f).dp, y = 1.dp)
            )
        }
    }
}

@Composable
private fun FilmstripVideoClipBlock(
    index: Int,
    clip: VideoClip,
    widthDp: Dp,
    dpPerSec: Float,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTrim: (Long, Long) -> Unit
) {
    val latestClip by rememberUpdatedState(clip)
    val latestOnTrim by rememberUpdatedState(onTrim)
    val density = LocalDensity.current
    val pxPerSec = with(density) { dpPerSec.dp.toPx() }.coerceAtLeast(1f)

    // Decode available filmstrip thumbnails once per clip
    val thumbs: List<Bitmap> = remember(clip.thumbnailPaths) {
        clip.thumbnailPaths.mapNotNull { path ->
            if (File(path).exists()) runCatching { BitmapFactory.decodeFile(path) }.getOrNull() else null
        }
    }

    val borderColor = if (isSelected) Color(0xFFFFC107) else Color(0xFF2D374D)
    val shape = RoundedCornerShape(8.dp)

    Box(
        modifier = Modifier
            .width(widthDp)
            .height(56.dp)
            .clip(shape)
            .background(Color(0xFF1A2030))
            .border(width = if (isSelected) 2.5.dp else 1.dp, color = borderColor, shape = shape)
            .clickable(onClick = onClick)
            .testTag("timeline_clip_$index")
    ) {
        // 1. Procedural Color Canvas OR Stitched Continuous Filmstrip Frames
        if (clip.colorCanvas != null) {
            val cfg = clip.colorCanvas
            val bgModifier = when (cfg.style) {
                CanvasBackgroundStyle.SOLID -> Modifier
                    .fillMaxSize()
                    .background(Color(cfg.primaryColorArgb))
                else -> Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(cfg.primaryColorArgb),
                                Color(cfg.secondaryColorArgb),
                                Color(cfg.tertiaryColorArgb)
                            )
                        )
                    )
            }
            Box(modifier = bgModifier) {
                Text(
                    text = clip.displayName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = if (isSelected) 17.dp else 6.dp, bottom = 5.dp, end = 6.dp)
                )
            }
        } else if (thumbs.isNotEmpty()) {
            val tileCount = (widthDp.value / 42f).roundToInt().coerceIn(1, 12)
            Row(modifier = Modifier.fillMaxSize()) {
                for (i in 0 until tileCount) {
                    val bmp = thumbs[(i * thumbs.size) / tileCount]
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        } else {
            // Sleek dark gradient fallback while thumbnails generate
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF202A40), Color(0xFF1A2234)))
                    )
            )
        }

        // Subtle bottom scrim for waveform & labels
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC090C12)))
                )
        )

        // 2. Embedded Clip Audio Waveform Strip along bottom edge
        if (clip.waveformPeaks.isNotEmpty() && !clip.isMuted) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = if (isSelected) 16.dp else 4.dp, vertical = 2.dp)
            ) {
                val count = clip.waveformPeaks.size
                val step = size.width / count.coerceAtLeast(1)
                clip.waveformPeaks.forEachIndexed { i, amp ->
                    val h = (amp * size.height).coerceAtLeast(2f)
                    val x = i * step + step / 2f
                    drawLine(
                        color = Color(0xCC3AE8B0),
                        start = Offset(x, size.height),
                        end = Offset(x, size.height - h),
                        strokeWidth = (step * 0.55f).coerceAtLeast(1.5f)
                    )
                }
            }
        }

        // 3. Top Micro Badges (Duration + Speed + Filter + Mute)
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected) 17.dp else 5.dp, top = 3.dp, end = if (isSelected) 17.dp else 5.dp)
        ) {
            ClipMicroTag(
                text = String.format("%.1fs", clip.effectiveDurationMs / 1000f),
                bg = Color(0xB8080B10),
                fg = Color.White
            )
            if (clip.safeSpeed != 1f) {
                ClipMicroTag(
                    text = "${String.format("%.1f", clip.safeSpeed).removeSuffix(".0")}x",
                    bg = Color(0xCC7B2CBF),
                    fg = Color.White
                )
            }
            if (!clip.colorGrade.isIdentity) {
                Surface(
                    color = Color(0xCC00B4D8),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .padding(2.dp)
                            .size(10.dp)
                    )
                }
            }
            if (clip.isReversed) {
                ClipMicroTag(text = "REV", bg = Color(0xCCEC4899), fg = Color.White)
            }
            if (clip.visualEffect != VideoVisualEffect.NONE) {
                ClipMicroTag(text = "FX", bg = Color(0xCC9333EA), fg = Color.White)
            }
            if (clip.panZoomPreset != PanZoomPreset.NONE) {
                ClipMicroTag(text = "PZ", bg = Color(0xCC0EA5E9), fg = Color.White)
            }
            if (clip.chromaKeyEnabled) {
                ClipMicroTag(text = "KEY", bg = Color(0xCC10B981), fg = Color.White)
            }
            if (clip.isMuted) {
                ClipMicroTag(text = "MUTE", bg = Color(0xCCFF3B5C), fg = Color.White)
            }
        }

        // 4. KineMaster / Filmora Golden Draggable Left & Right Trim Handles (when selected)
        if (isSelected) {
            // Left Trim Handle
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(15.dp)
                    .fillMaxHeight()
                    .background(Color(0xFFFFC107))
                    .pointerInput(clip.id, pxPerSec) {
                        var accumPx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { accumPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                accumPx += dragAmount
                                val deltaMs = ((accumPx / pxPerSec) * 1000f * latestClip.safeSpeed).toLong()
                                if (abs(deltaMs) >= 80L) {
                                    accumPx = 0f
                                    val nextStart = (latestClip.trimStartMs + deltaMs)
                                        .coerceIn(0L, (latestClip.trimEndMs - 300L).coerceAtLeast(0L))
                                    latestOnTrim(nextStart, latestClip.trimEndMs)
                                }
                            }
                        )
                    }
                    .testTag("timeline_trim_left_handle_$index")
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1B1400))
                )
            }

            // Right Trim Handle
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(15.dp)
                    .fillMaxHeight()
                    .background(Color(0xFFFFC107))
                    .pointerInput(clip.id, pxPerSec) {
                        var accumPx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { accumPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                accumPx += dragAmount
                                val deltaMs = ((accumPx / pxPerSec) * 1000f * latestClip.safeSpeed).toLong()
                                if (abs(deltaMs) >= 80L) {
                                    accumPx = 0f
                                    val nextEnd = (latestClip.trimEndMs + deltaMs)
                                        .coerceIn(latestClip.trimStartMs + 300L, latestClip.durationMs)
                                    latestOnTrim(latestClip.trimStartMs, nextEnd)
                                }
                            }
                        )
                    }
                    .testTag("timeline_trim_right_handle_$index")
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1B1400))
                )
            }
        }
    }
}

@Composable
private fun ClipMicroTag(text: String, bg: Color, fg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun OverlayLayerTrackPill(
    layer: VideoOverlayLayer,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isSticker = layer.kind == OverlayLayerKind.STICKER
    Surface(
        onClick = onClick,
        color = if (isSelected) Color(0xFF0284C7) else if (isSticker) Color(0xFF3E1F47) else Color(0xFF153854),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(
            if (isSelected) 1.5.dp else 1.dp,
            if (isSelected) Color(0xFFFFC107) else if (isSticker) Color(0xFFE879F9) else Color(0xFF38BDF8)
        ),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            if (isSticker) {
                Text(text = layer.stickerGlyph, fontSize = 11.sp)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = Color(0xFFBAE6FD),
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = layer.label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TextTrackPill(
    overlay: VideoTextOverlay,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (isSelected) Color(0xFF7B2CBF) else Color(0xFF3A245E),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Color(0xFFFFC107) else Color(0xFF7A4EC7)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Title,
                contentDescription = null,
                tint = Color(0xFFE7D0FF),
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = overlay.text.ifBlank { "Text" },
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AudioTrackPill(
    track: VideoAudioOverlay,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isVo = track.role == AudioTrackRole.VOICEOVER
    val bg = if (track.isMuted) Color(0xFF332028) else if (isVo) Color(0xFF143C54) else Color(0xFF10423B)
    val border = if (track.isMuted) Color(0xFF75424F) else if (isVo) Color(0xFF38BDF8) else Color(0xFF2DD4BF)
    val iconTint = if (isVo) Color(0xFF7DD3FC) else Color(0xFF5EEAD4)

    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle waveform texture behind label
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                val bars = (size.width / 4.5f).toInt().coerceIn(6, 90)
                val step = size.width / bars
                val midY = size.height / 2f
                for (i in 0 until bars) {
                    val amp = ((kotlin.math.sin(i * 0.85) * 0.45 + 0.55)).toFloat()
                    val half = amp * midY * 0.85f
                    val x = i * step
                    drawLine(
                        color = iconTint.copy(alpha = 0.25f),
                        start = Offset(x, midY - half),
                        end = Offset(x, midY + half),
                        strokeWidth = 2f
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 6.dp)
            ) {
                Icon(
                    imageVector = if (isVo) Icons.Rounded.Mic else Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = track.displayName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
