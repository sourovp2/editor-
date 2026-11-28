package com.example.videostudio.export

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import com.example.videostudio.audio.VideoAudioEngine
import com.example.videostudio.model.ExportProfile
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.render.VideoFrameCompositor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class VideoExportOutcome(
    val outputFile: File,
    val clipCountExported: Int,
    val usedOriginalMedia: Boolean,
    val usedUniversalRenderer: Boolean,
    val fileSizeBytes: Long
)

/**
 * Offline MP4 Exporter supporting:
 * 1. Universal Re-Encode Pipeline (H.264 + AAC-LC) that normalizes mixed clips, aspect ratios,
 *    Fit/Fill/Blur BG, speed (0.25x..4x), rotate/flip, color filters, transitions, Unicode text overlays,
 *    and mixed/cleaned Music + Voiceover + Clip audio.
 * 2. Optional Fast Lossless Passthrough Muxer when no effects/mixed formats require re-encoding.
 */
class VideoTimelineExporter(private val context: Context) {

    private val exportsDir = File(context.cacheDir, "videostudio/exports").apply { mkdirs() }

    suspend fun exportProjectToMp4(
        project: VideoProject,
        onProgress: (Float, String) -> Unit
    ): Result<VideoExportOutcome> = withContext(Dispatchers.Default) {
        val playableClips = project.clips.filter { clip ->
            clip.isColorCanvas || File(clip.activePlaybackPath(preferProxy = project.useProxyForExport)).exists()
        }
        if (playableClips.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No available clips to export."))
        }

        val safeName = project.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_").take(32).ifBlank { "pixelforge_video" }
        val outputFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val shouldReencode = project.requiresReencodeForEffects
        val result = if (shouldReencode) {
            exportUniversalReencode(project, playableClips, outputFile, onProgress)
        } else {
            exportFastPassthrough(project, playableClips, outputFile, onProgress)
        }

        result.onFailure {
            if (outputFile.exists()) outputFile.delete()
        }
    }

