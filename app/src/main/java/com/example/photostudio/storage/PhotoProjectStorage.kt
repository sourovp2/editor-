package com.example.photostudio.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.photostudio.adjustment.ColorAdjustments
import com.example.photostudio.filter.FilterConfig
import com.example.photostudio.filter.FilterPreset
import com.example.photostudio.layer.LayerTransform
import com.example.photostudio.layer.LayerType
import com.example.photostudio.layer.PhotoBlendMode
import com.example.photostudio.layer.PhotoDocument
import com.example.photostudio.layer.PhotoLayer
import com.example.photostudio.layer.ShapeKind
import com.example.photostudio.layer.ShapeLayerSpec
import com.example.photostudio.layer.TextFontOption
import com.example.photostudio.layer.TextLayerSpec
import com.example.photostudio.render.RenderEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Entity(tableName = "photo_projects")
data class PhotoProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val layerCount: Int,
    val thumbnailPath: String,
    val projectFilePath: String,
    val originTag: String = "Canvas",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface PhotoProjectDao {
    @Query("SELECT * FROM photo_projects ORDER BY updatedAtMillis DESC")
    fun observeAllProjects(): Flow<List<PhotoProjectEntity>>

    @Query("SELECT * FROM photo_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): PhotoProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: PhotoProjectEntity)

    @Query("DELETE FROM photo_projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}

@Database(entities = [PhotoProjectEntity::class], version = 1, exportSchema = false)
abstract class PhotoStudioDatabase : RoomDatabase() {
    abstract fun projectDao(): PhotoProjectDao

    companion object {
        @Volatile
        private var INSTANCE: PhotoStudioDatabase? = null

        fun getInstance(context: Context): PhotoStudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhotoStudioDatabase::class.java,
                    "pixelforge_photo_studio_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

/**
 * Native editable `.pfs` (PixelForge Studio) archive format serializer & deserializer.
 * Stores manifest.json + lossless PNG layer bitmaps + mask PNGs inside a standard ZIP container.
 */
object PfsProjectSerializer {

    suspend fun saveToPfsFile(
        document: PhotoDocument,
        targetPfsFile: File,
        thumbnailFile: File? = null
    ) = withContext(Dispatchers.IO) {
        val manifest = JSONObject().apply {
            put("formatVersion", 1)
            put("projectId", document.projectId)
            put("name", document.name)
            put("canvasWidth", document.canvasWidth)
            put("canvasHeight", document.canvasHeight)
            put("globalAdjustments", adjustmentsToJson(document.globalAdjustments))
            put("activeFilter", filterToJson(document.activeFilter))
            val layersArr = JSONArray()
            document.layers.forEach { layer ->
                layersArr.put(layerToJson(layer))
            }
            put("layers", layersArr)
        }

        targetPfsFile.parentFile?.mkdirs()
        FileOutputStream(targetPfsFile).use { fos ->
            ZipOutputStream(fos).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                document.layers.forEach { layer ->
                    val bmp = layer.rasterBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        zos.putNextEntry(ZipEntry("layers/${layer.id}.png"))
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        zos.write(baos.toByteArray())
                        zos.closeEntry()
                    }
                    val mask = layer.maskBitmap
                    if (layer.hasMask && mask != null && !mask.isRecycled) {
                        zos.putNextEntry(ZipEntry("masks/${layer.id}.png"))
                        val baos = ByteArrayOutputStream()
                        mask.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        zos.write(baos.toByteArray())
                        zos.closeEntry()
                    }
                }
                zos.finish()
            }
        }

        if (thumbnailFile != null) {
            thumbnailFile.parentFile?.mkdirs()
            val preview = RenderEngine.renderComposite(document, maxDimension = 360)
            try {
                FileOutputStream(thumbnailFile).use { fos ->
                    preview.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                    fos.flush()
                }
            } finally {
                preview.recycle()
            }
        }
    }

    suspend fun loadFromPfsFile(pfsFile: File): PhotoDocument = withContext(Dispatchers.IO) {
        require(pfsFile.exists()) { "Project file not found." }
        var manifestJson: String? = null
        val rasterBytes = mutableMapOf<String, ByteArray>()
        val maskBytes = mutableMapOf<String, ByteArray>()

        FileInputStream(pfsFile).use { fis ->
            ZipInputStream(fis).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val bytes = zis.readBytes()
                    when {
                        entry.name == "manifest.json" -> manifestJson = String(bytes, Charsets.UTF_8)
                        entry.name.startsWith("layers/") && entry.name.endsWith(".png") -> {
                            val id = entry.name.removePrefix("layers/").removeSuffix(".png")
                            rasterBytes[id] = bytes
                        }
                        entry.name.startsWith("masks/") && entry.name.endsWith(".png") -> {
                            val id = entry.name.removePrefix("masks/").removeSuffix(".png")
                            maskBytes[id] = bytes
                        }
                    }
                    zis.closeEntry()
                }
            }
        }

        val root = JSONObject(manifestJson ?: error("Invalid .pfs project: missing manifest.json"))
        val layersArr = root.optJSONArray("layers") ?: JSONArray()
        val layers = buildList {
            for (i in 0 until layersArr.length()) {
                val lj = layersArr.getJSONObject(i)
                val id = lj.getString("id")
                val raster = rasterBytes[id]?.let { b ->
                    BitmapFactory.decodeByteArray(b, 0, b.size)?.copy(Bitmap.Config.ARGB_8888, true)
                }
                val mask = maskBytes[id]?.let { b ->
                    BitmapFactory.decodeByteArray(b, 0, b.size)?.copy(Bitmap.Config.ARGB_8888, true)
                }
                add(layerFromJson(lj, raster, mask))
            }
        }

        PhotoDocument(
            projectId = root.optString("projectId", java.util.UUID.randomUUID().toString()),
            name = root.optString("name", "Imported Project"),
            canvasWidth = root.optInt("canvasWidth", 1080).coerceIn(32, 4096),
            canvasHeight = root.optInt("canvasHeight", 1080).coerceIn(32, 4096),
            layers = layers,
            globalAdjustments = root.optJSONObject("globalAdjustments")?.let { adjustmentsFromJson(it) } ?: ColorAdjustments(),
            activeFilter = root.optJSONObject("activeFilter")?.let { filterFromJson(it) } ?: FilterConfig()
        )
    }

    private fun layerToJson(layer: PhotoLayer): JSONObject = JSONObject().apply {
        put("id", layer.id)
        put("name", layer.name)
        put("type", layer.type.name)
        put("parentGroupId", layer.parentGroupId ?: JSONObject.NULL)
        put("visible", layer.visible)
        put("locked", layer.locked)
        put("opacity", layer.opacity.toDouble())
        put("blendMode", layer.blendMode.name)
        put("isClippingMask", layer.isClippingMask)
        put("hasMask", layer.hasMask)
        put("maskInverted", layer.maskInverted)
        put("transform", JSONObject().apply {
            put("offsetX", layer.transform.offsetX.toDouble())
            put("offsetY", layer.transform.offsetY.toDouble())
            put("scaleX", layer.transform.scaleX.toDouble())
            put("scaleY", layer.transform.scaleY.toDouble())
            put("rotationDegrees", layer.transform.rotationDegrees.toDouble())
            put("skewX", layer.transform.skewX.toDouble())
            put("skewY", layer.transform.skewY.toDouble())
            put("perspectiveTopInset", layer.transform.perspectiveTopInset.toDouble())
            put("perspectiveSideInset", layer.transform.perspectiveSideInset.toDouble())
        })
        layer.textSpec?.let { t ->
            put("textSpec", JSONObject().apply {
                put("text", t.text)
                put("fontOption", t.fontOption.name)
                put("customFontPath", t.customFontPath ?: JSONObject.NULL)
                put("customFontName", t.customFontName ?: JSONObject.NULL)
                put("fontSizePx", t.fontSizePx.toDouble())
                put("textColor", t.textColor)
                put("isBold", t.isBold)
                put("isItalic", t.isItalic)
                put("outlineColor", t.outlineColor)
                put("outlineWidthPx", t.outlineWidthPx.toDouble())
                put("shadowRadiusPx", t.shadowRadiusPx.toDouble())
                put("shadowColor", t.shadowColor)
                put("letterSpacing", t.letterSpacing.toDouble())
            })
        }
        layer.shapeSpec?.let { s ->
            put("shapeSpec", JSONObject().apply {
                put("shapeKind", s.shapeKind.name)
                put("widthPx", s.widthPx.toDouble())
                put("heightPx", s.heightPx.toDouble())
                put("fillColor", s.fillColor)
                put("useGradient", s.useGradient)
                put("gradientEndColor", s.gradientEndColor)
                put("strokeColor", s.strokeColor)
                put("strokeWidthPx", s.strokeWidthPx.toDouble())
                put("shadowRadiusPx", s.shadowRadiusPx.toDouble())
                put("stickerSymbol", s.stickerSymbol)
            })
        }
        layer.adjustmentSpec?.let { put("adjustmentSpec", adjustmentsToJson(it)) }
    }

    private fun layerFromJson(j: JSONObject, raster: Bitmap?, mask: Bitmap?): PhotoLayer {
        val tj = j.optJSONObject("transform")
        val transform = if (tj != null) {
            LayerTransform(
                offsetX = tj.optDouble("offsetX", 0.0).toFloat(),
                offsetY = tj.optDouble("offsetY", 0.0).toFloat(),
                scaleX = tj.optDouble("scaleX", 1.0).toFloat(),
                scaleY = tj.optDouble("scaleY", 1.0).toFloat(),
                rotationDegrees = tj.optDouble("rotationDegrees", 0.0).toFloat(),
                skewX = tj.optDouble("skewX", 0.0).toFloat(),
                skewY = tj.optDouble("skewY", 0.0).toFloat(),
                perspectiveTopInset = tj.optDouble("perspectiveTopInset", 0.0).toFloat(),
                perspectiveSideInset = tj.optDouble("perspectiveSideInset", 0.0).toFloat()
            )
        } else LayerTransform()

        val textSpec = j.optJSONObject("textSpec")?.let { t ->
            TextLayerSpec(
                text = t.optString("text", "Text"),
                fontOption = runCatching { TextFontOption.valueOf(t.optString("fontOption")) }.getOrDefault(TextFontOption.SANS),
                customFontPath = t.optString("customFontPath").takeIf { it.isNotBlank() && it != "null" },
                customFontName = t.optString("customFontName").takeIf { it.isNotBlank() && it != "null" },
                fontSizePx = t.optDouble("fontSizePx", 72.0).toFloat(),
                textColor = t.optInt("textColor", 0xFFFFFFFF.toInt()),
                isBold = t.optBoolean("isBold", true),
                isItalic = t.optBoolean("isItalic", false),
                outlineColor = t.optInt("outlineColor", 0xFF000000.toInt()),
                outlineWidthPx = t.optDouble("outlineWidthPx", 0.0).toFloat(),
                shadowRadiusPx = t.optDouble("shadowRadiusPx", 6.0).toFloat(),
                shadowColor = t.optInt("shadowColor", 0x99000000.toInt()),
                letterSpacing = t.optDouble("letterSpacing", 0.0).toFloat()
            )
        }

        val shapeSpec = j.optJSONObject("shapeSpec")?.let { s ->
            ShapeLayerSpec(
                shapeKind = runCatching { ShapeKind.valueOf(s.optString("shapeKind")) }.getOrDefault(ShapeKind.ROUNDED_RECT),
                widthPx = s.optDouble("widthPx", 300.0).toFloat(),
                heightPx = s.optDouble("heightPx", 220.0).toFloat(),
                fillColor = s.optInt("fillColor", 0xFF3E4CE0.toInt()),
                useGradient = s.optBoolean("useGradient", false),
                gradientEndColor = s.optInt("gradientEndColor", 0xFF0F7A5A.toInt()),
                strokeColor = s.optInt("strokeColor", 0xFFFFFFFF.toInt()),
                strokeWidthPx = s.optDouble("strokeWidthPx", 4.0).toFloat(),
                shadowRadiusPx = s.optDouble("shadowRadiusPx", 0.0).toFloat(),
                stickerSymbol = s.optString("stickerSymbol", "★")
            )
        }

        val adjSpec = j.optJSONObject("adjustmentSpec")?.let { adjustmentsFromJson(it) }

        return PhotoLayer(
            id = j.getString("id"),
            name = j.optString("name", "Layer"),
            type = runCatching { LayerType.valueOf(j.optString("type")) }.getOrDefault(LayerType.RASTER),
            parentGroupId = j.optString("parentGroupId").takeIf { it.isNotBlank() && it != "null" },
            visible = j.optBoolean("visible", true),
            locked = j.optBoolean("locked", false),
            opacity = j.optDouble("opacity", 1.0).toFloat(),
            blendMode = runCatching { PhotoBlendMode.valueOf(j.optString("blendMode")) }.getOrDefault(PhotoBlendMode.NORMAL),
            isClippingMask = j.optBoolean("isClippingMask", false),
            hasMask = j.optBoolean("hasMask", false),
            maskInverted = j.optBoolean("maskInverted", false),
            maskBitmap = mask,
            rasterBitmap = raster,
            transform = transform,
            textSpec = textSpec,
            shapeSpec = shapeSpec,
            adjustmentSpec = adjSpec
        )
    }

    private fun adjustmentsToJson(a: ColorAdjustments): JSONObject = JSONObject().apply {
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

    private fun adjustmentsFromJson(j: JSONObject): ColorAdjustments = ColorAdjustments(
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

    private fun filterToJson(f: FilterConfig): JSONObject = JSONObject().apply {
        put("preset", f.preset.name)
        put("intensity", f.intensity.toDouble())
        put("radius", f.radius.toDouble())
        put("duotoneDarkColor", f.duotoneDarkColor)
        put("duotoneLightColor", f.duotoneLightColor)
    }

    private fun filterFromJson(j: JSONObject): FilterConfig = FilterConfig(
        preset = runCatching { FilterPreset.valueOf(j.optString("preset")) }.getOrDefault(FilterPreset.NONE),
        intensity = j.optDouble("intensity", 0.7).toFloat(),
        radius = j.optDouble("radius", 8.0).toFloat(),
        duotoneDarkColor = j.optInt("duotoneDarkColor", 0xFF18222F.toInt()),
        duotoneLightColor = j.optInt("duotoneLightColor", 0xFF4EDBA9.toInt())
    )
}

/**
 * Local Repository combining Room project metadata with local `.pfs` files & crash recovery.
 */
class PhotoProjectRepository(private val context: Context) {

    private val dao = PhotoStudioDatabase.getInstance(context).projectDao()

    private val projectsDir: File
        get() = File(context.filesDir, "pixelforge_projects").apply { if (!exists()) mkdirs() }

    private val autosaveFile: File
        get() = File(projectsDir, "autosave_recovery.pfs")

    val allProjects: Flow<List<PhotoProjectEntity>> = dao.observeAllProjects()

    fun hasCrashRecoverySession(): Boolean = autosaveFile.exists() && autosaveFile.length() > 64L

    suspend fun saveAutosaveRecovery(document: PhotoDocument) {
        runCatching {
            PfsProjectSerializer.saveToPfsFile(document, autosaveFile, thumbnailFile = null)
        }
    }

    suspend fun loadCrashRecovery(): PhotoDocument? = runCatching {
        if (hasCrashRecoverySession()) PfsProjectSerializer.loadFromPfsFile(autosaveFile) else null
    }.getOrNull()

    fun clearCrashRecovery() {
        runCatching { if (autosaveFile.exists()) autosaveFile.delete() }
    }

    suspend fun saveProject(document: PhotoDocument, originTag: String = "Canvas"): PhotoProjectEntity {
        val projectFile = File(projectsDir, "${document.projectId}.pfs")
        val thumbFile = File(projectsDir, "${document.projectId}_thumb.jpg")
        PfsProjectSerializer.saveToPfsFile(document, projectFile, thumbFile)
        val existing = dao.getProjectById(document.projectId)
        val now = System.currentTimeMillis()
        val entity = PhotoProjectEntity(
            id = document.projectId,
            name = document.name.ifBlank { "Untitled Project" },
            width = document.canvasWidth,
            height = document.canvasHeight,
            layerCount = document.layers.size,
            thumbnailPath = thumbFile.absolutePath,
            projectFilePath = projectFile.absolutePath,
            originTag = existing?.originTag ?: originTag,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now
        )
        dao.upsertProject(entity)
        clearCrashRecovery()
        return entity
    }

    suspend fun loadProject(projectId: String): PhotoDocument {
        val entity = dao.getProjectById(projectId) ?: error("Project metadata not found.")
        return PfsProjectSerializer.loadFromPfsFile(File(entity.projectFilePath))
    }

    suspend fun duplicateProject(projectId: String): PhotoProjectEntity {
        val original = loadProject(projectId)
        val copy = original.copy(
            projectId = java.util.UUID.randomUUID().toString(),
            name = "${original.name} Copy"
        )
        return saveProject(copy, originTag = "Duplicate")
    }

    suspend fun renameProject(projectId: String, newName: String) {
        val entity = dao.getProjectById(projectId) ?: return
        val clean = newName.trim().ifBlank { entity.name }
        val doc = PfsProjectSerializer.loadFromPfsFile(File(entity.projectFilePath)).copy(name = clean)
        saveProject(doc, originTag = entity.originTag)
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        val entity = dao.getProjectById(projectId)
        if (entity != null) {
            runCatching { File(entity.projectFilePath).delete() }
            runCatching { File(entity.thumbnailPath).delete() }
        }
        dao.deleteProjectById(projectId)
    }

    suspend fun exportProjectToUserUri(document: PhotoDocument, targetUri: Uri): Long =
        withContext(Dispatchers.IO) {
            val tempPfs = File(context.cacheDir, "pixelforge_exports/${document.projectId}.pfs")
            PfsProjectSerializer.saveToPfsFile(document, tempPfs)
            val bytes = tempPfs.readBytes()
            context.contentResolver.openOutputStream(targetUri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Unable to save .pfs project file.")
            tempPfs.delete()
            bytes.size.toLong()
        }

    suspend fun importProjectFromUserUri(uri: Uri): PhotoDocument = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "pixelforge_exports/import_${System.currentTimeMillis()}.pfs")
        tempFile.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        } ?: error("Unable to open .pfs project file.")
        try {
            val doc = PfsProjectSerializer.loadFromPfsFile(tempFile)
            saveProject(doc, originTag = "Imported .pfs")
            doc
        } finally {
            tempFile.delete()
        }
    }
}
