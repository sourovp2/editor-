package com.example.videostudio.model

import java.util.UUID
import kotlin.math.roundToLong

enum class ProxyResolution(val label: String, val targetHeight: Int, val bitrateBps: Int) {
    P360("360p Fast", 360, 1_200_000),
    P540("540p Balanced", 540, 2_400_000),
    P720("720p Sharp", 720, 4_200_000),
    ORIGINAL("Original", 0, 0)
}

enum class PreviewQuality(val label: String, val maxPreviewWidth: Int) {
    DRAFT("Draft (480px)", 480),
    BALANCED("Balanced (720px)", 720),
    HIGH("High (1080px)", 1080)
}

enum class TargetAspectRatio(val label: String, val ratio: Float) {
    RATIO_16_9("16:9 YouTube", 16f / 9f),
    RATIO_9_16("9:16 Reels", 9f / 16f),
    RATIO_1_1("1:1 Square", 1f)
}

enum class CanvasFitMode(val label: String) {
    FIT_BLACK("Fit"),
    FILL_CROP("Fill Crop"),
    BLUR_BACKGROUND("Blur BG")
}

enum class VideoTransitionType(val label: String) {
    NONE("Cut"),
    CROSSFADE("Fade"),
    DIP_BLACK("Dip Black"),
    DIP_WHITE("Dip White"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    ZOOM_IN("Zoom"),
    WIPE_LEFT("Wipe")
}

enum class VideoFilterPreset(val label: String) {
    NONE("Original"),
    CINEMATIC("Cinematic"),
    VIVID("Vivid"),
    WARM_SUNSET("Warm"),
    COOL_BLUE("Cool"),
    NOIR_BW("B&W Noir"),
    VINTAGE_FILM("Vintage"),
    TEAL_ORANGE("Teal & Orange"),
    GOLDEN_HOUR("Golden"),
    CYBER_NEON("Cyber")
}

enum class VideoVisualEffect(val label: String) {
    NONE("None"),
    GLITCH_RGB("Glitch"),
    RETRO_VHS("VHS"),
    PIXEL_MOSAIC("Mosaic"),
    DREAMY_BLOOM("Dreamy"),
    MIRROR_SPLIT("Mirror"),
    VIGNETTE_DARK("Cinema"),
    FLASH_BEAT("Flash")
}

enum class PanZoomPreset(val label: String, val startScale: Float, val endScale: Float, val startPanX: Float = 0f, val endPanX: Float = 0f) {
    NONE("Static", 1f, 1f),
    ZOOM_IN("Zoom In", 1.0f, 1.28f),
    ZOOM_OUT("Zoom Out", 1.28f, 1.0f),
    PAN_LEFT("Pan Left", 1.18f, 1.18f, 0.08f, -0.08f),
    PAN_RIGHT("Pan Right", 1.18f, 1.18f, -0.08f, 0.08f)
}

enum class VoiceEffectPreset(val label: String) {
    NORMAL("Original"),
    PODCAST_WARM("Studio"),
    CHIPMUNK("High Pitch"),
    DEEP_VOICE("Deep Bass"),
    ROBOT_ECHO("Echo")
}

enum class TextAnimationType(val label: String) {
    NONE("None"),
    FADE_IN("Fade"),
    POP_SCALE("Pop"),
    SLIDE_UP("Slide Up"),
    TYPEWRITER("Typewriter")
}

enum class OverlayLayerKind(val label: String) {
    IMAGE("PIP Photo"),
    STICKER("Sticker")
}

enum class OverlayCornerShape(val label: String) {
    RECT("Square"),
    ROUNDED("Rounded"),
    CIRCLE("Circle")
}

enum class CanvasBackgroundStyle(val label: String) {
    SOLID("Solid Color"),
    LINEAR_GRADIENT("Multi Gradient"),
    RADIAL_GLOW("Radial Glow"),
    ANIMATED_MULTICOLOR("Animated RGB")
}

data class ColorCanvasConfig(
    val style: CanvasBackgroundStyle = CanvasBackgroundStyle.SOLID,
    val primaryColorArgb: Int = 0xFF000000.toInt(),
    val secondaryColorArgb: Int = 0xFF1E1B4B.toInt(),
    val tertiaryColorArgb: Int = 0xFFEC4899.toInt(),
    val gradientAngleDeg: Float = 135f
)

data class ColorCanvasPreset(
    val id: String,
    val label: String,
    val config: ColorCanvasConfig
)

object ColorCanvasPresets {
    val ALL: List<ColorCanvasPreset> = listOf(
        ColorCanvasPreset(
            id = "pure_black",
            label = "Black Screen",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.SOLID,
                primaryColorArgb = 0xFF000000.toInt(),
                secondaryColorArgb = 0xFF000000.toInt(),
                tertiaryColorArgb = 0xFF000000.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "pure_white",
            label = "White Screen",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.SOLID,
                primaryColorArgb = 0xFFFFFFFF.toInt(),
                secondaryColorArgb = 0xFFF1F5F9.toInt(),
                tertiaryColorArgb = 0xFFE2E8F0.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "chroma_green",
            label = "Green Screen",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.SOLID,
                primaryColorArgb = 0xFF00D64F.toInt(),
                secondaryColorArgb = 0xFF00D64F.toInt(),
                tertiaryColorArgb = 0xFF00D64F.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "midnight_slate",
            label = "Midnight Dark",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.SOLID,
                primaryColorArgb = 0xFF0F172A.toInt(),
                secondaryColorArgb = 0xFF0F172A.toInt(),
                tertiaryColorArgb = 0xFF0F172A.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "cinema_crimson",
            label = "Crimson Red",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.SOLID,
                primaryColorArgb = 0xFF991B1B.toInt(),
                secondaryColorArgb = 0xFF7F1D1D.toInt(),
                tertiaryColorArgb = 0xFF450A0A.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "ocean_navy",
            label = "Ocean Blue",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.SOLID,
                primaryColorArgb = 0xFF0C4A6E.toInt(),
                secondaryColorArgb = 0xFF082F49.toInt(),
                tertiaryColorArgb = 0xFF082F49.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "sunset_multi",
            label = "Sunset Multi",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.LINEAR_GRADIENT,
                primaryColorArgb = 0xFFFF512F.toInt(),
                secondaryColorArgb = 0xFFDD2476.toInt(),
                tertiaryColorArgb = 0xFF6D28D9.toInt(),
                gradientAngleDeg = 135f
            )
        ),
        ColorCanvasPreset(
            id = "neon_cyber",
            label = "Neon Cyber",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.ANIMATED_MULTICOLOR,
                primaryColorArgb = 0xFF0F172A.toInt(),
                secondaryColorArgb = 0xFF7C3AED.toInt(),
                tertiaryColorArgb = 0xFF06B6D4.toInt(),
                gradientAngleDeg = 120f
            )
        ),
        ColorCanvasPreset(
            id = "aurora_wave",
            label = "Aurora Wave",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.ANIMATED_MULTICOLOR,
                primaryColorArgb = 0xFF064E3B.toInt(),
                secondaryColorArgb = 0xFF0EA5E9.toInt(),
                tertiaryColorArgb = 0xFF8B5CF6.toInt(),
                gradientAngleDeg = 145f
            )
        ),
        ColorCanvasPreset(
            id = "rainbow_prism",
            label = "Rainbow Flow",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.ANIMATED_MULTICOLOR,
                primaryColorArgb = 0xFFFF3B5C.toInt(),
                secondaryColorArgb = 0xFFF59E0B.toInt(),
                tertiaryColorArgb = 0xFF10B981.toInt(),
                gradientAngleDeg = 45f
            )
        ),
        ColorCanvasPreset(
            id = "insta_glow",
            label = "Reels Glow",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.LINEAR_GRADIENT,
                primaryColorArgb = 0xFFF58529.toInt(),
                secondaryColorArgb = 0xFFDD2A7B.toInt(),
                tertiaryColorArgb = 0xFF515BD4.toInt(),
                gradientAngleDeg = 135f
            )
        ),
        ColorCanvasPreset(
            id = "royal_gold",
            label = "Royal Gold",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.RADIAL_GLOW,
                primaryColorArgb = 0xFFF59E0B.toInt(),
                secondaryColorArgb = 0xFF92400E.toInt(),
                tertiaryColorArgb = 0xFF111827.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "galaxy_nebula",
            label = "Galaxy Aura",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.RADIAL_GLOW,
                primaryColorArgb = 0xFFEC4899.toInt(),
                secondaryColorArgb = 0xFF4F46E5.toInt(),
                tertiaryColorArgb = 0xFF090B10.toInt()
            )
        ),
        ColorCanvasPreset(
            id = "emerald_mint",
            label = "Emerald Mint",
            config = ColorCanvasConfig(
                style = CanvasBackgroundStyle.LINEAR_GRADIENT,
                primaryColorArgb = 0xFF10B981.toInt(),
                secondaryColorArgb = 0xFF0D9488.toInt(),
                tertiaryColorArgb = 0xFF0F172A.toInt(),
                gradientAngleDeg = 160f
            )
        )
    )
}

