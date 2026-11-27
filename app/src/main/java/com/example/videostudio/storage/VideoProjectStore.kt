package com.example.videostudio.storage

import com.example.videostudio.model.AudioPostSettings
import com.example.videostudio.model.AudioTrackRole
import com.example.videostudio.model.CanvasFitMode
import com.example.videostudio.model.ExportBitratePreset
import com.example.videostudio.model.ExportProfile
import com.example.videostudio.model.PreviewQuality
import com.example.videostudio.model.ProxyResolution
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.TextOverlayStyle
import com.example.videostudio.model.VideoAudioOverlay
import com.example.videostudio.model.VideoClip
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoProjectSummary
import com.example.videostudio.model.VideoTextOverlay
import com.example.videostudio.model.VideoTransitionType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Pure local JSON storage & crash-recovery store for PixelForge Video Studio.
 * Backward-compatible schema supporting clips, transforms, transitions, color grades,
 * text overlays, music/voiceover tracks, and audio DSP settings.
 */
class VideoProjectStore(private val rootDir: File) {

    private val projectsDir = File(rootDir, "projects").apply { mkdirs() }
    private val recoveryDir = File(rootDir, "recovery").apply { mkdirs() }
    private val recoveryFile = File(recoveryDir, "autosave_recovery.json")

    fun saveProject(project: VideoProject): VideoProject {
        val updated = project.copy(updatedAtMs = System.currentTimeMillis())
        val targetFile = File(projectsDir, "${updated.id}.vproj.json")
        writeAtomically(targetFile, serializeProject(updated).toString(2))
        return updated
    }

    fun loadProject(projectId: String): VideoProject? {
        val file = File(projectsDir, "$projectId.vproj.json")
        if (!file.exists()) return null
        return runCatching {
            deserializeProject(JSONObject(file.readText()))
        }.getOrNull()
    }

