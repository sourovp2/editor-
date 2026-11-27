package com.example.videostudio.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.videostudio.model.VideoClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class AudioPcmWindow(
    val timestampMs: Long,
    val durationMs: Long,
    val peakNormalized: Float,
    val rmsNormalized: Float,
    val clippedSampleCount: Int,
    val totalSamples: Int
)

data class DecodedAudioAnalysis(
    val waveformBars: List<Float>,
    val windows: List<AudioPcmWindow>,
    val sampleRate: Int,
    val channelCount: Int
)

/**
 * Memory-safe Android media probing, disk-backed filmstrip thumbnail caching,
 * single-frame preview decoding, and background PCM waveform analysis.
 */
class VideoMediaProbe(private val context: Context) {

    private val importedMediaDir = File(context.filesDir, "videostudio/media").apply { mkdirs() }
    private val thumbCacheDir = File(context.cacheDir, "videostudio/thumbs").apply { mkdirs() }

    suspend fun importUriToLocalStorage(uri: Uri): Result<VideoClip> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(uri) ?: "video_${System.currentTimeMillis()}.mp4"
            val ext = displayName.substringAfterLast('.', "mp4").lowercase().take(5)
            val safeFile = File(importedMediaDir, "${UUID.randomUUID()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(safeFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to open selected video stream.")

            if (!safeFile.exists() || safeFile.length() == 0L) {
                safeFile.delete()
                error("Imported video file was empty.")
            }