data class VideoOverlayLayer(
    val id: String = UUID.randomUUID().toString(),
    val kind: OverlayLayerKind = OverlayLayerKind.STICKER,
    val label: String = "Sticker",
    val imagePath: String? = null,
    val stickerGlyph: String = "🔥",
    val startMs: Long = 0L,
    val durationMs: Long = 3500L,
    val posXNorm: Float = 0.5f,
    val posYNorm: Float = 0.35f,
    val scale: Float = 0.42f,         // 0.15f .. 1.4f
    val rotationDeg: Float = 0f,      // -180f .. 180f
    val opacity: Float = 1f,          // 0.1f .. 1f
    val cornerShape: OverlayCornerShape = OverlayCornerShape.ROUNDED,
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorArgb: Int = 0xFF00FF00.toInt(),
    val chromaKeyTolerance: Float = 0.35f
) {
    val endMs: Long get() = startMs + durationMs.coerceAtLeast(300L)
}

data class VideoColorGrade(
    val preset: VideoFilterPreset = VideoFilterPreset.NONE,
    val brightness: Float = 0f,     // -0.45f .. +0.45f
    val contrast: Float = 1f,       // 0.5f .. 1.75f
    val saturation: Float = 1f,     // 0f .. 2f
    val temperature: Float = 0f,    // -1f (cool) .. +1f (warm)
    val vignette: Float = 0f        // 0f .. 1f
) {
    val isIdentity: Boolean
        get() = preset == VideoFilterPreset.NONE &&
            brightness == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            temperature == 0f &&
            vignette <= 0.01f
}

