package com.walrus.app.data

import com.walrus.app.model.DownloadProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface DownloadProgressState {
    data object Idle : DownloadProgressState
    data class Downloading(val progress: DownloadProgress) : DownloadProgressState
    data class Success(val savedPath: String, val fileName: String) : DownloadProgressState
    data class Error(val message: String) : DownloadProgressState
}

/**
 * Repositorio compartido entre DownloadService y WalrusViewModel para mantener
 * sincronizada la barra de progreso incluso si el usuario sale y vuelve a abrir la app.
 */
object DownloadStateRepository {

    private val _downloadState = MutableStateFlow<DownloadProgressState>(DownloadProgressState.Idle)
    val downloadState: StateFlow<DownloadProgressState> = _downloadState.asStateFlow()

    val isDownloading: Boolean
        get() = _downloadState.value is DownloadProgressState.Downloading

    fun update(state: DownloadProgressState) {
        _downloadState.value = state
    }

    fun updateProgress(transform: (DownloadProgress?) -> DownloadProgress) {
        val current = (_downloadState.value as? DownloadProgressState.Downloading)?.progress
        _downloadState.value = DownloadProgressState.Downloading(transform(current))
    }

    fun resetIfNotDownloading() {
        if (_downloadState.value !is DownloadProgressState.Downloading) {
            _downloadState.value = DownloadProgressState.Idle
        }
    }
}