            probeLocalFile(safeFile, displayName)
        }
    }

    fun probeLocalFile(file: File, displayName: String = file.name): VideoClip {
        val exists = file.exists() && file.length() > 0L
        if (!exists) {
            return VideoClip(
                displayName = displayName,
                originalPath = file.absolutePath,
                durationMs = 1000L,
                width = 1920,
                height = 1080,
                mediaAvailable = false,
                codecSupported = false
            )
        }

        var durationMs = 0L
        var width = 0
        var height = 0
        var rotation = 0
        var bitrate = 0L
        var hasAudio = false

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } catch (_: Throwable) {
            // Fall through to MediaExtractor probing
        } finally {
            runCatching { retriever.release() }
        }

        var videoMime = "video/avc"
        var audioMime: String? = null
        var frameRate = 30f
        var videoCodecSupported = false
        var audioCodecSupported = true

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    videoMime = mime
                    if (width <= 0 && format.containsKey(MediaFormat.KEY_WIDTH)) {
                        width = format.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (height <= 0 && format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    if (durationMs <= 0L && format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        frameRate = runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                            .recoverCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                            .getOrDefault(30f)
                    }
                    videoCodecSupported = isDecoderAvailable(mime)
                } else if (mime.startsWith("audio/")) {
                    audioMime = mime
                    hasAudio = true
                    audioCodecSupported = isDecoderAvailable(mime)
                }
            }
        } catch (_: Throwable) {
            // Handled via defaults / codecSupported flag
        } finally {
            runCatching { extractor.release() }
        }

        val safeDuration = durationMs.coerceAtLeast(250L)
        return VideoClip(
            displayName = displayName,
            originalPath = file.absolutePath,
            durationMs = safeDuration,
            trimStartMs = 0L,
            trimEndMs = safeDuration,
            width = if (width > 0) width else 1280,
            height = if (height > 0) height else 720,
            rotationDegrees = rotation,
            frameRate = if (frameRate > 1f) frameRate else 30f,
            videoMime = videoMime,
            audioMime = audioMime,
            hasAudio = hasAudio,
            bitrateBps = bitrate,
            codecSupported = videoCodecSupported && audioCodecSupported,
            mediaAvailable = true
        )
    }

    /**
     * Loads a single downscaled preview frame at the requested clip offset without caching full bitmaps in RAM.
     */
    suspend fun loadPreviewFrame(
        mediaPath: String,
        offsetMs: Long,
        maxWidth: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(mediaPath)
        if (!file.exists()) return@withContext null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val timeUs = (offsetMs.coerceAtLeast(0L)) * 1000L
            val maxHeight = ((maxWidth * 9f) / 16f).roundToInt().coerceAtLeast(240)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxWidth,
                    maxHeight
                )
            } else {
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                raw?.let { downscaleAndRecycleSource(it, maxWidth) }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Generates lightweight disk-cached 160x90 JPEG filmstrip thumbnails on a background dispatcher.
     */
    suspend fun generateFilmstripThumbnails(
        clip: VideoClip,
        count: Int = 6,
        maxCacheBudgetBytes: Long = 64L * 1024L * 1024L
    ): List<String> = withContext(Dispatchers.IO) {
        val mediaFile = File(clip.originalPath)
        if (!mediaFile.exists()) return@withContext emptyList()
        enforceDirectoryBudget(thumbCacheDir, maxCacheBudgetBytes)

        val clipThumbDir = File(thumbCacheDir, clip.id).apply { mkdirs() }
        val existing = (0 until count).map { File(clipThumbDir, "thumb_$it.jpg") }
        if (existing.all { it.exists() && it.length() > 0L }) {
            return@withContext existing.map { it.absolutePath }
        }

        val results = mutableListOf<String>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(mediaFile.absolutePath)
            val stepMs = max(1L, clip.durationMs / max(1, count))
            for (idx in 0 until count) {
                coroutineContext.ensureActive()
                val outFile = File(clipThumbDir, "thumb_$idx.jpg")
                val sampleMs = (idx * stepMs + stepMs / 2).coerceIn(0L, clip.durationMs)
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        sampleMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        160,
                        90
                    )
                } else {
                    retriever.getFrameAtTime(
                        sampleMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )?.let { downscaleAndRecycleSource(it, 160) }
                }
                if (bmp != null) {
                    FileOutputStream(outFile).use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 72, fos)
                    }
                    bmp.recycle()
                    results.add(outFile.absolutePath)
                }
            }
        } catch (_: Throwable) {
            // Return whatever thumbnails were successfully extracted
        } finally {
            runCatching { retriever.release() }
        }
        results
    }

    /**
     * Decodes audio PCM using Android MediaExtractor + MediaCodec in bounded chunks to build
     * real timeline waveform peaks and per-window loudness/clipping stats for the Quality Inspector.
     */
    suspend fun analyzeAudioWaveformAndWindows(
        mediaPath: String,
        targetBars: Int = 48,
        windowMs: Long = 500L
    ): DecodedAudioAnalysis? = withContext(Dispatchers.IO) {
        val file = File(mediaPath)
        if (!file.exists()) return@withContext null

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return@withContext null

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            extractor.selectTrack(audioTrackIndex)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val windows = mutableListOf<AudioPcmWindow>()
            var inputDone = false
            var outputDone = false
            var currentWindowStartMs = -1L
            var winPeak = 0f
            var winSumSq = 0.0
            var winSamples = 0
            var winClipped = 0

            // Cap decode scan to first 120 seconds for bounded memory/CPU responsiveness
            val maxAnalyzeDurationUs = 120_000_000L

            while (!outputDone) {
                coroutineContext.ensureActive()
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        val ptsUs = extractor.sampleTime
                        if (sampleSize < 0 || ptsUs > maxAnalyzeDurationUs) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val ptsMs = bufferInfo.presentationTimeUs / 1000L
                        if (currentWindowStartMs < 0L) currentWindowStartMs = ptsMs

                        val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val count = shortBuf.remaining()
                        for (i in 0 until count) {
                            val raw = shortBuf.get(i).toInt()
                            val norm = abs(raw) / 32768f
                            if (norm > winPeak) winPeak = norm
                            winSumSq += (norm * norm).toDouble()
                            if (abs(raw) >= 32400) winClipped++
                            winSamples++
                        }

                        if (ptsMs - currentWindowStartMs >= windowMs && winSamples > 0) {
                            val rms = sqrt(winSumSq / winSamples).toFloat().coerceIn(0f, 1f)
                            windows.add(
                                AudioPcmWindow(
                                    timestampMs = currentWindowStartMs,
                                    durationMs = (ptsMs - currentWindowStartMs).coerceAtLeast(windowMs),
                                    peakNormalized = winPeak.coerceIn(0f, 1f),
                                    rmsNormalized = rms,
                                    clippedSampleCount = winClipped,
                                    totalSamples = winSamples
                                )
                            )
                            currentWindowStartMs = ptsMs
                            winPeak = 0f
                            winSumSq = 0.0
                            winSamples = 0
                            winClipped = 0
                        }
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            if (winSamples > 0 && currentWindowStartMs >= 0L) {
                val rms = sqrt(winSumSq / winSamples).toFloat().coerceIn(0f, 1f)
                windows.add(
                    AudioPcmWindow(
                        timestampMs = currentWindowStartMs,
                        durationMs = windowMs,
                        peakNormalized = winPeak.coerceIn(0f, 1f),
                        rmsNormalized = rms,
                        clippedSampleCount = winClipped,
                        totalSamples = winSamples
                    )
                )
            }

            val bars = downsampleWaveformBars(windows.map { it.peakNormalized }, targetBars)
            DecodedAudioAnalysis(
                waveformBars = bars,
                windows = windows,
                sampleRate = sampleRate,
                channelCount = channels
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    fun decodeThumbnailBitmap(path: String): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun getThumbnailCacheBytes(): Long = directorySizeBytes(thumbCacheDir)

    fun clearThumbnailCache(): Long {
        val freed = directorySizeBytes(thumbCacheDir)
        thumbCacheDir.deleteRecursively()
        thumbCacheDir.mkdirs()
        return freed
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun isDecoderAvailable(mime: String): Boolean {
        return runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
        }.getOrDefault(true)
    }

    private fun downscaleAndRecycleSource(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth) return source
        val scale = maxWidth.toFloat() / source.width.toFloat()
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, maxWidth, targetH, true)
        if (scaled !== source) {
            source.recycle()
        }
        return scaled
    }

    companion object {
        fun downsampleWaveformBars(peaks: List<Float>, targetCount: Int): List<Float> {
            if (peaks.isEmpty() || targetCount <= 0) return emptyList()
            if (peaks.size <= targetCount) return peaks
            val step = peaks.size.toFloat() / targetCount.toFloat()
            return List(targetCount) { i ->
                val start = (i * step).toInt().coerceIn(0, peaks.lastIndex)
                val end = min(peaks.size, ((i + 1) * step).toInt().coerceAtLeast(start + 1))
                var maxPeak = 0f
                for (j in start until end) {
                    if (peaks[j] > maxPeak) maxPeak = peaks[j]
                }
                maxPeak.coerceIn(0f, 1f)
            }
        }

        fun directorySizeBytes(dir: File): Long {
            if (!dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }

        fun enforceDirectoryBudget(dir: File, maxBytes: Long) {
            if (!dir.exists()) return
            val files = dir.walkTopDown().filter { it.isFile }.sortedBy { it.lastModified() }.toList()
            var total = files.sumOf { it.length() }
            for (file in files) {
                if (total <= maxBytes) break
                val len = file.length()
                if (file.delete()) {
                    total -= len
                }
            }
        }
    }
}