    private suspend fun exportUniversalReencode(
        project: VideoProject,
        clips: List<VideoClip>,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): Result<VideoExportOutcome> = runCatching {
        var (outW, outH) = computeExportDimensions(project.targetAspectRatio, project.exportProfile, clips)
        val targetFps = chooseSafeFpsForDevice()
        val frameDurationUs = 1_000_000L / targetFps.coerceIn(15, 30)
        var bitrate = project.exportBitrate.bitrateBps

        onProgress(0.04f, "Mixing audio & applying DSP cleanup...")
        val masterAudioPcm = VideoAudioEngine.buildMasterTimelinePcm(project)

        onProgress(0.12f, "Configuring universal ${outW}×${outH} H.264 encoder...")
        var videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var muxVideoTrack = -1
        var muxAudioTrack = -1

        // Pre-encode AAC audio format if audio exists so muxer can start with both tracks cleanly
        val aacTempFile = if (masterAudioPcm != null) {
            File(exportsDir, "tmp_audio_${System.currentTimeMillis()}.m4a")
        } else null

        var audioExtractor: MediaExtractor? = null
        var audioFormatFromTemp: MediaFormat? = null

        try {
            if (masterAudioPcm != null && aacTempFile != null) {
                onProgress(0.16f, "Encoding AAC-LC master audio track...")
                encodePcmToTempM4a(masterAudioPcm, aacTempFile)
                val ext = MediaExtractor()
                ext.setDataSource(aacTempFile.absolutePath)
                for (i in 0 until ext.trackCount) {
                    val tf = ext.getTrackFormat(i)
                    if (tf.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        ext.selectTrack(i)
                        audioExtractor = ext
                        audioFormatFromTemp = tf
                        break
                    }
                }
                if (audioExtractor == null) ext.release()
            }

            // Configure H.264 encoder with automatic safe 720p fallback for budget phones
            val configured = runCatching {
                val fmt = buildAvcFormat(outW, outH, bitrate, targetFps)
                videoEncoder.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            if (configured.isFailure) {
                runCatching { videoEncoder.release() }
                videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val (fallbackW, fallbackH) = computeExportDimensions(project.targetAspectRatio, ExportProfile.HD_720P, clips)
                outW = fallbackW
                outH = fallbackH
                bitrate = min(bitrate, 6_000_000)
                val fallbackFmt = buildAvcFormat(outW, outH, bitrate, targetFps)
                videoEncoder.configure(fallbackFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            val inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var encodedVideoFrames = 0L
            var lastVideoPtsUs = -1L

            fun drainVideoEncoder(endOfStream: Boolean) {
                if (endOfStream) videoEncoder.signalEndOfInputStream()
                var eosPolls = 0
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            eosPolls++
                            if (eosPolls > 180) break // Prevent infinite hang on quirky hardware encoders
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxVideoTrack = muxer.addTrack(videoEncoder.outputFormat)
                                if (audioFormatFromTemp != null) {
                                    muxAudioTrack = muxer.addTrack(audioFormatFromTemp)
                                }
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val data = videoEncoder.getOutputBuffer(outIdx)
                            if (data != null && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted && muxVideoTrack >= 0
                            ) {
                                // Stamp deterministic timeline PTS instead of Surface wall-clock System.nanoTime()
                                // so exported duration and A/V sync stay 100% locked across all phones.
                                val deterministicPtsUs = encodedVideoFrames * frameDurationUs
                                val safePtsUs = if (deterministicPtsUs <= lastVideoPtsUs) {
                                    lastVideoPtsUs + 1000L
                                } else {
                                    deterministicPtsUs
                                }
                                lastVideoPtsUs = safePtsUs
                                encodedVideoFrames++

                                bufferInfo.presentationTimeUs = safePtsUs
                                data.position(bufferInfo.offset)
                                data.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(muxVideoTrack, data, bufferInfo)
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            // Open retrievers lazily per clip to keep RAM low on 4GB devices
            val totalTimelineMs = clips.sumOf { it.effectiveDurationMs }.coerceAtLeast(200L)
            val frameStepMs = max(33L, 1000L / targetFps)
            val totalFrames = max(1, (totalTimelineMs / frameStepMs).toInt())

            // Precompute timeline spans per clip
            val spans = mutableListOf<Triple<VideoClip, Long, Long>>()
            var cursor = 0L
            for (clip in clips) {
                val end = cursor + clip.effectiveDurationMs
                spans.add(Triple(clip, cursor, end))
                cursor = end
            }

            var currentClipId: String? = null
            var activeRetriever: MediaMetadataRetriever? = null

            try {
                for (frameIdx in 0 until totalFrames) {
                    coroutineContext.ensureActive()
                    val timelineMs = min(totalTimelineMs, frameIdx * frameStepMs)
                    val spanIdx = spans.indexOfFirst { timelineMs < it.third }.let { if (it < 0) spans.lastIndex else it }
                    val (clip, clipStartTl, clipEndTl) = spans[spanIdx]

                    if (currentClipId != clip.id) {
                        runCatching { activeRetriever?.release() }
                        activeRetriever = if (clip.isColorCanvas) {
                            null
                        } else {
                            MediaMetadataRetriever().apply {
                                setDataSource(clip.activePlaybackPath(preferProxy = project.useProxyForExport))
                            }
                        }
                        currentClipId = clip.id
                    }

                    val localTimelineMs = (timelineMs - clipStartTl).coerceAtLeast(0L)
                    val clipProgressNorm = (localTimelineMs.toFloat() / clip.effectiveDurationMs.coerceAtLeast(1L).toFloat())
                        .coerceIn(0f, 1f)
                    val scaledDeltaMs = (localTimelineMs * clip.safeSpeed).toLong()
                    val sourceOffsetMs = if (clip.isReversed) {
                        (clip.trimEndMs - scaledDeltaMs).coerceIn(clip.trimStartMs, clip.trimEndMs)
                    } else {
                        (clip.trimStartMs + scaledDeltaMs).coerceIn(clip.trimStartMs, clip.trimEndMs)
                    }

                    val frameBmp = if (clip.isColorCanvas && clip.colorCanvas != null) {
                        VideoFrameCompositor.renderColorCanvasBitmap(
                            config = clip.colorCanvas,
                            width = outW,
                            height = outH,
                            timelineMs = timelineMs
                        )
                    } else {
                        activeRetriever?.let { extractScaledFrame(it, sourceOffsetMs, outW, outH) }
                    }

                    // Transition calculation near clip end
                    val remainingInClipMs = (clipEndTl - timelineMs).coerceAtLeast(0L)
                    val transDur = clip.transitionDurationMs.coerceIn(150L, clip.effectiveDurationMs / 2)
                    val inTransition = clip.transitionOut != VideoTransitionType.NONE &&
                        spanIdx < spans.lastIndex &&
                        remainingInClipMs <= transDur

                    val transFrac = if (inTransition) {
                        1f - (remainingInClipMs.toFloat() / transDur.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    val canvas: Canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawColor(Color.BLACK)
                        if (frameBmp != null) {
                            val nextClip = if (inTransition) spans[spanIdx + 1].first else null
                            when {
                                !inTransition -> {
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas = canvas,
                                        sourceBitmap = frameBmp,
                                        destWidth = outW,
                                        destHeight = outH,
                                        clip = clip,
                                        fitMode = project.canvasFitMode,
                                        alpha = 1f,
                                        slideOffsetX = 0f,
                                        clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm,
                                        timelineMs = timelineMs
                                    )
                                }
                                clip.transitionOut == VideoTransitionType.DIP_BLACK -> {
                                    val alpha = (1f - transFrac).coerceIn(0f, 1f)
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = alpha, clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm, timelineMs = timelineMs
                                    )
                                }
                                clip.transitionOut == VideoTransitionType.DIP_WHITE -> {
                                    canvas.drawColor(Color.WHITE)
                                    val alpha = (1f - transFrac).coerceIn(0f, 1f)
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = alpha, clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm, timelineMs = timelineMs
                                    )
                                }
                                clip.transitionOut == VideoTransitionType.CROSSFADE -> {
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = (1f - transFrac).coerceIn(0f, 1f), clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm, timelineMs = timelineMs
                                    )
                                    val nextBmp = nextClip?.let { extractNextClipFrame(it, project.useProxyForExport, outW, outH, timelineMs) }
                                    if (nextClip != null && nextBmp != null) {
                                        VideoFrameCompositor.drawFrameToCanvas(
                                            canvas, nextBmp, outW, outH, nextClip, project.canvasFitMode,
                                            alpha = transFrac, clearCanvasFirst = false,
                                            clipProgressNorm = 0f, timelineMs = timelineMs
                                        )
                                        nextBmp.recycle()
                                    }
                                }
                                clip.transitionOut == VideoTransitionType.SLIDE_LEFT -> {
                                    val shiftX = -outW * transFrac
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = 1f, slideOffsetX = shiftX, clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm, timelineMs = timelineMs
                                    )
                                    val nextBmp = nextClip?.let { extractNextClipFrame(it, project.useProxyForExport, outW, outH, timelineMs) }
                                    if (nextClip != null && nextBmp != null) {
                                        VideoFrameCompositor.drawFrameToCanvas(
                                            canvas, nextBmp, outW, outH, nextClip, project.canvasFitMode,
                                            alpha = 1f, slideOffsetX = outW + shiftX, clearCanvasFirst = false,
                                            clipProgressNorm = 0f, timelineMs = timelineMs
                                        )
                                        nextBmp.recycle()
                                    }
                                }
                                clip.transitionOut == VideoTransitionType.SLIDE_RIGHT -> {
                                    val shiftX = outW * transFrac
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = 1f, slideOffsetX = shiftX, clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm, timelineMs = timelineMs
                                    )
                                    val nextBmp = nextClip?.let { extractNextClipFrame(it, project.useProxyForExport, outW, outH, timelineMs) }
                                    if (nextClip != null && nextBmp != null) {
                                        VideoFrameCompositor.drawFrameToCanvas(
                                            canvas, nextBmp, outW, outH, nextClip, project.canvasFitMode,
                                            alpha = 1f, slideOffsetX = shiftX - outW, clearCanvasFirst = false,
                                            clipProgressNorm = 0f, timelineMs = timelineMs
                                        )
                                        nextBmp.recycle()
                                    }
                                }
                                clip.transitionOut == VideoTransitionType.ZOOM_IN -> {
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = (1f - transFrac).coerceIn(0f, 1f),
                                        clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm,
                                        timelineMs = timelineMs,
                                        extraScale = 1f + transFrac * 0.45f
                                    )
                                    val nextBmp = nextClip?.let { extractNextClipFrame(it, project.useProxyForExport, outW, outH, timelineMs) }
                                    if (nextClip != null && nextBmp != null) {
                                        VideoFrameCompositor.drawFrameToCanvas(
                                            canvas, nextBmp, outW, outH, nextClip, project.canvasFitMode,
                                            alpha = transFrac,
                                            clearCanvasFirst = false,
                                            clipProgressNorm = 0f,
                                            timelineMs = timelineMs,
                                            extraScale = 1.25f - transFrac * 0.25f
                                        )
                                        nextBmp.recycle()
                                    }
                                }
                                clip.transitionOut == VideoTransitionType.WIPE_LEFT -> {
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = 1f, clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm, timelineMs = timelineMs
                                    )
                                    val nextBmp = nextClip?.let { extractNextClipFrame(it, project.useProxyForExport, outW, outH, timelineMs) }
                                    if (nextClip != null && nextBmp != null) {
                                        VideoFrameCompositor.drawFrameToCanvas(
                                            canvas, nextBmp, outW, outH, nextClip, project.canvasFitMode,
                                            alpha = 1f, clearCanvasFirst = false,
                                            clipProgressNorm = 0f, timelineMs = timelineMs,
                                            clipWipeWidthPx = outW * transFrac
                                        )
                                        nextBmp.recycle()
                                    }
                                }
                                else -> {
                                    VideoFrameCompositor.drawFrameToCanvas(
                                        canvas, frameBmp, outW, outH, clip, project.canvasFitMode,
                                        alpha = 1f, clearCanvasFirst = false,
                                        clipProgressNorm = clipProgressNorm, timelineMs = timelineMs
                                    )
                                }
                            }
                        }

                        // Bake PIP Photo & Sticker Overlays (with Rounded/Circle mask & Chroma Key)
                        VideoFrameCompositor.drawOverlayLayers(canvas, outW, outH, timelineMs, project.overlayLayers)

                        // Bake all active animated Unicode Text, Subtitle, Lower-Third, and Watermark overlays
                        VideoFrameCompositor.drawTextOverlays(canvas, outW, outH, timelineMs, project.textOverlays)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                        frameBmp?.recycle()
                    }

                    drainVideoEncoder(endOfStream = false)
                    if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                        val prog = 0.22f + 0.68f * ((frameIdx + 1).toFloat() / totalFrames.toFloat())
                        onProgress(prog, "Rendering frame ${frameIdx + 1}/$totalFrames (${outW}×${outH})...")
                    }
                }
            } finally {
                runCatching { activeRetriever?.release() }
            }

            drainVideoEncoder(endOfStream = true)

            // Mux pre-encoded master AAC audio track with monotonic PTS guard
            if (muxerStarted && audioExtractor != null && muxAudioTrack >= 0) {
                onProgress(0.93f, "Muxing master AAC audio...")
                val audioBuf = ByteBuffer.allocateDirect(128 * 1024)
                val aInfo = MediaCodec.BufferInfo()
                var lastAudioPtsUs = -1L
                while (true) {
                    coroutineContext.ensureActive()
                    val size = audioExtractor.readSampleData(audioBuf, 0)
                    if (size < 0) break
                    val rawPts = audioExtractor.sampleTime
                    if (rawPts < 0L) break
                    val safeAudioPts = if (rawPts <= lastAudioPtsUs) lastAudioPtsUs + 1000L else rawPts
                    lastAudioPtsUs = safeAudioPts
                    aInfo.offset = 0
                    aInfo.size = size
                    aInfo.presentationTimeUs = safeAudioPts
                    aInfo.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(muxAudioTrack, audioBuf, aInfo)
                    if (!audioExtractor.advance()) break
                }
            }

            if (muxerStarted) {
                runCatching { muxer.stop() }
                muxerStarted = false
            }
            require(outputFile.exists() && outputFile.length() > 512L) {
                "Export produced an empty MP4 file. Please try 720p HD profile."
            }

            onProgress(1f, "Universal MP4 export complete")
            VideoExportOutcome(
                outputFile = outputFile,
                clipCountExported = clips.size,
                usedOriginalMedia = !project.useProxyForExport,
                usedUniversalRenderer = true,
                fileSizeBytes = outputFile.length()
            )
        } finally {
            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            runCatching { audioExtractor?.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            aacTempFile?.delete()
        }
    }

    private suspend fun encodePcmToTempM4a(pcm: FloatArray, outM4a: File) {
        val muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            VideoAudioEngine.encodePcmToAacTrack(
                stereoPcm = pcm,
                muxer = muxer,
                audioTrackIndexProvider = { fmt ->
                    val idx = muxer.addTrack(fmt)
                    muxer.start()
                    started = true
                    idx
                },
                isMuxerReady = { started }
            )
        } finally {
            if (started) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private suspend fun exportFastPassthrough(
        project: VideoProject,
        playableClips: List<VideoClip>,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): Result<VideoExportOutcome> = runCatching {
        onProgress(0.05f, "Preparing fast passthrough MP4...")
        val firstPath = playableClips.first().activePlaybackPath(preferProxy = project.useProxyForExport)
        val probeExtractor = MediaExtractor()
        var videoTrackFormat: MediaFormat? = null
        var audioTrackFormat: MediaFormat? = null
        val rotationHint = playableClips.first().totalRotationDegrees

        try {
            probeExtractor.setDataSource(firstPath)
            for (i in 0 until probeExtractor.trackCount) {
                val tf = probeExtractor.getTrackFormat(i)
                val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoTrackFormat == null) videoTrackFormat = tf
                else if (mime.startsWith("audio/") && audioTrackFormat == null) audioTrackFormat = tf
            }
        } finally {
            probeExtractor.release()
        }

        if (videoTrackFormat == null) error("Source clip does not contain a valid video track.")

        val includeAudio = audioTrackFormat != null && playableClips.any { !it.isMuted && it.hasAudio }
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false

        try {
            val outVideoTrack = muxer.addTrack(videoTrackFormat)
            val outAudioTrack = if (includeAudio) muxer.addTrack(audioTrackFormat!!) else -1
            if (rotationHint in listOf(0, 90, 180, 270)) muxer.setOrientationHint(rotationHint)
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocateDirect(512 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()
            var timelineOffsetUs = 0L
            var lastVideoPtsUs = -1L
            var lastAudioPtsUs = -1L

            playableClips.forEachIndexed { idx, clip ->
                coroutineContext.ensureActive()
                val clipPath = clip.activePlaybackPath(preferProxy = project.useProxyForExport)
                onProgress(
                    0.10f + 0.85f * (idx.toFloat() / playableClips.size.toFloat()),
                    "Muxing clip ${idx + 1}/${playableClips.size}: ${clip.displayName}"
                )

                val startUs = clip.trimStartMs * 1000L
                val endUs = clip.trimEndMs * 1000L
                var maxClipRelativePtsUs = 0L

                val vExtractor = MediaExtractor()
                try {
                    vExtractor.setDataSource(clipPath)
                    val vIdx = findTrackIndex(vExtractor, "video/")
                    if (vIdx >= 0) {
                        vExtractor.selectTrack(vIdx)
                        vExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        var clipBasePtsUs = -1L
                        while (true) {
                            coroutineContext.ensureActive()
                            val sampleSize = vExtractor.readSampleData(buffer, 0)
                            if (sampleSize < 0) break
                            val pts = vExtractor.sampleTime
                            if (pts < 0L || pts > endUs) break
                            if (clipBasePtsUs < 0L) clipBasePtsUs = pts
                            val relPts = (pts - clipBasePtsUs).coerceAtLeast(0L)
                            if (relPts > maxClipRelativePtsUs) maxClipRelativePtsUs = relPts

                            val rawOutPts = timelineOffsetUs + relPts
                            val safeOutPts = if (rawOutPts <= lastVideoPtsUs) lastVideoPtsUs + 1000L else rawOutPts
                            lastVideoPtsUs = safeOutPts

                            bufferInfo.offset = 0
                            bufferInfo.size = sampleSize
                            bufferInfo.presentationTimeUs = safeOutPts
                            bufferInfo.flags = vExtractor.sampleFlags
                            muxer.writeSampleData(outVideoTrack, buffer, bufferInfo)
                            if (!vExtractor.advance()) break
                        }
                    }
                } finally {
                    vExtractor.release()
                }

                if (outAudioTrack >= 0 && !clip.isMuted) {
                    val aExtractor = MediaExtractor()
                    try {
                        aExtractor.setDataSource(clipPath)
                        val aIdx = findTrackIndex(aExtractor, "audio/")
                        if (aIdx >= 0) {
                            aExtractor.selectTrack(aIdx)
                            aExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            var clipBaseAudioUs = -1L
                            while (true) {
                                coroutineContext.ensureActive()
                                val sampleSize = aExtractor.readSampleData(buffer, 0)
                                if (sampleSize < 0) break
                                val pts = aExtractor.sampleTime
                                if (pts < 0L || pts > endUs) break
                                if (clipBaseAudioUs < 0L) clipBaseAudioUs = pts
                                val relPts = (pts - clipBaseAudioUs).coerceAtLeast(0L)

                                val rawAudioPts = timelineOffsetUs + relPts
                                val safeAudioPts = if (rawAudioPts <= lastAudioPtsUs) lastAudioPtsUs + 1000L else rawAudioPts
                                lastAudioPtsUs = safeAudioPts

                                bufferInfo.offset = 0
                                bufferInfo.size = sampleSize
                                bufferInfo.presentationTimeUs = safeAudioPts
                                bufferInfo.flags = aExtractor.sampleFlags
                                muxer.writeSampleData(outAudioTrack, buffer, bufferInfo)
                                if (!aExtractor.advance()) break
                            }
                        }
                    } finally {
                        aExtractor.release()
                    }
                }

                timelineOffsetUs += maxOf(maxClipRelativePtsUs + 33_333L, clip.effectiveDurationMs * 1000L)
            }

            if (muxerStarted) {
                runCatching { muxer.stop() }
                muxerStarted = false
            }
            require(outputFile.exists() && outputFile.length() > 512L) {
                "Fast passthrough export produced an empty MP4. Enable Universal Re-Encode."
            }

            onProgress(1f, "Fast passthrough export complete")
            VideoExportOutcome(
                outputFile = outputFile,
                clipCountExported = playableClips.size,
                usedOriginalMedia = !project.useProxyForExport,
                usedUniversalRenderer = false,
                fileSizeBytes = outputFile.length()
            )
        } finally {
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun extractNextClipFrame(
        clip: VideoClip,
        useProxyForExport: Boolean,
        outW: Int,
        outH: Int,
        timelineMs: Long
    ): Bitmap? {
        if (clip.isColorCanvas && clip.colorCanvas != null) {
            return VideoFrameCompositor.renderColorCanvasBitmap(
                config = clip.colorCanvas,
                width = outW,
                height = outH,
                timelineMs = timelineMs
            )
        }
        val nextOffset = if (clip.isReversed) clip.trimEndMs else clip.trimStartMs
        return extractSingleFrameSafe(clip.activePlaybackPath(useProxyForExport), nextOffset, outW, outH)
    }

    private fun buildAvcFormat(width: Int, height: Int, bitrateBps: Int, fps: Int): MediaFormat =
        MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        offsetMs: Long,
        maxW: Int,
        maxH: Int
    ): Bitmap? = runCatching {
        val timeUs = offsetMs.coerceAtLeast(0L) * 1000L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, maxW, maxH)
                ?: retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxW, maxH)
        } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
    }.getOrNull()

    private fun extractSingleFrameSafe(path: String, offsetMs: Long, maxW: Int, maxH: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            extractScaledFrame(r, offsetMs, maxW, maxH)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    private fun chooseSafeFpsForDevice(): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val totalMb = info.totalMem / (1024L * 1024L)
        return if (totalMb in 1L..5_200L) 24 else 30
    }

    private fun findTrackIndex(extractor: MediaExtractor, prefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(prefix)) return i
        }
        return -1
    }

    companion object {
        /**
         * Computes H.264 macroblock-aligned (multiple of 16) universal output dimensions
         * matching the chosen TargetAspectRatio and ExportProfile.
         */
        fun computeExportDimensions(
            aspect: TargetAspectRatio,
            profile: ExportProfile,
            clips: List<VideoClip>
        ): Pair<Int, Int> {
            val shortEdge = when (profile) {
                ExportProfile.HD_720P -> 720
                ExportProfile.FHD_1080P -> 1080
                ExportProfile.UHD_4K -> 1440 // Safe mobile encoder cap for universal phone compatibility
                ExportProfile.ORIGINAL_PASSTHROUGH -> {
                    val srcMin = clips.firstOrNull()?.let { min(it.orientedWidth, it.orientedHeight) } ?: 720
                    srcMin.coerceIn(480, 1080)
                }
            }
            val (rawW, rawH) = when (aspect) {
                TargetAspectRatio.RATIO_16_9 -> Pair((shortEdge * 16f / 9f).roundToInt(), shortEdge)
                TargetAspectRatio.RATIO_9_16 -> Pair(shortEdge, (shortEdge * 16f / 9f).roundToInt())
                TargetAspectRatio.RATIO_1_1 -> Pair(shortEdge, shortEdge)
            }
            val alignedW = ((rawW + 8) / 16) * 16
            val alignedH = ((rawH + 8) / 16) * 16
            return Pair(alignedW.coerceAtLeast(320), alignedH.coerceAtLeast(320))
        }
    }
}
