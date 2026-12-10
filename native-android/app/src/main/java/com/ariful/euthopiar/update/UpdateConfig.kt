package com.ariful.euthopiar.update

import java.io.File

data class UpdateConfig(
    val appName: String,
    val latestVersion: String,
    val latestVersionCode: Int,
    val minimumSupportedVersionCode: Int,
    val downloadUrl: String,
    val sha256: String,
    val fileSizeBytes: Long,
    val releaseNotes: String,
    val forceUpdate: Boolean,
    val updatedAt: String = ""
) {
    fun isUpdateAvailableFor(installedVersionCode: Int): Boolean =
        latestVersionCode > installedVersionCode &&
            downloadUrl.startsWith("https://", ignoreCase = true)

    fun isMandatoryFor(installedVersionCode: Int): Boolean =
        isUpdateAvailableFor(installedVersionCode) &&
            (forceUpdate || installedVersionCode < minimumSupportedVersionCode)
}

sealed interface UpdatePhase {
    data object Idle : UpdatePhase
    data object Checking : UpdatePhase
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int
    ) : UpdatePhase

    data class Available(
        val config: UpdateConfig,
        val isMandatory: Boolean
    ) : UpdatePhase

    data class Downloading(
        val config: UpdateConfig,
        val isMandatory: Boolean,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : UpdatePhase

    data class Verifying(
        val config: UpdateConfig,
        val isMandatory: Boolean
    ) : UpdatePhase

    data class PermissionRequired(
        val config: UpdateConfig,
        val isMandatory: Boolean,
        val apkFile: File
    ) : UpdatePhase

    data class ReadyToInstall(
        val config: UpdateConfig,
        val isMandatory: Boolean,
        val apkFile: File
    ) : UpdatePhase

    data class Error(
        val config: UpdateConfig?,
        val isMandatory: Boolean,
        val message: String,
        val isFetchError: Boolean
    ) : UpdatePhase
}

data class UpdateUiState(
    val phase: UpdatePhase = UpdatePhase.Idle,
    val dialogVisible: Boolean = false,
    val bannerVisible: Boolean = false,
    val currentVersionName: String = "",
    val currentVersionCode: Int = 0
)
