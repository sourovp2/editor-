package com.example.videostudio.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.OverlayCornerShape
import com.example.videostudio.model.OverlayLayerKind
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.TextAnimationType
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoOverlayLayer
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.model.VideoVisualEffect
import com.example.videostudio.render.VideoFrameCompositor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Hardware-accelerated real-time video & synced audio preview monitor.
 * Uses Android's native TextureView + MediaPlayer (with speed & secondary music/voiceover sync)
 * plus live WYSIWYG aspect framing, Fit/Fill/Blur BG, rotation/flip, color grade, transitions,
 * and Bengali/English Unicode text overlays.
 */
@Composable
fun VideoRealtimePreviewPlayer(
    state: VideoStudioUiState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onNudge: (Long) -> Unit,
    onPlayheadTick: (Long) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onAddClip: () -> Unit,
    onOpenColorCanvas: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onSelectTextOverlay: (String) -> Unit,
    onDragTextOverlay: (String, Float, Float) -> Unit,
    onSelectOverlayLayer: (String) -> Unit,
    onDragOverlayLayer: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject
    val totalMs = project.totalDurationMs.coerceAtLeast(1L)
    val resolved = remember(project, state.playheadMs) {
        resolveClipSpanAtTimelineMs(project, state.playheadMs)
    }
    val activeClip = resolved?.clip
    val activeMediaPath = remember(activeClip, project.useProxyForPlayback) {
        if (activeClip?.isColorCanvas == true) null
        else activeClip?.activePlaybackPath(preferProxy = project.useProxyForPlayback)
            ?.takeIf { File(it).exists() }
    }

    val controller = remember { RealtimeMediaPlayerController() }
    var surfaceReady by remember { mutableStateOf(false) }
    var hwVideoVisible by remember { mutableStateOf(false) }

    val latestProject by rememberUpdatedState(project)
    val latestPlayheadTick by rememberUpdatedState(onPlayheadTick)
    val latestPlaybackCompleted by rememberUpdatedState(onPlaybackCompleted)

    DisposableEffect(Unit) {
        onDispose {
            controller.releaseAll()
        }
    }

    // Bind & sync hardware MediaPlayer whenever clip, path, or playback state changes
    LaunchedEffect(activeMediaPath, surfaceReady, state.isPlaying, activeClip?.safeSpeed, activeClip?.isMuted, activeClip?.audioGainDb) {
        val clip = activeClip
        val path = activeMediaPath
        if (!surfaceReady || clip == null || path == null) {
            if (clip?.isColorCanvas == true && state.isPlaying) {
                controller.syncAudioOverlay(latestProject, state.playheadMs, shouldPlay = true)
            } else {
                controller.pauseAll()
            }
            hwVideoVisible = false
            return@LaunchedEffect
        }

        val targetSourceMs = resolved.sourceOffsetMs
        val prepared = controller.prepareVideoIfNeeded(path, targetSourceMs)
        if (!prepared) {
            hwVideoVisible = false
            return@LaunchedEffect
        }

        controller.applyClipParams(clip)
        if (state.isPlaying) {
            // Re-sync if drifted more than 140ms
            if (abs(controller.currentVideoPositionMs() - targetSourceMs) > 140L) {
                controller.seekVideoTo(targetSourceMs)
            }
            controller.startVideo()
            controller.syncAudioOverlay(latestProject, state.playheadMs, shouldPlay = true)
            hwVideoVisible = true
        } else {
            controller.pauseAll()
            if (abs(controller.currentVideoPositionMs() - targetSourceMs) > 90L) {
                controller.seekVideoTo(targetSourceMs)
            }
            hwVideoVisible = false
        }
    }

    // Real-time 30fps playhead synchronization loop while playing
    LaunchedEffect(state.isPlaying, activeClip?.id, activeMediaPath) {
        if (!state.isPlaying || activeClip == null || resolved == null) return@LaunchedEffect
        var lastWallMs = System.currentTimeMillis()
        var currentTlMs = state.playheadMs

        while (isActive && state.isPlaying) {
            delay(33L)
            val now = System.currentTimeMillis()
            val dt = (now - lastWallMs).coerceIn(10L, 120L)
            lastWallMs = now

            val span = resolveClipSpanAtTimelineMs(latestProject, currentTlMs)
            if (span == null) {
                latestPlaybackCompleted()
                break
            }

            // Use hardware MediaPlayer clock when playing current clip smoothly; fallback to wall clock for Color Canvas
            val nextTlMs = if (!span.clip.isColorCanvas && controller.isVideoPlaying() && controller.currentPath == span.clip.activePlaybackPath(latestProject.useProxyForPlayback)) {
                val mediaPos = controller.currentVideoPositionMs()
                val relSourceMs = (mediaPos - span.clip.trimStartMs).coerceAtLeast(0L)
                val computedTl = span.clipStartTimelineMs + (relSourceMs / span.clip.safeSpeed).toLong()
                if (computedTl > currentTlMs) computedTl else currentTlMs + dt
            } else {
                currentTlMs + dt
            }

            val maxDur = latestProject.totalDurationMs.coerceAtLeast(1L)
            if (nextTlMs >= maxDur - 20L) {
                controller.pauseAll()
                latestPlayheadTick(maxDur)
                latestPlaybackCompleted()
                break
            } else {
                currentTlMs = nextTlMs
                latestPlayheadTick(currentTlMs)
                // Handle clip boundary transition smoothly
                val nextSpan = resolveClipSpanAtTimelineMs(latestProject, currentTlMs)
                if (nextSpan != null && nextSpan.clip.id != span.clip.id) {
                    if (nextSpan.clip.isColorCanvas) {
                        hwVideoVisible = false
                    } else {
                        val nextPath = nextSpan.clip.activePlaybackPath(latestProject.useProxyForPlayback)
                        if (File(nextPath).exists()) {
                            controller.prepareVideoIfNeeded(nextPath, nextSpan.sourceOffsetMs)
                            controller.applyClipParams(nextSpan.clip)
                            controller.startVideo()
                            hwVideoVisible = true
                        }
                    }
                }
                controller.syncAudioOverlay(latestProject, currentTlMs, shouldPlay = true)
            }
        }
    }

    // Compute live transition alpha & horizontal slide offset near end of active clip
    val transitionEffect = remember(resolved, state.playheadMs, project.clips.size) {
        computeLiveTransition(resolved, state.playheadMs, project.clips.size)
    }

    val activeTextOverlays = remember(project.textOverlays, state.playheadMs) {
        project.textOverlays.filter { it.text.isNotBlank() && state.playheadMs in it.startMs..it.endMs }
    }

    val activeOverlayLayers = remember(project.overlayLayers, state.playheadMs) {
        project.overlayLayers.filter { state.playheadMs in it.startMs..it.endMs }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF090B10)),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Cinema Preview Viewport (takes remaining height dynamically)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF06080D))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val containerW = maxWidth
            val containerH = maxHeight
            val targetRatio = project.targetAspectRatio.ratio
            val containerRatio = if (containerH.value > 0f) containerW.value / containerH.value else 16f / 9f

            val viewportModifier = if (targetRatio > containerRatio) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(targetRatio)
            } else {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(targetRatio)
            }

            if (project.clips.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color(0xFF171C28),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color(0xFF2B3447)),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = Color(0xFFFF3B5C),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = "Import videos or start with a Black / Multi-Color Screen",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9EA8BC),
                        textAlign = TextAlign.Center
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onAddClip,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFF3B5C),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Add Video", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onOpenColorCanvas,
                            border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFF141D2E),
                                contentColor = Color(0xFF7DD3FC)
                            ),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("empty_stage_color_canvas_btn")
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Black / Color", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // Active Target Aspect Ratio Stage (Tap anywhere to Play/Pause)
                BoxWithConstraints(
                    modifier = viewportModifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black)
                        .border(1.dp, Color(0xFF202635), RoundedCornerShape(6.dp))
                        .clipToBounds()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onTogglePlay
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val clip = activeClip
                    val colorFilter = remember(clip?.colorGrade) {
                        if (clip == null || clip.colorGrade.isIdentity) null
                        else ColorFilter.colorMatrix(
                            ColorMatrix(VideoFrameCompositor.buildComposeColorMatrixValues(clip.colorGrade))
                        )
                    }
                    val bmp: Bitmap? = state.previewBitmap

                    // Optional Blurred Background Layer (for Blur BG mode e.g. landscape clip in 9:16 Reels)
                    if (project.canvasFitMode == CanvasFitMode.BLUR_BACKGROUND && bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = colorFilter,
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(18.dp)
                                .alpha(0.65f)
                        )
                    }

                    // 1. Hardware TextureView Surface (active during real-time playback)
                    val clipProgressNorm = if (resolved != null && activeClip != null) {
                        ((state.playheadMs - resolved.clipStartTimelineMs).toFloat() /
                            activeClip.effectiveDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val pz = clip?.panZoomPreset ?: PanZoomPreset.NONE
                    val pzScale = (pz.startScale + (pz.endScale - pz.startScale) * clipProgressNorm) * transitionEffect.scale
                    val pzPanX = (pz.startPanX + (pz.endPanX - pz.startPanX) * clipProgressNorm) * stageWidthPx

                    val transformMod = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (clip != null) {
                                rotationZ = clip.extraRotationDegrees.toFloat()
                                scaleX = (if (clip.flipHorizontal) -1f else 1f) * pzScale
                                scaleY = (if (clip.flipVertical) -1f else 1f) * pzScale
                            }
                            alpha = transitionEffect.alpha
                            translationX = transitionEffect.slideNormX * stageWidthPx + pzPanX
                        }

                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                isOpaque = false
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                        controller.attachSurface(Surface(st))
                                        surfaceReady = true
                                    }

                                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                        surfaceReady = false
                                        controller.detachSurface()
                                        return true
                                    }

                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                                }
                            }
                        },
                        modifier = transformMod.alpha(if (hwVideoVisible) 1f else 0f)
                    )

                    // 2. Instant WYSIWYG Frame Layer OR Procedural Color / Multi-Color Screen Canvas
                    if (clip?.isColorCanvas == true && clip.colorCanvas != null) {
                        val canvasCfg = clip.colorCanvas
                        val currentPlayhead = state.playheadMs
                        Canvas(modifier = transformMod) {
                            drawIntoCanvas { composeCanvas ->
                                VideoFrameCompositor.drawColorCanvasToCanvas(
                                    canvas = composeCanvas.nativeCanvas,
                                    config = canvasCfg,
                                    width = size.width,
                                    height = size.height,
                                    timelineMs = currentPlayhead
                                )
                            }
                        }
                    } else if (!hwVideoVisible && bmp != null) {
                        val contentScale = if (project.canvasFitMode == CanvasFitMode.FILL_CROP) {
                            ContentScale.Crop
                        } else {
                            ContentScale.Fit
                        }
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Video frame preview",
                            contentScale = contentScale,
                            colorFilter = colorFilter,
                            modifier = transformMod
                        )
                    }

                    // Dip-to-White transition flash overlay
                    if (transitionEffect.whiteDipAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White.copy(alpha = transitionEffect.whiteDipAlpha))
                        )
                    }

                    // Subtle live tint hint over HW surface when a color preset is active during playback
                    if (hwVideoVisible && clip != null && !clip.colorGrade.isIdentity) {
                        val tintColor = previewOverlayTintForGrade(clip)
                        if (tintColor.alpha > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(tintColor)
                            )
                        }
                    }

                    // Live Visual FX & Vignette screen-space preview layer
                    if (clip != null) {
                        LiveVisualEffectPreviewOverlay(
                            clip = clip,
                            timelineMs = state.playheadMs,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // 3. Live Direct-Draggable PIP Photo & Sticker Layers
                    activeOverlayLayers.forEach { layer ->
                        LiveOverlayLayerChip(
                            layer = layer,
                            isSelected = layer.id == state.selectedOverlayLayerId,
                            stageWidthPx = stageWidthPx,
                            stageHeightPx = stageHeightPx,
                            onSelect = { onSelectOverlayLayer(layer.id) },
                            onDrag = { nx, ny -> onDragOverlayLayer(layer.id, nx, ny) }
                        )
                    }

                    // 4. Live Direct-Draggable Animated Unicode Text / Subtitle / Lower Third / Watermark Overlays
                    activeTextOverlays.forEach { overlay ->
                        LiveTextOverlayChip(
                            overlay = overlay,
                            timelineMs = state.playheadMs,
                            isSelected = overlay.id == state.selectedTextOverlayId,
                            stageWidthPx = stageWidthPx,
                            stageHeightPx = stageHeightPx,
                            onSelect = { onSelectTextOverlay(overlay.id) },
                            onDrag = { nx, ny -> onDragTextOverlay(overlay.id, nx, ny) }
                        )
                    }
                }
            }

            // Playback Source Pill (Proxy vs Original + Live indicator + Active FX badges)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Surface(
                    color = Color(0xCC10141C),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (state.isPlaying && hwVideoVisible) "LIVE • ${state.previewSourceLabel}" else state.previewSourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isPlaying && hwVideoVisible) {
                            Color(0xFF4EDBA9)
                        } else if (state.previewSourceLabel.startsWith("PROXY")) {
                            Color(0xFF4EDBA9)
                        } else {
                            Color.White
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (activeClip != null) {
                    val badges = buildList {
                        if (activeClip.safeSpeed != 1f) add("${String.format("%.2f", activeClip.safeSpeed).trimEnd('0').trimEnd('.')}x")
                        if (activeClip.isReversed) add("REV")
                        if (!activeClip.colorGrade.isIdentity) add(activeClip.colorGrade.preset.label)
                        if (activeClip.visualEffect != VideoVisualEffect.NONE) add(activeClip.visualEffect.label)
                        if (activeClip.panZoomPreset != PanZoomPreset.NONE) add(activeClip.panZoomPreset.label)
                        if (activeClip.chromaKeyEnabled) add("Chroma")
                    }
                    if (badges.isNotEmpty()) {
                        Surface(
                            color = Color(0xCC1D1530),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = badges.take(3).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE0B4FF),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (state.previewLoading && !state.isPlaying) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color(0xFFC06BFF)
                )
            }
        }

        // Pro Filmora / KineMaster Transport Control Strip
        Surface(
            color = Color(0xFF10141E),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Crisp Tabular Timecode
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = formatPreciseTimecode(state.playheadMs),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "/",
                        fontSize = 11.sp,
                        color = Color(0xFF5D677D)
                    )
                    Text(
                        text = formatPreciseTimecode(project.totalDurationMs),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF8C96AD)
                    )
                }

                // Center: Frame Step Back | Big Circular Play/Pause | Frame Step Forward
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { onNudge(-100L) },
                        enabled = project.clips.isNotEmpty(),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Step back",
                            tint = if (project.clips.isNotEmpty()) Color(0xFFB8C2D6) else Color(0xFF475066),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Surface(
                        onClick = onTogglePlay,
                        enabled = project.clips.isNotEmpty(),
                        shape = CircleShape,
                        color = if (state.isPlaying) Color(0xFFFF3B5C) else Color.White,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("video_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = if (state.isPlaying) Color.White else Color(0xFF0A0C12),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onNudge(100L) },
                        enabled = project.clips.isNotEmpty(),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Step forward",
                            tint = if (project.clips.isNotEmpty()) Color(0xFFB8C2D6) else Color(0xFF475066),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Right: Undo / Redo + Fullscreen Preview Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(
                        onClick = onUndo,
                        enabled = state.canUndo,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("video_editor_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo",
                            tint = if (state.canUndo) Color.White else Color(0xFF464F64),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = state.canRedo,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("video_editor_redo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo",
                            tint = if (state.canRedo) Color.White else Color(0xFF464F64),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("video_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit Fullscreen" else "Fullscreen Preview",
                            tint = Color(0xFFD5DDF0),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatPreciseTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val tenth = (safe % 1000L) / 100L
    return String.format("%02d:%02d.%d", min, sec, tenth)
}

@Composable
private fun LiveVisualEffectPreviewOverlay(
    clip: VideoClip,
    timelineMs: Long,
    modifier: Modifier = Modifier
) {
    val fx = clip.visualEffect
    val intensity = clip.effectIntensity.coerceIn(0.1f, 1f)
    val vignetteStrength = max(
        clip.colorGrade.vignette.coerceIn(0f, 1f),
        if (fx == VideoVisualEffect.VIGNETTE_DARK) 0.72f * intensity else 0f
    )

    if (fx == VideoVisualEffect.NONE && vignetteStrength <= 0.01f) return

    Canvas(modifier = modifier) {
        when (fx) {
            VideoVisualEffect.RETRO_VHS -> {
                var y = 0f
                val step = max(5f, size.height / 72f)
                while (y < size.height) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.22f * intensity),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5f
                    )
                    y += step
                }
                drawRect(color = Color(0xFFFFC378).copy(alpha = 0.11f * intensity))
            }
            VideoVisualEffect.GLITCH_RGB -> {
                val barY = ((timelineMs / 21L) % size.height.toInt().coerceAtLeast(1)).toFloat()
                drawRect(color = Color(0xFF00F0FF).copy(alpha = 0.14f * intensity), topLeft = Offset(0f, barY), size = androidx.compose.ui.geometry.Size(size.width, 10f))
                drawRect(color = Color(0xFFFF2D5F).copy(alpha = 0.10f * intensity), topLeft = Offset(0f, (barY + 26f) % size.height), size = androidx.compose.ui.geometry.Size(size.width, 6f))
            }
            VideoVisualEffect.DREAMY_BLOOM -> {
                drawRect(color = Color(0xFFFFF4E6).copy(alpha = 0.18f * intensity))
            }
            VideoVisualEffect.FLASH_BEAT -> {
                val beatPhase = (timelineMs % 500L) / 500f
                val flashAlpha = ((1f - beatPhase).pow(3.2f) * 0.55f * intensity).coerceIn(0f, 0.7f)
                if (flashAlpha > 0.02f) {
                    drawRect(color = Color.White.copy(alpha = flashAlpha))
                }
            }
            else -> Unit
        }
        if (vignetteStrength > 0.01f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = (0.78f * vignetteStrength).coerceIn(0f, 0.85f))),
                    radius = max(size.width, size.height) * 0.72f
                )
            )
        }
    }
}

