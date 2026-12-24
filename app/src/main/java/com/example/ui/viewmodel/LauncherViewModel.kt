package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppLanguage
import com.example.core.LauncherConfig
import com.example.core.LauncherPreferences
import com.example.core.LauncherPreferencesStore
import com.example.core.SampClientInfo
import com.example.core.SampLaunchResult
import com.example.core.SampLauncherBridge
import com.example.core.SecurityUtils
import com.example.data.LauncherRepository
import com.example.database.CachedNewsEntity
import com.example.database.ServerBrandingEntity
import com.example.database.VersionHistoryEntity
import com.example.network.ManifestFileDto
import com.example.network.ServerStatusResponse
import com.example.network.UpdateManifestResponse
import com.example.updater.ApkInstallStatus
import com.example.updater.ApkInstaller
import com.example.updater.DownloadPhase
import com.example.updater.DownloadProgressSnapshot
import com.example.updater.IntegrityScanReport
import com.example.updater.UpdateWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class LauncherDestination {
    SPLASH,
    HOME,
    UPDATE_DOWNLOADING,
    UPDATE_COMPLETE,
    NEWS,
    SETTINGS,
}

enum class FilesStatus {
    CHECKING,
    NOT_VERIFIED,
    READY,
    UPDATE_AVAILABLE,
    CORRUPTED,
}

