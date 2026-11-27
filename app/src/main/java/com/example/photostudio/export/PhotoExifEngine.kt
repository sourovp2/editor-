package com.example.photostudio.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class PhotoExifReport(
    val fileName: String,
    val width: Int,
    val height: Int,
    val cameraMake: String?,
    val cameraModel: String?,
    val dateTimeOriginal: String?,
    val exposureTime: String?,
    val fNumber: String?,
    val isoSpeed: String?,
    val focalLength: String?,
    val software: String?,
    val orientationLabel: String,
    val gpsLatitude: Double?,
    val gpsLongitude: Double?,
    val detectedIdentifyingTags: Int
) {
    val hasGpsLocation: Boolean get() = gpsLatitude != null && gpsLongitude != null
    val hasSensitiveMetadata: Boolean get() = hasGpsLocation || detectedIdentifyingTags > 0

    fun formattedGps(): String? {
        val lat = gpsLatitude ?: return null
        val lon = gpsLongitude ?: return null
        val latDir = if (lat >= 0) "N" else "S"
        val lonDir = if (lon >= 0) "E" else "W"
        return String.format(Locale.US, "%.5f° %s, %.5f° %s", kotlin.math.abs(lat), latDir, kotlin.math.abs(lon), lonDir)
    }
}

/**
 * 100% Offline Photo EXIF Metadata Inspector & Privacy Scrubber using AndroidX ExifInterface.
 * Reads hidden camera, lens, timestamp, software, and GPS coordinates directly from SAF URIs
 * or local files, and produces orientation-correct, zero-EXIF clean copies.
 */
object PhotoExifEngine {

    suspend fun inspectFromUri(context: Context, uri: Uri): PhotoExifReport = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(context, uri) ?: "Selected Photo"
        val tempFile = File(context.cacheDir, "exif_inspect_${System.currentTimeMillis()}.tmp")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            } ?: error("Unable to open image for EXIF inspection.")
            inspectFromFile(tempFile, displayName)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun inspectFromFile(file: File, displayName: String = file.name): PhotoExifReport {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)

        val exif = runCatching { ExifInterface(file.absolutePath) }.getOrNull()
        val make = exif?.getAttribute(ExifInterface.TAG_MAKE)?.trim()?.takeIf { it.isNotEmpty() }
        val model = exif?.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
        val dateTime = (exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif?.getAttribute(ExifInterface.TAG_DATETIME))?.trim()?.takeIf { it.isNotEmpty() }
        val exposure = exif?.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.trim()?.takeIf { it.isNotEmpty() }
        val fNumber = exif?.getAttribute(ExifInterface.TAG_F_NUMBER)?.trim()?.takeIf { it.isNotEmpty() }?.let { "f/$it" }
        val iso = exif?.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.trim()?.takeIf { it.isNotEmpty() }?.let { "ISO $it" }
        val focal = exif?.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.trim()?.takeIf { it.isNotEmpty() }
        val software = exif?.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim()?.takeIf { it.isNotEmpty() }
        val orientationInt = exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            ?: ExifInterface.ORIENTATION_NORMAL

        val latLong = exif?.latLong
        val gpsLat = latLong?.getOrNull(0)
        val gpsLon = latLong?.getOrNull(1)

        val identifyingCount = listOfNotNull(
            make, model, dateTime, exposure, fNumber, iso, focal, software,
            if (gpsLat != null && gpsLon != null) "GPS" else null
        ).size

        return PhotoExifReport(
            fileName = displayName,
            width = bounds.outWidth.coerceAtLeast(0),
            height = bounds.outHeight.coerceAtLeast(0),
            cameraMake = make,
            cameraModel = model,
            dateTimeOriginal = dateTime,
            exposureTime = exposure,
            fNumber = fNumber,
            isoSpeed = iso,
            focalLength = focal,
            software = software,
            orientationLabel = orientationLabel(orientationInt),
            gpsLatitude = gpsLat,
            gpsLongitude = gpsLon,
            detectedIdentifyingTags = identifyingCount
        )
    }

    /**
     * Decodes pixels respecting EXIF orientation and re-encodes as a completely clean image
     * with ZERO GPS, camera, software, or timestamp EXIF tags.
     */
    suspend fun scrubExifFromUriToFile(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        format: PhotoExportFormat = PhotoExportFormat.JPG,
        quality: Int = 95
    ): File = withContext(Dispatchers.IO) {
        val tempIn = File(context.cacheDir, "exif_scrub_in_${System.currentTimeMillis()}.tmp")
        try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempIn).use { output -> input.copyTo(output) }
            } ?: error("Unable to read source photo.")
            scrubExifFromFile(tempIn, outputFile, format, quality)
        } finally {
            runCatching { tempIn.delete() }
        }
    }

    fun scrubExifFromFile(
        sourceFile: File,
        outputFile: File,
        format: PhotoExportFormat = PhotoExportFormat.JPG,
        quality: Int = 95
    ): File {
        val orientation = runCatching {
            ExifInterface(sourceFile.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 4096 || bounds.outHeight / sample > 4096) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBmp = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
            ?: error("Unable to decode image for EXIF scrubbing.")
        val uprightBmp = applyExifOrientation(rawBmp, orientation)
        try {
            outputFile.parentFile?.mkdirs()
            val compressFormat = when (format) {
                PhotoExportFormat.PNG -> Bitmap.CompressFormat.PNG
                PhotoExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                else -> Bitmap.CompressFormat.JPEG
            }
            FileOutputStream(outputFile).use { fos ->
                uprightBmp.compress(compressFormat, quality.coerceIn(50, 100), fos)
                fos.flush()
            }
        } finally {
            if (uprightBmp !== rawBmp) uprightBmp.recycle()
            rawBmp.recycle()
        }
        return outputFile
    }

    suspend fun scrubExifFromUriToTargetUri(
        context: Context,
        sourceUri: Uri,
        targetUri: Uri,
        format: PhotoExportFormat = PhotoExportFormat.JPG,
        quality: Int = 95
    ): Long = withContext(Dispatchers.IO) {
        val tempOut = File(context.cacheDir, "exif_clean_${System.currentTimeMillis()}.${format.extension}")
        try {
            scrubExifFromUriToFile(context, sourceUri, tempOut, format, quality)
            val bytes = tempOut.readBytes()
            context.contentResolver.openOutputStream(targetUri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Unable to write scrubbed photo.")
            bytes.size.toLong()
        } finally {
            runCatching { tempOut.delete() }
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun orientationLabel(orientation: Int): String = when (orientation) {
        ExifInterface.ORIENTATION_NORMAL -> "Normal (0°)"
        ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90° CW"
        ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180°"
        ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270° CW"
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flipped Horizontal"
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped Vertical"
        else -> "Standard"
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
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
}
