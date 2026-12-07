package com.walrus.app.model

import androidx.annotation.StringRes
import com.walrus.app.R
import com.walrus.app.data.DownloadProgressState
import com.walrus.app.ui.theme.ThemeMode
import com.yausername.youtubedl_android.YoutubeDL
import java.util.Locale

enum class DownloadFormat(
    @param:StringRes val labelRes: Int,
    val extension: String,
    @param:StringRes val descriptionRes: Int
) {
    VIDEO_MP4(
        labelRes = R.string.format_video_mp4_label,
        extension = "mp4",
        descriptionRes = R.string.format_video_mp4_description
    ),
    AUDIO_M4A(
        labelRes = R.string.format_audio_m4a_label,
        extension = "m4a",
        descriptionRes = R.string.format_audio_m4a_description
    ),
    AUDIO_MP3(
        labelRes = R.string.format_audio_mp3_label,
        extension = "mp3",
        descriptionRes = R.string.format_audio_mp3_description
    )
}

enum class EngineUpdateChannel(
    @param:StringRes val labelRes: Int,
    @param:StringRes val descriptionRes: Int
) {
    STABLE(
        labelRes = R.string.channel_stable_label,
        descriptionRes = R.string.channel_stable_description
    ),
    NIGHTLY(
        labelRes = R.string.channel_nightly_label,
        descriptionRes = R.string.channel_nightly_description
    );

    fun toYoutubeDlChannel(): YoutubeDL.UpdateChannel = when (this) {
        STABLE -> YoutubeDL.UpdateChannel.STABLE
        NIGHTLY -> YoutubeDL.UpdateChannel.NIGHTLY
    }
}

data class VideoMetadata(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Long,
    val thumbnailUrl: String?,
    val extractor: String?
)

data class DownloadProgress(
    val percent: Float = -1f,
    val etaSeconds: Long = -1L,
    val speed: String = "",
    val statusLine: String = ""
)

sealed interface EngineState {
    data object Initializing : EngineState
    data class Ready(val version: String?) : EngineState
    data class Error(val message: String) : EngineState
}

data class WalrusUiState(
    val urlInput: String = "",
    val engineState: EngineState = EngineState.Initializing,
    val isAnalyzing: Boolean = false,
    val analyzeError: String? = null,
    val videoMetadata: VideoMetadata? = null,
    val selectedFormat: DownloadFormat = DownloadFormat.VIDEO_MP4,
    val downloadState: DownloadProgressState = DownloadProgressState.Idle,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val updateChannel: EngineUpdateChannel = EngineUpdateChannel.STABLE,
    val isUpdatingEngine: Boolean = false,
    val snackbarMessage: String? = null
)

fun formatDuration(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "--:--"
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
