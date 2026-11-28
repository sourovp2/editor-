package com.example

import com.example.videostudio.audio.VideoAudioEngine
import com.example.videostudio.export.VideoTimelineExporter
import com.example.videostudio.inspector.FrameLumaMetrics
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.media.AudioPcmWindow
import com.example.videostudio.model.AudioPostSettings
import com.example.videostudio.model.AudioTrackRole
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.ExportBitratePreset
import com.example.videostudio.model.ExportProfile
import com.example.videostudio.model.OverlayCornerShape
import com.example.videostudio.model.OverlayLayerKind
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.ProxyResolution
import com.example.videostudio.model.QualityIssueType
import com.example.videostudio.model.QualityRepairKind
import com.example.videostudio.model.RamPerformanceTier
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.TextAnimationType
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoAudioOverlay
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoOverlayLayer
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.model.VideoVisualEffect
import com.example.videostudio.model.VoiceEffectPreset
import com.example.videostudio.proxy.SmartProxyPerformanceEngine
import com.example.videostudio.render.VideoFrameCompositor
import com.example.videostudio.storage.VideoProjectStore
import com.example.videostudio.ui.VideoStudioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class VideoStudioPhase1Test {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun qualityInspector_detectsBlackOverUnderFrozenAndFlickerFrames() {
        val w = 16
        val h = 12
        val blackPixels = IntArray(w * h) { 0xFF020202.toInt() }
        val whitePixels = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        val darkPixels = IntArray(w * h) { 0xFF141414.toInt() }
        val midPixels = IntArray(w * h) { 0xFF808080.toInt() }

        val blackMetrics = SmartVideoQualityInspector.computeFrameLumaMetrics(0L, blackPixels, w, h)
        val overMetrics = SmartVideoQualityInspector.computeFrameLumaMetrics(500L, whitePixels, w, h)
        val underMetrics = SmartVideoQualityInspector.computeFrameLumaMetrics(1000L, darkPixels, w, h)

        val basicIssues = SmartVideoQualityInspector.analyzeFrameSequence(
            clipId = "c1",
            clipName = "shot.mp4",
            clipTrimStartMs = 0L,
            clipTimelineStartMs = 0L,
            frames = listOf(blackMetrics, overMetrics, underMetrics)
        )
        assertTrue(basicIssues.any { it.type == QualityIssueType.BLACK_FRAME && it.repairKind == QualityRepairKind.TRIM_LEADING_ISSUE })
        assertTrue(basicIssues.any { it.type == QualityIssueType.OVEREXPOSURE })
        assertTrue(basicIssues.any { it.type == QualityIssueType.UNDEREXPOSURE })

        // Frozen frames (3 identical mid-luma frames)
        val frozenFrames = listOf(
            SmartVideoQualityInspector.computeFrameLumaMetrics(0L, midPixels, w, h),
            SmartVideoQualityInspector.computeFrameLumaMetrics(500L, midPixels, w, h),
            SmartVideoQualityInspector.computeFrameLumaMetrics(1000L, midPixels, w, h)
        )
        val frozenIssues = SmartVideoQualityInspector.analyzeFrameSequence("c2", "freeze.mp4", 0L, 0L, frozenFrames)
        assertTrue(frozenIssues.any { it.type == QualityIssueType.FROZEN_FRAME })

        // Flicker (rapid alternating luma swings > 12%)
        val flickerFrames = listOf(
            FrameLumaMetrics(0L, 0.30f, 0f, 0f, FloatArray(48) { 0.30f }),
            FrameLumaMetrics(300L, 0.65f, 0f, 0f, FloatArray(48) { 0.65f }),
            FrameLumaMetrics(600L, 0.28f, 0f, 0f, FloatArray(48) { 0.28f }),
            FrameLumaMetrics(900L, 0.68f, 0f, 0f, FloatArray(48) { 0.68f })
        )
        val flickerIssues = SmartVideoQualityInspector.analyzeFrameSequence("c3", "led.mp4", 0L, 0L, flickerFrames)
        assertTrue(flickerIssues.any { it.type == QualityIssueType.FLICKER })
    }

    @Test
    fun qualityInspector_detectsAudioClippingAndSustainedSilence() {
        val windows = listOf(
            AudioPcmWindow(0L, 600L, peakNormalized = 0.002f, rmsNormalized = 0.001f, clippedSampleCount = 0, totalSamples = 1000),
            AudioPcmWindow(600L, 600L, peakNormalized = 0.003f, rmsNormalized = 0.002f, clippedSampleCount = 0, totalSamples = 1000),
            AudioPcmWindow(1200L, 600L, peakNormalized = 0.002f, rmsNormalized = 0.001f, clippedSampleCount = 0, totalSamples = 1000),
            AudioPcmWindow(1800L, 600L, peakNormalized = 0.995f, rmsNormalized = 0.62f, clippedSampleCount = 42, totalSamples = 1000)
        )
        val issues = SmartVideoQualityInspector.analyzeAudioWindows(
            clipId = "a1",
            clipName = "dialogue.mp4",
            clipTrimStartMs = 0L,
            clipTrimEndMs = 2400L,
            clipTimelineStartMs = 0L,
            gainDb = 0f,
            windows = windows
        )
        assertTrue(issues.any { it.type == QualityIssueType.AUDIO_CLIPPING && it.repairKind == QualityRepairKind.REDUCE_AUDIO_GAIN })
        assertTrue(issues.any { it.type == QualityIssueType.AUDIO_SILENCE && it.repairKind == QualityRepairKind.TRIM_LEADING_ISSUE })
    }

    @Test
    fun qualityInspector_detectsMissingMediaCodecAspectResolutionAndExportMismatches() {
        val realFile = tempFolder.newFile("clip1.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val clip1 = VideoClip(
            id = "c1",
            displayName = "clip1.mp4",
            originalPath = realFile.absolutePath,
            durationMs = 4000L,
            width = 1280,
            height = 720,
            mediaAvailable = true,
            codecSupported = true
        )
        val clip2 = VideoClip(
            id = "c2",
            displayName = "vertical_missing.mp4",
            originalPath = File(tempFolder.root, "does_not_exist.mp4").absolutePath,
            proxyPath = realFile.absolutePath,
            proxyResolution = ProxyResolution.P360,
            durationMs = 3000L,
            width = 1080,
            height = 1920,
            mediaAvailable = false,
            codecSupported = false
        )
        val project = VideoProject(
            name = "Mismatch Project",
            targetAspectRatio = TargetAspectRatio.RATIO_16_9,
            exportProfile = ExportProfile.UHD_4K,
            useProxyForExport = true,
            clips = listOf(clip1, clip2)
        )

        val issues = SmartVideoQualityInspector.evaluateProjectAndClipMetadata(project)
        assertTrue(issues.any { it.type == QualityIssueType.MISSING_MEDIA })
        assertTrue(issues.any { it.type == QualityIssueType.UNSUPPORTED_CODEC })
        assertTrue(issues.any { it.type == QualityIssueType.ASPECT_RATIO_MISMATCH })
        assertTrue(issues.any { it.type == QualityIssueType.RESOLUTION_MISMATCH })
        assertTrue(issues.any { it.type == QualityIssueType.EXPORT_SETTING_MISMATCH })
    }

    @Test
    fun proxyEngine_ramTiersDimensionsAndOriginalLinking() {
        assertEquals(RamPerformanceTier.TIER_4GB, SmartProxyPerformanceEngine.classifyRamTier(3_800L))
        assertEquals(RamPerformanceTier.TIER_6GB, SmartProxyPerformanceEngine.classifyRamTier(6_000L))
        assertEquals(RamPerformanceTier.TIER_8GB, SmartProxyPerformanceEngine.classifyRamTier(8_192L))
        assertEquals(RamPerformanceTier.TIER_12GB_PLUS, SmartProxyPerformanceEngine.classifyRamTier(12_288L))

        val (wLandscape, hLandscape) = SmartProxyPerformanceEngine.computeProxyDimensions(3840, 2160, 540)
        assertEquals(960, wLandscape)
        assertEquals(540, hLandscape)
        assertEquals(0, wLandscape % 2)
        assertEquals(0, hLandscape % 2)

        val (wPortrait, hPortrait) = SmartProxyPerformanceEngine.computeProxyDimensions(1080, 1920, 360)
        assertEquals(360, wPortrait)
        assertEquals(640, hPortrait)

        val clip = VideoClip(
            displayName = "4k.mp4",
            originalPath = "/orig/4k.mp4",
            proxyPath = "/cache/4k_540p.mp4",
            proxyResolution = ProxyResolution.P540,
            durationMs = 5000L,
            width = 3840,
            height = 2160
        )
        assertEquals("/cache/4k_540p.mp4", clip.activePlaybackPath(preferProxy = true))
        assertEquals("/orig/4k.mp4", clip.activePlaybackPath(preferProxy = false))
        assertFalse(VideoProject().useProxyForExport)
    }

    @Test
    fun projectStore_savesLoadsRecoversAndResolvesTimelinePlayhead() {
        val storeRoot = tempFolder.newFolder("videostudio_store")
        val mediaFile = tempFolder.newFile("sample.mp4").apply { writeBytes(byteArrayOf(9, 8, 7)) }
        val store = VideoProjectStore(storeRoot)

        val clipA = VideoClip(
            id = "a",
            displayName = "Intro.mp4",
            originalPath = mediaFile.absolutePath,
            durationMs = 5000L,
            trimStartMs = 500L,
            trimEndMs = 3500L,
            width = 1920,
            height = 1080,
            hasAudio = true,
            waveformPeaks = listOf(0.2f, 0.8f, 0.4f)
        )
        val clipB = VideoClip(
            id = "b",
            displayName = "Main.mp4",
            originalPath = mediaFile.absolutePath,
            durationMs = 4000L,
            width = 1920,
            height = 1080
        )
        val project = VideoProject(
            id = "proj_01",
            name = "Offline Reel",
            clips = listOf(clipA, clipB)
        )

        store.saveProject(project)
        val listed = store.listProjects()
        assertEquals(1, listed.size)
        assertEquals("Offline Reel", listed.first().name)
        assertEquals(7000L, listed.first().totalDurationMs)

        val loaded = store.loadProject("proj_01")
        assertNotNull(loaded)
        assertEquals(2, loaded!!.clips.size)
        assertEquals(500L, loaded.clips[0].trimStartMs)
        assertEquals(3500L, loaded.clips[0].trimEndMs)

        // Playhead resolution across trimmed clips
        val at1s = VideoStudioViewModel.resolveClipAtTimelineMs(loaded, 1000L)
        assertEquals("a", at1s?.first?.id)
        assertEquals(1500L, at1s?.second)

        val at4s = VideoStudioViewModel.resolveClipAtTimelineMs(loaded, 4000L)
        assertEquals("b", at4s?.first?.id)
        assertEquals(1000L, at4s?.second)

        // Crash recovery snapshot roundtrip
        store.saveRecoverySnapshot(loaded)
        assertNotNull(store.loadRecoverySnapshot())
        store.clearRecoverySnapshot()
        assertNull(store.loadRecoverySnapshot())
    }

    @Test
    fun customExportFolderManager_formatsPathsAndSanitizesFilenames() {
        assertEquals(
            "Internal Storage/Documents/MyStudio",
            com.example.storage.CustomExportFolderManager.formatRawDocumentId("primary:Documents/MyStudio")
        )
        assertEquals(
            "Documents/Exports",
            com.example.storage.CustomExportFolderManager.formatRawDocumentId("home:Exports")
        )
        assertEquals(
            "report_2026_final.pdf",
            com.example.storage.CustomExportFolderManager.sanitizeFileName("report:2026/final.pdf")
        )
    }

    @Test
    fun speedAdjustedTimeline_computesDurationAndPlayheadOffsetAccurately() {
        val fastClip = VideoClip(
            id = "fast",
            displayName = "Fast.mp4",
            originalPath = "/tmp/fast.mp4",
            durationMs = 4000L,
            trimStartMs = 0L,
            trimEndMs = 4000L,
            speed = 2.0f,
            width = 1920,
            height = 1080
        )
        val slowClip = VideoClip(
            id = "slow",
            displayName = "Slow.mp4",
            originalPath = "/tmp/slow.mp4",
            durationMs = 2000L,
            trimStartMs = 0L,
            trimEndMs = 2000L,
            speed = 0.5f,
            width = 1920,
            height = 1080
        )
        assertEquals(2000L, fastClip.effectiveDurationMs)
        assertEquals(4000L, slowClip.effectiveDurationMs)

        val project = VideoProject(clips = listOf(fastClip, slowClip))
        assertEquals(6000L, project.totalDurationMs)

        val midFast = VideoStudioViewModel.resolveClipAtTimelineMs(project, 1000L)
        assertEquals("fast", midFast?.first?.id)
        assertEquals(2000L, midFast?.second)

        val midSlow = VideoStudioViewModel.resolveClipAtTimelineMs(project, 4000L)
        assertEquals("slow", midSlow?.first?.id)
        assertEquals(1000L, midSlow?.second)
    }

    @Test
    fun colorGradingMatrix_matchesIdentityAndModifiesPresets() {
        val identity = VideoFrameCompositor.buildComposeColorMatrixValues(VideoColorGrade())
        assertEquals(20, identity.size)
        assertEquals(1f, identity[0], 0.001f)
        assertEquals(1f, identity[6], 0.001f)
        assertEquals(1f, identity[12], 0.001f)

        val warm = VideoFrameCompositor.buildComposeColorMatrixValues(
            VideoColorGrade(preset = VideoFilterPreset.WARM_SUNSET, temperature = 0.6f)
        )
        assertTrue(warm[0] > warm[12]) // Warm increases red scale relative to blue

        val noir = VideoFrameCompositor.buildComposeColorMatrixValues(
            VideoColorGrade(preset = VideoFilterPreset.NOIR_BW)
        )
        // Noir converts RGB to equal luminance coefficients across R/G/B rows
        assertEquals(noir[0], noir[5], 0.001f)
        assertEquals(noir[1], noir[6], 0.001f)
    }

    @Test
    fun audioEngineDsp_reducesNoiseNormalizesLoudnessAndPreventsClipping() {
        // 1. Noise Reduction attenuates low-level background hiss
        val hiss = FloatArray(4410) { idx -> (sin(idx * 0.1) * 0.005).toFloat() }
        val beforeRms = sqrt(hiss.map { it * it }.average()).toFloat()
        VideoAudioEngine.applyOfflineAudioDsp(hiss, AudioPostSettings(noiseReduction = 0.9f))
        val afterRms = sqrt(hiss.map { it * it }.average()).toFloat()
        assertTrue("Expected noise reduction to lower hiss RMS ($afterRms < $beforeRms)", afterRms < beforeRms * 0.5f)

        // 2. Auto Loudness Normalization boosts quiet signal and soft limiter caps peaks <= 1.0
        val quietTone = FloatArray(4410) { idx -> (sin(idx * 0.05) * 0.05).toFloat() }
        VideoAudioEngine.applyOfflineAudioDsp(quietTone, AudioPostSettings(autoNormalize = true))
        val normRms = sqrt(quietTone.map { it * it }.average()).toFloat()
        assertTrue("Expected auto-normalize to lift quiet RMS ($normRms > 0.10)", normRms > 0.10f)
        assertTrue(quietTone.all { abs(it) <= 1.0f })

        // 3. Mix envelope fades smoothly at start/end
        val master = FloatArray(200)
        val source = FloatArray(200) { 1f }
        VideoAudioEngine.mixIntoMaster(master, source, startFrame = 0, volume = 0.8f, fadeInFrames = 10, fadeOutFrames = 10)
        assertEquals(0f, master[0], 0.001f)
        assertEquals(0.8f, master[100], 0.001f)
        assertEquals(0f, master[198], 0.001f)
    }

    @Test
    fun universalExporter_computesMacroblockAlignedDimensionsForAllRatios() {
        val (w16, h16) = VideoTimelineExporter.computeExportDimensions(
            TargetAspectRatio.RATIO_16_9,
            ExportProfile.FHD_1080P,
            emptyList()
        )
        assertEquals(0, w16 % 16)
        assertEquals(0, h16 % 16)
        assertTrue(w16 > h16)

        val (w9, h9) = VideoTimelineExporter.computeExportDimensions(
            TargetAspectRatio.RATIO_9_16,
            ExportProfile.HD_720P,
            emptyList()
        )
        assertEquals(0, w9 % 16)
        assertEquals(0, h9 % 16)
        assertTrue(h9 > w9)

        val (w1, h1) = VideoTimelineExporter.computeExportDimensions(
            TargetAspectRatio.RATIO_1_1,
            ExportProfile.HD_720P,
            emptyList()
        )
        assertEquals(w1, h1)
        assertEquals(0, w1 % 16)
    }

    @Test
    fun projectStoreV2_persistsCreativeEffectsUnicodeTextAudioAndDsp() {
        val storeRoot = tempFolder.newFolder("videostudio_store_v2")
        val mediaFile = tempFolder.newFile("clip_v2.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val audioFile = tempFolder.newFile("bgm.m4a").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val store = VideoProjectStore(storeRoot)

        val project = VideoProject(
            id = "proj_v2",
            name = "Reels Bangla Edit",
            targetAspectRatio = TargetAspectRatio.RATIO_9_16,
            canvasFitMode = CanvasFitMode.BLUR_BACKGROUND,
            exportBitrate = ExportBitratePreset.STUDIO_14M,
            universalReencodeExport = true,
            clips = listOf(
                VideoClip(
                    id = "c1",
                    displayName = "Intro.mp4",
                    originalPath = mediaFile.absolutePath,
                    durationMs = 6000L,
                    width = 1920,
                    height = 1080,
                    extraRotationDegrees = 90,
                    flipHorizontal = true,
                    speed = 1.5f,
                    transitionOut = VideoTransitionType.CROSSFADE,
                    transitionDurationMs = 700L,
                    colorGrade = VideoColorGrade(
                        preset = VideoFilterPreset.CINEMATIC,
                        brightness = 0.1f,
                        contrast = 1.15f,
                        saturation = 1.2f,
                        temperature = 0.25f
                    )
                )
            ),
            textOverlays = listOf(
                VideoTextOverlay(
                    id = "t1",
                    text = "নতুন ভিডিও এডিট!",
                    style = TextOverlayStyle.TITLE,
                    startMs = 500L,
                    durationMs = 2500L,
                    fontSizeSp = 24f
                )
            ),
            audioOverlays = listOf(
                VideoAudioOverlay(
                    id = "a1",
                    displayName = "LoFi Beat.m4a",
                    filePath = audioFile.absolutePath,
                    role = AudioTrackRole.MUSIC,
                    startTimelineMs = 0L,
                    durationMs = 5000L,
                    volume = 0.65f,
                    fadeInMs = 500L,
                    fadeOutMs = 800L
                )
            ),
            audioPostSettings = AudioPostSettings(
                noiseReduction = 0.45f,
                voiceClarity = 0.60f,
                autoNormalize = true
            )
        )

        store.saveProject(project)
        val loaded = store.loadProject("proj_v2")
        assertNotNull(loaded)
        loaded!!
        assertEquals(CanvasFitMode.BLUR_BACKGROUND, loaded.canvasFitMode)
        assertEquals(ExportBitratePreset.STUDIO_14M, loaded.exportBitrate)
        assertEquals(90, loaded.clips[0].extraRotationDegrees)
        assertTrue(loaded.clips[0].flipHorizontal)
        assertEquals(1.5f, loaded.clips[0].speed, 0.001f)
        assertEquals(VideoTransitionType.CROSSFADE, loaded.clips[0].transitionOut)
        assertEquals(VideoFilterPreset.CINEMATIC, loaded.clips[0].colorGrade.preset)
        assertEquals("নতুন ভিডিও এডিট!", loaded.textOverlays[0].text)
        assertEquals(AudioTrackRole.MUSIC, loaded.audioOverlays[0].role)
        assertEquals(0.45f, loaded.audioPostSettings.noiseReduction, 0.001f)
        assertTrue(loaded.audioPostSettings.autoNormalize)
    }

    @Test
    fun projectStoreV3_persistsKineMasterFilmoraLayersEffectsAndLutPresets() {
        val storeRoot = tempFolder.newFolder("videostudio_store_v3")
        val mediaFile = tempFolder.newFile("clip_v3.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val pipFile = tempFolder.newFile("pip.png").apply { writeBytes(byteArrayOf(7, 8, 9)) }
        val store = VideoProjectStore(storeRoot)

        val project = VideoProject(
            id = "proj_v3",
            name = "Pro Cinema Edit",
            clips = listOf(
                VideoClip(
                    id = "c_pro",
                    displayName = "Scene.mp4",
                    originalPath = mediaFile.absolutePath,
                    durationMs = 5000L,
                    width = 1920,
                    height = 1080,
                    isReversed = true,
                    transitionOut = VideoTransitionType.ZOOM_IN,
                    colorGrade = VideoColorGrade(
                        preset = VideoFilterPreset.TEAL_ORANGE,
                        vignette = 0.55f
                    ),
                    visualEffect = VideoVisualEffect.GLITCH_RGB,
                    effectIntensity = 0.8f,
                    panZoomPreset = PanZoomPreset.ZOOM_IN,
                    chromaKeyEnabled = true,
                    chromaKeyColorArgb = 0xFF00FF00.toInt(),
                    chromaKeyTolerance = 0.42f
                )
            ),
            overlayLayers = listOf(
                VideoOverlayLayer(
                    id = "ov1",
                    kind = OverlayLayerKind.IMAGE,
                    label = "Logo PIP",
                    imagePath = pipFile.absolutePath,
                    startMs = 400L,
                    durationMs = 2600L,
                    cornerShape = OverlayCornerShape.CIRCLE,
                    chromaKeyEnabled = true
                )
            ),
            textOverlays = listOf(
                VideoTextOverlay(
                    id = "tx1",
                    text = "ভাইরাল হুক",
                    animation = TextAnimationType.POP_SCALE
                )
            ),
            audioPostSettings = AudioPostSettings(voiceEffect = VoiceEffectPreset.PODCAST_WARM)
        )

        store.saveProject(project)
        val loaded = store.loadProject("proj_v3")
        assertNotNull(loaded)
        loaded!!
        val clip = loaded.clips.first()
        assertTrue(clip.isReversed)
        assertEquals(VideoTransitionType.ZOOM_IN, clip.transitionOut)
        assertEquals(VideoFilterPreset.TEAL_ORANGE, clip.colorGrade.preset)
        assertEquals(0.55f, clip.colorGrade.vignette, 0.001f)
        assertEquals(VideoVisualEffect.GLITCH_RGB, clip.visualEffect)
        assertEquals(PanZoomPreset.ZOOM_IN, clip.panZoomPreset)
        assertTrue(clip.chromaKeyEnabled)
        assertEquals(1, loaded.overlayLayers.size)
        assertEquals(OverlayCornerShape.CIRCLE, loaded.overlayLayers.first().cornerShape)
        assertEquals(TextAnimationType.POP_SCALE, loaded.textOverlays.first().animation)
        assertEquals(VoiceEffectPreset.PODCAST_WARM, loaded.audioPostSettings.voiceEffect)

        for (preset in listOf(VideoFilterPreset.TEAL_ORANGE, VideoFilterPreset.GOLDEN_HOUR, VideoFilterPreset.CYBER_NEON)) {
            val matrix = VideoFrameCompositor.buildComposeColorMatrixValues(VideoColorGrade(preset = preset))
            assertEquals(20, matrix.size)
            assertTrue(matrix.all { it.isFinite() })
        }
    }
}