@Composable
private fun LiveOverlayLayerChip(
    layer: VideoOverlayLayer,
    isSelected: Boolean,
    stageWidthPx: Float,
    stageHeightPx: Float,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    val latestLayer by rememberUpdatedState(layer)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val dx = ((layer.posXNorm.coerceIn(0.06f, 0.94f) - 0.5f) * stageWidthPx).roundToInt()
    val dy = ((layer.posYNorm.coerceIn(0.06f, 0.94f) - 0.5f) * stageHeightPx).roundToInt()
    val shape = when (layer.cornerShape) {
        OverlayCornerShape.RECT -> RoundedCornerShape(2.dp)
        OverlayCornerShape.ROUNDED -> RoundedCornerShape(12.dp)
        OverlayCornerShape.CIRCLE -> CircleShape
    }

    val decodedBitmap = remember(layer.imagePath, layer.chromaKeyEnabled, layer.chromaKeyColorArgb, layer.chromaKeyTolerance) {
        if (layer.kind == OverlayLayerKind.IMAGE && !layer.imagePath.isNullOrBlank() && File(layer.imagePath).exists()) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val raw = BitmapFactory.decodeFile(layer.imagePath, opts)
                if (raw != null && layer.chromaKeyEnabled) {
                    VideoFrameCompositor.applyChromaKey(raw, layer.chromaKeyColorArgb, layer.chromaKeyTolerance)
                } else raw
            }.getOrNull()
        } else null
    }

    val baseDp = (min(stageWidthPx, stageHeightPx) / 3.2f * layer.scale.coerceIn(0.15f, 1.4f)).coerceIn(32f, 220f).dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset(dx, dy) }
            .graphicsLayer {
                rotationZ = layer.rotationDeg
                alpha = layer.opacity.coerceIn(0.1f, 1f)
            }
            .then(
                if (isSelected) {
                    Modifier.border(1.5.dp, Color(0xFF00E5FF), shape)
                } else Modifier
            )
            .clickable(onClick = onSelect)
            .pointerInput(layer.id, stageWidthPx, stageHeightPx) {
                detectDragGestures(
                    onDragStart = { onSelect() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val nx = (latestLayer.posXNorm + dragAmount.x / stageWidthPx).coerceIn(0.06f, 0.94f)
                        val ny = (latestLayer.posYNorm + dragAmount.y / stageHeightPx).coerceIn(0.06f, 0.94f)
                        latestOnDrag(nx, ny)
                    }
                )
            }
    ) {
        when (layer.kind) {
            OverlayLayerKind.STICKER -> {
                Text(
                    text = layer.stickerGlyph,
                    fontSize = (28f * layer.scale.coerceIn(0.25f, 1.4f) * 1.4f).coerceIn(18f, 68f).sp,
                    modifier = Modifier.padding(4.dp)
                )
            }
            OverlayLayerKind.IMAGE -> {
                if (decodedBitmap != null) {
                    Image(
                        bitmap = decodedBitmap.asImageBitmap(),
                        contentDescription = layer.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(baseDp)
                            .clip(shape)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTextOverlayChip(
    overlay: VideoTextOverlay,
    timelineMs: Long,
    isSelected: Boolean,
    stageWidthPx: Float,
    stageHeightPx: Float,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    val latestOverlay by rememberUpdatedState(overlay)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val elapsedMs = (timelineMs - overlay.startMs).coerceAtLeast(0L)
    val remainingMs = (overlay.endMs - timelineMs).coerceAtLeast(0L)
    val durMs = overlay.durationMs.coerceAtLeast(300L)

    var animAlpha = 1f
    var animScale = 1f
    var animOffsetY = 0f
    var displayText = overlay.text
    when (overlay.animation) {
        TextAnimationType.NONE -> Unit
        TextAnimationType.FADE_IN -> {
            animAlpha = min((elapsedMs / 380f).coerceIn(0f, 1f), (remainingMs / 240f).coerceIn(0f, 1f))
        }
        TextAnimationType.POP_SCALE -> {
            val p = (elapsedMs / 340f).coerceIn(0f, 1f)
            animScale = if (p < 0.7f) 0.55f + (p / 0.7f) * 0.57f else 1.12f - ((p - 0.7f) / 0.3f) * 0.12f
            animAlpha = (elapsedMs / 180f).coerceIn(0f, 1f)
        }
        TextAnimationType.SLIDE_UP -> {
            val p = (elapsedMs / 380f).coerceIn(0f, 1f)
            val ease = 1f - (1f - p).pow(3)
            animOffsetY = (1f - ease) * 32f
            animAlpha = ease
        }
        TextAnimationType.TYPEWRITER -> {
            val frac = (elapsedMs / (durMs * 0.65f).coerceAtLeast(300f)).coerceIn(0f, 1f)
            displayText = overlay.text.take(max(1, (overlay.text.length * frac).roundToInt()))
        }
    }

    val dx = ((overlay.posXNorm.coerceIn(0.08f, 0.92f) - 0.5f) * stageWidthPx).roundToInt()
    val dy = ((overlay.posYNorm.coerceIn(0.08f, 0.92f) - 0.5f) * stageHeightPx + animOffsetY).roundToInt()
    val scaledSp = (overlay.fontSizeSp * 0.65f).coerceIn(11f, 26f).sp
    val bgColor = if (overlay.style == TextOverlayStyle.WATERMARK) {
        Color.Transparent
    } else {
        Color(overlay.bgColorArgb)
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(dx, dy) }
            .graphicsLayer {
                alpha = animAlpha
                scaleX = animScale
                scaleY = animScale
            }
            .clip(RoundedCornerShape(if (overlay.style == TextOverlayStyle.LOWER_THIRD) 4.dp else 8.dp))
            .background(bgColor)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = Color(0xFFFFC107),
                        shape = RoundedCornerShape(if (overlay.style == TextOverlayStyle.LOWER_THIRD) 4.dp else 8.dp)
                    )
                } else Modifier
            )
            .clickable(onClick = onSelect)
            .pointerInput(overlay.id, stageWidthPx, stageHeightPx) {
                detectDragGestures(
                    onDragStart = { onSelect() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val nx = (latestOverlay.posXNorm + dragAmount.x / stageWidthPx).coerceIn(0.08f, 0.92f)
                        val ny = (latestOverlay.posYNorm + dragAmount.y / stageHeightPx).coerceIn(0.08f, 0.92f)
                        latestOnDrag(nx, ny)
                    }
                )
            }
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = displayText,
            color = Color(overlay.textColorArgb),
            fontSize = scaledSp,
            fontWeight = when (overlay.style) {
                TextOverlayStyle.TITLE, TextOverlayStyle.LOWER_THIRD -> FontWeight.Bold
                else -> FontWeight.Medium
            },
            textAlign = TextAlign.Center,
            style = TextStyle(
                shadow = if (overlay.hasShadow) {
                    Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 2f), blurRadius = 4f)
                } else null
            )
        )
    }
}