enum class TextOverlayStyle(val label: String) {
    TITLE("Title"),
    SUBTITLE("Subtitle"),
    LOWER_THIRD("Lower Third"),
    WATERMARK("Watermark")
}

data class VideoTextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val style: TextOverlayStyle = TextOverlayStyle.SUBTITLE,
    val animation: TextAnimationType = TextAnimationType.FADE_IN,
    val startMs: Long = 0L,
    val durationMs: Long = 3000L,
    val posXNorm: Float = 0.5f,
    val posYNorm: Float = 0.84f,
    val fontSizeSp: Float = 20f,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val bgColorArgb: Int = 0x99000000.toInt(),
    val hasShadow: Boolean = true
) {
    val endMs: Long get() = startMs + durationMs.coerceAtLeast(300L)
}

enum class AudioTrackRole(val label: String) {
    MUSIC("Music"),
    VOICEOVER("Voiceover")
}

data class VideoAudioOverlay(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val filePath: String,
    val role: AudioTrackRole = AudioTrackRole.MUSIC,
    val startTimelineMs: Long = 0L,
    val durationMs: Long = 3000L,
    val volume: Float = 0.85f,      // 0f .. 1.5f
    val fadeInMs: Long = 400L,
    val fadeOutMs: Long = 600L,
    val isMuted: Boolean = false
)

data class AudioPostSettings(
    val noiseReduction: Float = 0f, // 0f .. 1f
    val voiceClarity: Float = 0f,   // 0f .. 1f
    val autoNormalize: Boolean = false,
    val voiceEffect: VoiceEffectPreset = VoiceEffectPreset.NORMAL
) {
    val hasActiveDsp: Boolean
        get() = noiseReduction > 0.01f ||
            voiceClarity > 0.01f ||
            autoNormalize ||
            voiceEffect != VoiceEffectPreset.NORMAL
}

enum class ExportProfile(val label: String, val maxHeight: Int, val targetFps: Int) {
    HD_720P("720p HD", 720, 30),
    FHD_1080P("1080p Full HD", 1080, 30),
    UHD_4K("4K UHD", 2160, 30),
    ORIGINAL_PASSTHROUGH("Match Source", 0, 0)
}

enum class ExportBitratePreset(val label: String, val bitrateBps: Int) {
    STANDARD_4M("Compact (4 Mbps)", 4_000_000),
    HIGH_8M("High (8 Mbps)", 8_000_000),
    STUDIO_14M("Studio (14 Mbps)", 14_000_000)
}

enum class VideoWorkspaceTab(val label: String) {
    TIMELINE("Timeline"),
    EDIT_FX("Edit & FX"),
    TEXT("Text"),
    AUDIO("Audio"),
    PROXY_PERF("Proxy"),
    QUALITY_INSPECTOR("Quality")
}

