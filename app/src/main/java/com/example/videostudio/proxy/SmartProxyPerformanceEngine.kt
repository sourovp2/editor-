package com.example.videostudio.proxy

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import android.os.PowerManager
import com.example.videostudio.media.VideoMediaProbe
import com.example.videostudio.model.DeviceRuntimeMetrics
import com.example.videostudio.model.ProxyResolution
import com.example.videostudio.model.RamPerformanceTier
import com.example.videostudio.model.ThermalStateLevel
import com.example.videostudio.model.VideoClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ProxyGenerationOutcome(
    val clipId: String,
    val proxyFilePath: String,
    val resolution: ProxyResolution,
    val outputWidth: Int,
    val outputHeight: Int,
    val outputSizeBytes: Long,
    val originalSizeBytes: Long
)

/**
 * Phase 1A: Smart Proxy & Performance Engine.
 * - Real device RAM tier budgeting (4GB..12GB+) & live thermal throttling detection.
 * - Real offline H.264 MP4 proxy generation (360p / 540p / 720p) with cancellable progress.
 * - Original-media linking (originalPath stays untouched; export defaults to original).
 * - Disk-backed proxy & thumbnail cache size tracking and one-tap cleanup.
 */
class SmartProxyPerformanceEngine(
    private val context: Context,
    private val mediaProbe: VideoMediaProbe
) {

    private val proxyCacheDir = File(context.cacheDir, "videostudio/proxies").apply { mkdirs() }

    fun readDeviceRuntimeMetrics(): DeviceRuntimeMetrics {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(memInfo)
        }
        val totalRamMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 4096L
        val availableRamMb = if (memInfo.availMem > 0L) memInfo.availMem / (1024L * 1024L) else 1536L

        val rt = Runtime.getRuntime()
        val usedHeapMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val maxHeapMb = rt.maxMemory() / (1024L * 1024L)

        val tier = classifyRamTier(totalRamMb)
        val thermal = readThermalState()
        val proxyFiles = proxyCacheDir.listFiles { f -> f.isFile && f.extension.equals("mp4", ignoreCase = true) }
            ?: emptyArray()

        return DeviceRuntimeMetrics(
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            usedHeapMb = usedHeapMb,
            maxHeapMb = maxHeapMb,
            tier = tier,
            thermalState = thermal,
            proxyCacheBytes = VideoMediaProbe.directorySizeBytes(proxyCacheDir),
            thumbnailCacheBytes = mediaProbe.getThumbnailCacheBytes(),
            activeProxyCount = proxyFiles.size,
            isLowMemory = memInfo.lowMemory
        )
    }

    fun shouldAutoGenerateProxy(clip: VideoClip, metrics: DeviceRuntimeMetrics): Boolean {
        if (!clip.mediaAvailable || !clip.codecSupported) return false
        if (!clip.proxyPath.isNullOrBlank() && File(clip.proxyPath).exists()) return false
        val shortEdge = min(clip.orientedWidth, clip.orientedHeight)
        return shortEdge >= metrics.tier.autoProxyThresholdHeight ||
            clip.bitrateBps >= 12_000_000L ||
            metrics.thermalState == ThermalStateLevel.SEVERE
    }

    /**
     * Generates a real, playable downscaled H.264 MP4 proxy file on-device using MediaCodec + MediaMuxer.
     * Supports immediate coroutine cancellation and cleans up partial files on cancel/failure.
     */
    suspend fun generateProxy(
        clip: VideoClip,
        resolution: ProxyResolution,
        onProgress: (Float, String) -> Unit
    ): Result<ProxyGenerationOutcome> = withContext(Dispatchers.Default) {
        if (resolution == ProxyResolution.ORIGINAL) {
            return@withContext Result.failure(IllegalArgumentException("Select 360p, 540p, or 720p for proxy generation."))
        }
        val sourceFile = File(clip.originalPath)
        if (!sourceFile.exists()) {
            return@withContext Result.failure(IllegalStateException("Original media file is missing."))
        }

        val metrics = readDeviceRuntimeMetrics()
        if (metrics.thermalState == ThermalStateLevel.CRITICAL) {
            return@withContext Result.failure(
                IllegalStateException("Device thermal state is CRITICAL. Let the device cool down before generating proxies.")
            )
        }

        val budgetBytes = metrics.tier.proxyCacheBudgetMb.toLong() * 1024L * 1024L
        VideoMediaProbe.enforceDirectoryBudget(proxyCacheDir, budgetBytes)

        val (targetW, targetH) = computeProxyDimensions(
            sourceWidth = clip.orientedWidth,
            sourceHeight = clip.orientedHeight,
            targetShortOrHeight = resolution.targetHeight
        )
        val outFile = File(proxyCacheDir, "${clip.id}_${resolution.name.lowercase()}.mp4")
        val tempFile = File(proxyCacheDir, "${clip.id}_${resolution.name.lowercase()}.tmp.mp4")
        if (tempFile.exists()) tempFile.delete()

        val result = runCatching {
            transcodeProxyToMp4(
                sourceFile = sourceFile,
                outputFile = tempFile,
                durationMs = clip.durationMs,
                targetWidth = targetW,
                targetHeight = targetH,
                bitrateBps = resolution.bitrateBps,
                targetFps = min(24, clip.frameRate.roundToInt().coerceIn(15, 30)),
                hasAudio = clip.hasAudio,
                onProgress = onProgress
            )
            if (outFile.exists()) outFile.delete()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            ProxyGenerationOutcome(
                clipId = clip.id,
                proxyFilePath = outFile.absolutePath,
                resolution = resolution,
                outputWidth = targetW,
                outputHeight = targetH,
                outputSizeBytes = outFile.length(),
                originalSizeBytes = sourceFile.length()
            )
        }

        if (result.isFailure) {
            tempFile.delete()
        }
        result
    }

    fun deleteProxyForClip(clip: VideoClip): Long {
        val path = clip.proxyPath ?: return 0L
        val file = File(path)
        if (!file.exists()) return 0L
        val size = file.length()
        file.delete()
        return size
    }

    fun clearAllProxyCache(): Long {
        val freed = VideoMediaProbe.directorySizeBytes(proxyCacheDir)
        proxyCacheDir.deleteRecursively()
        proxyCacheDir.mkdirs()
        return freed
    }

    fun clearAllCaches(): Long = clearAllProxyCache() + mediaProbe.clearThumbnailCache()

    private suspend fun transcodeProxyToMp4(
        sourceFile: File,
        outputFile: File,
        durationMs: Long,
        targetWidth: Int,
        targetHeight: Int,
        bitrateBps: Int,
        targetFps: Int,
        hasAudio: Boolean,
        onProgress: (Float, String) -> Unit
    ) {
        onProgress(0.03f, "Configuring ${targetWidth}×${targetHeight} H.264 encoder...")
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, targetWidth, targetHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val retriever = MediaMetadataRetriever()
        var muxer: MediaMuxer? = null
        var audioExtractor: MediaExtractor? = null
        var muxerStarted = false

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            retriever.setDataSource(sourceFile.absolutePath)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var audioTrackSrcIndex = -1
            var audioTrackMuxIndex = -1
            var audioFormat: MediaFormat? = null
            if (hasAudio) {
                val extractor = MediaExtractor()
                extractor.setDataSource(sourceFile.absolutePath)
                for (i in 0 until extractor.trackCount) {
                    val tf = extractor.getTrackFormat(i)
                    val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        audioTrackSrcIndex = i
                        audioFormat = tf
                        break
                    }
                }
                if (audioTrackSrcIndex >= 0) {
                    extractor.selectTrack(audioTrackSrcIndex)
                    audioExtractor = extractor
                } else {
                    extractor.release()
                }
            }

            var videoTrackMuxIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / targetFps.coerceIn(15, 30)
            val frameIntervalMs = max(33L, 1000L / targetFps)
            val totalFrames = max(1, (durationMs / frameIntervalMs).toInt())
            val destRect = Rect(0, 0, targetWidth, targetHeight)
            var encodedVideoFrames = 0L
            var lastVideoPtsUs = -1L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                var eosPolls = 0
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            eosPolls++
                            if (eosPolls > 180) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoTrackMuxIndex = muxer!!.addTrack(encoder.outputFormat)
                                if (audioFormat != null) {
                                    audioTrackMuxIndex = muxer!!.addTrack(audioFormat)
                                }
                                muxer!!.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encodedData = encoder.getOutputBuffer(outIdx)
                            if (encodedData != null && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted && videoTrackMuxIndex >= 0
                            ) {
                                val deterministicPtsUs = encodedVideoFrames * frameDurationUs
                                val safePtsUs = if (deterministicPtsUs <= lastVideoPtsUs) {
                                    lastVideoPtsUs + 1000L
                                } else {
                                    deterministicPtsUs
                                }
                                lastVideoPtsUs = safePtsUs
                                encodedVideoFrames++

                                bufferInfo.presentationTimeUs = safePtsUs
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                muxer!!.writeSampleData(videoTrackMuxIndex, encodedData, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val timeMs = min(durationMs, frameIdx * frameIntervalMs)
                val timeUs = timeMs * 1000L
                val frameBmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, targetWidth, targetHeight)
                        ?: retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetWidth, targetHeight)
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }

                val canvas: Canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.BLACK)
                    if (frameBmp != null) {
                        canvas.drawBitmap(frameBmp, null, destRect, null)
                    }
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                    frameBmp?.recycle()
                }

                drainEncoder(endOfStream = false)
                val progress = 0.05f + 0.80f * ((frameIdx + 1).toFloat() / totalFrames.toFloat())
                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    onProgress(progress, "Encoding proxy frame ${frameIdx + 1}/$totalFrames...")
                }
            }

            drainEncoder(endOfStream = true)

            if (muxerStarted && audioExtractor != null && audioTrackMuxIndex >= 0) {
                onProgress(0.88f, "Muxing original audio track...")
                val audioBuffer = ByteBuffer.allocateDirect(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                var lastAudioPtsUs = -1L
                while (true) {
                    coroutineContext.ensureActive()
                    val sampleSize = audioExtractor.readSampleData(audioBuffer, 0)
                    if (sampleSize < 0) break
                    val rawPts = audioExtractor.sampleTime
                    if (rawPts < 0L) break
                    val safeAudioPts = if (rawPts <= lastAudioPtsUs) lastAudioPtsUs + 1000L else rawPts
                    lastAudioPtsUs = safeAudioPts
                    audioInfo.offset = 0
                    audioInfo.size = sampleSize
                    audioInfo.presentationTimeUs = safeAudioPts
                    audioInfo.flags = audioExtractor.sampleFlags
                    muxer!!.writeSampleData(audioTrackMuxIndex, audioBuffer, audioInfo)
                    if (!audioExtractor.advance()) break
                }
            }

            onProgress(1f, "Proxy ready (${targetWidth}×${targetHeight})")
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { retriever.release() }
            runCatching { audioExtractor?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun readThermalState(): ThermalStateLevel {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalStateLevel.NOMINAL
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return ThermalStateLevel.NOMINAL
        return when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE,
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalStateLevel.NOMINAL
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalStateLevel.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalStateLevel.SEVERE
            else -> ThermalStateLevel.CRITICAL
        }
    }

    companion object {
        fun classifyRamTier(totalRamMb: Long): RamPerformanceTier = when {
            totalRamMb < 5_200L -> RamPerformanceTier.TIER_4GB
            totalRamMb < 7_200L -> RamPerformanceTier.TIER_6GB
            totalRamMb < 10_500L -> RamPerformanceTier.TIER_8GB
            else -> RamPerformanceTier.TIER_12GB_PLUS
        }

        /**
         * Preserves orientation & aspect ratio while rounding to even H.264 macroblock dimensions.
         */
        fun computeProxyDimensions(
            sourceWidth: Int,
            sourceHeight: Int,
            targetShortOrHeight: Int
        ): Pair<Int, Int> {
            val safeW = sourceWidth.coerceAtLeast(16)
            val safeH = sourceHeight.coerceAtLeast(16)
            val shortEdge = min(safeW, safeH)
            if (shortEdge <= targetShortOrHeight) {
                return Pair((safeW / 2) * 2, (safeH / 2) * 2)
            }
            val scale = targetShortOrHeight.toFloat() / shortEdge.toFloat()
            val outW = (((safeW * scale).roundToInt() / 2) * 2).coerceAtLeast(160)
            val outH = (((safeH * scale).roundToInt() / 2) * 2).coerceAtLeast(160)
            return Pair(outW, outH)
        }
    }
}