private data class ClipTimelineSpan(
    val clip: VideoClip,
    val clipIndex: Int,
    val clipStartTimelineMs: Long,
    val clipEndTimelineMs: Long,
    val sourceOffsetMs: Long
)

private data class LiveTransitionEffect(
    val alpha: Float = 1f,
    val slideNormX: Float = 0f,
    val scale: Float = 1f,
    val whiteDipAlpha: Float = 0f
)

private fun resolveClipSpanAtTimelineMs(project: VideoProject, timelineMs: Long): ClipTimelineSpan? {
    if (project.clips.isEmpty()) return null
    var cursor = 0L
    project.clips.forEachIndexed { idx, clip ->
        val end = cursor + clip.effectiveDurationMs
        if (timelineMs <= end || idx == project.clips.lastIndex) {
            val localTl = (timelineMs - cursor).coerceIn(0L, clip.effectiveDurationMs)
            val scaledDelta = (localTl * clip.safeSpeed).toLong()
            val srcOffset = if (clip.isReversed) {
                (clip.trimEndMs - scaledDelta).coerceIn(clip.trimStartMs, clip.trimEndMs)
            } else {
                (clip.trimStartMs + scaledDelta).coerceIn(clip.trimStartMs, clip.trimEndMs)
            }
            return ClipTimelineSpan(
                clip = clip,
                clipIndex = idx,
                clipStartTimelineMs = cursor,
                clipEndTimelineMs = end,
                sourceOffsetMs = srcOffset
            )
        }
        cursor = end
    }
    return null
}

