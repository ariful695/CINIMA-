package com.ariful.euthopiar.update

import android.content.Context
import com.ariful.euthopiar.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class UpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val repository = UpdateRepository(appContext)
    private val downloader = ApkDownloader(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val launchCheckTriggered = AtomicBoolean(false)
    private var activeCheckJob: Job? = null
    private var activeDownloadJob: Job? = null
    private var lastServerBaseUrl: String = BuildConfig.API_BASE_URL

    private val installedVersionCode: Int = BuildConfig.VERSION_CODE
    private val installedVersionName: String = BuildConfig.VERSION_NAME

    private val _uiState = MutableStateFlow(
        UpdateUiState(
            phase = UpdatePhase.Idle,
            dialogVisible = false,
            bannerVisible = false,
            currentVersionName = installedVersionName,
            currentVersionCode = installedVersionCode
        )
    )
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    fun checkOnLaunch(serverBaseUrl: String) {
        if (!launchCheckTriggered.compareAndSet(false, true)) return
        lastServerBaseUrl = serverBaseUrl
        performCheck(serverBaseUrl = serverBaseUrl, isManual = false)
    }

    fun checkManually(serverBaseUrl: String, onUpToDate: () -> Unit = {}) {
        lastServerBaseUrl = serverBaseUrl
        performCheck(serverBaseUrl = serverBaseUrl, isManual = true, onUpToDate = onUpToDate)
    }

    private fun performCheck(
        serverBaseUrl: String,
        isManual: Boolean,
        onUpToDate: () -> Unit = {}
    ) {
        if (activeDownloadJob?.isActive == true) {
            _uiState.update { it.copy(dialogVisible = true) }
            return
        }
        if (activeCheckJob?.isActive == true) return

        activeCheckJob = scope.launch {
            if (isManual) {
                _uiState.update { it.copy(phase = UpdatePhase.Checking) }
            }

            when (val result = repository.fetchRemoteConfig(serverBaseUrl)) {
                is FetchConfigResult.Success -> {
                    handleConfigResult(
                        config = result.config,
                        isManual = isManual,
                        onUpToDate = onUpToDate
                    )
                }

                is FetchConfigResult.Failure -> {
                    val cached = result.cachedConfig
                    if (cached != null && cached.isMandatoryFor(installedVersionCode)) {
                        // Cached mandatory update exists: block access with Retry rather than letting incompatible app run,
                        // while allowing Retry if network was temporarily down.
                        _uiState.update {
                            it.copy(
                                phase = UpdatePhase.Error(
                                    config = cached,
                                    isMandatory = true,
                                    message = "A mandatory update (v${cached.latestVersion}) is required. ${result.errorMessage}",
                                    isFetchError = true
                                ),
                                dialogVisible = true,
                                bannerVisible = false
                            )
                        }
                    } else if (isManual) {
                        _uiState.update {
                            it.copy(
                                phase = UpdatePhase.Error(
                                    config = null,
                                    isMandatory = false,
                                    message = result.errorMessage,
                                    isFetchError = true
                                ),
                                dialogVisible = true,
                                bannerVisible = false
                            )
                        }
                    } else {
                        // Startup network failure without confirmed mandatory update: never lock user out
                        _uiState.update { it.copy(phase = UpdatePhase.Idle) }
                    }
                }
            }
        }
    }

    private fun handleConfigResult(
        config: UpdateConfig,
        isManual: Boolean,
        onUpToDate: () -> Unit
    ) {
        if (!config.isUpdateAvailableFor(installedVersionCode)) {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.UpToDate(installedVersionName, installedVersionCode),
                    dialogVisible = false,
                    bannerVisible = false
                )
            }
            if (isManual) onUpToDate()
            return
        }

        val mandatory = config.isMandatoryFor(installedVersionCode)
        _uiState.update { current ->
            // Do not show duplicate dialogs if the exact same version is already open
            val alreadyOpenSame = current.dialogVisible && when (val p = current.phase) {
                is UpdatePhase.Available -> p.config.latestVersionCode == config.latestVersionCode
                is UpdatePhase.Downloading -> p.config.latestVersionCode == config.latestVersionCode
                is UpdatePhase.Verifying -> p.config.latestVersionCode == config.latestVersionCode
                is UpdatePhase.PermissionRequired -> p.config.latestVersionCode == config.latestVersionCode
                is UpdatePhase.ReadyToInstall -> p.config.latestVersionCode == config.latestVersionCode
                else -> false
            }
            if (alreadyOpenSame && !isManual) {
                current
            } else {
                current.copy(
                    phase = UpdatePhase.Available(config = config, isMandatory = mandatory),
                    dialogVisible = true,
                    bannerVisible = false
                )
            }
        }
    }

    fun startUpdate() {
        val currentPhase = _uiState.value.phase
        val config = when (currentPhase) {
            is UpdatePhase.Available -> currentPhase.config
            is UpdatePhase.Error -> currentPhase.config
            is UpdatePhase.ReadyToInstall -> {
                proceedToInstall(currentPhase.config, currentPhase.isMandatory, currentPhase.apkFile)
                return
            }
            is UpdatePhase.PermissionRequired -> {
                proceedToInstall(currentPhase.config, currentPhase.isMandatory, currentPhase.apkFile)
                return
            }
            else -> null
        } ?: return

        val mandatory = config.isMandatoryFor(installedVersionCode)
        if (activeDownloadJob?.isActive == true) return

        activeDownloadJob = scope.launch {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.Downloading(
                        config = config,
                        isMandatory = mandatory,
                        bytesDownloaded = 0L,
                        totalBytes = config.fileSizeBytes,
                        progressPercent = 0
                    ),
                    dialogVisible = true,
                    bannerVisible = false
                )
            }

            val downloadResult = downloader.downloadApk(config) { downloaded, total, percent ->
                _uiState.update {
                    it.copy(
                        phase = UpdatePhase.Downloading(
                            config = config,
                            isMandatory = mandatory,
                            bytesDownloaded = downloaded,
                            totalBytes = total,
                            progressPercent = percent
                        )
                    )
                }
            }

            val apkFile = downloadResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        phase = UpdatePhase.Error(
                            config = config,
                            isMandatory = mandatory,
                            message = err.localizedMessage ?: "Failed to download update package.",
                            isFetchError = false
                        ),
                        dialogVisible = true
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    phase = UpdatePhase.Verifying(config = config, isMandatory = mandatory)
                )
            }

            when (val verifyResult = ApkInstaller.verifyDownloadedApk(appContext, apkFile, config, installedVersionCode)) {
                is ApkVerificationResult.Verified -> {
                    proceedToInstall(config, mandatory, apkFile)
                }

                is ApkVerificationResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            phase = UpdatePhase.Error(
                                config = config,
                                isMandatory = mandatory,
                                message = verifyResult.reason,
                                isFetchError = false
                            ),
                            dialogVisible = true
                        )
                    }
                }
            }
        }
    }

    private fun proceedToInstall(config: UpdateConfig, mandatory: Boolean, apkFile: File) {
        if (!apkFile.exists()) {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.Error(
                        config = config,
                        isMandatory = mandatory,
                        message = "Downloaded APK file could not be found. Please download again.",
                        isFetchError = false
                    ),
                    dialogVisible = true
                )
            }
            return
        }

        if (!ApkInstaller.canRequestPackageInstalls(appContext)) {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.PermissionRequired(
                        config = config,
                        isMandatory = mandatory,
                        apkFile = apkFile
                    ),
                    dialogVisible = true
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                phase = UpdatePhase.ReadyToInstall(
                    config = config,
                    isMandatory = mandatory,
                    apkFile = apkFile
                ),
                dialogVisible = true
            )
        }

        val launchRes = ApkInstaller.launchSystemInstaller(appContext, apkFile)
        if (launchRes.isFailure) {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.Error(
                        config = config,
                        isMandatory = mandatory,
                        message = launchRes.exceptionOrNull()?.localizedMessage
                            ?: "Unable to open Android system installer.",
                        isFetchError = false
                    ),
                    dialogVisible = true
                )
            }
        }
    }

    fun onHostResumed() {
        val phase = _uiState.value.phase
        if (phase is UpdatePhase.PermissionRequired && ApkInstaller.canRequestPackageInstalls(appContext)) {
            proceedToInstall(phase.config, phase.isMandatory, phase.apkFile)
        }
    }

    fun retry() {
        val phase = _uiState.value.phase
        if (phase is UpdatePhase.Error) {
            if (phase.isFetchError || phase.config == null) {
                performCheck(serverBaseUrl = lastServerBaseUrl, isManual = true)
            } else {
                startUpdate()
            }
        } else {
            performCheck(serverBaseUrl = lastServerBaseUrl, isManual = true)
        }
    }

    fun dismissOptionalUpdate() {
        val phase = _uiState.value.phase
        val isMandatory = when (phase) {
            is UpdatePhase.Available -> phase.isMandatory
            is UpdatePhase.Downloading -> phase.isMandatory
            is UpdatePhase.Verifying -> phase.isMandatory
            is UpdatePhase.PermissionRequired -> phase.isMandatory
            is UpdatePhase.ReadyToInstall -> phase.isMandatory
            is UpdatePhase.Error -> phase.isMandatory
            else -> false
        }
        if (isMandatory) return

        downloader.cancel()
        activeDownloadJob?.cancel()

        val hasConfig = when (phase) {
            is UpdatePhase.Available -> true
            is UpdatePhase.Downloading -> true
            is UpdatePhase.Verifying -> true
            is UpdatePhase.PermissionRequired -> true
            is UpdatePhase.ReadyToInstall -> true
            is UpdatePhase.Error -> phase.config != null
            else -> false
        }

        val nextPhase = when (phase) {
            is UpdatePhase.Downloading -> UpdatePhase.Available(phase.config, phase.isMandatory)
            is UpdatePhase.Verifying -> UpdatePhase.Available(phase.config, phase.isMandatory)
            is UpdatePhase.Error -> if (phase.config != null) UpdatePhase.Available(phase.config, phase.isMandatory) else UpdatePhase.Idle
            else -> phase
        }

        _uiState.update {
            it.copy(
                phase = nextPhase,
                dialogVisible = false,
                bannerVisible = hasConfig
            )
        }
    }

    fun openFromBanner() {
        _uiState.update {
            it.copy(dialogVisible = true, bannerVisible = false)
        }
    }

    fun hideBanner() {
        _uiState.update { it.copy(bannerVisible = false) }
    }

    fun release() {
        downloader.cancel()
        scope.cancel()
    }
}