    fun listProjects(): List<VideoProjectSummary> {
        val files = projectsDir.listFiles { f -> f.isFile && f.name.endsWith(".vproj.json") }
            ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val project = deserializeProject(JSONObject(file.readText()))
                VideoProjectSummary(
                    id = project.id,
                    name = project.name,
                    clipCount = project.clips.size,
                    totalDurationMs = project.totalDurationMs,
                    updatedAtMs = project.updatedAtMs,
                    thumbnailPath = project.clips.firstOrNull()?.thumbnailPaths?.firstOrNull { File(it).exists() }
                )
            }.getOrNull()
        }.sortedByDescending { it.updatedAtMs }
    }

    fun deleteProject(projectId: String): Boolean {
        val file = File(projectsDir, "$projectId.vproj.json")
        return !file.exists() || file.delete()
    }

    fun saveRecoverySnapshot(project: VideoProject) {
        runCatching {
            writeAtomically(recoveryFile, serializeProject(project).toString())
        }
    }

    fun loadRecoverySnapshot(): VideoProject? {
        if (!recoveryFile.exists()) return null
        return runCatching {
            deserializeProject(JSONObject(recoveryFile.readText()))
        }.getOrNull()
    }

    fun clearRecoverySnapshot() {
        if (recoveryFile.exists()) {
            recoveryFile.delete()
        }
    }

    private fun writeAtomically(target: File, content: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content)
        if (!temp.renameTo(target)) {
            target.writeText(content)
            temp.delete()
        }
    }

    companion object {
        fun serializeProject(project: VideoProject): JSONObject = JSONObject().apply {
            put("schemaVersion", 2)
            put("id", project.id)
            put("name", project.name)
            put("createdAtMs", project.createdAtMs)
            put("updatedAtMs", project.updatedAtMs)
            put("targetAspectRatio", project.targetAspectRatio.name)
            put("canvasFitMode", project.canvasFitMode.name)
            put("exportProfile", project.exportProfile.name)
            put("exportBitrate", project.exportBitrate.name)
            put("universalReencodeExport", project.universalReencodeExport)
            put("preferredProxyResolution", project.preferredProxyResolution.name)
            put("previewQuality", project.previewQuality.name)
            put("autoProxyEnabled", project.autoProxyEnabled)
            put("useProxyForPlayback", project.useProxyForPlayback)
            put("useProxyForExport", project.useProxyForExport)
            put("clips", JSONArray().apply { project.clips.forEach { put(serializeClip(it)) } })
            put("textOverlays", JSONArray().apply { project.textOverlays.forEach { put(serializeTextOverlay(it)) } })
            put("audioOverlays", JSONArray().apply { project.audioOverlays.forEach { put(serializeAudioOverlay(it)) } })
            put("audioPostSettings", JSONObject().apply {
                put("noiseReduction", project.audioPostSettings.noiseReduction.toDouble())
                put("voiceClarity", project.audioPostSettings.voiceClarity.toDouble())
                put("autoNormalize", project.audioPostSettings.autoNormalize)
            })
        }

        fun deserializeProject(json: JSONObject): VideoProject {
            val clipsJson = json.optJSONArray("clips") ?: JSONArray()
            val clips = List(clipsJson.length()) { deserializeClip(clipsJson.getJSONObject(it)) }

            val textJson = json.optJSONArray("textOverlays") ?: JSONArray()
            val texts = List(textJson.length()) { deserializeTextOverlay(textJson.getJSONObject(it)) }

            val audioJson = json.optJSONArray("audioOverlays") ?: JSONArray()
            val audios = List(audioJson.length()) { deserializeAudioOverlay(audioJson.getJSONObject(it)) }
                .filter { File(it.filePath).exists() || it.filePath.isNotBlank() }

            val dspObj = json.optJSONObject("audioPostSettings")
            val dsp = if (dspObj != null) {
                AudioPostSettings(
                    noiseReduction = dspObj.optDouble("noiseReduction", 0.0).toFloat().coerceIn(0f, 1f),
                    voiceClarity = dspObj.optDouble("voiceClarity", 0.0).toFloat().coerceIn(0f, 1f),
                    autoNormalize = dspObj.optBoolean("autoNormalize", false)
                )
            } else AudioPostSettings()

            return VideoProject(
                id = json.getString("id"),
                name = json.optString("name", "Untitled Video Project"),
                createdAtMs = json.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = json.optLong("updatedAtMs", System.currentTimeMillis()),
                targetAspectRatio = parseEnum(json.optString("targetAspectRatio"), TargetAspectRatio.RATIO_16_9),
                canvasFitMode = parseEnum(json.optString("canvasFitMode"), CanvasFitMode.FIT_BLACK),
                exportProfile = parseEnum(json.optString("exportProfile"), ExportProfile.FHD_1080P),
                exportBitrate = parseEnum(json.optString("exportBitrate"), ExportBitratePreset.HIGH_8M),
                universalReencodeExport = json.optBoolean("universalReencodeExport", true),
                preferredProxyResolution = parseEnum(json.optString("preferredProxyResolution"), ProxyResolution.P540),
                previewQuality = parseEnum(json.optString("previewQuality"), PreviewQuality.BALANCED),
                autoProxyEnabled = json.optBoolean("autoProxyEnabled", true),
                useProxyForPlayback = json.optBoolean("useProxyForPlayback", true),
                useProxyForExport = json.optBoolean("useProxyForExport", false),
                clips = clips,
                textOverlays = texts,
                audioOverlays = audios,
                audioPostSettings = dsp
            )
        }

        private fun serializeClip(clip: VideoClip): JSONObject = JSONObject().apply {
            put("id", clip.id)
            put("displayName", clip.displayName)
            put("originalPath", clip.originalPath)
            put("proxyPath", clip.proxyPath ?: JSONObject.NULL)
            put("proxyResolution", clip.proxyResolution.name)
            put("durationMs", clip.durationMs)
            put("trimStartMs", clip.trimStartMs)
            put("trimEndMs", clip.trimEndMs)
            put("width", clip.width)
            put("height", clip.height)
            put("rotationDegrees", clip.rotationDegrees)
            put("extraRotationDegrees", clip.extraRotationDegrees)
            put("flipHorizontal", clip.flipHorizontal)
            put("flipVertical", clip.flipVertical)
            put("speed", clip.speed.toDouble())
            put("transitionOut", clip.transitionOut.name)
            put("transitionDurationMs", clip.transitionDurationMs)
            put("colorGrade", JSONObject().apply {
                put("preset", clip.colorGrade.preset.name)
                put("brightness", clip.colorGrade.brightness.toDouble())
                put("contrast", clip.colorGrade.contrast.toDouble())
                put("saturation", clip.colorGrade.saturation.toDouble())
                put("temperature", clip.colorGrade.temperature.toDouble())
            })
            put("frameRate", clip.frameRate.toDouble())
            put("videoMime", clip.videoMime)
            put("audioMime", clip.audioMime ?: JSONObject.NULL)
            put("hasAudio", clip.hasAudio)
            put("bitrateBps", clip.bitrateBps)
            put("audioGainDb", clip.audioGainDb.toDouble())
            put("isMuted", clip.isMuted)
            put("codecSupported", clip.codecSupported)
            put("waveformPeaks", JSONArray().apply { clip.waveformPeaks.forEach { put(it.toDouble()) } })
            put("thumbnailPaths", JSONArray().apply { clip.thumbnailPaths.forEach { put(it) } })
        }

        private fun deserializeClip(json: JSONObject): VideoClip {
            val originalPath = json.getString("originalPath")
            val proxyRaw = if (json.isNull("proxyPath")) null else json.optString("proxyPath").takeIf { it.isNotBlank() }
            val proxyExists = proxyRaw != null && File(proxyRaw).exists()
            val peaksJson = json.optJSONArray("waveformPeaks") ?: JSONArray()
            val peaks = List(peaksJson.length()) { peaksJson.optDouble(it, 0.0).toFloat() }
            val thumbsJson = json.optJSONArray("thumbnailPaths") ?: JSONArray()
            val thumbs = buildList {
                for (i in 0 until thumbsJson.length()) {
                    val p = thumbsJson.optString(i)
                    if (p.isNotBlank() && File(p).exists()) add(p)
                }
            }
            val gradeObj = json.optJSONObject("colorGrade")
            val grade = if (gradeObj != null) {
                VideoColorGrade(
                    preset = parseEnum(gradeObj.optString("preset"), VideoFilterPreset.NONE),
                    brightness = gradeObj.optDouble("brightness", 0.0).toFloat(),
                    contrast = gradeObj.optDouble("contrast", 1.0).toFloat(),
                    saturation = gradeObj.optDouble("saturation", 1.0).toFloat(),
                    temperature = gradeObj.optDouble("temperature", 0.0).toFloat()
                )
            } else VideoColorGrade()

            val durationMs = json.optLong("durationMs", 1000L).coerceAtLeast(100L)
            return VideoClip(
                id = json.getString("id"),
                displayName = json.optString("displayName", "Clip"),
                originalPath = originalPath,
                proxyPath = if (proxyExists) proxyRaw else null,
                proxyResolution = if (proxyExists) {
                    parseEnum(json.optString("proxyResolution"), ProxyResolution.P540)
                } else ProxyResolution.ORIGINAL,
                durationMs = durationMs,
                trimStartMs = json.optLong("trimStartMs", 0L).coerceIn(0L, durationMs),
                trimEndMs = json.optLong("trimEndMs", durationMs).coerceIn(100L, durationMs),
                width = json.optInt("width", 1920),
                height = json.optInt("height", 1080),
                rotationDegrees = json.optInt("rotationDegrees", 0),
                extraRotationDegrees = json.optInt("extraRotationDegrees", 0),
                flipHorizontal = json.optBoolean("flipHorizontal", false),
                flipVertical = json.optBoolean("flipVertical", false),
                speed = json.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 4.0f),
                transitionOut = parseEnum(json.optString("transitionOut"), VideoTransitionType.NONE),
                transitionDurationMs = json.optLong("transitionDurationMs", 500L).coerceIn(150L, 1500L),
                colorGrade = grade,
                frameRate = json.optDouble("frameRate", 30.0).toFloat(),
                videoMime = json.optString("videoMime", "video/avc"),
                audioMime = if (json.isNull("audioMime")) null else json.optString("audioMime").takeIf { it.isNotBlank() },
                hasAudio = json.optBoolean("hasAudio", false),
                bitrateBps = json.optLong("bitrateBps", 0L),
                audioGainDb = json.optDouble("audioGainDb", 0.0).toFloat(),
                isMuted = json.optBoolean("isMuted", false),
                waveformPeaks = peaks,
                thumbnailPaths = thumbs,
                codecSupported = json.optBoolean("codecSupported", true),
                mediaAvailable = File(originalPath).exists()
            )
        }

        private fun serializeTextOverlay(item: VideoTextOverlay): JSONObject = JSONObject().apply {
            put("id", item.id)
            put("text", item.text)
            put("style", item.style.name)
            put("startMs", item.startMs)
            put("durationMs", item.durationMs)
            put("posXNorm", item.posXNorm.toDouble())
            put("posYNorm", item.posYNorm.toDouble())
            put("fontSizeSp", item.fontSizeSp.toDouble())
            put("textColorArgb", item.textColorArgb)
            put("bgColorArgb", item.bgColorArgb)
            put("hasShadow", item.hasShadow)
        }

        private fun deserializeTextOverlay(json: JSONObject): VideoTextOverlay = VideoTextOverlay(
            id = json.getString("id"),
            text = json.optString("text", ""),
            style = parseEnum(json.optString("style"), TextOverlayStyle.SUBTITLE),
            startMs = json.optLong("startMs", 0L).coerceAtLeast(0L),
            durationMs = json.optLong("durationMs", 3000L).coerceAtLeast(300L),
            posXNorm = json.optDouble("posXNorm", 0.5).toFloat().coerceIn(0.05f, 0.95f),
            posYNorm = json.optDouble("posYNorm", 0.84).toFloat().coerceIn(0.05f, 0.95f),
            fontSizeSp = json.optDouble("fontSizeSp", 20.0).toFloat().coerceIn(10f, 56f),
            textColorArgb = json.optInt("textColorArgb", 0xFFFFFFFF.toInt()),
            bgColorArgb = json.optInt("bgColorArgb", 0x99000000.toInt()),
            hasShadow = json.optBoolean("hasShadow", true)
        )

        private fun serializeAudioOverlay(item: VideoAudioOverlay): JSONObject = JSONObject().apply {
            put("id", item.id)
            put("displayName", item.displayName)
            put("filePath", item.filePath)
            put("role", item.role.name)
            put("startTimelineMs", item.startTimelineMs)
            put("durationMs", item.durationMs)
            put("volume", item.volume.toDouble())
            put("fadeInMs", item.fadeInMs)
            put("fadeOutMs", item.fadeOutMs)
            put("isMuted", item.isMuted)
        }

        private fun deserializeAudioOverlay(json: JSONObject): VideoAudioOverlay = VideoAudioOverlay(
            id = json.getString("id"),
            displayName = json.optString("displayName", "Audio Track"),
            filePath = json.getString("filePath"),
            role = parseEnum(json.optString("role"), AudioTrackRole.MUSIC),
            startTimelineMs = json.optLong("startTimelineMs", 0L).coerceAtLeast(0L),
            durationMs = json.optLong("durationMs", 3000L).coerceAtLeast(200L),
            volume = json.optDouble("volume", 0.85).toFloat().coerceIn(0f, 1.5f),
            fadeInMs = json.optLong("fadeInMs", 400L).coerceAtLeast(0L),
            fadeOutMs = json.optLong("fadeOutMs", 600L).coerceAtLeast(0L),
            isMuted = json.optBoolean("isMuted", false)
        )

        private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
            if (raw.isNullOrBlank()) return fallback
            return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
        }
    }
}
