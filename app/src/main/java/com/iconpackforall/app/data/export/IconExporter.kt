package com.iconpackforall.app.data.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.iconpackforall.app.engine.AdaptiveIconLayers
import com.iconpackforall.app.engine.ThemeRecipeBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ZipIconEntry(
    val fileNameBase: String,
    val previewBitmap: Bitmap,
    val adaptiveLayers: AdaptiveIconLayers? = null
)

/**
 * Handles saving PNG icons & Android Adaptive Icon layers to device Pictures (MediaStore),
 * packaging batch ZIP archives (for Samsung Theme Park / sharing), saving internal library PNGs,
 * and exporting/importing `.ipfa` offline theme recipe bundles.
 */
object IconExporter {

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Saves a single PNG bitmap to `Pictures/IconPackForAllIcons` using Scoped Storage MediaStore.
     */
    suspend fun savePngToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(fileName).let {
                if (it.endsWith(".png", ignoreCase = true)) it else "$it.png"
            }
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/IconPackForAllIcons"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create MediaStore entry for $safeName")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Unable to encode $safeName" }
                } ?: error("Unable to open output stream for $uri")
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) } // no empty leftovers in the gallery
                throw e
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            uri
        }
    }

    /**
     * Saves an Android Adaptive Icon 3-file set (`_preview.png`, `_foreground.png`, `_background.png`).
     */
    suspend fun saveAdaptiveSetToGallery(
        context: Context,
        layers: AdaptiveIconLayers,
        baseName: String
    ): Result<List<Uri>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = sanitizeFileName(baseName)
            listOf(
                savePngToGallery(context, layers.preview, "${clean}_preview.png").getOrThrow(),
                savePngToGallery(context, layers.foreground, "${clean}_foreground.png").getOrThrow(),
                savePngToGallery(context, layers.background, "${clean}_background.png").getOrThrow()
            )
        }
    }

    /**
     * Writes a batch of rendered icons (and optional adaptive icon layer folders) into a ZIP stream.
     */
    suspend fun writeZipArchive(
        outputStream: OutputStream,
        entries: List<ZipIconEntry>,
        includeAdaptiveLayers: Boolean
    ): Int = streamZipArchive(outputStream, includeAdaptiveLayers) { emit -> entries.forEach { emit(it) } }

    /**
     * Same archive, but icons are produced one at a time so a phone with hundreds of apps never has to
     * hold every full-size bitmap in memory at once.
     */
    suspend fun streamZipArchive(
        outputStream: OutputStream,
        includeAdaptiveLayers: Boolean,
        produce: suspend (emit: suspend (ZipIconEntry) -> Unit) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        var writtenFiles = 0
        ZipOutputStream(outputStream).use { zip ->
            val usedNames = HashSet<String>()
            produce { item ->
                var cleanBase = sanitizeFileName(item.fileNameBase)
                var suffix = 1
                while (!usedNames.add(cleanBase)) {
                    cleanBase = "${sanitizeFileName(item.fileNameBase)}_${suffix++}"
                }

                writeBitmapZipEntry(zip, "icons/$cleanBase.png", item.previewBitmap)
                writtenFiles++

                if (includeAdaptiveLayers && item.adaptiveLayers != null) {
                    writeBitmapZipEntry(
                        zip,
                        "adaptive/$cleanBase/foreground.png",
                        item.adaptiveLayers.foreground
                    )
                    writeBitmapZipEntry(
                        zip,
                        "adaptive/$cleanBase/background.png",
                        item.adaptiveLayers.background
                    )
                    writtenFiles += 2
                }
            }
        }
        writtenFiles
    }

    /**
     * Saves a rendered custom icon PNG into internal app storage for Room library & 1x1 widgets.
     */
    suspend fun saveInternalIconPng(
        context: Context,
        bitmap: Bitmap,
        nameHint: String
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "saved_icons").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileName(nameHint)}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file.absolutePath
    }

    /**
     * Serializes a [ThemeRecipeBundle] into a human-readable `.ipfa` JSON string.
     */
    fun serializeRecipeBundle(bundle: ThemeRecipeBundle): String {
        return prettyJson.encodeToString(bundle)
    }

    /**
     * Parses a `.ipfa` JSON string back into a [ThemeRecipeBundle].
     */
    fun deserializeRecipeBundle(jsonContent: String): Result<ThemeRecipeBundle> = runCatching {
        prettyJson.decodeFromString<ThemeRecipeBundle>(jsonContent)
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]+"), "_")
            .trim('_', '.')
            .take(80)
        return cleaned.ifBlank { "icon" }
    }

    private fun writeBitmapZipEntry(zip: ZipOutputStream, entryName: String, bitmap: Bitmap) {
        val bytes = ByteArrayOutputStream().use { baos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(bytes)
        zip.closeEntry()
    }
}
