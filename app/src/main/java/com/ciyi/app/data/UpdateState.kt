package com.ciyi.app.data

import java.io.File

/** WS6/A：应用内更新状态机（VM 驱动 Settings 卡与全局弹窗）。 */
sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class Available(val manifest: UpdateManifest) : UpdateUiState()
    data class Downloading(val versionCode: Int, val bytesRead: Long, val totalBytes: Long) : UpdateUiState()
    data object Verifying : UpdateUiState()
    data class ReadyToInstall(val manifest: UpdateManifest, val file: File) : UpdateUiState()
    data class Failed(val message: String) : UpdateUiState()
}
