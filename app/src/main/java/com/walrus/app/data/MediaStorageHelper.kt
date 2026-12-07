package com.walrus.app.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.walrus.app.R
import java.io.File
import java.io.IOException

data class ExportedMediaResult(
    val displayPath: String,
    val contentUri: Uri?
)

object MediaStorageHelper {

    private const val WALRUS_FOLDER = "Walrus"

    /**
     * Directorio público objetivo: /storage/emulated/0/Download/Walrus
     */
    fun getPublicWalrusDir(): File {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(downloadsDir, WALRUS_FOLDER)
    }

    /**
     * Comprueba si la app tiene permiso para escribir directamente en /storage/emulated/0/Download/Walrus
     * desde el proceso nativo de yt-dlp.
     */
    fun hasDirectPublicWriteAccess(context: Context): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                Environment.isExternalStorageManager()
            }
            else -> {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    /**
     * Asegura que exista /storage/emulated/0/Download/Walrus cuando hay acceso directo.
     */
    fun ensurePublicWalrusDir(context: Context): File {
        val dir = getPublicWalrusDir()
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException(context.getString(R.string.error_create_folder, dir.absolutePath))
        }
        return dir
    }

    /**
     * Crea una carpeta temporal aislada dentro de cacheDir para usar como respaldo
     * cuando el usuario aún no concede MANAGE_EXTERNAL_STORAGE en Android 11+.
     */
    fun createTempDownloadDir(context: Context): File {
        val tempDir = File(context.cacheDir, "walrus_tmp_${System.currentTimeMillis()}")
        if (!tempDir.exists()) {
            tempDir.mkdirs()
        }
        return tempDir
    }

    /**
     * Notifica al MediaStore (Galería / Reproductor de música) sobre archivos guardados directamente.
     */
    fun scanFiles(context: Context, files: List<File>) {
        if (files.isEmpty()) return
        val paths = files.map { it.absolutePath }.toTypedArray()
        val mimeTypes = files.map { guessMimeType(it) }.toTypedArray()
        MediaScannerConnection.scanFile(context.applicationContext, paths, mimeTypes, null)
    }

    /**
     * Respaldo con MediaStore.Downloads para Android 10+ (API 29+) cuando no se tiene acceso
     * directo POSIX al almacenamiento público. Guarda en Download/Walrus y registra automáticamente en galería.
     */
    fun exportFileToMediaStoreDownloads(context: Context, sourceFile: File): ExportedMediaResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val destDir = ensurePublicWalrusDir(context)
            val destFile = File(destDir, sourceFile.name)
            sourceFile.copyTo(destFile, overwrite = true)
            scanFiles(context, listOf(destFile))
            return ExportedMediaResult(
                displayPath = destFile.absolutePath,
                contentUri = getShareableUri(context, destFile)
            )
        }

        val mimeType = guessMimeType(sourceFile)
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$WALRUS_FOLDER"
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val itemUri = resolver.insert(collection, values)
            ?: throw IOException(context.getString(R.string.error_mediastore_create_entry, sourceFile.name))

        try {
            resolver.openOutputStream(itemUri)?.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output)
                }
            } ?: throw IOException(context.getString(R.string.error_mediastore_open_stream))

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(itemUri, null, null)
            throw e
        }

        val publicPath = "${getPublicWalrusDir().absolutePath}/${sourceFile.name}"
        val exportedFile = File(publicPath)
        if (exportedFile.exists()) {
            scanFiles(context, listOf(exportedFile))
        }
        return ExportedMediaResult(
            displayPath = publicPath,
            contentUri = itemUri
        )
    }

    fun getShareableUri(context: Context, file: File): Uri? = runCatching {
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }.getOrNull()

    fun guessMimeType(file: File): String {
        val ext = file.extension.lowercase()
        return when (ext) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "m4a" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "opus" -> "audio/opus"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
        }
    }
}
