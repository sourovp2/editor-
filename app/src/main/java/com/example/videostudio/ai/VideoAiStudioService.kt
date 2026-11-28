package com.example.videostudio.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.videostudio.model.PanZoomPreset
import com.example.videostudio.model.TargetAspectRatio
import com.example.videostudio.model.TextAnimationType
import com.example.videostudio.model.VideoColorGrade
import com.example.videostudio.model.VideoFilterPreset
import com.example.videostudio.model.VideoProject
import com.example.videostudio.model.VideoTransitionType
import com.example.videostudio.model.VideoVisualEffect
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "VideoAiStudioService"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val TIMEOUT_MS = 60_000L

data class AiDirectorPlan(
    val styleSummary: String,
    val recommendedFilter: VideoFilterPreset,
    val recommendedVisualEffect: VideoVisualEffect,
    val recommendedTransition: VideoTransitionType,
    val recommendedPanZoom: PanZoomPreset,
    val recommendedAspectRatio: TargetAspectRatio,
    val hookTitle: String,
    val outroCta: String,
    val editingTips: List<String>
)

data class AiGeneratedCaption(
    val text: String,
    val startMs: Long,
    val durationMs: Long,
    val animation: TextAnimationType
)

data class AiViralScript(
    val hookLine: String,
    val videoTitle: String,
    val sceneGuide: List<String>,
    val description: String,
    val hashtags: List<String>
)

data class AiColorMatchResult(
    val lookName: String,
    val rationale: String,
    val colorGrade: VideoColorGrade,
    val visualEffect: VideoVisualEffect
)

/**
 * Dedicated Gemini AI Video Studio engine powered by Firebase AI Logic (`gemini-3.8-flash`).
 * - Lazily initializes Firebase AI models on demand.
 * - Uses strict structured JSON schemas (`Schema.obj`) for 1-tap timeline application.
 * - Streams real-time AI Editing Assistant advice via `generateContentStream()`.
 */
class VideoAiStudioService {

    private val directorSchema = Schema.obj(
        properties = mapOf(
            "styleSummary" to Schema.string(description = "2-sentence creative direction explaining the cinematic look and pacing"),
            "filterPreset" to Schema.string(
                description = "Exact enum name: NONE, CINEMATIC, VIVID, WARM_SUNSET, COOL_BLUE, NOIR_BW, VINTAGE_FILM, TEAL_ORANGE, GOLDEN_HOUR, CYBER_NEON"
            ),
            "visualEffect" to Schema.string(
                description = "Exact enum name: NONE, GLITCH_RGB, RETRO_VHS, PIXEL_MOSAIC, DREAMY_BLOOM, MIRROR_SPLIT, VIGNETTE_DARK, FLASH_BEAT"
            ),
            "transitionType" to Schema.string(
                description = "Exact enum name: NONE, CROSSFADE, DIP_BLACK, DIP_WHITE, SLIDE_LEFT, SLIDE_RIGHT, ZOOM_IN, WIPE_LEFT"
            ),
            "panZoomPreset" to Schema.string(
                description = "Exact enum name: NONE, ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT"
            ),
            "aspectRatio" to Schema.string(
                description = "Exact enum name: RATIO_16_9, RATIO_9_16, RATIO_1_1"
            ),
            "hookTitle" to Schema.string(description = "Short punchy 3-7 word opening title overlay to grab viewers in the first 2 seconds"),
            "outroCta" to Schema.string(description = "Short 3-6 word closing call-to-action overlay"),
            "editingTips" to Schema.array(
                items = Schema.string(),
                description = "3 concise actionable editing tips tailored to this video"
            )
        )
    )

