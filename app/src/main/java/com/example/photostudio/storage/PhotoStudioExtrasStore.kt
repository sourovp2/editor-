package com.example.photostudio.storage

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.example.photostudio.adjustment.ColorAdjustments
import com.example.photostudio.filter.FilterConfig
import com.example.photostudio.filter.FilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ColorGradePreset(
    val id: String,
    val name: String,
    val adjustments: ColorAdjustments,
    val filter: FilterConfig = FilterConfig(),
    val isBuiltIn: Boolean = false
)

data class CustomFontEntry(
    val id: String,
    val displayName: String,
    val filePath: String
)

/**
 * Local-only store for PixelForge Photo Studio Color Grade Presets (LUTs) and Custom .TTF/.OTF Fonts.
 * Persists strictly in app-private storage (`filesDir`) with zero network or cloud dependencies.
 */
class PhotoStudioExtrasStore(private val context: Context) {

    private val presetsFile: File
        get() = File(context.filesDir, "pixelforge_presets.json")

    private val fontsDir: File
        get() = File(context.filesDir, "pixelforge_fonts").apply { if (!exists()) mkdirs() }

    companion object {
        val BuiltInColorPresets: List<ColorGradePreset> = listOf(
            ColorGradePreset(
                id = "builtin_vivid_pop",
                name = "Vivid Pop",
                adjustments = ColorAdjustments(
                    contrast = 0.16f,
                    vibrance = 0.34f,
                    saturation = 0.14f,
                    highlights = 0.08f,
                    shadows = 0.10f
                ),
                isBuiltIn = true
            ),
            ColorGradePreset(
                id = "builtin_moody_film",
                name = "Moody Film",
                adjustments = ColorAdjustments(
                    contrast = 0.22f,
                    exposure = -0.15f,
                    saturation = -0.18f,
                    temperature = -0.10f,
                    blacks = -0.14f,
                    vignette = 0.35f,
                    grain = 0.18f
                ),
                filter = FilterConfig(preset = FilterPreset.CINEMATIC, intensity = 0.35f),
                isBuiltIn = true
            ),
            ColorGradePreset(
                id = "builtin_golden_hour",
                name = "Golden Hour",
                adjustments = ColorAdjustments(
                    exposure = 0.12f,
                    temperature = 0.36f,
                    tint = 0.08f,
                    vibrance = 0.24f,
                    highlights = 0.12f,
                    vignette = 0.20f
                ),
                isBuiltIn = true
            ),
            ColorGradePreset(
                id = "builtin_matte_editorial",
                name = "Matte Editorial",
                adjustments = ColorAdjustments(
                    contrast = -0.06f,
                    saturation = -0.14f,
                    blacks = 0.22f,
                    curveShadow = 0.16f,
                    curveHighlight = -0.08f,
                    grain = 0.12f
                ),
                isBuiltIn = true
            ),
            ColorGradePreset(
                id = "builtin_noir_bw",
                name = "Noir B&W",
                adjustments = ColorAdjustments(
                    contrast = 0.38f,
                    highlights = 0.14f,
                    blacks = -0.18f,
                    vignette = 0.42f,
                    grain = 0.22f
                ),
                filter = FilterConfig(preset = FilterPreset.GRAYSCALE, intensity = 1.0f),
                isBuiltIn = true
            ),
            ColorGradePreset(
                id = "builtin_clean_portrait",
                name = "Clean Portrait",
                adjustments = ColorAdjustments(
                    brightness = 0.06f,
                    contrast = 0.08f,
                    shadows = 0.22f,
                    temperature = 0.10f,
                    vibrance = 0.14f,
                    noiseReduction = 0.20f
                ),
                isBuiltIn = true
            )
        )
    }

    // region Color Grade Presets

    suspend fun loadAllColorPresets(): List<ColorGradePreset> = withContext(Dispatchers.IO) {
        BuiltInColorPresets + loadCustomPresetsInternal()
    }

