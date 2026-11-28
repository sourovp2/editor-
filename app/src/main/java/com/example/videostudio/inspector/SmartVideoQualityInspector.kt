package com.example.videostudio.inspector

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import com.example.videostudio.media.AudioPcmWindow
import com.example.videostudio.media.VideoMediaProbe
import com.example.videostudio.model.ExportProfile
import com.example.videostudio.model.QualityInspectionReport
import com.example.videostudio.model.QualityIssueReportItem
import com.example.videostudio.model.QualityIssueType
import com.example.videostudio.model.QualityRepairKind
import com.example.videostudio.model.QualitySeverity
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class FrameLumaMetrics(
    val timestampMs: Long,
    val meanLuma: Float,
    val clippedWhiteRatio: Float,
    val crushedBlackRatio: Float,
    val downsampledGrid: FloatArray
)

data class ContainerTimingMetrics(
    val droppedFrameTimestampsMs: List<Long>,
    val avSyncDriftMs: Long
)

/**
 * Phase 1B: Smart Video Quality Inspector.
 * Real offline pre-export diagnostics across all 14 checks:
 * 1. Black frames          2. Frozen frames       3. Dropped frames
 * 4. Exposure flicker      5. Overexposure        6. Underexposure
 * 7. Audio clipping        8. Audio silence       9. A/V sync drift
 * 10. Aspect ratio mismatch 11. Resolution mismatch 12. Missing media
 * 13. Unsupported codecs   14. Export setting mismatches
 */