    private val captionsSchema = Schema.obj(
        properties = mapOf(
            "captions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string(description = "Short subtitle text (max 8 words) in the requested language"),
                        "startSec" to Schema.double(description = "Start timestamp in seconds"),
                        "durationSec" to Schema.double(description = "Duration in seconds (between 1.2 and 4.5)"),
                        "animation" to Schema.string(description = "Exact enum: NONE, FADE_IN, POP_SCALE, SLIDE_UP, TYPEWRITER")
                    )
                ),
                description = "3 to 7 timed subtitle blocks evenly spanning the video timeline"
            )
        )
    )

    private val scriptSchema = Schema.obj(
        properties = mapOf(
            "hookLine" to Schema.string(description = "Scroll-stopping opening 2-second hook text"),
            "videoTitle" to Schema.string(description = "Catchy YouTube/Reels title"),
            "sceneGuide" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 shot-by-shot editing/filming beats with timing"
            ),
            "description" to Schema.string(description = "Short engaging caption/description ready to post"),
            "hashtags" to Schema.array(
                items = Schema.string(),
                description = "5 to 8 relevant hashtags starting with #"
            )
        )
    )

    private val colorMatchSchema = Schema.obj(
        properties = mapOf(
            "lookName" to Schema.string(description = "Short creative name for the color grade"),
            "rationale" to Schema.string(description = "1-2 sentences explaining why this color grade fits the footage and mood"),
            "preset" to Schema.string(
                description = "Exact enum: NONE, CINEMATIC, VIVID, WARM_SUNSET, COOL_BLUE, NOIR_BW, VINTAGE_FILM, TEAL_ORANGE, GOLDEN_HOUR, CYBER_NEON"
            ),
            "brightness" to Schema.double(description = "Brightness offset from -0.35 to 0.35"),
            "contrast" to Schema.double(description = "Contrast multiplier from 0.65 to 1.65"),
            "saturation" to Schema.double(description = "Saturation multiplier from 0.0 to 1.85"),
            "temperature" to Schema.double(description = "Temperature shift from -0.9 to 0.9"),
            "vignette" to Schema.double(description = "Vignette intensity from 0.0 to 0.85"),
            "visualEffect" to Schema.string(
                description = "Exact enum: NONE, GLITCH_RGB, RETRO_VHS, PIXEL_MOSAIC, DREAMY_BLOOM, MIRROR_SPLIT, VIGNETTE_DARK, FLASH_BEAT"
            )
        )
    )

    private val directorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = directorSchema
            }
        )
    }

    private val captionsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = captionsSchema
            }
        )
    }

    private val scriptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = scriptSchema
            }
        )
    }

    private val colorMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = colorMatchSchema
            }
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(modelName = MODEL_NAME)
    }

    suspend fun analyzeAndDirectVideo(
        project: VideoProject,
        keyframes: List<Bitmap>,
        creativeGoal: String
    ): AiDirectorPlan {
        try {
            val prompt = content {
                text(
                    buildString {
                        appendLine("You are an award-winning KineMaster & Filmora video director.")
                        appendLine("Project name: \"${project.name}\"")
                        appendLine("Clips: ${project.clips.size}, Total duration: ${(project.totalDurationMs / 1000.0)} seconds")
                        appendLine("Current aspect ratio: ${project.targetAspectRatio.name}")
                        appendLine("Creator's goal: ${creativeGoal.ifBlank { "Make this video look cinematic, punchy, and social-media ready" }}")
                        appendLine("Inspect the provided video keyframes (if any) and produce a complete JSON editing blueprint using ONLY the exact enum values described in the schema.")
                    }
                )
                keyframes.take(4).forEach { image(it) }
            }

            val response = withTimeout(TIMEOUT_MS) {
                directorModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("AI Director returned an empty response.")
            val json = JSONObject(raw)

            val tipsArr = json.optJSONArray("editingTips")
            val tips = buildList {
                if (tipsArr != null) {
                    for (i in 0 until tipsArr.length()) {
                        val tip = tipsArr.optString(i).trim()
                        if (tip.isNotEmpty()) add(tip)
                    }
                }
            }

            return AiDirectorPlan(
                styleSummary = json.optString("styleSummary", "Cinematic edit blueprint ready."),
                recommendedFilter = parseEnum(json.optString("filterPreset"), VideoFilterPreset.CINEMATIC),
                recommendedVisualEffect = parseEnum(json.optString("visualEffect"), VideoVisualEffect.NONE),
                recommendedTransition = parseEnum(json.optString("transitionType"), VideoTransitionType.CROSSFADE),
                recommendedPanZoom = parseEnum(json.optString("panZoomPreset"), PanZoomPreset.ZOOM_IN),
                recommendedAspectRatio = parseEnum(json.optString("aspectRatio"), project.targetAspectRatio),
                hookTitle = json.optString("hookTitle", "").trim(),
                outroCta = json.optString("outroCta", "").trim(),
                editingTips = tips
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Director timed out", e)
            throw IllegalStateException("AI Director timed out after 60 seconds. Please retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Director failed", e)
            throw e
        }
    }

    suspend fun generateTimedCaptions(
        project: VideoProject,
        keyframes: List<Bitmap>,
        languageLabel: String,
        topicHint: String
    ): List<AiGeneratedCaption> {
        try {
            val totalSec = (project.totalDurationMs.coerceAtLeast(3000L) / 1000.0)
            val prompt = content {
                text(
                    buildString {
                        appendLine("You are a pro subtitle creator for YouTube Shorts, Reels, and vlogs.")
                        appendLine("Generate engaging timed subtitle blocks in language: $languageLabel.")
                        appendLine("Total video length: ${"%.1f".format(totalSec)} seconds.")
                        if (topicHint.isNotBlank()) {
                            appendLine("Video topic / script context: $topicHint")
                        }
                        appendLine("Look at the provided video frames to match the visual story accurately.")
                        appendLine("Ensure startSec + durationSec never exceeds ${"%.1f".format(totalSec)} seconds and subtitles do not overlap.")
                    }
                )
                keyframes.take(4).forEach { image(it) }
            }

            val response = withTimeout(TIMEOUT_MS) {
                captionsModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("AI Captions returned an empty response.")
            val json = JSONObject(raw)
            val arr = json.optJSONArray("captions")
                ?: throw IllegalStateException("AI Captions did not contain any subtitle items.")

            val maxDuration = project.totalDurationMs.coerceAtLeast(3000L)
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val txt = obj.optString("text", "").trim()
                    if (txt.isEmpty()) continue
                    val startMs = (obj.optDouble("startSec", i * 2.5) * 1000.0).toLong()
                        .coerceIn(0L, (maxDuration - 500L).coerceAtLeast(0L))
                    val durMs = (obj.optDouble("durationSec", 2.4) * 1000.0).toLong()
                        .coerceIn(800L, (maxDuration - startMs).coerceAtLeast(800L))
                    val anim = parseEnum(obj.optString("animation"), TextAnimationType.POP_SCALE)
                    add(AiGeneratedCaption(text = txt, startMs = startMs, durationMs = durMs, animation = anim))
                }
            }.sortedBy { it.startMs }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Captions timed out", e)
            throw IllegalStateException("AI Captions timed out after 60 seconds. Please retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Captions failed", e)
            throw e
        }
    }

    suspend fun generateViralScriptAndHook(
        topic: String,
        languageLabel: String,
        aspectRatio: TargetAspectRatio
    ): AiViralScript {
        try {
            val prompt = content {
                text(
                    buildString {
                        appendLine("Create a high-retention video script, hook, shot guide, description, and hashtags.")
                        appendLine("Topic: $topic")
                        appendLine("Language: $languageLabel")
                        appendLine("Format: ${aspectRatio.label}")
                        appendLine("Keep the hook punchy, concise, and immediately usable as an opening title overlay.")
                    }
                )
            }

            val response = withTimeout(TIMEOUT_MS) {
                scriptModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("AI Script generator returned an empty response.")
            val json = JSONObject(raw)

            val scenes = buildList {
                val arr = json.optJSONArray("sceneGuide")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val tags = buildList {
                val arr = json.optJSONArray("hashtags")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val tag = arr.optString(i).trim()
                        if (tag.isNotEmpty()) add(if (tag.startsWith("#")) tag else "#$tag")
                    }
                }
            }

            return AiViralScript(
                hookLine = json.optString("hookLine", topic),
                videoTitle = json.optString("videoTitle", topic),
                sceneGuide = scenes,
                description = json.optString("description", ""),
                hashtags = tags
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Script timed out", e)
            throw IllegalStateException("AI Script request timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Script failed", e)
            throw e
        }
    }

    suspend fun matchColorMood(
        frameBitmap: Bitmap?,
        moodPrompt: String
    ): AiColorMatchResult {
        try {
            val prompt = content {
                text(
                    buildString {
                        appendLine("You are a Hollywood DI colorist for Filmora/KineMaster.")
                        appendLine("Target cinematic mood: $moodPrompt")
                        appendLine("Analyze the attached video frame (if provided) and output exact color grading parameters in JSON.")
                    }
                )
                if (frameBitmap != null) image(frameBitmap)
            }

            val response = withTimeout(TIMEOUT_MS) {
                colorMatchModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("AI Color Match returned an empty response.")
            val json = JSONObject(raw)

            val grade = VideoColorGrade(
                preset = parseEnum(json.optString("preset"), VideoFilterPreset.CINEMATIC),
                brightness = json.optDouble("brightness", 0.0).toFloat().coerceIn(-0.40f, 0.40f),
                contrast = json.optDouble("contrast", 1.08).toFloat().coerceIn(0.6f, 1.7f),
                saturation = json.optDouble("saturation", 1.1).toFloat().coerceIn(0f, 1.9f),
                temperature = json.optDouble("temperature", 0.0).toFloat().coerceIn(-0.95f, 0.95f),
                vignette = json.optDouble("vignette", 0.25).toFloat().coerceIn(0f, 0.9f)
            )
            return AiColorMatchResult(
                lookName = json.optString("lookName", "Custom AI Look"),
                rationale = json.optString("rationale", ""),
                colorGrade = grade,
                visualEffect = parseEnum(json.optString("visualEffect"), VideoVisualEffect.NONE)
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Color Match timed out", e)
            throw IllegalStateException("AI Color Match timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Color Match failed", e)
            throw e
        }
    }

    fun streamEditingAdvice(
        project: VideoProject,
        question: String
    ): Flow<String> = flow {
        val prompt = content {
            text(
                buildString {
                    appendLine("You are an expert mobile video editing coach for a KineMaster/Filmora-style editor.")
                    appendLine("Reply in the same language the user asks in (Bengali, English, or Hindi). Keep answers practical, crisp, and actionable.")
                    appendLine("Current project context:")
                    appendLine("- Name: ${project.name}")
                    appendLine("- Clips: ${project.clips.size}, Duration: ${(project.totalDurationMs / 1000.0)}s")
                    appendLine("- Aspect ratio: ${project.targetAspectRatio.label}, Fit: ${project.canvasFitMode.label}")
                    appendLine("- Layers/PIP: ${project.overlayLayers.size}, Text overlays: ${project.textOverlays.size}, Audio tracks: ${project.audioOverlays.size}")
                    appendLine("User question: $question")
                }
            )
        }

        val accumulated = StringBuilder()
        try {
            withTimeout(TIMEOUT_MS) {
                chatModel.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("AI Assistant returned an empty response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Assistant stream timed out", e)
            throw IllegalStateException("AI Assistant timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Assistant stream failed", e)
            throw e
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw.trim().uppercase()) }.getOrDefault(fallback)
    }
}