enum class QualitySeverity(val label: String) {
    CRITICAL("Critical"),
    WARNING("Warning"),
    INFO("Info")
}

enum class QualityRepairKind {
    NONE,
    TRIM_LEADING_ISSUE,
    REDUCE_AUDIO_GAIN,
    MATCH_EXPORT_PROFILE,
    RELINK_MEDIA
}

enum class QualityIssueType(val displayName: String) {
    BLACK_FRAME("Black Frames"),
    FROZEN_FRAME("Frozen Frames"),
    DROPPED_FRAMES("Dropped Frames"),
    FLICKER("Exposure Flicker"),
    OVEREXPOSURE("Overexposure"),
    UNDEREXPOSURE("Underexposure"),
    AUDIO_CLIPPING("Audio Clipping"),
    AUDIO_SILENCE("Audio Silence"),
    AV_SYNC_DRIFT("A/V Sync Drift"),
    ASPECT_RATIO_MISMATCH("Aspect Ratio Mismatch"),
    RESOLUTION_MISMATCH("Resolution Mismatch"),
    MISSING_MEDIA("Missing Media"),
    UNSUPPORTED_CODEC("Unsupported Codec"),
    EXPORT_SETTING_MISMATCH("Export Setting Mismatch")
}

data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val originalPath: String,
    val proxyPath: String? = null,
    val proxyResolution: ProxyResolution = ProxyResolution.ORIGINAL,
    val durationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int = 0,
    val extraRotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val speed: Float = 1.0f,
    val isReversed: Boolean = false,
    val transitionOut: VideoTransitionType = VideoTransitionType.NONE,
    val transitionDurationMs: Long = 500L,
    val colorGrade: VideoColorGrade = VideoColorGrade(),
    val visualEffect: VideoVisualEffect = VideoVisualEffect.NONE,
    val effectIntensity: Float = 0.65f,
    val panZoomPreset: PanZoomPreset = PanZoomPreset.NONE,
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorArgb: Int = 0xFF00FF00.toInt(),
    val chromaKeyTolerance: Float = 0.35f,
    val frameRate: Float = 30f,
    val videoMime: String = "video/avc",
    val audioMime: String? = null,
    val hasAudio: Boolean = false,
    val bitrateBps: Long = 0L,
    val audioGainDb: Float = 0f,
    val isMuted: Boolean = false,
    val waveformPeaks: List<Float> = emptyList(),
    val thumbnailPaths: List<String> = emptyList(),
    val codecSupported: Boolean = true,
    val mediaAvailable: Boolean = true,
    val colorCanvas: ColorCanvasConfig? = null
) {
    val isColorCanvas: Boolean
        get() = colorCanvas != null

    val safeSpeed: Float
        get() = speed.coerceIn(0.25f, 4.0f)

    val effectiveDurationMs: Long
        get() = ((trimEndMs - trimStartMs).coerceAtLeast(100L) / safeSpeed).roundToLong().coerceAtLeast(100L)

    val totalRotationDegrees: Int
        get() = ((rotationDegrees + extraRotationDegrees) % 360 + 360) % 360

    val orientedWidth: Int
        get() = if (totalRotationDegrees % 180 != 0) height else width

    val orientedHeight: Int
        get() = if (totalRotationDegrees % 180 != 0) width else height

    val aspectRatio: Float
        get() = if (orientedHeight > 0) orientedWidth.toFloat() / orientedHeight.toFloat() else 16f / 9f

    fun activePlaybackPath(preferProxy: Boolean): String =
        if (preferProxy && !proxyPath.isNullOrBlank()) proxyPath else originalPath
}

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Video Project",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val targetAspectRatio: TargetAspectRatio = TargetAspectRatio.RATIO_16_9,
    val canvasFitMode: CanvasFitMode = CanvasFitMode.FIT_BLACK,
    val exportProfile: ExportProfile = ExportProfile.FHD_1080P,
    val exportBitrate: ExportBitratePreset = ExportBitratePreset.HIGH_8M,
    val universalReencodeExport: Boolean = true,
    val preferredProxyResolution: ProxyResolution = ProxyResolution.P540,
    val previewQuality: PreviewQuality = PreviewQuality.BALANCED,
    val autoProxyEnabled: Boolean = true,
    val useProxyForPlayback: Boolean = true,
    val useProxyForExport: Boolean = false,
    val clips: List<VideoClip> = emptyList(),
    val overlayLayers: List<VideoOverlayLayer> = emptyList(),
    val textOverlays: List<VideoTextOverlay> = emptyList(),
    val audioOverlays: List<VideoAudioOverlay> = emptyList(),
    val audioPostSettings: AudioPostSettings = AudioPostSettings()
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }

    val requiresReencodeForEffects: Boolean
        get() = universalReencodeExport ||
            canvasFitMode != CanvasFitMode.FIT_BLACK ||
            overlayLayers.isNotEmpty() ||
            textOverlays.isNotEmpty() ||
            audioOverlays.isNotEmpty() ||
            audioPostSettings.hasActiveDsp ||
            clips.any {
                it.isColorCanvas ||
                    it.safeSpeed != 1f ||
                    it.isReversed ||
                    it.extraRotationDegrees != 0 ||
                    it.flipHorizontal ||
                    it.flipVertical ||
                    it.transitionOut != VideoTransitionType.NONE ||
                    !it.colorGrade.isIdentity ||
                    it.visualEffect != VideoVisualEffect.NONE ||
                    it.panZoomPreset != PanZoomPreset.NONE ||
                    it.chromaKeyEnabled ||
                    it.audioGainDb != 0f
            } ||
            clips.map { Pair(it.orientedWidth, it.orientedHeight) }.distinct().size > 1
}