class SmartVideoQualityInspector(
    private val mediaProbe: VideoMediaProbe
) {

    suspend fun inspectProject(
        project: VideoProject,
        onProgress: (Float, String, String) -> Unit
    ): QualityInspectionReport = withContext(Dispatchers.Default) {
        val issues = mutableListOf<QualityIssueReportItem>()
        var totalFramesAnalyzed = 0
        var totalAudioWindows = 0
        var timelineCursorMs = 0L

        val totalClips = max(1, project.clips.size)

        // Evaluate project-wide metadata / container / export mismatches first
        issues.addAll(evaluateProjectAndClipMetadata(project))

        project.clips.forEachIndexed { clipIdx, clip ->
            coroutineContext.ensureActive()
            val clipStartTimelineMs = timelineCursorMs
            val baseProgress = clipIdx.toFloat() / totalClips.toFloat()
            val clipWeight = 1f / totalClips.toFloat()

            onProgress(baseProgress, "Inspecting media container...", clip.displayName)
            if (clip.isColorCanvas) {
                timelineCursorMs += clip.effectiveDurationMs
                return@forEachIndexed
            }
            val file = File(clip.originalPath)
            if (!file.exists() || !clip.mediaAvailable || !clip.codecSupported) {
                timelineCursorMs += clip.effectiveDurationMs
                return@forEachIndexed
            }

            // 1. PTS inspection for Dropped Frames & A/V Sync Drift
            val timing = inspectContainerTimestamps(file, clip.frameRate)
            if (timing.droppedFrameTimestampsMs.isNotEmpty()) {
                val firstDropMs = timing.droppedFrameTimestampsMs.first()
                issues.add(
                    QualityIssueReportItem(
                        clipId = clip.id,
                        clipName = clip.displayName,
                        type = QualityIssueType.DROPPED_FRAMES,
                        severity = QualitySeverity.WARNING,
                        timelineTimestampMs = clipStartTimelineMs + (firstDropMs - clip.trimStartMs).coerceAtLeast(0L),
                        clipOffsetMs = firstDropMs,
                        title = "${timing.droppedFrameTimestampsMs.size} dropped frame gap(s) detected",
                        description = "Presentation timestamps jumped >2.2× the expected frame interval (${clip.frameRate.toInt()} fps).",
                        suggestedCorrection = "Trim around the stutter point or generate a constant-frame-rate proxy before editing."
                    )
                )
            }
            if (abs(timing.avSyncDriftMs) >= 85L) {
                issues.add(
                    QualityIssueReportItem(
                        clipId = clip.id,
                        clipName = clip.displayName,
                        type = QualityIssueType.AV_SYNC_DRIFT,
                        severity = if (abs(timing.avSyncDriftMs) >= 180L) QualitySeverity.CRITICAL else QualitySeverity.WARNING,
                        timelineTimestampMs = clipStartTimelineMs,
                        clipOffsetMs = clip.trimStartMs,
                        title = "Audio/Video start drift of ${timing.avSyncDriftMs} ms",
                        description = "First audio packet and video keyframe are offset by ${abs(timing.avSyncDriftMs)} ms.",
                        suggestedCorrection = "Re-mux source media or trim the leading offset before final export."
                    )
                )
            }

            // 2. Sampled Frame Pixel Analysis (Black, Frozen, Flicker, Overexposure, Underexposure)
            onProgress(baseProgress + clipWeight * 0.2f, "Analyzing video frames (luma & motion)...", clip.displayName)
            val sampledFrames = sampleClipFrames(clip, maxSamples = 18) { fraction ->
                onProgress(
                    baseProgress + clipWeight * (0.2f + 0.5f * fraction),
                    "Analyzing video frames...",
                    clip.displayName
                )
            }
            totalFramesAnalyzed += sampledFrames.size
            issues.addAll(
                analyzeFrameSequence(
                    clipId = clip.id,
                    clipName = clip.displayName,
                    clipTrimStartMs = clip.trimStartMs,
                    clipTimelineStartMs = clipStartTimelineMs,
                    frames = sampledFrames
                )
            )

            // 3. Decoded Audio PCM Analysis (Clipping & Silence)
            if (clip.hasAudio && !clip.isMuted) {
                onProgress(baseProgress + clipWeight * 0.78f, "Scanning audio PCM loudness & clipping...", clip.displayName)
                val decodedAudio = mediaProbe.analyzeAudioWaveformAndWindows(clip.originalPath, targetBars = 48)
                if (decodedAudio != null) {
                    totalAudioWindows += decodedAudio.windows.size
                    issues.addAll(
                        analyzeAudioWindows(
                            clipId = clip.id,
                            clipName = clip.displayName,
                            clipTrimStartMs = clip.trimStartMs,
                            clipTrimEndMs = clip.trimEndMs,
                            clipTimelineStartMs = clipStartTimelineMs,
                            gainDb = clip.audioGainDb,
                            windows = decodedAudio.windows
                        )
                    )
                }
            }

            timelineCursorMs += clip.effectiveDurationMs
        }

        onProgress(1f, "Inspection complete", "")
        QualityInspectionReport(
            clipsScanned = project.clips.size,
            framesAnalyzed = totalFramesAnalyzed,
            audioWindowsAnalyzed = totalAudioWindows,
            issues = issues.sortedWith(compareBy<QualityIssueReportItem> { it.severity.ordinal }.thenBy { it.timelineTimestampMs })
        )
    }

    private suspend fun sampleClipFrames(
        clip: VideoClip,
        maxSamples: Int,
        onFraction: (Float) -> Unit
    ): List<FrameLumaMetrics> {
        val metrics = mutableListOf<FrameLumaMetrics>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(clip.originalPath)
            val spanMs = clip.effectiveDurationMs
            val count = min(maxSamples, max(3, (spanMs / 750L).toInt()))
            val stepMs = max(100L, spanMs / count)
            for (i in 0 until count) {
                coroutineContext.ensureActive()
                val sampleMs = (clip.trimStartMs + i * stepMs).coerceIn(clip.trimStartMs, clip.trimEndMs)
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        sampleMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        96,
                        54
                    )
                } else {
                    retriever.getFrameAtTime(sampleMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                        val scaled = Bitmap.createScaledBitmap(raw, 96, 54, true)
                        if (scaled !== raw) raw.recycle()
                        scaled
                    }
                }
                if (bmp != null) {
                    val pixels = IntArray(bmp.width * bmp.height)
                    bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                    metrics.add(computeFrameLumaMetrics(sampleMs, pixels, bmp.width, bmp.height))
                    bmp.recycle()
                }
                onFraction((i + 1).toFloat() / count.toFloat())
            }
        } catch (_: Throwable) {
            // Return frames collected so far
        } finally {
            runCatching { retriever.release() }
        }
        return metrics
    }

    private fun inspectContainerTimestamps(file: File, expectedFps: Float): ContainerTimingMetrics {
        val extractor = MediaExtractor()
        val dropped = mutableListOf<Long>()
        var firstVideoPtsUs: Long? = null
        var firstAudioPtsUs: Long? = null

        try {
            extractor.setDataSource(file.absolutePath)
            var videoTrack = -1
            var audioTrack = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoTrack < 0) videoTrack = i
                if (mime.startsWith("audio/") && audioTrack < 0) audioTrack = i
            }

            if (videoTrack >= 0) {
                extractor.selectTrack(videoTrack)
                val expectedStepUs = (1_000_000.0 / expectedFps.coerceIn(10f, 120f)).toLong()
                var prevPtsUs = -1L
                var inspectedSamples = 0
                while (inspectedSamples < 450) {
                    val pts = extractor.sampleTime
                    if (pts < 0L) break
                    if (firstVideoPtsUs == null) firstVideoPtsUs = pts
                    if (prevPtsUs >= 0L) {
                        val delta = pts - prevPtsUs
                        if (delta > (expectedStepUs * 2.3).toLong()) {
                            dropped.add(pts / 1000L)
                        }
                    }
                    prevPtsUs = pts
                    inspectedSamples++
                    if (!extractor.advance()) break
                }
                extractor.unselectTrack(videoTrack)
            }

            if (audioTrack >= 0) {
                extractor.selectTrack(audioTrack)
                val pts = extractor.sampleTime
                if (pts >= 0L) firstAudioPtsUs = pts
            }
        } catch (_: Throwable) {
            // Best-effort container check
        } finally {
            runCatching { extractor.release() }
        }

        val driftMs = if (firstVideoPtsUs != null && firstAudioPtsUs != null) {
            (firstAudioPtsUs - firstVideoPtsUs) / 1000L
        } else {
            0L
        }
        return ContainerTimingMetrics(
            droppedFrameTimestampsMs = dropped,
            avSyncDriftMs = driftMs
        )
    }

    companion object {
        /**
         * Pure pixel analyzer (testable on JVM without Android Bitmap dependencies).
         */
        fun computeFrameLumaMetrics(
            timestampMs: Long,
            argbPixels: IntArray,
            width: Int,
            height: Int
        ): FrameLumaMetrics {
            val total = argbPixels.size.coerceAtLeast(1)
            var sumLuma = 0.0
            var clippedWhite = 0
            var crushedBlack = 0

            val gridW = 8
            val gridH = 6
            val gridSums = DoubleArray(gridW * gridH)
            val gridCounts = IntArray(gridW * gridH)

            for (y in 0 until height) {
                val gy = ((y * gridH) / height.coerceAtLeast(1)).coerceIn(0, gridH - 1)
                for (x in 0 until width) {
                    val px = argbPixels[y * width + x]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    // Rec.709 relative luma [0..1]
                    val luma = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
                    sumLuma += luma
                    if (luma >= 0.96) clippedWhite++
                    if (luma <= 0.05) crushedBlack++

                    val gx = ((x * gridW) / width.coerceAtLeast(1)).coerceIn(0, gridW - 1)
                    val cell = gy * gridW + gx
                    gridSums[cell] += luma
                    gridCounts[cell]++
                }
            }

            val grid = FloatArray(gridW * gridH) { idx ->
                if (gridCounts[idx] > 0) (gridSums[idx] / gridCounts[idx]).toFloat() else 0f
            }

            return FrameLumaMetrics(
                timestampMs = timestampMs,
                meanLuma = (sumLuma / total).toFloat(),
                clippedWhiteRatio = clippedWhite.toFloat() / total.toFloat(),
                crushedBlackRatio = crushedBlack.toFloat() / total.toFloat(),
                downsampledGrid = grid
            )
        }

        fun computeFrameDiff(a: FrameLumaMetrics, b: FrameLumaMetrics): Float {
            val size = min(a.downsampledGrid.size, b.downsampledGrid.size)
            if (size == 0) return 0f
            var diffSum = 0f
            for (i in 0 until size) {
                diffSum += abs(a.downsampledGrid[i] - b.downsampledGrid[i])
            }
            return diffSum / size.toFloat()
        }

        /**
         * Evaluates metadata/container/export mismatches (Missing media, Unsupported codec,
         * Aspect ratio mismatch, Resolution mismatch, Export setting mismatch).
         */
        fun evaluateProjectAndClipMetadata(project: VideoProject): List<QualityIssueReportItem> {
            val issues = mutableListOf<QualityIssueReportItem>()
            var cursorMs = 0L
            var maxSourceHeight = 0

            val firstClip = project.clips.firstOrNull()
            val baselineWidth = firstClip?.orientedWidth ?: 0
            val baselineHeight = firstClip?.orientedHeight ?: 0

            for (clip in project.clips) {
                val fileExists = clip.isColorCanvas || (clip.mediaAvailable && File(clip.originalPath).exists())
                if (!fileExists) {
                    issues.add(
                        QualityIssueReportItem(
                            clipId = clip.id,
                            clipName = clip.displayName,
                            type = QualityIssueType.MISSING_MEDIA,
                            severity = QualitySeverity.CRITICAL,
                            timelineTimestampMs = cursorMs,
                            clipOffsetMs = clip.trimStartMs,
                            title = "Source media file missing",
                            description = "Original file at ${clip.originalPath} cannot be read from device storage.",
                            suggestedCorrection = "Relink a replacement video file from your device before exporting.",
                            repairKind = QualityRepairKind.RELINK_MEDIA
                        )
                    )
                }

                if (!clip.codecSupported) {
                    issues.add(
                        QualityIssueReportItem(
                            clipId = clip.id,
                            clipName = clip.displayName,
                            type = QualityIssueType.UNSUPPORTED_CODEC,
                            severity = QualitySeverity.CRITICAL,
                            timelineTimestampMs = cursorMs,
                            clipOffsetMs = clip.trimStartMs,
                            title = "Unsupported codec (${clip.videoMime})",
                            description = "No hardware or software decoder for ${clip.videoMime} was reported by Android MediaCodecList.",
                            suggestedCorrection = "Replace this clip with an H.264/HEVC MP4 source."
                        )
                    )
                }

                val targetRatio = project.targetAspectRatio.ratio
                if (abs(clip.aspectRatio - targetRatio) > 0.14f) {
                    issues.add(
                        QualityIssueReportItem(
                            clipId = clip.id,
                            clipName = clip.displayName,
                            type = QualityIssueType.ASPECT_RATIO_MISMATCH,
                            severity = QualitySeverity.WARNING,
                            timelineTimestampMs = cursorMs,
                            clipOffsetMs = clip.trimStartMs,
                            title = "Aspect ratio mismatch (${clip.orientedWidth}×${clip.orientedHeight})",
                            description = "Clip ratio (${String.format("%.2f", clip.aspectRatio)}) differs from project target ${project.targetAspectRatio.label}.",
                            suggestedCorrection = "Switch project aspect ratio or keep letterboxing during export."
                        )
                    )
                }

                if (baselineWidth > 0 && baselineHeight > 0 &&
                    (clip.orientedWidth != baselineWidth || clip.orientedHeight != baselineHeight)
                ) {
                    issues.add(
                        QualityIssueReportItem(
                            clipId = clip.id,
                            clipName = clip.displayName,
                            type = QualityIssueType.RESOLUTION_MISMATCH,
                            severity = QualitySeverity.INFO,
                            timelineTimestampMs = cursorMs,
                            clipOffsetMs = clip.trimStartMs,
                            title = "Resolution differs from timeline baseline",
                            description = "Clip is ${clip.orientedWidth}×${clip.orientedHeight} while first clip is ${baselineWidth}×${baselineHeight}.",
                            suggestedCorrection = "Generate uniform proxies for smooth playback and verify export resolution."
                        )
                    )
                }

                maxSourceHeight = max(maxSourceHeight, min(clip.orientedWidth, clip.orientedHeight))
                cursorMs += clip.effectiveDurationMs
            }

            if (project.clips.isNotEmpty() && project.exportProfile != ExportProfile.ORIGINAL_PASSTHROUGH) {
                if (maxSourceHeight in 1 until project.exportProfile.maxHeight) {
                    issues.add(
                        QualityIssueReportItem(
                            clipId = null,
                            clipName = project.name,
                            type = QualityIssueType.EXPORT_SETTING_MISMATCH,
                            severity = QualitySeverity.WARNING,
                            timelineTimestampMs = 0L,
                            clipOffsetMs = 0L,
                            title = "Export profile (${project.exportProfile.label}) exceeds source (${maxSourceHeight}p)",
                            description = "Upscaling ${maxSourceHeight}p footage to ${project.exportProfile.label} inflates file size without adding detail.",
                            suggestedCorrection = "Match Export Profile to source resolution.",
                            repairKind = QualityRepairKind.MATCH_EXPORT_PROFILE
                        )
                    )
                }
            }

            if (project.useProxyForExport && project.clips.any { !it.proxyPath.isNullOrBlank() }) {
                issues.add(
                    QualityIssueReportItem(
                        clipId = null,
                        clipName = project.name,
                        type = QualityIssueType.EXPORT_SETTING_MISMATCH,
                        severity = QualitySeverity.WARNING,
                        timelineTimestampMs = 0L,
                        clipOffsetMs = 0L,
                        title = "Proxy Export Override is enabled",
                        description = "Final export is currently set to read low-resolution proxy files instead of original media.",
                        suggestedCorrection = "Disable 'Use Proxy for Export' in Proxy & Perf before final render.",
                        repairKind = QualityRepairKind.MATCH_EXPORT_PROFILE
                    )
                )
            }

            return issues
        }

        /**
         * Analyzes sampled frames for Black frames, Frozen frames, Flicker, Overexposure, and Underexposure.
         */
        fun analyzeFrameSequence(
            clipId: String,
            clipName: String,
            clipTrimStartMs: Long,
            clipTimelineStartMs: Long,
            frames: List<FrameLumaMetrics>
        ): List<QualityIssueReportItem> {
            if (frames.isEmpty()) return emptyList()
            val issues = mutableListOf<QualityIssueReportItem>()

            // 1. Black frames
            val blackFrame = frames.firstOrNull { it.meanLuma < 0.045f && it.crushedBlackRatio > 0.92f }
            if (blackFrame != null) {
                val isLeading = blackFrame.timestampMs <= clipTrimStartMs + 600L
                issues.add(
                    QualityIssueReportItem(
                        clipId = clipId,
                        clipName = clipName,
                        type = QualityIssueType.BLACK_FRAME,
                        severity = QualitySeverity.WARNING,
                        timelineTimestampMs = clipTimelineStartMs + (blackFrame.timestampMs - clipTrimStartMs).coerceAtLeast(0L),
                        clipOffsetMs = blackFrame.timestampMs,
                        title = "Black frame detected (${(blackFrame.crushedBlackRatio * 100).toInt()}% dark)",
                        description = "Mean luma dropped to ${(blackFrame.meanLuma * 100).toInt()}% at ${formatShortTime(blackFrame.timestampMs)}.",
                        suggestedCorrection = if (isLeading) "Trim 500ms off the clip start to remove leading black frames." else "Split and trim around this timestamp.",
                        repairKind = if (isLeading) QualityRepairKind.TRIM_LEADING_ISSUE else QualityRepairKind.NONE
                    )
                )
            }

            // 2. Overexposure
            val overFrame = frames.firstOrNull { it.clippedWhiteRatio >= 0.35f || it.meanLuma >= 0.88f }
            if (overFrame != null) {
                issues.add(
                    QualityIssueReportItem(
                        clipId = clipId,
                        clipName = clipName,
                        type = QualityIssueType.OVEREXPOSURE,
                        severity = QualitySeverity.WARNING,
                        timelineTimestampMs = clipTimelineStartMs + (overFrame.timestampMs - clipTrimStartMs).coerceAtLeast(0L),
                        clipOffsetMs = overFrame.timestampMs,
                        title = "Highlight clipping / Overexposure (${(overFrame.clippedWhiteRatio * 100).toInt()}% clipped)",
                        description = "More than 35% of pixels hit peak white luma near ${formatShortTime(overFrame.timestampMs)}.",
                        suggestedCorrection = "Trim blown-out camera transition or inspect highlight exposure."
                    )
                )
            }

            // 3. Underexposure (dim footage that is not purely black)
            val underFrame = frames.firstOrNull {
                it.meanLuma in 0.045f..0.16f && (it.crushedBlackRatio >= 0.35f || it.meanLuma <= 0.11f)
            }
            if (underFrame != null) {
                issues.add(
                    QualityIssueReportItem(
                        clipId = clipId,
                        clipName = clipName,
                        type = QualityIssueType.UNDEREXPOSURE,
                        severity = QualitySeverity.INFO,
                        timelineTimestampMs = clipTimelineStartMs + (underFrame.timestampMs - clipTrimStartMs).coerceAtLeast(0L),
                        clipOffsetMs = underFrame.timestampMs,
                        title = "Underexposed footage (${(underFrame.meanLuma * 100).toInt()}% avg luma)",
                        description = "Shadows are heavily crushed (${(underFrame.crushedBlackRatio * 100).toInt()}% near black).",
                        suggestedCorrection = "Review dark shot visibility or replace with a brighter take."
                    )
                )
            }

            // 4. Frozen frames (2+ consecutive ultra-low-diff frames on non-black content)
            var frozenRun = 0
            var frozenStartMs = -1L
            for (i in 1 until frames.size) {
                val prev = frames[i - 1]
                val curr = frames[i]
                val diff = computeFrameDiff(prev, curr)
                if (diff < 0.0045f && curr.meanLuma >= 0.05f) {
                    if (frozenRun == 0) frozenStartMs = prev.timestampMs
                    frozenRun++
                } else {
                    frozenRun = 0
                }
                if (frozenRun >= 2) {
                    issues.add(
                        QualityIssueReportItem(
                            clipId = clipId,
                            clipName = clipName,
                            type = QualityIssueType.FROZEN_FRAME,
                            severity = QualitySeverity.WARNING,
                            timelineTimestampMs = clipTimelineStartMs + (frozenStartMs - clipTrimStartMs).coerceAtLeast(0L),
                            clipOffsetMs = frozenStartMs,
                            title = "Frozen / static frame segment detected",
                            description = "Consecutive frames near ${formatShortTime(frozenStartMs)} had <0.5% pixel motion change.",
                            suggestedCorrection = "Jump to timestamp and trim static hold if unintended."
                        )
                    )
                    break
                }
            }

            // 5. Exposure flicker (alternating luma sign changes with >12% amplitude)
            if (frames.size >= 4) {
                var oscillationCount = 0
                var flickerTimestampMs = frames[1].timestampMs
                for (i in 2 until frames.size) {
                    val d1 = frames[i - 1].meanLuma - frames[i - 2].meanLuma
                    val d2 = frames[i].meanLuma - frames[i - 1].meanLuma
                    if ((d1 > 0.12f && d2 < -0.12f) || (d1 < -0.12f && d2 > 0.12f)) {
                        oscillationCount++
                        if (oscillationCount == 1) flickerTimestampMs = frames[i - 1].timestampMs
                    }
                }
                if (oscillationCount >= 2) {
                    issues.add(
                        QualityIssueReportItem(
                            clipId = clipId,
                            clipName = clipName,
                            type = QualityIssueType.FLICKER,
                            severity = QualitySeverity.WARNING,
                            timelineTimestampMs = clipTimelineStartMs + (flickerTimestampMs - clipTrimStartMs).coerceAtLeast(0L),
                            clipOffsetMs = flickerTimestampMs,
                            title = "Exposure flicker detected ($oscillationCount rapid swings)",
                            description = "Alternating brightness jumps >12% detected starting at ${formatShortTime(flickerTimestampMs)}.",
                            suggestedCorrection = "Trim flickering LED/fluorescent segment or isolate shot."
                        )
                    )
                }
            }

            return issues
        }

        /**
         * Analyzes decoded PCM windows for Audio Clipping and Audio Silence.
         */
        fun analyzeAudioWindows(
            clipId: String,
            clipName: String,
            clipTrimStartMs: Long,
            clipTrimEndMs: Long,
            clipTimelineStartMs: Long,
            gainDb: Float,
            windows: List<AudioPcmWindow>
        ): List<QualityIssueReportItem> {
            val active = windows.filter { it.timestampMs in clipTrimStartMs..clipTrimEndMs }
            if (active.isEmpty()) return emptyList()
            val issues = mutableListOf<QualityIssueReportItem>()

            val gainLinear = Math.pow(10.0, gainDb / 20.0).toFloat()

            // 1. Audio clipping
            val clippedWin = active.firstOrNull { win ->
                val boostedPeak = win.peakNormalized * gainLinear
                boostedPeak >= 0.985f || (win.totalSamples > 0 && win.clippedSampleCount.toFloat() / win.totalSamples >= 0.01f)
            }
            if (clippedWin != null) {
                issues.add(
                    QualityIssueReportItem(
                        clipId = clipId,
                        clipName = clipName,
                        type = QualityIssueType.AUDIO_CLIPPING,
                        severity = QualitySeverity.CRITICAL,
                        timelineTimestampMs = clipTimelineStartMs + (clippedWin.timestampMs - clipTrimStartMs).coerceAtLeast(0L),
                        clipOffsetMs = clippedWin.timestampMs,
                        title = "Audio clipping detected near ${formatShortTime(clippedWin.timestampMs)}",
                        description = "Peak level reached 0 dBFS (${clippedWin.clippedSampleCount} clipped samples).",
                        suggestedCorrection = "Apply -3 dB clip gain attenuation to restore headroom.",
                        repairKind = QualityRepairKind.REDUCE_AUDIO_GAIN
                    )
                )
            }

            // 2. Sustained audio silence (>= 1.5s continuous rms < 0.008)
            var silentRunMs = 0L
            var silentStartMs = -1L
            for (win in active) {
                if (win.rmsNormalized * gainLinear < 0.008f) {
                    if (silentStartMs < 0L) silentStartMs = win.timestampMs
                    silentRunMs += win.durationMs
                    if (silentRunMs >= 1500L) {
                        val isLeading = silentStartMs <= clipTrimStartMs + 500L
                        issues.add(
                            QualityIssueReportItem(
                                clipId = clipId,
                                clipName = clipName,
                                type = QualityIssueType.AUDIO_SILENCE,
                                severity = QualitySeverity.INFO,
                                timelineTimestampMs = clipTimelineStartMs + (silentStartMs - clipTrimStartMs).coerceAtLeast(0L),
                                clipOffsetMs = silentStartMs,
                                durationMs = silentRunMs,
                                title = "Sustained audio silence (${silentRunMs / 1000.0}s)",
                                description = "Audio RMS stayed below -42 dBFS starting at ${formatShortTime(silentStartMs)}.",
                                suggestedCorrection = if (isLeading) "Trim leading silence from clip start." else "Split and remove dead air on timeline.",
                                repairKind = if (isLeading) QualityRepairKind.TRIM_LEADING_ISSUE else QualityRepairKind.NONE
                            )
                        )
                        break
                    }
                } else {
                    silentRunMs = 0L
                    silentStartMs = -1L
                }
            }

            return issues
        }

        fun formatShortTime(ms: Long): String {
            val clamped = ms.coerceAtLeast(0L)
            val totalSec = clamped / 1000L
            val mins = totalSec / 60L
            val secs = totalSec % 60L
            val tenths = (clamped % 1000L) / 100L
            return String.format("%02d:%02d.%d", mins, secs, tenths)
        }
    }
}
