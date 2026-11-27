package com.example.videostudio.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.render.VideoFrameCompositor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.abs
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
    onPlayheadTick: (Long) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onAddClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject
    val totalMs = project.totalDurationMs.coerceAtLeast(1L)
    val resolved = remember(project, state.playheadMs) {
        resolveClipSpanAtTimelineMs(project, state.playheadMs)
    }
    val activeClip = resolved?.clip
    val activeMediaPath = remember(activeClip, project.useProxyForPlayback) {
        activeClip?.activePlaybackPath(preferProxy = project.useProxyForPlayback)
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
            controller.pauseAll()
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

            // Use hardware MediaPlayer clock when playing current clip smoothly; fallback to wall clock
            val nextTlMs = if (controller.isVideoPlaying() && controller.currentPath == span.clip.activePlaybackPath(latestProject.useProxyForPlayback)) {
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
                    val nextPath = nextSpan.clip.activePlaybackPath(latestProject.useProxyForPlayback)
                    if (File(nextPath).exists()) {
                        controller.prepareVideoIfNeeded(nextPath, nextSpan.sourceOffsetMs)
                        controller.applyClipParams(nextSpan.clip)
                        controller.startVideo()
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1117))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF06080C)),
            contentAlignment = Alignment.Center
        ) {
            val containerW = maxWidth
            val containerH = maxHeight
            val targetRatio = project.targetAspectRatio.ratio
            val containerRatio = if (containerH.value > 0f) containerW.value / containerH.value else 16f / 9f

            // Fit target aspect-ratio viewport (16:9 / 9:16 / 1:1) cleanly inside monitor container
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
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = Color(0xFF8D96A8),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Add video clips to start editing",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB5BECB)
                    )
                    OutlinedButton(onClick = onAddClip) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import Clip")
                    }
                }
            } else {
                // Active Target Aspect Ratio Stage
                BoxWithConstraints(
                    modifier = viewportModifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black)
                        .clipToBounds(),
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
                    val transformMod = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (clip != null) {
                                rotationZ = clip.extraRotationDegrees.toFloat()
                                scaleX = if (clip.flipHorizontal) -1f else 1f
                                scaleY = if (clip.flipVertical) -1f else 1f
                            }
                            alpha = transitionEffect.alpha
                            translationX = transitionEffect.slideNormX * stageWidthPx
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

                    // 2. Instant WYSIWYG Frame Layer (shown while scrubbing/paused or while HW surface primes)
                    if (!hwVideoVisible && bmp != null) {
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

                    // 3. Live Unicode Text / Subtitle / Lower Third / Watermark Overlays
                    activeTextOverlays.forEach { overlay ->
                        LiveTextOverlayChip(
                            overlay = overlay,
                            stageWidthPx = stageWidthPx,
                            stageHeightPx = stageHeightPx
                        )
                    }
                }
            }

            // Playback Source Pill (Proxy vs Original + Live indicator)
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
                if (activeClip != null && (activeClip.safeSpeed != 1f || !activeClip.colorGrade.isIdentity)) {
                    Surface(
                        color = Color(0xCC1D1530),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        val parts = buildList {
                            if (activeClip.safeSpeed != 1f) add("${String.format("%.2f", activeClip.safeSpeed).trimEnd('0').trimEnd('.')}x")
                            if (!activeClip.colorGrade.isIdentity) add(activeClip.colorGrade.preset.label)
                        }
                        Text(
                            text = parts.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE0B4FF),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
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

        // Transport Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onTogglePlay,
                enabled = project.clips.isNotEmpty(),
                modifier = Modifier.testTag("video_play_pause_btn")
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = Color.White
                )
            }
            Text(
                text = SmartVideoQualityInspector.formatShortTime(state.playheadMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
            Slider(
                value = state.playheadMs.toFloat().coerceIn(0f, totalMs.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..totalMs.toFloat(),
                enabled = project.clips.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("video_timeline_scrubber")
            )
            Text(
                text = SmartVideoQualityInspector.formatShortTime(project.totalDurationMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFAEB6C5)
            )
        }
    }
}

@Composable
private fun LiveTextOverlayChip(
    overlay: VideoTextOverlay,
    stageWidthPx: Float,
    stageHeightPx: Float
) {
    val dx = ((overlay.posXNorm.coerceIn(0.08f, 0.92f) - 0.5f) * stageWidthPx).roundToInt()
    val dy = ((overlay.posYNorm.coerceIn(0.08f, 0.92f) - 0.5f) * stageHeightPx).roundToInt()
    val scaledSp = (overlay.fontSizeSp * 0.62f).coerceIn(10f, 24f).sp
    val bgColor = if (overlay.style == TextOverlayStyle.WATERMARK) {
        Color.Transparent
    } else {
        Color(overlay.bgColorArgb)
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(dx, dy) }
            .clip(RoundedCornerShape(if (overlay.style == TextOverlayStyle.LOWER_THIRD) 4.dp else 8.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = overlay.text,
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
    val slideNormX: Float = 0f
)

private fun resolveClipSpanAtTimelineMs(project: VideoProject, timelineMs: Long): ClipTimelineSpan? {
    if (project.clips.isEmpty()) return null
    var cursor = 0L
    project.clips.forEachIndexed { idx, clip ->
        val end = cursor + clip.effectiveDurationMs
        if (timelineMs <= end || idx == project.clips.lastIndex) {
            val localTl = (timelineMs - cursor).coerceIn(0L, clip.effectiveDurationMs)
            val srcOffset = (clip.trimStartMs + (localTl * clip.safeSpeed).toLong())
                .coerceIn(clip.trimStartMs, clip.trimEndMs)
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
        VideoTransitionType.SLIDE_LEFT -> LiveTransitionEffect(slideNormX = -frac)
        VideoTransitionType.NONE -> LiveTransitionEffect()
    }
}

private fun previewOverlayTintForGrade(clip: VideoClip): Color {
    val g = clip.colorGrade
    return when {
        g.temperature > 0.15f -> Color(0xFFFF8C3A).copy(alpha = (g.temperature * 0.16f).coerceIn(0f, 0.22f))
        g.temperature < -0.15f -> Color(0xFF3A8BFF).copy(alpha = (-g.temperature * 0.16f).coerceIn(0f, 0.22f))
        g.preset.name == "WARM_SUNSET" -> Color(0x28FF7E29)
        g.preset.name == "COOL_BLUE" -> Color(0x262B85FF)
        g.preset.name == "CINEMATIC" -> Color(0x1E0D3B5E)
        g.preset.name == "VINTAGE_FILM" -> Color(0x24C49654)
        g.preset.name == "NOIR_BW" -> Color(0x36141414)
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