data class QualityIssueReportItem(
    val id: String = UUID.randomUUID().toString(),
    val clipId: String?,
    val clipName: String,
    val type: QualityIssueType,
    val severity: QualitySeverity,
    val timelineTimestampMs: Long,
    val clipOffsetMs: Long,
    val durationMs: Long = 0L,
    val title: String,
    val description: String,
    val suggestedCorrection: String,
    val repairKind: QualityRepairKind = QualityRepairKind.NONE
)

data class QualityInspectionReport(
    val inspectedAtMs: Long = System.currentTimeMillis(),
    val clipsScanned: Int,
    val framesAnalyzed: Int,
    val audioWindowsAnalyzed: Int,
    val issues: List<QualityIssueReportItem>
) {
    val criticalCount: Int get() = issues.count { it.severity == QualitySeverity.CRITICAL }
    val warningCount: Int get() = issues.count { it.severity == QualitySeverity.WARNING }
    val infoCount: Int get() = issues.count { it.severity == QualitySeverity.INFO }
}

enum class RamPerformanceTier(
    val label: String,
    val thumbnailCacheBudgetMb: Int,
    val proxyCacheBudgetMb: Int,
    val autoProxyThresholdHeight: Int,
    val defaultProxyResolution: ProxyResolution
) {
    TIER_4GB("4 GB Conservative", 32, 256, 720, ProxyResolution.P360),
    TIER_6GB("6 GB Balanced", 64, 512, 1080, ProxyResolution.P540),
    TIER_8GB("8 GB High Performance", 96, 1024, 1080, ProxyResolution.P540),
    TIER_12GB_PLUS("12 GB+ Studio Pro", 160, 2048, 2160, ProxyResolution.P720)
}

enum class ThermalStateLevel(val label: String) {
    NOMINAL("Cool / Nominal"),
    MODERATE("Warm (Throttling Ready)"),
    SEVERE("Hot (Proxy Recommended)"),
    CRITICAL("Critical (Pause Heavy Jobs)")
}

data class DeviceRuntimeMetrics(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val usedHeapMb: Long,
    val maxHeapMb: Long,
    val tier: RamPerformanceTier,
    val thermalState: ThermalStateLevel,
    val proxyCacheBytes: Long,
    val thumbnailCacheBytes: Long,
    val activeProxyCount: Int,
    val isLowMemory: Boolean
)

data class ProxyJobStatus(
    val isRunning: Boolean = false,
    val activeClipId: String? = null,
    val activeClipName: String = "",
    val progress: Float = 0f,
    val stageLabel: String = "",
    val lastResultMessage: String? = null,
    val isError: Boolean = false
)

data class QualityScanStatus(
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val stageLabel: String = "",
    val activeClipName: String = ""
)

data class ExportJobStatus(
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val stageLabel: String = "",
    val exportedFilePath: String? = null,
    val errorMessage: String? = null
)

data class VoiceoverRecorderStatus(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val levelNormalized: Float = 0f
)

data class VideoProjectSummary(
    val id: String,
    val name: String,
    val clipCount: Int,
    val totalDurationMs: Long,
    val updatedAtMs: Long,
    val thumbnailPath: String?
)