data class LauncherUiState(
    val destination: LauncherDestination = LauncherDestination.SPLASH,
    val preferences: LauncherPreferences = LauncherPreferences(),
    val branding: ServerBrandingEntity? = null,
    val serverStatus: ServerStatusResponse = ServerStatusResponse(online = false),
    val splashStepIndex: Int = 0,
    val splashProgress: Float = 0.08f,
    val splashErrorNotice: String? = null,
    val filesStatus: FilesStatus = FilesStatus.NOT_VERIFIED,
    val pendingManifest: UpdateManifestResponse? = null,
    val pendingDeltaFiles: List<ManifestFileDto> = emptyList(),
    val showUpdateDialog: Boolean = false,
    val downloadProgress: DownloadProgressSnapshot = DownloadProgressSnapshot(
        currentFile = "",
        downloadedBytes = 0L,
        totalBytes = 0L,
        speedBytesPerSec = 0L,
        remainingFiles = 0,
        totalFiles = 0,
        phase = DownloadPhase.IDLE,
    ),
    val downloadedApkFile: File? = null,
    val needsInstallPermission: Boolean = false,
    val installMessage: String? = null,
    val newsItems: List<CachedNewsEntity> = emptyList(),
    val selectedNewsCategory: String = "all",
    val isRefreshingNews: Boolean = false,
    val versionHistory: List<VersionHistoryEntity> = emptyList(),
    val showRepairDialog: Boolean = false,
    val isScanningFiles: Boolean = false,
    val scanReport: IntegrityScanReport? = null,
    val showVersionHistoryDialog: Boolean = false,
    val showSampClientDialog: Boolean = false,
    val sampClients: List<SampClientInfo> = emptyList(),
    val lastLaunchResult: SampLaunchResult? = null,
    val toastMessage: String? = null,
    val isBackendConnected: Boolean = false,
    val appVersionName: String = "1.0.0",
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val prefsStore = LauncherPreferencesStore(context)
    private val repository = LauncherRepository(context)

    private val _uiState = MutableStateFlow(
        LauncherUiState(appVersionName = readAppVersionName()),
    )
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null
    private var pollingJob: Job? = null
    private val pauseRequested = AtomicBoolean(false)

    init {
        observeLocalStores()
        refreshSampClients()
        runStartupSequence()
    }

    private fun readAppVersionName(): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    private fun observeLocalStores() {
        viewModelScope.launch {
            prefsStore.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            repository.newsFlow.collect { items ->
                _uiState.update { it.copy(newsItems = items) }
            }
        }
        viewModelScope.launch {
            repository.versionHistoryFlow.collect { versions ->
                _uiState.update { it.copy(versionHistory = versions) }
            }
        }
        viewModelScope.launch {
            repository.brandingFlow.collect { brand ->
                _uiState.update { it.copy(branding = brand) }
            }
        }
    }

    fun runStartupSequence() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    destination = LauncherDestination.SPLASH,
                    splashStepIndex = 0,
                    splashProgress = 0.15f,
                    splashErrorNotice = null,
                    filesStatus = FilesStatus.CHECKING,
                )
            }
            val prefs = prefsStore.snapshot()

            // Step 1: Network check
            delay(280)
            val connected = repository.isNetworkConnected()
            _uiState.update { it.copy(splashStepIndex = 1, splashProgress = 0.35f) }

            // Step 2: Fetch branding & app version metadata
            delay(250)
            val brand = if (connected) repository.fetchBranding(prefs.apiBaseUrl) else null
            _uiState.update { it.copy(splashStepIndex = 2, splashProgress = 0.55f) }

            // Step 3: Fetch update manifest & inspect local files
            val manifest = if (connected) repository.fetchAndStoreManifest(prefs.apiBaseUrl) else null
            val deltaFiles: List<ManifestFileDto>
            val fileStatus: FilesStatus
            if (manifest != null) {
                val report = repository.scanLocalIntegrity(manifest.files)
                deltaFiles = report.filesNeedingDownload
                fileStatus = when {
                    report.isHealthy -> FilesStatus.READY
                    report.corruptedCount > 0 -> FilesStatus.CORRUPTED
                    deltaFiles.isNotEmpty() -> FilesStatus.UPDATE_AVAILABLE
                    else -> FilesStatus.READY
                }
                _uiState.update { it.copy(scanReport = report, isBackendConnected = true) }
            } else {
                val cachedReport = repository.scanLocalIntegrity()
                deltaFiles = emptyList()
                fileStatus = if (cachedReport.totalFiles > 0 && cachedReport.isHealthy) {
                    FilesStatus.READY
                } else {
                    FilesStatus.NOT_VERIFIED
                }
                _uiState.update { it.copy(isBackendConnected = false) }
            }

            _uiState.update {
                it.copy(
                    splashStepIndex = 3,
                    splashProgress = 0.78f,
                    filesStatus = fileStatus,
                    pendingManifest = manifest,
                    pendingDeltaFiles = deltaFiles,
                )
            }

            // Step 4: Live SA-MP server status + cached news
            val host = brand?.serverHost ?: prefs.serverHost
            val port = brand?.serverPort ?: prefs.serverPort
            val status = repository.fetchServerStatus(prefs.apiBaseUrl, host, port)
            if (connected) {
                repository.fetchAndStoreNews(prefs.apiBaseUrl)
                repository.fetchAndStoreVersionHistory(prefs.apiBaseUrl, prefs.installedFilesVersion)
            }

            _uiState.update {
                it.copy(
                    splashStepIndex = 4,
                    splashProgress = 1f,
                    serverStatus = status,
                    splashErrorNotice = if (manifest == null) "offline" else null,
                )
            }

            delay(320)

            val isMandatoryOrUrgent = manifest != null &&
                (manifest.releaseType.equals("mandatory", true) || manifest.releaseType.equals("urgent", true))
            val shouldAutoDownload = manifest != null && deltaFiles.isNotEmpty() &&
                (prefs.autoUpdateEnabled || isMandatoryOrUrgent)

            _uiState.update {
                it.copy(
                    destination = LauncherDestination.HOME,
                    showUpdateDialog = false,
                )
            }

            if (shouldAutoDownload) {
                startUpdateDownload(deltaFiles)
            }

            startServerStatusPolling()
        }
    }

    private fun startServerStatusPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(LauncherConfig.STATUS_POLL_INTERVAL_MS)
                val state = _uiState.value
                val host = state.branding?.serverHost ?: state.preferences.serverHost
                val port = state.branding?.serverPort ?: state.preferences.serverPort
                val status = repository.fetchServerStatus(state.preferences.apiBaseUrl, host, port)
                _uiState.update { it.copy(serverStatus = status) }
            }
        }
    }

    fun refreshServerStatusNow() {
        viewModelScope.launch {
            val state = _uiState.value
            val host = state.branding?.serverHost ?: state.preferences.serverHost
            val port = state.branding?.serverPort ?: state.preferences.serverPort
            val status = repository.fetchServerStatus(state.preferences.apiBaseUrl, host, port)
            _uiState.update { it.copy(serverStatus = status) }
        }
    }

    fun navigateTo(destination: LauncherDestination) {
        _uiState.update { it.copy(destination = destination) }
        if (destination == LauncherDestination.NEWS && _uiState.value.newsItems.isEmpty()) {
            refreshNews()
        }
    }

    fun handleBack(): Boolean {
        val state = _uiState.value
        if (state.showSampClientDialog) {
            dismissSampClientDialog()
            return true
        }
        if (state.showRepairDialog) {
            dismissRepairDialog()
            return true
        }
        if (state.showVersionHistoryDialog) {
            dismissVersionHistoryDialog()
            return true
        }
        if (state.showUpdateDialog) {
            val mandatory = state.pendingManifest?.releaseType.equals("mandatory", true)
            if (!mandatory) dismissUpdateDialog()
            return true
        }
        if (state.destination != LauncherDestination.HOME && state.destination != LauncherDestination.SPLASH) {
            if (state.destination == LauncherDestination.UPDATE_DOWNLOADING) {
                pauseDownload()
            }
            _uiState.update { it.copy(destination = LauncherDestination.HOME) }
            return true
        }
        return false
    }

    fun dismissUpdateDialog() {
        val mandatory = _uiState.value.pendingManifest?.releaseType.equals("mandatory", true)
        if (!mandatory) {
            _uiState.update { it.copy(showUpdateDialog = false) }
        }
    }

    fun openUpdateDialogIfAvailable() {
        if (_uiState.value.pendingManifest != null && _uiState.value.pendingDeltaFiles.isNotEmpty()) {
            _uiState.update { it.copy(showUpdateDialog = true) }
        } else {
            openRepairDialogAndScan()
        }
    }

    fun startUpdateDownload(filesOverride: List<ManifestFileDto>? = null) {
        val state = _uiState.value
        val files = filesOverride ?: state.pendingDeltaFiles
        if (files.isEmpty()) {
            openRepairDialogAndScan()
            return
        }

        // Enqueue WorkManager backup task when download runs for background continuity
        UpdateWorker.enqueue(context)

        pauseRequested.set(false)
        val totalSize = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        _uiState.update {
            it.copy(
                showUpdateDialog = false,
                showRepairDialog = false,
                destination = LauncherDestination.UPDATE_DOWNLOADING,
                installMessage = null,
                needsInstallPermission = false,
                downloadProgress = DownloadProgressSnapshot(
                    currentFile = files.first().path,
                    downloadedBytes = 0L,
                    totalBytes = totalSize,
                    speedBytesPerSec = 0L,
                    remainingFiles = files.size,
                    totalFiles = files.size,
                    phase = DownloadPhase.DOWNLOADING,
                ),
            )
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            val result = repository.downloadFiles(
                files = files,
                isPaused = { pauseRequested.get() },
                onProgress = { snapshot ->
                    _uiState.update { it.copy(downloadProgress = snapshot) }
                },
            )

            val manifestVersion = _uiState.value.pendingManifest?.version ?: "unknown"
            val prefs = prefsStore.snapshot()

            when (result.phase) {
                DownloadPhase.COMPLETED -> {
                    prefsStore.setInstalledFilesVersion(manifestVersion)
                    repository.markVersionInstalled(manifestVersion)
                    repository.sendTelemetry(
                        apiBaseUrl = prefs.apiBaseUrl,
                        eventType = "download_complete",
                        manifestVersion = manifestVersion,
                        appVersion = _uiState.value.appVersionName,
                    )
                    _uiState.update {
                        it.copy(
                            downloadProgress = result,
                            downloadedApkFile = result.downloadedApkFile,
                            filesStatus = FilesStatus.READY,
                            pendingDeltaFiles = emptyList(),
                            destination = LauncherDestination.UPDATE_COMPLETE,
                        )
                    }
                }
                DownloadPhase.PAUSED -> {
                    _uiState.update { it.copy(downloadProgress = result) }
                }
                DownloadPhase.ROLLED_BACK -> {
                    repository.sendTelemetry(
                        apiBaseUrl = prefs.apiBaseUrl,
                        eventType = "rollback",
                        manifestVersion = manifestVersion,
                        filePath = result.currentFile,
                        errorDetail = result.errorMessage,
                        appVersion = _uiState.value.appVersionName,
                    )
                    _uiState.update {
                        it.copy(
                            downloadProgress = result,
                            filesStatus = FilesStatus.CORRUPTED,
                        )
                    }
                }
                DownloadPhase.FAILED -> {
                    repository.sendTelemetry(
                        apiBaseUrl = prefs.apiBaseUrl,
                        eventType = "download_failed",
                        manifestVersion = manifestVersion,
                        filePath = result.currentFile,
                        errorDetail = result.errorMessage,
                        appVersion = _uiState.value.appVersionName,
                    )
                    _uiState.update { it.copy(downloadProgress = result) }
                }
                else -> Unit
            }
        }
    }

    fun pauseDownload() {
        pauseRequested.set(true)
    }

    fun resumeDownload() {
        startUpdateDownload(_uiState.value.pendingDeltaFiles)
    }

    fun cancelDownload() {
        pauseRequested.set(true)
        downloadJob?.cancel()
        val mandatory = _uiState.value.pendingManifest?.releaseType.equals("mandatory", true)
        _uiState.update {
            it.copy(
                destination = LauncherDestination.HOME,
                showUpdateDialog = mandatory,
            )
        }
    }

    fun triggerInstallNow() {
        val apkFile = _uiState.value.downloadedApkFile
        if (apkFile != null && apkFile.exists()) {
            when (val status = ApkInstaller.launchInstaller(context, apkFile)) {
                ApkInstallStatus.NeedsPermission -> {
                    _uiState.update {
                        it.copy(needsInstallPermission = true, installMessage = "permission")
                    }
                }
                ApkInstallStatus.InstallerOpened -> {
                    _uiState.update {
                        it.copy(needsInstallPermission = false, installMessage = "opened")
                    }
                }
                is ApkInstallStatus.Error -> {
                    _uiState.update {
                        it.copy(needsInstallPermission = false, installMessage = "error:${status.reason}")
                    }
                }
            }
        } else {
            // Data files were already atomically verified & committed to game_data/
            _uiState.update { it.copy(installMessage = "data_ok") }
        }
    }

    fun openInstallPermissionSettings() {
        ApkInstaller.openInstallPermissionSettings(context)
    }

    fun openManualInstallLink() {
        val url = _uiState.value.branding?.websiteUrl ?: LauncherConfig.DEFAULT_DISCORD_URL
        openExternalUrl(url)
    }

    fun openRepairDialogAndScan() {
        _uiState.update { it.copy(showRepairDialog = true, isScanningFiles = true) }
        viewModelScope.launch {
            val prefs = prefsStore.snapshot()
            val manifest = repository.fetchAndStoreManifest(prefs.apiBaseUrl) ?: _uiState.value.pendingManifest
            val report = repository.scanLocalIntegrity(manifest?.files)
            val newStatus = when {
                report.totalFiles == 0 -> FilesStatus.NOT_VERIFIED
                report.isHealthy -> FilesStatus.READY
                report.corruptedCount > 0 -> FilesStatus.CORRUPTED
                else -> FilesStatus.UPDATE_AVAILABLE
            }
            _uiState.update {
                it.copy(
                    isScanningFiles = false,
                    scanReport = report,
                    pendingManifest = manifest,
                    pendingDeltaFiles = report.filesNeedingDownload,
                    filesStatus = newStatus,
                    isBackendConnected = manifest != null,
                )
            }
        }
    }

    fun dismissRepairDialog() {
        _uiState.update { it.copy(showRepairDialog = false) }
    }

    fun openVersionHistoryDialog() {
        _uiState.update { it.copy(showVersionHistoryDialog = true) }
        viewModelScope.launch {
            val prefs = prefsStore.snapshot()
            repository.fetchAndStoreVersionHistory(prefs.apiBaseUrl, prefs.installedFilesVersion)
        }
    }

    fun dismissVersionHistoryDialog() {
        _uiState.update { it.copy(showVersionHistoryDialog = false) }
    }

    fun refreshNews() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingNews = true) }
            val prefs = prefsStore.snapshot()
            repository.fetchAndStoreNews(prefs.apiBaseUrl)
            _uiState.update { it.copy(isRefreshingNews = false) }
        }
    }

    fun selectNewsCategory(category: String) {
        _uiState.update { it.copy(selectedNewsCategory = category) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsStore.setLanguage(language) }
    }

    fun savePlayerName(name: String): Boolean {
        if (!SecurityUtils.isValidSampNickname(name)) return false
        viewModelScope.launch { prefsStore.setPlayerName(name.trim()) }
        return true
    }

    fun setAutoUpdate(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoUpdate(enabled) }
    }

    fun saveServerAddress(host: String, port: Int): Boolean {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || port !in 1..65535) return false
        viewModelScope.launch {
            prefsStore.setServerAddress(cleanHost, port)
            refreshServerStatusNow()
        }
        return true
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearCache()
            _uiState.update { it.copy(toastMessage = "cache_cleared") }
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun refreshSampClients() {
        _uiState.update { it.copy(sampClients = SampLauncherBridge.inspectClients(context)) }
    }

    fun onPlayClicked() {
        val state = _uiState.value
        val mandatory = state.pendingManifest?.releaseType.equals("mandatory", true) &&
            state.pendingDeltaFiles.isNotEmpty()
        if (mandatory) {
            _uiState.update { it.copy(showUpdateDialog = true) }
            return
        }
        refreshSampClients()
        val host = state.branding?.serverHost ?: state.preferences.serverHost
        val port = state.branding?.serverPort ?: state.preferences.serverPort
        val result = SampLauncherBridge.launchServer(context, host, port, state.preferences.playerName)
        if (!result.launched) {
            _uiState.update {
                it.copy(
                    lastLaunchResult = result,
                    showSampClientDialog = true,
                )
            }
        }
    }

    fun openSampClientDialog() {
        refreshSampClients()
        _uiState.update { it.copy(showSampClientDialog = true, lastLaunchResult = null) }
    }

    fun dismissSampClientDialog() {
        _uiState.update { it.copy(showSampClientDialog = false) }
    }

    fun openExternalUrl(rawUrl: String) {
        if (!SecurityUtils.isSafeExternalUrl(rawUrl)) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // Device has no browser handler
        }
    }

    fun openDiscord() {
        openExternalUrl(_uiState.value.branding?.discordUrl ?: LauncherConfig.DEFAULT_DISCORD_URL)
    }

    fun openWebsite() {
        openExternalUrl(_uiState.value.branding?.websiteUrl ?: LauncherConfig.DEFAULT_WEBSITE_URL)
    }

    fun openSupport() {
        openExternalUrl(_uiState.value.branding?.supportUrl ?: LauncherConfig.DEFAULT_SUPPORT_URL)
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
        downloadJob?.cancel()
    }
}
