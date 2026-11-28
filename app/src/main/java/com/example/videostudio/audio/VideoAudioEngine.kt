package com.example.videostudio.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.videostudio.model.AudioPostSettings
import com.example.videostudio.model.AudioTrackRole
import com.example.videostudio.model.VideoAudioOverlay
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VoiceEffectPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Offline Audio Engine for PixelForge Video Studio:
 * 1. Audio track import (MP3/M4A/WAV via SAF)
 * 2. Live on-device Voiceover Recorder (AAC .m4a via MediaRecorder)
 * 3. Offline PCM Audio Mixer & DSP Cleanup (Noise Reduction, Voice Clarity, Fade In/Out, Loudness Normalization)
 */
class VideoAudioEngine(private val context: Context) {

    private val audioDir = File(context.filesDir, "videostudio/audio").apply { mkdirs() }
    private var recorder: MediaRecorder? = null
    private var activeRecordingFile: File? = null
    private var recordingStartedAtMs: Long = 0L

    suspend fun importAudioUri(uri: Uri, role: AudioTrackRole = AudioTrackRole.MUSIC): Result<VideoAudioOverlay> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveDisplayName(uri) ?: "audio_${System.currentTimeMillis()}.m4a"
                val ext = displayName.substringAfterLast('.', "m4a").lowercase().take(5)
                val dest = File(audioDir, "${UUID.randomUUID()}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                } ?: error("Cannot read selected audio file.")

                val durationMs = probeAudioDurationMs(dest).coerceAtLeast(500L)
                VideoAudioOverlay(
                    displayName = displayName,
                    filePath = dest.absolutePath,
                    role = role,
                    startTimelineMs = 0L,
                    durationMs = durationMs,
                    volume = if (role == AudioTrackRole.MUSIC) 0.55f else 1.0f
                )
            }
        }

    fun startVoiceoverRecording(): Result<File> = runCatching {
        stopAndDiscardVoiceover()
        val outFile = File(audioDir, "voiceover_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioSamplingRate(44_100)
        mr.setAudioEncodingBitRate(128_000)
        mr.setOutputFile(outFile.absolutePath)
        mr.prepare()
        mr.start()

        recorder = mr
        activeRecordingFile = outFile
        recordingStartedAtMs = System.currentTimeMillis()
        outFile
    }

    fun readMicLevelNormalized(): Float {
        val mr = recorder ?: return 0f
        return runCatching { (mr.maxAmplitude / 28000f).coerceIn(0f, 1f) }.getOrDefault(0f)
    }

    fun stopVoiceoverRecording(startTimelineMs: Long): Result<VideoAudioOverlay> = runCatching {
        val mr = recorder ?: error("No active recording.")
        val file = activeRecordingFile ?: error("Recording file unavailable.")
        val elapsed = (System.currentTimeMillis() - recordingStartedAtMs).coerceAtLeast(400L)
        runCatching { mr.stop() }
        runCatching { mr.release() }
        recorder = null
        activeRecordingFile = null

        val probedDur = probeAudioDurationMs(file)
        val durationMs = if (probedDur > 200L) probedDur else elapsed
        VideoAudioOverlay(
            displayName = "Voiceover ${file.name.takeLast(8).removeSuffix(".m4a")}",
            filePath = file.absolutePath,
            role = AudioTrackRole.VOICEOVER,
            startTimelineMs = startTimelineMs.coerceAtLeast(0L),
            durationMs = durationMs,
            volume = 1.0f,
            fadeInMs = 150L,
            fadeOutMs = 200L
        )
    }

    fun stopAndDiscardVoiceover() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        activeRecordingFile?.delete()
        activeRecordingFile = null
    }

    private fun probeAudioDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    companion object {
        const val MIX_SAMPLE_RATE = 44_100
        const val MIX_CHANNELS = 2

        /**
         * Decodes an audio or video file's audio track into 44.1kHz Stereo FloatArray [-1..1]
         * within [trimStartMs..trimEndMs], resampled with optional speed scaling.
         */
        suspend fun decodeAudioToStereoFloat(
            mediaPath: String,
            trimStartMs: Long,
            trimEndMs: Long,
            speed: Float = 1f,
            maxOutputSeconds: Int = 180
        ): FloatArray? = withContext(Dispatchers.IO) {
            val file = File(mediaPath)
            if (!file.exists()) return@withContext null

            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            try {
                extractor.setDataSource(file.absolutePath)
                var audioTrack = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val tf = extractor.getTrackFormat(i)
                    val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        audioTrack = i
                        format = tf
                        break
                    }
                }
                if (audioTrack < 0 || format == null) return@withContext null
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
                val srcSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                val srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)

                extractor.selectTrack(audioTrack)
                val startUs = trimStartMs.coerceAtLeast(0L) * 1000L
                val endUs = trimEndMs.coerceAtLeast(trimStartMs + 100L) * 1000L
                if (startUs > 0L) {
                    extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                }

                decoder = MediaCodec.createDecoderByType(mime)
                decoder.configure(format, null, null, 0)
                decoder.start()

                val safeSpeed = speed.coerceIn(0.25f, 4f)
                val expectedOutFrames = (((endUs - startUs) / 1_000_000.0) / safeSpeed * MIX_SAMPLE_RATE)
                    .roundToInt()
                    .coerceIn(1, maxOutputSeconds * MIX_SAMPLE_RATE)
                val rawStereo = ArrayList<Float>(min(expectedOutFrames * 2, 4_000_000))

                val info = MediaCodec.BufferInfo()
                var inDone = false
                var outDone = false
                var eosPolls = 0
                val resampleStep = (srcSampleRate.toDouble() * safeSpeed) / MIX_SAMPLE_RATE.toDouble()
                var srcCursor = 0.0

                while (!outDone) {
                    coroutineContext.ensureActive()
                    if (!inDone) {
                        val inIdx = decoder.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val buf = decoder.getInputBuffer(inIdx)
                            val size = if (buf != null) extractor.readSampleData(buf, 0) else -1
                            val pts = extractor.sampleTime
                            if (size < 0 || pts > endUs + 250_000L) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, size, pts, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(info, 10_000L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inDone) {
                        eosPolls++
                        if (eosPolls > 120) outDone = true
                    } else if (outIdx >= 0) {
                        eosPolls = 0
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && info.presentationTimeUs >= startUs - 50_000L) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val sampleCount = shortBuf.remaining()
                            val frameCount = sampleCount / srcChannels

                            while (srcCursor < frameCount && rawStereo.size < expectedOutFrames * 2) {
                                val fIdx = srcCursor.toInt().coerceIn(0, frameCount - 1)
                                val l = shortBuf.get(fIdx * srcChannels) / 32768f
                                val r = if (srcChannels == 2) shortBuf.get(fIdx * srcChannels + 1) / 32768f else l
                                rawStereo.add(l)
                                rawStereo.add(r)
                                srcCursor += resampleStep
                            }
                            srcCursor -= frameCount
                            if (srcCursor < 0.0) srcCursor = 0.0
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                            rawStereo.size >= expectedOutFrames * 2
                        ) {
                            outDone = true
                        }
                    }
                }

                FloatArray(rawStereo.size) { rawStereo[it] }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { decoder?.stop() }
                runCatching { decoder?.release() }
                runCatching { extractor.release() }
            }
        }

        /**
         * Builds the full timeline stereo PCM master mix from all video clips + music/voiceover overlays,
         * then applies fade-in/out, Noise Reduction, Voice Clarity, and Loudness Normalization.
         */
        suspend fun buildMasterTimelinePcm(project: VideoProject): FloatArray? = withContext(Dispatchers.Default) {
            val totalDurationMs = project.totalDurationMs.coerceIn(100L, 180_000L)
            val totalFrames = ((totalDurationMs / 1000.0) * MIX_SAMPLE_RATE).roundToInt().coerceAtLeast(1)
            val hasAnyAudio = project.clips.any { it.hasAudio && !it.isMuted } ||
                project.audioOverlays.any { !it.isMuted && File(it.filePath).exists() }
            if (!hasAnyAudio) return@withContext null

            val mix = FloatArray(totalFrames * MIX_CHANNELS)

            // 1. Mix video clip audio tracks
            var cursorMs = 0L
            for (clip in project.clips) {
                coroutineContext.ensureActive()
                if (clip.hasAudio && !clip.isMuted && File(clip.originalPath).exists()) {
                    val clipPcm = decodeAudioToStereoFloat(
                        mediaPath = clip.originalPath,
                        trimStartMs = clip.trimStartMs,
                        trimEndMs = clip.trimEndMs,
                        speed = clip.safeSpeed
                    )
                    if (clipPcm != null) {
                        if (clip.isReversed) {
                            reverseStereoFramesInPlace(clipPcm)
                        }
                        val gain = 10.0.pow(clip.audioGainDb / 20.0).toFloat()
                        mixIntoMaster(
                            master = mix,
                            source = clipPcm,
                            startFrame = ((cursorMs / 1000.0) * MIX_SAMPLE_RATE).roundToInt(),
                            volume = gain,
                            fadeInFrames = 440,
                            fadeOutFrames = 440
                        )
                    }
                }
                cursorMs += clip.effectiveDurationMs
            }

            // 2. Mix Music & Voiceover overlays with volume & fade envelopes
            for (track in project.audioOverlays) {
                coroutineContext.ensureActive()
                if (track.isMuted || !File(track.filePath).exists()) continue
                val trackPcm = decodeAudioToStereoFloat(
                    mediaPath = track.filePath,
                    trimStartMs = 0L,
                    trimEndMs = track.durationMs,
                    speed = 1f
                ) ?: continue
                mixIntoMaster(
                    master = mix,
                    source = trackPcm,
                    startFrame = ((track.startTimelineMs / 1000.0) * MIX_SAMPLE_RATE).roundToInt(),
                    volume = track.volume.coerceIn(0f, 1.5f),
                    fadeInFrames = ((track.fadeInMs / 1000.0) * MIX_SAMPLE_RATE).roundToInt(),
                    fadeOutFrames = ((track.fadeOutMs / 1000.0) * MIX_SAMPLE_RATE).roundToInt()
                )
            }

            // 3. Apply Offline Audio Cleanup DSP (Noise Reduction, Voice Clarity, Voice FX, Auto Normalization + Soft Limiter)
            applyOfflineAudioDsp(mix, project.audioPostSettings)
            mix
        }

        private fun reverseStereoFramesInPlace(stereoPcm: FloatArray) {
            val frames = stereoPcm.size / MIX_CHANNELS
            for (f in 0 until frames / 2) {
                val mirror = frames - 1 - f
                val i1 = f * 2
                val i2 = mirror * 2
                val tmpL = stereoPcm[i1]
                val tmpR = stereoPcm[i1 + 1]
                stereoPcm[i1] = stereoPcm[i2]
                stereoPcm[i1 + 1] = stereoPcm[i2 + 1]
                stereoPcm[i2] = tmpL
                stereoPcm[i2 + 1] = tmpR
            }
        }

        /**
         * Pure DSP pipeline (unit-testable on JVM):
         * - Adaptive soft-knee noise gate/expander for room hiss reduction
         * - 1-pole high-pass + vocal presence shelf for Voice Clarity
         * - Creative Voice Changer FX (Studio Warm, Chipmunk, Deep Bass, Robot Echo)
         * - RMS Loudness Normalization + hyperbolic tangent soft limiter preventing digital clipping
         */
        fun applyOfflineAudioDsp(stereoPcm: FloatArray, settings: AudioPostSettings) {
            if (stereoPcm.isEmpty()) return

            // A. Noise Reduction (smooth block-RMS downward expander)
            if (settings.noiseReduction > 0.01f) {
                val threshold = 0.008f + settings.noiseReduction * 0.042f
                val maxAttenuation = 1f - settings.noiseReduction * 0.85f
                val blockSamples = 882 // ~10ms stereo
                var smoothedGain = 1f
                var i = 0
                while (i < stereoPcm.size) {
                    val end = min(stereoPcm.size, i + blockSamples)
                    var sumSq = 0.0
                    for (j in i until end) {
                        val s = stereoPcm[j]
                        sumSq += (s * s).toDouble()
                    }
                    val rms = sqrt(sumSq / (end - i).coerceAtLeast(1)).toFloat()
                    val targetGain = if (rms < threshold) {
                        val ratio = (rms / threshold).coerceIn(0f, 1f)
                        maxAttenuation + (1f - maxAttenuation) * (ratio * ratio)
                    } else 1f

                    for (j in i until end) {
                        smoothedGain += (targetGain - smoothedGain) * 0.05f
                        stereoPcm[j] *= smoothedGain
                    }
                    i = end
                }
            }

            // B. Voice Clarity (100Hz High-Pass Rumble Filter + Mild Presence Emphasis)
            if (settings.voiceClarity > 0.01f) {
                val amount = settings.voiceClarity.coerceIn(0f, 1f)
                val hpAlpha = 0.985f // ~105Hz cutoff at 44.1kHz
                var prevInL = 0f
                var prevOutL = 0f
                var prevInR = 0f
                var prevOutR = 0f
                var idx = 0
                while (idx + 1 < stereoPcm.size) {
                    val inL = stereoPcm[idx]
                    val inR = stereoPcm[idx + 1]
                    val hpL = hpAlpha * (prevOutL + inL - prevInL)
                    val hpR = hpAlpha * (prevOutR + inR - prevInR)
                    prevInL = inL
                    prevOutL = hpL
                    prevInR = inR
                    prevOutR = hpR
                    // Blend clean HPF + subtle upper-mid crispness
                    val presenceL = hpL + (hpL - inL * 0.35f) * (0.28f * amount)
                    val presenceR = hpR + (hpR - inR * 0.35f) * (0.28f * amount)
                    stereoPcm[idx] = inL * (1f - amount) + presenceL * amount
                    stereoPcm[idx + 1] = inR * (1f - amount) + presenceR * amount
                    idx += 2
                }
            }

            // C. Creative Voice Effect Presets (KineMaster / Filmora Voice Changer)
            when (settings.voiceEffect) {
                VoiceEffectPreset.NORMAL -> Unit
                VoiceEffectPreset.PODCAST_WARM -> {
                    // Low-shelf broadcast warmth + gentle compression sheen
                    var lpL = 0f
                    var lpR = 0f
                    var idx = 0
                    while (idx + 1 < stereoPcm.size) {
                        lpL += (stereoPcm[idx] - lpL) * 0.08f
                        lpR += (stereoPcm[idx + 1] - lpR) * 0.08f
                        stereoPcm[idx] = stereoPcm[idx] * 0.92f + lpL * 0.34f
                        stereoPcm[idx + 1] = stereoPcm[idx + 1] * 0.92f + lpR * 0.34f
                        idx += 2
                    }
                }
                VoiceEffectPreset.CHIPMUNK -> {
                    applyGranularPitchShift(stereoPcm, pitchFactor = 1.38f)
                }
                VoiceEffectPreset.DEEP_VOICE -> {
                    applyGranularPitchShift(stereoPcm, pitchFactor = 0.76f)
                }
                VoiceEffectPreset.ROBOT_ECHO -> {
                    // Comb-filter metallic ring + 140ms studio echo feedback
                    val delaySamples = (MIX_SAMPLE_RATE * 0.140f).roundToInt() * MIX_CHANNELS
                    val ringDelay = (MIX_SAMPLE_RATE * 0.012f).roundToInt() * MIX_CHANNELS
                    for (i in stereoPcm.indices) {
                        var v = stereoPcm[i]
                        if (i >= ringDelay) v += stereoPcm[i - ringDelay] * 0.32f
                        if (i >= delaySamples) v += stereoPcm[i - delaySamples] * 0.38f
                        stereoPcm[i] = v * 0.78f
                    }
                }
            }

            // D. Auto Loudness Normalization (-14 LUFS approx RMS target ~0.18)
            var normGain = 1f
            if (settings.autoNormalize) {
                var sumSq = 0.0
                for (s in stereoPcm) sumSq += (s * s).toDouble()
                val rms = sqrt(sumSq / stereoPcm.size).toFloat()
                if (rms > 0.002f) {
                    normGain = (0.18f / rms).coerceIn(0.35f, 3.5f)
                }
            }

            // E. True-Peak Soft Limiter (guarantees zero harsh digital clipping)
            for (i in stereoPcm.indices) {
                val scaled = stereoPcm[i] * normGain
                stereoPcm[i] = if (abs(scaled) > 0.92f) {
                    tanh(scaled.toDouble()).toFloat() * 0.96f
                } else {
                    scaled
                }
            }
        }

        private fun applyGranularPitchShift(stereoPcm: FloatArray, pitchFactor: Float) {
            val totalFrames = stereoPcm.size / MIX_CHANNELS
            if (totalFrames < 64) return
            val src = stereoPcm.copyOf()
            val grainFrames = 1764 // ~40ms Hann-windowed grain so duration stays 100% locked
            val hop = grainFrames / 2
            stereoPcm.fill(0f)

            var outStart = 0
            while (outStart < totalFrames) {
                val len = min(grainFrames, totalFrames - outStart)
                for (k in 0 until len) {
                    val window = 0.5f * (1f - kotlin.math.cos(2.0 * kotlin.math.PI * k / grainFrames).toFloat())
                    val srcFrame = (outStart + (k * pitchFactor).toInt()).coerceIn(0, totalFrames - 1)
                    val dstIdx = (outStart + k) * 2
                    val srcIdx = srcFrame * 2
                    stereoPcm[dstIdx] += src[srcIdx] * window
                    stereoPcm[dstIdx + 1] += src[srcIdx + 1] * window
                }
                outStart += hop
            }
        }

        fun mixIntoMaster(
            master: FloatArray,
            source: FloatArray,
            startFrame: Int,
            volume: Float,
            fadeInFrames: Int,
            fadeOutFrames: Int
        ) {
            val srcFrames = source.size / MIX_CHANNELS
            val masterFrames = master.size / MIX_CHANNELS
            for (f in 0 until srcFrames) {
                val dstF = startFrame + f
                if (dstF < 0 || dstF >= masterFrames) continue
                var env = volume
                if (fadeInFrames > 0 && f < fadeInFrames) {
                    env *= f.toFloat() / fadeInFrames.toFloat()
                }
                val rem = srcFrames - 1 - f
                if (fadeOutFrames > 0 && rem < fadeOutFrames) {
                    env *= rem.toFloat() / fadeOutFrames.toFloat()
                }
                val dstIdx = dstF * MIX_CHANNELS
                val srcIdx = f * MIX_CHANNELS
                master[dstIdx] += source[srcIdx] * env
                master[dstIdx + 1] += source[srcIdx + 1] * env
            }
        }

        /**
         * Encodes stereo FloatArray PCM to AAC-LC and writes directly into an already-started MediaMuxer.
         */
        suspend fun encodePcmToAacTrack(
            stereoPcm: FloatArray,
            muxer: MediaMuxer,
            audioTrackIndexProvider: (MediaFormat) -> Int,
            isMuxerReady: () -> Boolean
        ) = withContext(Dispatchers.Default) {
            val format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                MIX_SAMPLE_RATE,
                MIX_CHANNELS
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder.start()

                val info = MediaCodec.BufferInfo()
                var sampleCursor = 0
                var framesSubmitted = 0L
                var inputDone = false
                var outputDone = false
                var eosPolls = 0
                var muxTrackIdx = -1

                while (!outputDone) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)
                            if (sampleCursor >= stereoPcm.size || inBuf == null) {
                                encoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                inBuf.clear()
                                val maxShorts = inBuf.remaining() / 2
                                val count = min(maxShorts, stereoPcm.size - sampleCursor)
                                val shortBuf = inBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                for (k in 0 until count) {
                                    val clamped = stereoPcm[sampleCursor + k].coerceIn(-1f, 1f)
                                    shortBuf.put((clamped * 32767f).roundToInt().toShort())
                                }
                                val ptsUs = (framesSubmitted * 1_000_000L) / MIX_SAMPLE_RATE
                                encoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                                sampleCursor += count
                                framesSubmitted += (count / MIX_CHANNELS)
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(info, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (inputDone) {
                                eosPolls++
                                if (eosPolls > 150) outputDone = true
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            muxTrackIdx = audioTrackIndexProvider(encoder.outputFormat)
                        }
                        outIdx >= 0 -> {
                            eosPolls = 0
                            val outBuf = encoder.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0 &&
                                (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                isMuxerReady() && muxTrackIdx >= 0
                            ) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer.writeSampleData(muxTrackIdx, outBuf, info)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
            }
        }
    }
}
