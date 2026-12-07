package com.walrus.app.data

import com.walrus.app.model.DownloadFormat
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/**
 * Constructor compartido de peticiones yt-dlp con opciones de red resilientes
 * para Android y mitigación de YouTube SABR.
 */
object YoutubeDlRequestFactory {

    private const val SOCKET_TIMEOUT_SECONDS = "30"
    private const val RETRIES_COUNT = "10"
    private const val FRAGMENT_RETRIES_COUNT = "10"

    const val PRIMARY_YT_PLAYER_CLIENTS = "android,web"
    const val FALLBACK_YT_PLAYER_CLIENTS = "tv,mweb"

    // Extrae velocidades típicas de yt-dlp como "2.84MiB/s", "512.0KiB/s" o "1.2GB/s"
    private val SPEED_REGEX = Regex("""at\s+([0-9]+(?:\.[0-9]+)?[KMGTP]?i?B/s)""")

    fun buildInfoRequest(
        url: String,
        playerClients: String = PRIMARY_YT_PLAYER_CLIENTS
    ): YoutubeDLRequest = YoutubeDLRequest(url).apply {
        applyResilienceAndExtractorOptions(playerClients)
        addOption("--no-playlist")
    }

    fun buildDownloadRequest(
        url: String,
        outputDir: File,
        format: DownloadFormat,
        playerClients: String = PRIMARY_YT_PLAYER_CLIENTS
    ): YoutubeDLRequest = YoutubeDLRequest(url).apply {
        applyResilienceAndExtractorOptions(playerClients)
        addOption("--no-playlist")
        addOption("--no-mtime")
        addOption("-o", "${outputDir.absolutePath}/%(title).180B.%(ext)s")

        when (format) {
            DownloadFormat.VIDEO_MP4 -> {
                addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best")
                addOption("--merge-output-format", "mp4")
            }
            DownloadFormat.AUDIO_M4A -> {
                addOption("-x")
                addOption("--audio-format", "m4a")
                addOption("--audio-quality", "0")
            }
            DownloadFormat.AUDIO_MP3 -> {
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "0")
            }
        }
    }

    fun shouldRetryWithFallbackClient(error: Throwable): Boolean {
        val msg = buildString {
            append(error.message.orEmpty())
            error.cause?.message?.let { append(' ').append(it) }
        }.lowercase()
        return msg.contains("sabr") ||
            msg.contains("page needs to be reloaded") ||
            msg.contains("http error 403") ||
            msg.contains("forbidden") ||
            msg.contains("requested format is not available") ||
            msg.contains("unable to extract")
    }

    fun extractSpeed(line: String): String? {
        return SPEED_REGEX.find(line)?.groupValues?.getOrNull(1)
    }

    private fun YoutubeDLRequest.applyResilienceAndExtractorOptions(playerClients: String) {
        addOption("--force-ipv4")
        addOption("--socket-timeout", SOCKET_TIMEOUT_SECONDS)
        addOption("--retries", RETRIES_COUNT)
        addOption("--fragment-retries", FRAGMENT_RETRIES_COUNT)
        addOption("--extractor-args", "youtube:player_client=$playerClients")
    }
}
