package com.walrus.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.walrus.app.model.AppReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

object AppUpdateManager {

    private const val TAG = "AppUpdateManager"
    private const val GITHUB_RELEASE_URL = "https://api.github.com/repos/JellyNut/Walrus/releases/latest"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Consulta la API de GitHub Releases para obtener la última versión publicada.
     * Retorna [AppReleaseInfo] si hay una versión válida con un activo .apk, o null si no la hay.
     */
    suspend fun fetchLatestRelease(): AppReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(GITHUB_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Walrus-App")
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.w(TAG, "Error al consultar GitHub Releases: HTTP ${response.code}")
                return@withContext null
            }

            val responseBody = response.body?.string() ?: return@withContext null
            val json = JSONObject(responseBody)

            val tagName = json.optString("tag_name", "")
            if (tagName.isBlank()) return@withContext null

            val versionName = tagName.trim().removePrefix("v").removePrefix("V")
            val changelog = json.optString("body", "").trim()
            val assetsArray = json.optJSONArray("assets") ?: return@withContext null

            val apkAssets = mutableListOf<Triple<String, String, Long>>() // name, downloadUrl, size
            for (i in 0 until assetsArray.length()) {
                val assetObj = assetsArray.optJSONObject(i) ?: continue
                val name = assetObj.optString("name", "")
                val url = assetObj.optString("browser_download_url", "")
                val size = assetObj.optLong("size", 0L)
                if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                    apkAssets.add(Triple(name, url, size))
                }
            }

            if (apkAssets.isEmpty()) {
                Log.w(TAG, "No se encontraron activos .apk en la última release")
                return@withContext null
            }

            // Prioriza arm64-v8a, luego arm64, luego universal, o el primero disponible
            val selectedAsset = apkAssets.find { it.first.contains("arm64-v8a", ignoreCase = true) }
                ?: apkAssets.find { it.first.contains("arm64", ignoreCase = true) }
                ?: apkAssets.find { it.first.contains("universal", ignoreCase = true) }
                ?: apkAssets.first()

            AppReleaseInfo(
                versionName = versionName,
                tagName = tagName,
                changelog = changelog,
                downloadUrl = selectedAsset.second,
                fileName = selectedAsset.first,
                sizeBytes = selectedAsset.third
            )
        } catch (e: Exception) {
            Log.e(TAG, "Excepción al consultar GitHub Releases", e)
            null
        }
    }

    /**
     * Compara semánticamente dos versiones (ej. "1.0.1" vs "1.0.0").
     * Retorna verdadero si remoteVersion es estrictamente superior a currentVersion.
     */
    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        return compareSemVer(remoteVersion, currentVersion) > 0
    }

    private fun compareSemVer(v1: String, v2: String): Int {
        val clean1 = v1.trim().removePrefix("v").removePrefix("V")
        val clean2 = v2.trim().removePrefix("v").removePrefix("V")

        val main1 = clean1.split("-", "+")[0]
        val main2 = clean2.split("-", "+")[0]

        val parts1 = main1.split(".").mapNotNull { it.toIntOrNull() }
        val parts2 = main2.split(".").mapNotNull { it.toIntOrNull() }

        val maxLen = maxOf(parts1.size, parts2.size)
        for (i in 0 until maxLen) {
            val p1 = parts1.getOrElse(i) { 0 }
            val p2 = parts2.getOrElse(i) { 0 }
            if (p1 != p2) {
                return p1.compareTo(p2)
            }
        }
        return 0
    }

    /**
     * Descarga el archivo .apk en el directorio privado externo de la app
     * (context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)) reportando el progreso.
     */
    suspend fun downloadApk(
        context: Context,
        releaseInfo: AppReleaseInfo,
        onProgress: (percent: Float, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(releaseInfo.downloadUrl)
            .header("User-Agent", "Walrus-App")
            .build()

        val response = httpClient.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IOException("Error descargando APK: HTTP ${response.code}")
        }

        val body = response.body ?: throw IOException("Cuerpo de respuesta vacío al descargar el APK")
        val totalBytes = if (body.contentLength() > 0) body.contentLength() else releaseInfo.sizeBytes

        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: context.filesDir
        if (!downloadsDir.exists()) {
            downloadsDir.mkdirs()
        }

        val apkFile = File(downloadsDir, releaseInfo.fileName.ifBlank { "walrus-update.apk" })
        if (apkFile.exists()) {
            apkFile.delete()
        }

        body.byteStream().use { input ->
            FileOutputStream(apkFile).use { output ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                var downloadedBytes = 0L

                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    downloadedBytes += bytesRead
                    val percent = if (totalBytes > 0) {
                        (downloadedBytes.toFloat() / totalBytes.toFloat()) * 100f
                    } else {
                        -1f
                    }
                    onProgress(percent, downloadedBytes, totalBytes)
                }
                output.flush()
            }
        }

        apkFile
    }

    /**
     * Lanza la instalación del APK usando FileProvider.
     * Si no tiene permiso de instalar paquetes desconocidos en Android 8+, redirige a Ajustes.
     */
    fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            Log.e(TAG, "El archivo APK no existe: ${apkFile.absolutePath}")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            }
        }

        val contentUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(installIntent)
    }
}
