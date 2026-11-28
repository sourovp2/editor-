package com.example

import com.example.videostudio.audio.VideoAudioEngine
import com.example.videostudio.export.VideoTimelineExporter
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.AudioPostSettings
import com.example.videostudio.model.CanvasBackgroundStyle
import com.example.videostudio.model.ColorCanvasConfig
import com.example.videostudio.model.ColorCanvasPresets
import com.example.videostudio.model.ExportProfile
import com.example.videostudio.model.OverlayCornerShape
import com.example.videostudio.model.OverlayLayerKind
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.QualityIssueType
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.TextAnimationType
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoOverlayLayer
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.model.VideoVisualEffect
import com.example.videostudio.model.VoiceEffectPreset
import com.example.videostudio.ui.VideoStudioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class VideoStudioProFeaturesUnitTest {

    @Test
    fun proEnums_exposeFullKineMasterFilmoraCatalog() {
        assertEquals(8, VideoTransitionType.entries.size)
        assertEquals(10, VideoFilterPreset.entries.size)
        assertEquals(8, VideoVisualEffect.entries.size)
        assertEquals(5, PanZoomPreset.entries.size)
        assertEquals(5, VoiceEffectPreset.entries.size)
        assertEquals(5, TextAnimationType.entries.size)
        assertEquals(2, OverlayLayerKind.entries.size)
        assertEquals(3, OverlayCornerShape.entries.size)
    }

    @Test
    fun reversedClip_resolvesPlayheadBackwardFromTrimEndToTrimStart() {
        val reversedClip = VideoClip(
            id = "rev1",
            displayName = "Backflip.mp4",
            originalPath = "/tmp/backflip.mp4",
            durationMs = 5000L,
            trimStartMs = 1000L,
            trimEndMs = 4000L,
            speed = 1.0f,
            isReversed = true,
            width = 1920,
            height = 1080
        )
        val project = VideoProject(clips = listOf(reversedClip))
        assertEquals(3000L, project.totalDurationMs)

        val atStart = VideoStudioViewModel.resolveClipAtTimelineMs(project, 0L)
        assertNotNull(atStart)
        assertEquals("rev1", atStart!!.first.id)
        assertEquals(4000L, atStart.second)

        val atMid = VideoStudioViewModel.resolveClipAtTimelineMs(project, 1500L)
        assertEquals(2500L, atMid!!.second)

        val atEnd = VideoStudioViewModel.resolveClipAtTimelineMs(project, 3000L)
        assertEquals(1000L, atEnd!!.second)
    }

    @Test
    fun projectReencodeFlag_detectsAllProEffectsAndOverlays() {
        val cleanClip = VideoClip(
            id = "c1",
            displayName = "Raw.mp4",
            originalPath = "/tmp/raw.mp4",
            durationMs = 4000L,
            width = 1920,
            height = 1080
        )
        val cleanProject = VideoProject(universalReencodeExport = false, clips = listOf(cleanClip))
        assertFalse(cleanProject.requiresReencodeForEffects)

        assertTrue(cleanProject.copy(clips = listOf(cleanClip.copy(isReversed = true))).requiresReencodeForEffects)
        assertTrue(cleanProject.copy(clips = listOf(cleanClip.copy(visualEffect = VideoVisualEffect.GLITCH_RGB))).requiresReencodeForEffects)
        assertTrue(cleanProject.copy(clips = listOf(cleanClip.copy(panZoomPreset = PanZoomPreset.ZOOM_IN))).requiresReencodeForEffects)
        assertTrue(cleanProject.copy(clips = listOf(cleanClip.copy(chromaKeyEnabled = true))).requiresReencodeForEffects)
        assertTrue(cleanProject.copy(clips = listOf(cleanClip.copy(colorGrade = VideoColorGrade(vignette = 0.5f)))).requiresReencodeForEffects)
        assertTrue(cleanProject.copy(overlayLayers = listOf(VideoOverlayLayer(label = "Fire"))).requiresReencodeForEffects)
        assertTrue(cleanProject.copy(audioPostSettings = AudioPostSettings(voiceEffect = VoiceEffectPreset.DEEP_VOICE)).requiresReencodeForEffects)
    }

    @Test
    fun voiceEffectDspPresets_produceFiniteNonClippingStereoAudio() {
        val numFrames = 8820 // 200ms @ 44.1kHz
        for (preset in VoiceEffectPreset.entries) {
            val pcm = FloatArray(numFrames * 2) { idx ->
                val frame = idx / 2
                (sin(2.0 * Math.PI * 220.0 * frame / 44_100.0) * 0.45).toFloat()
            }
            val originalCopy = pcm.copyOf()
            VideoAudioEngine.applyOfflineAudioDsp(
                pcm,
                AudioPostSettings(
                    noiseReduction = 0.2f,
                    voiceClarity = 0.35f,
                    autoNormalize = true,
                    voiceEffect = preset
                )
            )
            assertTrue("Preset $preset produced NaN/Infinite", pcm.all { it.isFinite() })
            assertTrue("Preset $preset clipped beyond [-1, 1]", pcm.all { abs(it) <= 1.0f })
            if (preset != VoiceEffectPreset.NORMAL) {
                var maxDiff = 0f
                for (i in pcm.indices) {
                    val d = abs(pcm[i] - originalCopy[i])
                    if (d > maxDiff) maxDiff = d
                }
                assertTrue("Preset $preset should audibly transform signal", maxDiff > 0.05f)
            }
        }
    }

    @Test
    fun overlayAndTextModels_clampMinimumDurationAndMaintainMacroblockExportSizes() {
        val tinyOverlay = VideoOverlayLayer(startMs = 500L, durationMs = 50L)
        assertEquals(800L, tinyOverlay.endMs) // Clamped to min 300ms

        val tinyText = VideoTextOverlay(text = "বাংলা ক্যাপশন", startMs = 1000L, durationMs = 100L, animation = TextAnimationType.TYPEWRITER)
        assertEquals(1300L, tinyText.endMs)
        assertEquals(TextAnimationType.TYPEWRITER, tinyText.animation)

        for (ratio in TargetAspectRatio.entries) {
            for (profile in listOf(ExportProfile.HD_720P, ExportProfile.FHD_1080P, ExportProfile.UHD_4K)) {
                val (w, h) = VideoTimelineExporter.computeExportDimensions(ratio, profile, emptyList())
                assertEquals("Width must be macroblock-aligned for $ratio/$profile", 0, w % 16)
                assertEquals("Height must be macroblock-aligned for $ratio/$profile", 0, h % 16)
                assertTrue(w >= 320 && h >= 320)
            }
        }
    }

    @Test
    fun colorCanvasClips_workWithoutUploadedVideoAndTriggerUniversalExport() {
        assertEquals(14, ColorCanvasPresets.ALL.size)
        val blackPreset = ColorCanvasPresets.ALL.first { it.id == "pure_black" }
        assertEquals(CanvasBackgroundStyle.SOLID, blackPreset.config.style)
        assertEquals(0xFF000000.toInt(), blackPreset.config.primaryColorArgb)

        val multiPreset = ColorCanvasPresets.ALL.first { it.id == "neon_cyber" }
        assertEquals(CanvasBackgroundStyle.ANIMATED_MULTICOLOR, multiPreset.config.style)

        val blackClip = VideoClip(
            id = "bg_black",
            displayName = "Black Screen",
            originalPath = "canvas://color/black",
            durationMs = 10_000L,
            width = 1080,
            height = 1920,
            hasAudio = false,
            codecSupported = true,
            mediaAvailable = true,
            colorCanvas = blackPreset.config
        )
        assertTrue(blackClip.isColorCanvas)

        val project = VideoProject(
            name = "Black Screen Lyrics",
            targetAspectRatio = TargetAspectRatio.RATIO_9_16,
            universalReencodeExport = false,
            clips = listOf(blackClip)
        )
        assertTrue(project.requiresReencodeForEffects)
        assertEquals(10_000L, project.totalDurationMs)

        val resolved = VideoStudioViewModel.resolveClipAtTimelineMs(project, 4_500L)
        assertNotNull(resolved)
        assertEquals("bg_black", resolved!!.first.id)
        assertEquals(4_500L, resolved.second)

        val issues = SmartVideoQualityInspector.evaluateProjectAndClipMetadata(project)
        assertFalse(
            "Procedural Black/Color screen should never trigger Missing Media",
            issues.any { it.type == QualityIssueType.MISSING_MEDIA }
        )
    }
}
