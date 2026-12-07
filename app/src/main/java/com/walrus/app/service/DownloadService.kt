package com.walrus.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.walrus.app.MainActivity
import com.walrus.app.R
import com.walrus.app.data.DownloadProgressState
import com.walrus.app.data.DownloadStateRepository
import com.walrus.app.data.MediaStorageHelper
import com.walrus.app.data.YoutubeDlRequestFactory
import com.walrus.app.model.DownloadFormat
import com.walrus.app.model.DownloadProgress
import com.walrus.app.model.formatDuration
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var notificationManager: NotificationManager

    @Volatile
    private var activeProcessId: String? = null
    private var activeDownloadJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_DOWNLOAD -> {
                cancelActiveDownload()
                return START_NOT_STICKY
            }
            ACTION_START_DOWNLOAD -> {
                val url = intent.getStringExtra(EXTRA_URL)?.trim().orEmpty()
                val formatName = intent.getStringExtra(EXTRA_FORMAT)
                val outputDirPath = intent.getStringExtra(EXTRA_OUTPUT_DIR)
                    ?: MediaStorageHelper.getPublicWalrusDir().absolutePath
                val displayTitle = intent.getStringExtra(EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.notification_default_title)

                if (url.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                val format = DownloadFormat.entries.firstOrNull { it.name == formatName }
                    ?: DownloadFormat.VIDEO_MP4

                // Inicia inmediatamente en primer plano para evitar ForegroundServiceDidNotStartInTimeException
                val initialNotification = buildProgressNotification(
                    title = displayTitle,
                    progress = DownloadProgress(
                        percent = -1f,
                        etaSeconds = -1L,
                        speed = "",
                        statusLine = getString(R.string.download_status_preparing)
                    )
                )
                startForegroundCompat(initialNotification)

                if (activeDownloadJob?.isActive == true) {
                    Log.w(TAG, "Ya hay una descarga activa; se ignora la solicitud duplicada.")
                    return START_NOT_STICKY
                }

                launchDownload(
                    url = url,
                    format = format,
                    outputDirPath = outputDirPath,
                    displayTitle = displayTitle
                )
            }
            else -> {
                if (activeDownloadJob?.isActive != true) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val processId = activeProcessId
        activeProcessId = null
        if (processId != null) {
            runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID_PROGRESS,
            notification,
            foregroundType
        )
    }

    private fun launchDownload(
        url: String,
        format: DownloadFormat,
        outputDirPath: String,
        displayTitle: String
    ) {
        activeDownloadJob = serviceScope.launch {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                WAKE_LOCK_TAG
            ).apply {
                setReferenceCounted(false)
            }

            var workingDir: File? = null
            var useDirectPublicStorage = false

            try {
                // Mantiene CPU activa mientras dura la descarga aunque se apague la pantalla
                wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)

                // Asegura inicialización del motor si el proceso fue recreado por el sistema
                runCatching {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                }

                useDirectPublicStorage = MediaStorageHelper.hasDirectPublicWriteAccess(applicationContext)
                workingDir = if (useDirectPublicStorage) {
                    File(outputDirPath).apply {
                        if (!exists() && !mkdirs()) {
                            throw IOException(getString(R.string.error_create_folder, absolutePath))
                        }
                    }
                } else {
                    MediaStorageHelper.createTempDownloadDir(applicationContext)
                }

                val downloadStartMillis = System.currentTimeMillis() - 1_000L
                val processId = "walrus_dl_$downloadStartMillis"
                activeProcessId = processId

                val initialProgress = DownloadProgress(
                    percent = -1f,
                    etaSeconds = -1L,
                    speed = "",
                    statusLine = getString(R.string.download_status_preparing)
                )
                DownloadStateRepository.update(DownloadProgressState.Downloading(initialProgress))

                var lastNotificationUpdateMs = 0L
                val progressCallback: (Float, Long, String) -> Unit = { progress, etaInSeconds, line ->
                    val parsedSpeed = YoutubeDlRequestFactory.extractSpeed(line)
                    val cleanLine = line.trim()
                    var latestProgress = initialProgress

                    DownloadStateRepository.updateProgress { previous ->
                        latestProgress = DownloadProgress(
                            percent = progress.coerceIn(-1f, 100f),
                            etaSeconds = etaInSeconds,
                            speed = parsedSpeed ?: previous?.speed.orEmpty(),
                            statusLine = cleanLine.ifBlank { getString(R.string.download_status_processing_ytdlp) }
                        )
                        latestProgress
                    }

                    val now = SystemClock.elapsedRealtime()
                    if (now - lastNotificationUpdateMs >= NOTIFICATION_THROTTLE_MS || progress >= 100f) {
                        lastNotificationUpdateMs = now
                        notificationManager.notify(
                            NOTIFICATION_ID_PROGRESS,
                            buildProgressNotification(displayTitle, latestProgress)
                        )
                    }
                }

                val targetDir = requireNotNull(workingDir)
                val primaryRequest = YoutubeDlRequestFactory.buildDownloadRequest(
                    url = url,
                    outputDir = targetDir,
                    format = format,
                    playerClients = YoutubeDlRequestFactory.PRIMARY_YT_PLAYER_CLIENTS
                )

                try {
                    YoutubeDL.getInstance().execute(primaryRequest, processId, progressCallback)
                } catch (primaryError: Exception) {
                    if (primaryError is CancellationException ||
                        activeProcessId == null ||
                        !YoutubeDlRequestFactory.shouldRetryWithFallbackClient(primaryError)
                    ) {
                        throw primaryError
                    }

                    Log.w(
                        TAG,
                        "Cliente YouTube primario falló en DownloadService; reintentando con ${YoutubeDlRequestFactory.FALLBACK_YT_PLAYER_CLIENTS}",
                        primaryError
                    )
                    val retryProgress = DownloadProgress(
                        percent = -1f,
                        etaSeconds = -1L,
                        speed = "",
                        statusLine = getString(
                            R.string.download_status_retrying_fallback,
                            YoutubeDlRequestFactory.FALLBACK_YT_PLAYER_CLIENTS
                        )
                    )
                    DownloadStateRepository.update(DownloadProgressState.Downloading(retryProgress))
                    notificationManager.notify(
                        NOTIFICATION_ID_PROGRESS,
                        buildProgressNotification(displayTitle, retryProgress)
                    )

                    val fallbackRequest = YoutubeDlRequestFactory.buildDownloadRequest(
                        url = url,
                        outputDir = targetDir,
                        format = format,
                        playerClients = YoutubeDlRequestFactory.FALLBACK_YT_PLAYER_CLIENTS
                    )
                    YoutubeDL.getInstance().execute(fallbackRequest, processId, progressCallback)
                }

                val producedFiles = targetDir
                    .listFiles()
                    ?.filter { it.isFile && it.lastModified() >= downloadStartMillis }
                    ?.sortedByDescending { it.lastModified() }
                    .orEmpty()

                val primaryFile = producedFiles.firstOrNull()
                val finalPath: String
                val finalName: String
                val openUri: Uri?
                val mimeType: String?

                if (useDirectPublicStorage) {
                    MediaStorageHelper.scanFiles(applicationContext, producedFiles)
                    finalPath = primaryFile?.absolutePath ?: outputDirPath
                    finalName = primaryFile?.name ?: getString(R.string.download_default_file_name)
                    openUri = primaryFile?.let { MediaStorageHelper.getShareableUri(applicationContext, it) }
                    mimeType = primaryFile?.let { MediaStorageHelper.guessMimeType(it) }
                } else {
                    if (primaryFile != null) {
                        val exported = MediaStorageHelper.exportFileToMediaStoreDownloads(
                            applicationContext,
                            primaryFile
                        )
                        finalPath = exported.displayPath
                        finalName = primaryFile.name
                        openUri = exported.contentUri
                        mimeType = MediaStorageHelper.guessMimeType(primaryFile)
                    } else {
                        finalPath = outputDirPath
                        finalName = getString(R.string.download_default_file_name)
                        openUri = null
                        mimeType = null
                    }
                    targetDir.deleteRecursively()
                }

                DownloadStateRepository.update(
                    DownloadProgressState.Success(
                        savedPath = finalPath,
                        fileName = finalName
                    )
                )

                showCompletedNotification(
                    fileName = finalName,
                    contentUri = openUri,
                    mimeType = mimeType
                )
            } catch (e: CancellationException) {
                if (!useDirectPublicStorage) workingDir?.deleteRecursively()
                DownloadStateRepository.update(DownloadProgressState.Idle)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error durante la descarga en DownloadService", e)
                if (!useDirectPublicStorage) workingDir?.deleteRecursively()
                val isCancelledByUser = activeProcessId == null
                if (isCancelledByUser) {
                    DownloadStateRepository.update(DownloadProgressState.Idle)
                } else {
                    val errorMessage = e.localizedMessage ?: getString(R.string.error_download_generic)
                    DownloadStateRepository.update(DownloadProgressState.Error(errorMessage))
                    showErrorNotification(displayTitle, errorMessage)
                }
            } finally {
                activeProcessId = null
                if (wakeLock.isHeld) {
                    wakeLock.release()
                }
                ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun cancelActiveDownload() {
        val processId = activeProcessId
        activeProcessId = null
        serviceScope.launch {
            if (processId != null) {
                runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
            }
        }
        activeDownloadJob?.cancel()
        DownloadStateRepository.update(DownloadProgressState.Idle)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildProgressNotification(
        title: String,
        progress: DownloadProgress
    ): Notification {
        val isIndeterminate = progress.percent < 0f
        val percentInt = progress.percent.toInt().coerceIn(0, 100)

        val telemetry = buildString {
            if (!isIndeterminate) {
                append(String.format(Locale.US, "%.1f%%", progress.percent))
            } else {
                append(getString(R.string.download_status_processing))
            }
            if (progress.speed.isNotBlank()) {
                append(" · ").append(progress.speed)
            }
            if (progress.etaSeconds >= 0L) {
                append(" · ").append(
                    getString(R.string.notification_eta_value, formatDuration(progress.etaSeconds))
                )
            }
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, DownloadService::class.java).apply {
            action = ACTION_CANCEL_DOWNLOAD
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_CANCEL,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(telemetry)
            .setSubText(progress.statusLine.take(60))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, percentInt, isIndeterminate)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_cancel),
                cancelPendingIntent
            )
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun showCompletedNotification(
        fileName: String,
        contentUri: Uri?,
        mimeType: String?
    ) {
        val tapIntent = if (contentUri != null) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_FILE,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_COMPLETED)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(getString(R.string.notification_completed_title))
            .setContentText(fileName)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    getString(R.string.notification_completed_big_text, fileName)
                )
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_RESULT, notification)
    }

    private fun showErrorNotification(title: String, message: String) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_COMPLETED)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(getString(R.string.notification_error_title))
            .setContentText("$title: $message")
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_RESULT, notification)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val progressChannel = NotificationChannel(
            CHANNEL_ID_PROGRESS,
            getString(R.string.channel_progress_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_progress_description)
            setShowBadge(false)
        }

        val completedChannel = NotificationChannel(
            CHANNEL_ID_COMPLETED,
            getString(R.string.channel_completed_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.channel_completed_description)
        }

        notificationManager.createNotificationChannel(progressChannel)
        notificationManager.createNotificationChannel(completedChannel)
    }

    companion object {
        private const val TAG = "DownloadService"
        private const val WAKE_LOCK_TAG = "Walrus::DownloadWakeLock"
        private val WAKE_LOCK_TIMEOUT_MS = TimeUnit.HOURS.toMillis(2)
        private const val NOTIFICATION_THROTTLE_MS = 400L

        private const val CHANNEL_ID_PROGRESS = "walrus_download_progress"
        private const val CHANNEL_ID_COMPLETED = "walrus_download_completed"
        private const val NOTIFICATION_ID_PROGRESS = 1001
        private const val NOTIFICATION_ID_RESULT = 1002

        private const val REQUEST_CODE_OPEN_APP = 2001
        private const val REQUEST_CODE_CANCEL = 2002
        private const val REQUEST_CODE_OPEN_FILE = 2003

        const val ACTION_START_DOWNLOAD = "com.walrus.app.action.START_DOWNLOAD"
        const val ACTION_CANCEL_DOWNLOAD = "com.walrus.app.action.CANCEL_DOWNLOAD"

        const val EXTRA_URL = "extra_url"
        const val EXTRA_FORMAT = "extra_format"
        const val EXTRA_OUTPUT_DIR = "extra_output_dir"
        const val EXTRA_TITLE = "extra_title"

        fun startDownload(
            context: Context,
            url: String,
            format: DownloadFormat,
            outputDirPath: String,
            title: String?
        ) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_FORMAT, format.name)
                putExtra(EXTRA_OUTPUT_DIR, outputDirPath)
                putExtra(EXTRA_TITLE, title)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancelDownload(context: Context) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
            }
            context.startService(intent)
        }
    }
}
