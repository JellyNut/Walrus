package com.walrus.app.ui

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.walrus.app.BuildConfig
import com.walrus.app.R
import com.walrus.app.data.AppUpdateManager
import com.walrus.app.data.DownloadProgressState
import com.walrus.app.data.DownloadStateRepository
import com.walrus.app.data.MediaStorageHelper
import com.walrus.app.data.YoutubeDlRequestFactory
import com.walrus.app.model.AppReleaseInfo
import com.walrus.app.model.AppUpdateState
import com.walrus.app.model.DownloadFormat
import com.walrus.app.model.DownloadQueueItem
import com.walrus.app.model.EngineState
import com.walrus.app.model.EngineUpdateChannel
import com.walrus.app.model.PlaylistEntryItem
import com.walrus.app.model.PlaylistMetadata
import com.walrus.app.model.VideoMetadata
import com.walrus.app.model.WalrusUiState
import com.walrus.app.service.DownloadService
import com.walrus.app.ui.theme.ThemeMode
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class WalrusViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        WalrusUiState(
            downloadState = DownloadStateRepository.downloadState.value,
            themeMode = loadThemeMode(),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
            updateChannel = loadUpdateChannel()
        )
    )
    val uiState: StateFlow<WalrusUiState> = _uiState.asStateFlow()

    private val updateMutex = Mutex()

    init {
        observeDownloadServiceState()
        initializeEngines()
        checkForAppUpdates(silent = true)
    }

    /**
     * Observa el repositorio compartido con DownloadService para reflejar progreso,
     * finalización o errores en tiempo real incluso tras volver a abrir la app.
     */
    private fun observeDownloadServiceState() {
        viewModelScope.launch {
            var previousState: DownloadProgressState = DownloadStateRepository.downloadState.value
            DownloadStateRepository.downloadState.collect { newState ->
                val completionMessage = if (
                    previousState is DownloadProgressState.Downloading &&
                    newState is DownloadProgressState.Success
                ) {
                    str(R.string.snackbar_download_completed, newState.fileName)
                } else {
                    null
                }
                previousState = newState
                _uiState.update { state ->
                    state.copy(
                        downloadState = newState,
                        snackbarMessage = completionMessage ?: state.snackbarMessage
                    )
                }
            }
        }
    }

    /**
     * Inicializa YoutubeDL (Python + yt-dlp) y FFmpeg de forma asíncrona en Dispatchers.IO.
     * Si el binario local tiene más de 30 días o falla al leerse su versión, dispara una
     * auto-actualización silenciosa en canal NIGHTLY sin bloquear la interfaz.
     */
    fun initializeEngines() {
        _uiState.update { it.copy(engineState = EngineState.Initializing) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                YoutubeDL.getInstance().init(context)
                FFmpeg.getInstance().init(context)

                val versionResult = runCatching { YoutubeDL.getInstance().version(context) }
                val version = versionResult.getOrNull()
                _uiState.update {
                    it.copy(engineState = EngineState.Ready(version))
                }

                if (versionResult.isFailure || isBinaryOutdated(version)) {
                    launchSilentNightlyAutoUpdate(context)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al inicializar youtubedl-android / FFmpeg", e)
                _uiState.update {
                    it.copy(
                        engineState = EngineState.Error(
                            e.localizedMessage ?: str(R.string.error_engine_extract_binaries)
                        )
                    )
                }
            }
        }
    }

    private fun launchSilentNightlyAutoUpdate(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!updateMutex.tryLock()) return@launch
            try {
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    context,
                    YoutubeDL.UpdateChannel.NIGHTLY
                )
                prefs.edit().putLong(KEY_LAST_AUTO_UPDATE_MS, System.currentTimeMillis()).apply()
                val updatedVersion = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
                if (status == YoutubeDL.UpdateStatus.DONE && !updatedVersion.isNullOrBlank()) {
                    Log.i(TAG, "Auto-actualización silenciosa de yt-dlp (NIGHTLY) completada: v$updatedVersion")
                    _uiState.update { it.copy(engineState = EngineState.Ready(updatedVersion)) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Auto-actualización silenciosa de yt-dlp omitida por error de red/motor", e)
            } finally {
                updateMutex.unlock()
            }
        }
    }

    fun onUrlChange(newUrl: String) {
        _uiState.update {
            it.copy(
                urlInput = newUrl,
                analyzeError = null
            )
        }
    }

    fun onClearUrl() {
        DownloadStateRepository.resetIfNotDownloading()
        _uiState.update {
            it.copy(
                urlInput = "",
                analyzeError = null,
                videoMetadata = null,
                playlistMetadata = null
            )
        }
    }

    fun onFormatSelected(format: DownloadFormat) {
        _uiState.update { it.copy(selectedFormat = format) }
    }

    fun togglePlaylistItem(index: Int) {
        _uiState.update { state ->
            val playlist = state.playlistMetadata ?: return@update state
            if (index !in playlist.entries.indices) return@update state
            val updatedEntries = playlist.entries.mapIndexed { idx, item ->
                if (idx == index) item.copy(isSelected = !item.isSelected) else item
            }
            state.copy(playlistMetadata = playlist.copy(entries = updatedEntries))
        }
    }

    fun setAllPlaylistItemsSelected(selected: Boolean) {
        _uiState.update { state ->
            val playlist = state.playlistMetadata ?: return@update state
            val updatedEntries = playlist.entries.map { it.copy(isSelected = selected) }
            state.copy(playlistMetadata = playlist.copy(entries = updatedEntries))
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _uiState.update { it.copy(dynamicColor = enabled) }
    }

    fun setUpdateChannel(channel: EngineUpdateChannel) {
        prefs.edit().putString(KEY_UPDATE_CHANNEL, channel.name).apply()
        _uiState.update { it.copy(updateChannel = channel) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    /**
     * Extrae metadatos del enlace (video individual o playlist completa con `--flat-playlist --dump-single-json`)
     * sin iniciar la descarga todavía.
     */
    fun analyzeUrl(overrideUrl: String? = null) {
        val targetUrl = (overrideUrl ?: _uiState.value.urlInput).trim()
        if (targetUrl.isBlank()) {
            _uiState.update { it.copy(analyzeError = str(R.string.error_invalid_url)) }
            return
        }
        if (_uiState.value.engineState !is EngineState.Ready) {
            _uiState.update { it.copy(snackbarMessage = str(R.string.snackbar_engine_initializing_wait)) }
            return
        }

        DownloadStateRepository.resetIfNotDownloading()
        _uiState.update {
            it.copy(
                urlInput = targetUrl,
                isAnalyzing = true,
                analyzeError = null,
                videoMetadata = null,
                playlistMetadata = null
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = try {
                    executeAnalyzeJson(
                        targetUrl,
                        YoutubeDlRequestFactory.PRIMARY_YT_PLAYER_CLIENTS
                    )
                } catch (primaryError: Exception) {
                    if (!YoutubeDlRequestFactory.shouldRetryWithFallbackClient(primaryError)) {
                        throw primaryError
                    }
                    Log.w(
                        TAG,
                        "Cliente YouTube primario falló en analyzeUrl; reintentando con ${YoutubeDlRequestFactory.FALLBACK_YT_PLAYER_CLIENTS}",
                        primaryError
                    )
                    executeAnalyzeJson(
                        targetUrl,
                        YoutubeDlRequestFactory.FALLBACK_YT_PLAYER_CLIENTS
                    )
                }

                val type = json.optNonNullString("_type")?.lowercase(Locale.ROOT)
                val entriesArray = json.optJSONArray("entries")
                if (entriesArray != null &&
                    (type == "playlist" || type == "multi_video" || entriesArray.length() > 1)
                ) {
                    val playlist = parsePlaylistMetadata(targetUrl, json, entriesArray)
                    if (playlist.entries.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isAnalyzing = false,
                                videoMetadata = null,
                                playlistMetadata = null,
                                analyzeError = str(R.string.error_playlist_empty)
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isAnalyzing = false,
                                videoMetadata = null,
                                playlistMetadata = playlist,
                                analyzeError = null
                            )
                        }
                    }
                } else {
                    val metadata = parseSingleVideoMetadata(targetUrl, json)
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            videoMetadata = metadata,
                            playlistMetadata = null,
                            analyzeError = null
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al analizar URL", e)
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        videoMetadata = null,
                        playlistMetadata = null,
                        analyzeError = YoutubeDlRequestFactory.sanitizeErrorMessage(
                            e,
                            str(R.string.error_analyze_url)
                        )
                    )
                }
            }
        }
    }

    private fun executeAnalyzeJson(targetUrl: String, playerClients: String): JSONObject {
        val request = YoutubeDlRequestFactory.buildAnalyzeRequest(targetUrl, playerClients)
        val response = YoutubeDL.getInstance().execute(request)
        val rawOutput = response.out
        val jsonStart = rawOutput.indexOf('{')
        if (jsonStart < 0) {
            val stderr = response.err.trim()
            throw IllegalStateException(stderr.ifBlank { str(R.string.error_analyze_url) })
        }
        return JSONObject(rawOutput.substring(jsonStart))
    }

    private fun parseSingleVideoMetadata(targetUrl: String, json: JSONObject): VideoMetadata {
        return VideoMetadata(
            url = json.optNonNullString("webpage_url") ?: targetUrl,
            title = json.optNonNullString("title") ?: str(R.string.video_untitled),
            uploader = json.optNonNullString("uploader") ?: json.optNonNullString("channel"),
            durationSeconds = json.optDurationSeconds(),
            thumbnailUrl = extractBestThumbnail(json),
            extractor = json.optNonNullString("extractor") ?: json.optNonNullString("extractor_key")
        )
    }

    private fun parsePlaylistMetadata(
        targetUrl: String,
        json: JSONObject,
        entriesArray: JSONArray
    ): PlaylistMetadata {
        val rootExtractor = json.optNonNullString("extractor") ?: json.optNonNullString("extractor_key")
        val isYouTubeRoot = rootExtractor?.contains("youtube", ignoreCase = true) == true ||
            targetUrl.contains("youtube.com", ignoreCase = true) ||
            targetUrl.contains("youtu.be", ignoreCase = true)

        val entries = buildList {
            for (i in 0 until entriesArray.length()) {
                val entry = entriesArray.optJSONObject(i) ?: continue
                val rawTitle = entry.optNonNullString("title")
                val duration = entry.optDurationSeconds()
                if (rawTitle != null && isUnavailableEntryTitle(rawTitle) && duration <= 0L) {
                    continue
                }

                val entryId = entry.optNonNullString("id") ?: "item_$i"
                val ieKey = entry.optNonNullString("ie_key") ?: entry.optNonNullString("extractor")
                val isYouTubeEntry = ieKey?.contains("youtube", ignoreCase = true) == true || isYouTubeRoot

                val resolvedUrl = resolveEntryUrl(entry, entryId, isYouTubeEntry) ?: continue
                val thumbnail = extractBestThumbnail(entry) ?: if (isYouTubeEntry && YOUTUBE_ID_REGEX.matches(entryId)) {
                    "https://i.ytimg.com/vi/$entryId/hqdefault.jpg"
                } else {
                    null
                }

                add(
                    PlaylistEntryItem(
                        id = entryId,
                        url = resolvedUrl,
                        title = rawTitle ?: str(R.string.video_untitled),
                        uploader = entry.optNonNullString("uploader") ?: entry.optNonNullString("channel"),
                        durationSeconds = duration,
                        thumbnailUrl = thumbnail,
                        isSelected = true
                    )
                )
            }
        }

        return PlaylistMetadata(
            url = json.optNonNullString("webpage_url") ?: targetUrl,
            title = json.optNonNullString("title") ?: str(R.string.playlist_untitled),
            uploader = json.optNonNullString("uploader") ?: json.optNonNullString("channel"),
            thumbnailUrl = extractBestThumbnail(json) ?: entries.firstOrNull()?.thumbnailUrl,
            extractor = rootExtractor,
            entries = entries
        )
    }

    private fun resolveEntryUrl(
        entry: JSONObject,
        entryId: String,
        isYouTubeEntry: Boolean
    ): String? {
        val webpageUrl = entry.optNonNullString("webpage_url")
        if (webpageUrl != null && webpageUrl.startsWith("http", ignoreCase = true)) {
            return webpageUrl
        }
        val rawUrl = entry.optNonNullString("url")
        if (rawUrl != null && rawUrl.startsWith("http", ignoreCase = true)) {
            return rawUrl
        }
        if (isYouTubeEntry && YOUTUBE_ID_REGEX.matches(entryId)) {
            return "https://www.youtube.com/watch?v=$entryId"
        }
        return null
    }

    private fun extractBestThumbnail(json: JSONObject): String? {
        json.optNonNullString("thumbnail")?.let { return it }
        val thumbnails = json.optJSONArray("thumbnails") ?: return null
        var bestUrl: String? = null
        var bestScore = Int.MIN_VALUE

        for (i in 0 until thumbnails.length()) {
            val thumb = thumbnails.optJSONObject(i) ?: continue
            val url = thumb.optNonNullString("url") ?: continue
            val width = thumb.optInt("width", 0)
            // Prioriza miniaturas nítidas (~320-640px) sin descargar banners gigantes innecesarios
            val score = when {
                width in 300..640 -> 10_000 + width
                width > 640 -> 8_000 - (width - 640)
                width > 0 -> width
                else -> i
            }
            if (score >= bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun isUnavailableEntryTitle(title: String): Boolean {
        val lower = title.trim().lowercase(Locale.ROOT)
        return lower == "[deleted video]" ||
            lower == "[private video]" ||
            lower == "[unavailable video]"
    }

    private fun JSONObject.optNonNullString(key: String): String? {
        if (isNull(key)) return null
        return optString(key).trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONObject.optDurationSeconds(): Long {
        if (isNull("duration")) return 0L
        val value = optDouble("duration", Double.NaN)
        return if (!value.isNaN() && value > 0.0) value.toLong() else 0L
    }

    /**
     * Inicia la descarga delegando la ejecución de yt-dlp a DownloadService (Foreground Service)
     * para evitar cortes de red/DNS cuando el usuario sale de la app o apaga la pantalla.
     */
    fun startDownload() {
        val currentState = _uiState.value
        if (currentState.engineState !is EngineState.Ready) {
            showMessage(str(R.string.snackbar_engine_not_ready))
            return
        }
        if (DownloadStateRepository.isDownloading) {
            showMessage(str(R.string.snackbar_download_already_in_progress))
            return
        }

        val context = getApplication<Application>()
        val outputDirPath = MediaStorageHelper.getPublicWalrusDir().absolutePath

        val playlist = currentState.playlistMetadata
        if (playlist != null) {
            val selectedItems = playlist.selectedEntries.map {
                DownloadQueueItem(url = it.url, title = it.title)
            }
            if (selectedItems.isEmpty()) {
                showMessage(str(R.string.error_no_videos_selected))
                return
            }
            DownloadService.startPlaylistDownload(
                context = context,
                items = selectedItems,
                format = currentState.selectedFormat,
                outputDirPath = outputDirPath
            )
            return
        }

        val targetUrl = (currentState.videoMetadata?.url ?: currentState.urlInput).trim()
        if (targetUrl.isBlank()) {
            _uiState.update { it.copy(analyzeError = str(R.string.error_url_required_before_download)) }
            return
        }

        DownloadService.startDownload(
            context = context,
            url = targetUrl,
            format = currentState.selectedFormat,
            outputDirPath = outputDirPath,
            title = currentState.videoMetadata?.title
        )
    }

    fun cancelDownload() {
        DownloadService.cancelDownload(getApplication())
        showMessage(str(R.string.snackbar_canceling_download))
    }

    /**
     * Actualiza el binario yt-dlp localmente usando el canal STABLE o NIGHTLY.
     */
    fun updateEngine(channel: EngineUpdateChannel = _uiState.value.updateChannel) {
        if (_uiState.value.isUpdatingEngine) return
        if (_uiState.value.engineState !is EngineState.Ready) {
            showMessage(str(R.string.snackbar_engine_init_before_update))
            return
        }

        setUpdateChannel(channel)
        _uiState.update { it.copy(isUpdatingEngine = true) }

        viewModelScope.launch(Dispatchers.IO) {
            updateMutex.withLock {
                try {
                    val context = getApplication<Application>()
                    val status = YoutubeDL.getInstance().updateYoutubeDL(
                        context,
                        channel.toYoutubeDlChannel()
                    )
                    prefs.edit().putLong(KEY_LAST_AUTO_UPDATE_MS, System.currentTimeMillis()).apply()
                    val newVersion = YoutubeDL.getInstance().version(context)
                    val displayVersion = newVersion ?: str(R.string.engine_version_unknown)
                    val channelLabel = str(channel.labelRes)
                    val message = when (status) {
                        YoutubeDL.UpdateStatus.DONE ->
                            str(R.string.snackbar_engine_updated, channelLabel, displayVersion)
                        YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ->
                            str(R.string.snackbar_engine_up_to_date, channelLabel, displayVersion)
                        null ->
                            str(R.string.snackbar_engine_update_finished, channelLabel)
                    }
                    _uiState.update {
                        it.copy(
                            isUpdatingEngine = false,
                            engineState = EngineState.Ready(newVersion),
                            snackbarMessage = message
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error actualizando yt-dlp", e)
                    _uiState.update {
                        it.copy(
                            isUpdatingEngine = false,
                            snackbarMessage = str(
                                R.string.snackbar_engine_update_error,
                                e.localizedMessage ?: str(R.string.error_no_details)
                            )
                        )
                    }
                }
            }
        }
    }

    /**
     * Consulta la API de GitHub Releases para comprobar si hay actualizaciones de la app Walrus.
     * Si [silent] es verdadero, ignora errores de red y no muestra avisos cuando ya está al día.
     */
    fun checkForAppUpdates(silent: Boolean = false) {
        if (!silent) {
            _uiState.update { it.copy(appUpdateState = AppUpdateState.Checking) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val releaseInfo = AppUpdateManager.fetchLatestRelease()
                val currentVersion = BuildConfig.VERSION_NAME

                if (releaseInfo != null && AppUpdateManager.isNewerVersion(releaseInfo.versionName, currentVersion)) {
                    _uiState.update {
                        it.copy(
                            appUpdateState = AppUpdateState.UpdateAvailable(releaseInfo),
                            showAppUpdateDialog = true
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            appUpdateState = AppUpdateState.UpToDate,
                            snackbarMessage = if (!silent) str(R.string.app_update_up_to_date, currentVersion) else it.snackbarMessage
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al comprobar actualizaciones de Walrus", e)
                if (!silent) {
                    _uiState.update {
                        it.copy(
                            appUpdateState = AppUpdateState.Error(e.localizedMessage ?: str(R.string.error_no_details)),
                            snackbarMessage = str(R.string.app_update_error, e.localizedMessage ?: "")
                        )
                    }
                }
            }
        }
    }

    /**
     * Descarga el APK de la release e inicia la instalación.
     */
    fun downloadAndInstallUpdate(context: Context, releaseInfo: AppReleaseInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update {
                    it.copy(
                        appUpdateState = AppUpdateState.Downloading(
                            percent = 0f,
                            downloadedBytes = 0L,
                            totalBytes = releaseInfo.sizeBytes
                        ),
                        showAppUpdateDialog = true
                    )
                }

                val apkFile = AppUpdateManager.downloadApk(
                    context = context,
                    releaseInfo = releaseInfo,
                    onProgress = { percent, downloadedBytes, totalBytes ->
                        _uiState.update { state ->
                            state.copy(
                                appUpdateState = AppUpdateState.Downloading(
                                    percent = percent,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes
                                )
                            )
                        }
                    }
                )

                _uiState.update {
                    it.copy(
                        appUpdateState = AppUpdateState.ReadyToInstall(apkFile, releaseInfo)
                    )
                }

                withContext(Dispatchers.Main) {
                    AppUpdateManager.installApk(context, apkFile)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al descargar la actualización de Walrus", e)
                _uiState.update {
                    it.copy(
                        appUpdateState = AppUpdateState.Error(e.localizedMessage ?: str(R.string.error_no_details)),
                        snackbarMessage = str(R.string.app_update_error, e.localizedMessage ?: "")
                    )
                }
            }
        }
    }

    /**
     * Lanza el intent de instalación de un APK previamente descargado.
     */
    fun installDownloadedApk(context: Context, apkFile: File) {
        AppUpdateManager.installApk(context, apkFile)
    }

    fun dismissAppUpdateDialog() {
        _uiState.update { it.copy(showAppUpdateDialog = false) }
    }

    fun showAppUpdateDialog() {
        _uiState.update { it.copy(showAppUpdateDialog = true) }
    }

    private fun str(@StringRes resId: Int, vararg args: Any): String =
        getApplication<Application>().getString(resId, *args)

    /**
     * Comprueba si la versión local de yt-dlp (formato YYYY.MM.DD...) tiene más de 30 días
     * o no se pudo determinar.
     */
    private fun isBinaryOutdated(version: String?): Boolean {
        if (version.isNullOrBlank()) return true
        val match = VERSION_DATE_REGEX.find(version.trim())
        if (match == null) {
            val lastCheckMs = prefs.getLong(KEY_LAST_AUTO_UPDATE_MS, 0L)
            return lastCheckMs == 0L || (System.currentTimeMillis() - lastCheckMs) > AUTO_UPDATE_MAX_AGE_MS
        }
        val year = match.groupValues[1].toIntOrNull() ?: return true
        val month = match.groupValues[2].toIntOrNull() ?: return true
        val day = match.groupValues[3].toIntOrNull() ?: return true

        val binaryDateMillis = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, 0, 0, 0)
        }.timeInMillis

        return (System.currentTimeMillis() - binaryDateMillis) > AUTO_UPDATE_MAX_AGE_MS
    }

    private fun loadThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    private fun loadUpdateChannel(): EngineUpdateChannel {
        val raw = prefs.getString(KEY_UPDATE_CHANNEL, EngineUpdateChannel.STABLE.name)
        return EngineUpdateChannel.entries.firstOrNull { it.name == raw } ?: EngineUpdateChannel.STABLE
    }

    companion object {
        private const val TAG = "WalrusViewModel"
        private const val PREFS_NAME = "walrus_preferences"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_UPDATE_CHANNEL = "update_channel"
        private const val KEY_LAST_AUTO_UPDATE_MS = "last_auto_update_ms"

        private val AUTO_UPDATE_MAX_AGE_MS = TimeUnit.DAYS.toMillis(30)

        // Extrae la fecha inicial de versiones yt-dlp como "2026.10.22" o "2026.10.22.232812"
        private val VERSION_DATE_REGEX = Regex("""^(\d{4})\.(\d{2})\.(\d{2})""")
        private val YOUTUBE_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    }
}