    suspend fun saveCustomPreset(
        name: String,
        adjustments: ColorAdjustments,
        filter: FilterConfig
    ): ColorGradePreset = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(28).ifBlank { "Custom Grade" }
        val entry = ColorGradePreset(
            id = "custom_${UUID.randomUUID()}",
            name = cleanName,
            adjustments = adjustments,
            filter = filter,
            isBuiltIn = false
        )
        val current = loadCustomPresetsInternal().toMutableList()
        current.add(0, entry)
        persistCustomPresets(current)
        entry
    }

    suspend fun deleteCustomPreset(presetId: String): List<ColorGradePreset> = withContext(Dispatchers.IO) {
        val remaining = loadCustomPresetsInternal().filterNot { it.id == presetId }
        persistCustomPresets(remaining)
        BuiltInColorPresets + remaining
    }

    private fun loadCustomPresetsInternal(): List<ColorGradePreset> {
        if (!presetsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(presetsFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val adjObj = obj.optJSONObject("adjustments")
                    val filtObj = obj.optJSONObject("filter")
                    add(
                        ColorGradePreset(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", "Custom Preset"),
                            adjustments = adjObj?.let { parseAdjustments(it) } ?: ColorAdjustments(),
                            filter = filtObj?.let { parseFilter(it) } ?: FilterConfig(),
                            isBuiltIn = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistCustomPresets(presets: List<ColorGradePreset>) {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("adjustments", serializeAdjustments(p.adjustments))
                    put("filter", serializeFilter(p.filter))
                }
            )
        }
        presetsFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    private fun serializeAdjustments(a: ColorAdjustments): JSONObject = JSONObject().apply {
        put("brightness", a.brightness.toDouble()); put("contrast", a.contrast.toDouble())
        put("exposure", a.exposure.toDouble()); put("saturation", a.saturation.toDouble())
        put("vibrance", a.vibrance.toDouble()); put("temperature", a.temperature.toDouble())
        put("tint", a.tint.toDouble()); put("highlights", a.highlights.toDouble())
        put("shadows", a.shadows.toDouble()); put("whites", a.whites.toDouble())
        put("blacks", a.blacks.toDouble()); put("gamma", a.gamma.toDouble())
        put("levelsBlack", a.levelsBlack.toDouble()); put("levelsMid", a.levelsMid.toDouble())
        put("levelsWhite", a.levelsWhite.toDouble()); put("curveShadow", a.curveShadow.toDouble())
        put("curveMidtone", a.curveMidtone.toDouble()); put("curveHighlight", a.curveHighlight.toDouble())
        put("hslHueShift", a.hslHueShift.toDouble()); put("hslSaturation", a.hslSaturation.toDouble())
        put("hslLightness", a.hslLightness.toDouble()); put("colorBalanceRed", a.colorBalanceRed.toDouble())
        put("colorBalanceGreen", a.colorBalanceGreen.toDouble()); put("colorBalanceBlue", a.colorBalanceBlue.toDouble())
        put("vignette", a.vignette.toDouble()); put("grain", a.grain.toDouble())
        put("noiseReduction", a.noiseReduction.toDouble())
    }

    private fun parseAdjustments(j: JSONObject): ColorAdjustments = ColorAdjustments(
        brightness = j.optDouble("brightness", 0.0).toFloat(),
        contrast = j.optDouble("contrast", 0.0).toFloat(),
        exposure = j.optDouble("exposure", 0.0).toFloat(),
        saturation = j.optDouble("saturation", 0.0).toFloat(),
        vibrance = j.optDouble("vibrance", 0.0).toFloat(),
        temperature = j.optDouble("temperature", 0.0).toFloat(),
        tint = j.optDouble("tint", 0.0).toFloat(),
        highlights = j.optDouble("highlights", 0.0).toFloat(),
        shadows = j.optDouble("shadows", 0.0).toFloat(),
        whites = j.optDouble("whites", 0.0).toFloat(),
        blacks = j.optDouble("blacks", 0.0).toFloat(),
        gamma = j.optDouble("gamma", 1.0).toFloat(),
        levelsBlack = j.optDouble("levelsBlack", 0.0).toFloat(),
        levelsMid = j.optDouble("levelsMid", 1.0).toFloat(),
        levelsWhite = j.optDouble("levelsWhite", 1.0).toFloat(),
        curveShadow = j.optDouble("curveShadow", 0.0).toFloat(),
        curveMidtone = j.optDouble("curveMidtone", 0.0).toFloat(),
        curveHighlight = j.optDouble("curveHighlight", 0.0).toFloat(),
        hslHueShift = j.optDouble("hslHueShift", 0.0).toFloat(),
        hslSaturation = j.optDouble("hslSaturation", 0.0).toFloat(),
        hslLightness = j.optDouble("hslLightness", 0.0).toFloat(),
        colorBalanceRed = j.optDouble("colorBalanceRed", 0.0).toFloat(),
        colorBalanceGreen = j.optDouble("colorBalanceGreen", 0.0).toFloat(),
        colorBalanceBlue = j.optDouble("colorBalanceBlue", 0.0).toFloat(),
        vignette = j.optDouble("vignette", 0.0).toFloat(),
        grain = j.optDouble("grain", 0.0).toFloat(),
        noiseReduction = j.optDouble("noiseReduction", 0.0).toFloat()
    )

    private fun serializeFilter(f: FilterConfig): JSONObject = JSONObject().apply {
        put("preset", f.preset.name)
        put("intensity", f.intensity.toDouble())
        put("radius", f.radius.toDouble())
        put("duotoneDarkColor", f.duotoneDarkColor)
        put("duotoneLightColor", f.duotoneLightColor)
    }

    private fun parseFilter(j: JSONObject): FilterConfig = FilterConfig(
        preset = runCatching { FilterPreset.valueOf(j.optString("preset")) }.getOrDefault(FilterPreset.NONE),
        intensity = j.optDouble("intensity", 0.7).toFloat(),
        radius = j.optDouble("radius", 8.0).toFloat(),
        duotoneDarkColor = j.optInt("duotoneDarkColor", 0xFF18222F.toInt()),
        duotoneLightColor = j.optInt("duotoneLightColor", 0xFF4EDBA9.toInt())
    )

    // endregion

    // region Custom .TTF / .OTF Font Importer

    suspend fun listImportedFonts(): List<CustomFontEntry> = withContext(Dispatchers.IO) {
        val files = fontsDir.listFiles { f ->
            f.isFile && (f.name.endsWith(".ttf", ignoreCase = true) || f.name.endsWith(".otf", ignoreCase = true))
        } ?: return@withContext emptyList()
        files.sortedByDescending { it.lastModified() }.map { f ->
            val cleanDisplay = f.nameWithoutExtension
                .substringAfter("__", f.nameWithoutExtension)
                .replace('_', ' ')
                .trim()
                .ifBlank { f.nameWithoutExtension }
            CustomFontEntry(
                id = f.name,
                displayName = cleanDisplay,
                filePath = f.absolutePath
            )
        }
    }

    suspend fun importFontFromUri(uri: Uri): CustomFontEntry = withContext(Dispatchers.IO) {
        val rawName = queryDisplayName(uri) ?: "CustomFont.ttf"
        val lower = rawName.lowercase()
        val ext = when {
            lower.endsWith(".otf") -> "otf"
            lower.endsWith(".ttf") -> "ttf"
            else -> throw IllegalArgumentException("Please select a valid .ttf or .otf font file.")
        }
        val safeBase = rawName.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9\\u0980-\\u09FF _-]"), "")
            .trim()
            .replace(' ', '_')
            .take(32)
            .ifBlank { "CustomFont" }
        val uniquePrefix = UUID.randomUUID().toString().take(8)
        val destFile = File(fontsDir, "${uniquePrefix}__${safeBase}.$ext")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                val copied = input.copyTo(output)
                if (copied < 256L || copied > 24L * 1024L * 1024L) {
                    destFile.delete()
                    throw IllegalArgumentException("Font file size is invalid.")
                }
            }
        } ?: throw IllegalArgumentException("Unable to read selected font file.")

        // Validate the font file can actually be parsed by Android Typeface
        val parsed = runCatching { Typeface.createFromFile(destFile) }.getOrNull()
        if (parsed == null) {
            destFile.delete()
            throw IllegalArgumentException("Unsupported or corrupted .ttf/.otf font file.")
        }

        CustomFontEntry(
            id = destFile.name,
            displayName = safeBase.replace('_', ' '),
            filePath = destFile.absolutePath
        )
    }

    suspend fun deleteImportedFont(fontId: String): List<CustomFontEntry> = withContext(Dispatchers.IO) {
        val target = File(fontsDir, File(fontId).name)
        if (target.exists() && target.parentFile == fontsDir) {
            runCatching { target.delete() }
        }
        listImportedFonts()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx) else null
            } else null
        }
    }

    // endregion
}