private fun computeLiveTransition(
    span: ClipTimelineSpan?,
    timelineMs: Long,
    totalClips: Int
): LiveTransitionEffect {
    if (span == null || span.clip.transitionOut == VideoTransitionType.NONE || span.clipIndex >= totalClips - 1) {
        return LiveTransitionEffect()
    }
    val remaining = (span.clipEndTimelineMs - timelineMs).coerceAtLeast(0L)
    val dur = span.clip.transitionDurationMs.coerceIn(150L, span.clip.effectiveDurationMs / 2)
    if (remaining > dur || dur <= 0L) return LiveTransitionEffect()
    val frac = (1f - remaining.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    return when (span.clip.transitionOut) {
        VideoTransitionType.CROSSFADE, VideoTransitionType.DIP_BLACK -> LiveTransitionEffect(alpha = (1f - frac).coerceIn(0.05f, 1f))
        VideoTransitionType.DIP_WHITE -> LiveTransitionEffect(whiteDipAlpha = frac.coerceIn(0f, 0.92f))
        VideoTransitionType.SLIDE_LEFT, VideoTransitionType.WIPE_LEFT -> LiveTransitionEffect(slideNormX = -frac)
        VideoTransitionType.SLIDE_RIGHT -> LiveTransitionEffect(slideNormX = frac)
        VideoTransitionType.ZOOM_IN -> LiveTransitionEffect(alpha = (1f - frac * 0.7f).coerceIn(0.2f, 1f), scale = 1f + frac * 0.35f)
        VideoTransitionType.NONE -> LiveTransitionEffect()
    }
}

private fun previewOverlayTintForGrade(clip: VideoClip): Color {
    val g = clip.colorGrade
    return when {
        g.temperature > 0.15f -> Color(0xFFFF8C3A).copy(alpha = (g.temperature * 0.16f).coerceIn(0f, 0.22f))
        g.temperature < -0.15f -> Color(0xFF3A8BFF).copy(alpha = (-g.temperature * 0.16f).coerceIn(0f, 0.22f))
        g.preset == VideoFilterPreset.WARM_SUNSET -> Color(0x28FF7E29)
        g.preset == VideoFilterPreset.COOL_BLUE -> Color(0x262B85FF)
        g.preset == VideoFilterPreset.CINEMATIC -> Color(0x1E0D3B5E)
        g.preset == VideoFilterPreset.VINTAGE_FILM -> Color(0x24C49654)
        g.preset == VideoFilterPreset.NOIR_BW -> Color(0x36141414)
        g.preset == VideoFilterPreset.TEAL_ORANGE -> Color(0x2400A8B5)
        g.preset == VideoFilterPreset.GOLDEN_HOUR -> Color(0x2AFFB703)
        g.preset == VideoFilterPreset.CYBER_NEON -> Color(0x28D946EF)
        else -> Color.Transparent
    }
}

/**
 * Lightweight lifecycle-safe controller managing primary hardware video MediaPlayer
 * plus secondary background music / voiceover MediaPlayer synced to the timeline.
 */
private class RealtimeMediaPlayerController {
    private var videoPlayer: MediaPlayer? = null
    private var audioOverlayPlayer: MediaPlayer? = null
    private var surface: Surface? = null
    var currentPath: String? = null
        private set
    private var currentAudioTrackId: String? = null

    fun attachSurface(newSurface: Surface) {
        runCatching { surface?.release() }
        surface = newSurface
        runCatching { videoPlayer?.setSurface(newSurface) }
    }

    fun detachSurface() {
        runCatching { videoPlayer?.setSurface(null) }
        runCatching { surface?.release() }
        surface = null
    }

    fun prepareVideoIfNeeded(path: String, initialOffsetMs: Long): Boolean {
        if (currentPath == path && videoPlayer != null) {
            runCatching { surface?.let { videoPlayer?.setSurface(it) } }
            return true
        }
        releaseVideo()
        return runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(path)
            surface?.let { mp.setSurface(it) }
            mp.prepare()
            if (initialOffsetMs > 0L) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    mp.seekTo(initialOffsetMs, MediaPlayer.SEEK_CLOSEST)
                } else {
                    mp.seekTo(initialOffsetMs.toInt())
                }
            }
            videoPlayer = mp
            currentPath = path
            true
        }.getOrElse {
            releaseVideo()
            false
        }
    }

    fun applyClipParams(clip: VideoClip) {
        val mp = videoPlayer ?: return
        val linearVol = if (clip.isMuted) 0f else 10.0.pow(clip.audioGainDb / 20.0).toFloat().coerceIn(0f, 1f)
        runCatching { mp.setVolume(linearVol, linearVol) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val params = PlaybackParams().setSpeed(clip.safeSpeed)
                mp.playbackParams = params
            }
        }
    }

    fun seekVideoTo(offsetMs: Long) {
        val mp = videoPlayer ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(offsetMs.coerceAtLeast(0L), MediaPlayer.SEEK_CLOSEST)
            } else {
                mp.seekTo(offsetMs.coerceAtLeast(0L).toInt())
            }
        }
    }

    fun startVideo() {
        runCatching {
            if (videoPlayer?.isPlaying == false) videoPlayer?.start()
        }
    }

    fun isVideoPlaying(): Boolean = runCatching { videoPlayer?.isPlaying == true }.getOrDefault(false)

    fun currentVideoPositionMs(): Long = runCatching { videoPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)

    fun syncAudioOverlay(project: VideoProject, timelineMs: Long, shouldPlay: Boolean) {
        if (!shouldPlay) {
            runCatching { if (audioOverlayPlayer?.isPlaying == true) audioOverlayPlayer?.pause() }
            return
        }
        val activeTrack = project.audioOverlays.firstOrNull { track ->
            !track.isMuted &&
                File(track.filePath).exists() &&
                timelineMs in track.startTimelineMs..(track.startTimelineMs + track.durationMs)
        }
        if (activeTrack == null) {
            runCatching { if (audioOverlayPlayer?.isPlaying == true) audioOverlayPlayer?.pause() }
            return
        }

        val desiredOffset = (timelineMs - activeTrack.startTimelineMs).coerceAtLeast(0L)
        if (currentAudioTrackId != activeTrack.id || audioOverlayPlayer == null) {
            releaseAudioOverlay()
            runCatching {
                val ap = MediaPlayer()
                ap.setDataSource(activeTrack.filePath)
                ap.prepare()
                val vol = activeTrack.volume.coerceIn(0f, 1f)
                ap.setVolume(vol, vol)
                ap.seekTo(desiredOffset.toInt())
                ap.start()
                audioOverlayPlayer = ap
                currentAudioTrackId = activeTrack.id
            }
        } else {
            runCatching {
                val ap = audioOverlayPlayer ?: return@runCatching
                val vol = activeTrack.volume.coerceIn(0f, 1f)
                ap.setVolume(vol, vol)
                if (abs(ap.currentPosition - desiredOffset) > 280L) {
                    ap.seekTo(desiredOffset.toInt())
                }
                if (!ap.isPlaying) ap.start()
            }
        }
    }

    fun pauseAll() {
        runCatching { if (videoPlayer?.isPlaying == true) videoPlayer?.pause() }
        runCatching { if (audioOverlayPlayer?.isPlaying == true) audioOverlayPlayer?.pause() }
    }

    private fun releaseVideo() {
        runCatching { videoPlayer?.stop() }
        runCatching { videoPlayer?.release() }
        videoPlayer = null
        currentPath = null
    }

    private fun releaseAudioOverlay() {
        runCatching { audioOverlayPlayer?.stop() }
        runCatching { audioOverlayPlayer?.release() }
        audioOverlayPlayer = null
        currentAudioTrackId = null
    }

    fun releaseAll() {
        releaseVideo()
        releaseAudioOverlay()
        detachSurface()
    }
}
