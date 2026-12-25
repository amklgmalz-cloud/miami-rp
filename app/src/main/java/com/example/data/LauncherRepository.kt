package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.core.LauncherConfig
import com.example.core.SecurityUtils
import com.example.database.CachedNewsEntity
import com.example.database.LauncherDatabase
import com.example.database.ManifestFileEntity
import com.example.database.ServerBrandingEntity
import com.example.database.VersionHistoryEntity
import com.example.network.LauncherNetworkClient
import com.example.network.ManifestFileDto
import com.example.network.MiamiRpHealthClient
import com.example.network.ServerStatusResponse
import com.example.network.TelemetryEventRequest
import com.example.network.UpdateManifestResponse
import com.example.updater.DownloadPhase
import com.example.updater.DownloadProgressSnapshot
import com.example.updater.IntegrityScanReport
import com.example.updater.IntegrityScanner
import com.example.updater.ResumableDeltaDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class LauncherRepository(private val context: Context) {

    private val database = LauncherDatabase.getInstance(context)
    private val okHttpClient = LauncherNetworkClient.createOkHttpClient()

    val gameRootDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, LauncherConfig.GAME_DATA_DIR_NAME)

    val stagingDir: File
        get() = File(context.filesDir, LauncherConfig.UPDATES_DIR_NAME)

    val newsFlow: Flow<List<CachedNewsEntity>> = database.newsDao().observeAllNews()
    val manifestFilesFlow: Flow<List<ManifestFileEntity>> = database.manifestDao().observeFiles()
    val versionHistoryFlow: Flow<List<VersionHistoryEntity>> = database.versionHistoryDao().observeHistory()
    val brandingFlow: Flow<ServerBrandingEntity?> = database.brandingDao().observeBranding()

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun sanitizeHost(host: String?): Pair<String, Boolean> {
        val clean = host?.trim().orEmpty()
        return if (clean.isEmpty() || clean in LauncherConfig.LEGACY_REMOVED_HOSTS) {
            LauncherConfig.DEFAULT_SERVER_HOST to true
        } else {
            clean to false
        }
    }

    suspend fun fetchBranding(apiBaseUrl: String): ServerBrandingEntity? = withContext(Dispatchers.IO) {
        val api = LauncherNetworkClient.createService(apiBaseUrl, okHttpClient) ?: return@withContext null
        try {
            val dto = api.getBranding()
            val (safeHost, replacedLegacy) = sanitizeHost(dto.serverHost)
            val safePort = if (replacedLegacy) LauncherConfig.DEFAULT_SERVER_PORT else dto.serverPort.coerceIn(1, 65535)
            val entity = ServerBrandingEntity(
                id = 1,
                serverName = dto.serverName.ifBlank { LauncherConfig.DEFAULT_SERVER_NAME },
                serverHost = safeHost,
                serverPort = safePort,
                logoUrl = dto.logoUrl?.takeIf { SecurityUtils.isSafeExternalUrl(it) },
                splashBgUrl = dto.splashBgUrl?.takeIf { SecurityUtils.isSafeExternalUrl(it) },
                homeBgUrl = dto.homeBgUrl?.takeIf { SecurityUtils.isSafeExternalUrl(it) },
                discordUrl = dto.discordUrl.takeIf { SecurityUtils.isSafeExternalUrl(it) } ?: LauncherConfig.DEFAULT_DISCORD_URL,
                websiteUrl = dto.websiteUrl.takeIf { SecurityUtils.isSafeExternalUrl(it) } ?: LauncherConfig.DEFAULT_WEBSITE_URL,
                supportUrl = dto.supportUrl.takeIf { SecurityUtils.isSafeExternalUrl(it) } ?: LauncherConfig.DEFAULT_SUPPORT_URL,
                currentManifestVersion = dto.latestManifestVersion.ifBlank { LauncherConfig.BUNDLED_GAME_VERSION },
            )
            database.brandingDao().saveBranding(entity)
            entity
        } catch (_: Exception) {
            database.brandingDao().getBrandingSnapshot()?.let { cached ->
                val (safeHost, replaced) = sanitizeHost(cached.serverHost)
                if (replaced) cached.copy(serverHost = safeHost, serverPort = LauncherConfig.DEFAULT_SERVER_PORT) else cached
            }
        }
    }

    suspend fun fetchServerStatus(
        apiBaseUrl: String,
        host: String,
        port: Int,
    ): ServerStatusResponse = withContext(Dispatchers.IO) {
        val (safeHost, replaced) = sanitizeHost(host)
        val safePort = if (replaced) LauncherConfig.DEFAULT_SERVER_PORT else port.coerceIn(1, 65535)

        // 1. Primary: Query our live 50-player Cloudflare Worker host status
        val api = LauncherNetworkClient.createService(apiBaseUrl, okHttpClient)
        if (api != null) {
            val startNs = System.nanoTime()
            try {
                val remote = api.getServerStatus()
                val pingMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                if (remote.maxPlayers > 0) {
                    return@withContext remote.copy(
                        serverName = remote.serverName.ifBlank { LauncherConfig.DEFAULT_SERVER_NAME },
                        pingMs = pingMs,
                    )
                }
            } catch (_: Exception) {
                // Fall back to direct health check if user configured a custom VPS
            }
        }

        // 2. Fallback: Direct VPS `/api/health` if user configured a non-localhost custom server
        val isLocal = safeHost == "127.0.0.1" || safeHost == "localhost"
        if (!isLocal) {
            val health = MiamiRpHealthClient.query(safeHost, safePort, okHttpClient)
            if (health != null) {
                return@withContext ServerStatusResponse(
                    online = health.online,
                    serverName = LauncherConfig.DEFAULT_SERVER_NAME,
                    host = safeHost,
                    port = safePort,
                    players = health.onlinePlayers,
                    maxPlayers = health.maxPlayers,
                    gamemode = "MIAMI RP v${health.latestVersion}",
                    pingMs = health.pingMs,
                )
            }
        }

        // Honest offline state when host is turned off or unreachable
        ServerStatusResponse(
            online = false,
            serverName = LauncherConfig.DEFAULT_SERVER_NAME,
            host = safeHost,
            port = safePort,
            players = 0,
            maxPlayers = LauncherConfig.DEFAULT_MAX_PLAYERS,
            pingMs = null,
        )
    }

    suspend fun fetchAndStoreManifest(apiBaseUrl: String): UpdateManifestResponse? = withContext(Dispatchers.IO) {
        val api = LauncherNetworkClient.createService(apiBaseUrl, okHttpClient) ?: return@withContext null
        try {
            val manifest = api.getUpdateManifest()
            val entities = manifest.files.map { file ->
                ManifestFileEntity(
                    relativePath = file.path,
                    sha256 = file.sha256.trim().lowercase(),
                    sizeBytes = file.sizeBytes,
                    downloadUrl = file.url,
                    versionTag = manifest.version,
                    fileType = file.fileType,
                    isRequired = file.required,
                )
            }
            database.manifestDao().upsertAll(entities)
            manifest
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchAndStoreNews(apiBaseUrl: String): List<CachedNewsEntity> = withContext(Dispatchers.IO) {
        val api = LauncherNetworkClient.createService(apiBaseUrl, okHttpClient) ?: return@withContext emptyList()
        try {
            val dtos = api.getNews()
            val entities = dtos.map { dto ->
                CachedNewsEntity(
                    id = dto.id,
                    titleAr = dto.titleAr,
                    titleEn = dto.titleEn,
                    bodyAr = dto.bodyAr,
                    bodyEn = dto.bodyEn,
                    category = dto.category,
                    imageUrl = dto.imageUrl?.takeIf { SecurityUtils.isSafeExternalUrl(it) },
                    publishedAt = dto.publishedAt,
                    isPinned = dto.pinned,
                )
            }
            database.newsDao().clearAll()
            database.newsDao().insertAll(entities)
            entities
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchAndStoreVersionHistory(apiBaseUrl: String, installedVersion: String) = withContext(Dispatchers.IO) {
        val api = LauncherNetworkClient.createService(apiBaseUrl, okHttpClient) ?: return@withContext
        try {
            val versions = api.getVersionHistory().map { dto ->
                VersionHistoryEntity(
                    version = dto.version,
                    releaseType = dto.releaseType,
                    notesAr = dto.notesAr,
                    notesEn = dto.notesEn,
                    totalSizeBytes = dto.totalSizeBytes,
                    releasedAt = dto.releasedAt,
                    isInstalled = dto.version == installedVersion,
                )
            }
            database.versionHistoryDao().upsertAll(versions)
        } catch (_: Exception) {
            // Keep existing cached version history
        }
    }

    suspend fun scanLocalIntegrity(manifestOverride: List<ManifestFileDto>? = null): IntegrityScanReport =
        withContext(Dispatchers.IO) {
            val files = manifestOverride ?: database.manifestDao().getFilesSnapshot().map {
                ManifestFileDto(
                    path = it.relativePath,
                    sha256 = it.sha256,
                    sizeBytes = it.sizeBytes,
                    url = it.downloadUrl,
                    fileType = it.fileType,
                    required = it.isRequired,
                )
            }
            IntegrityScanner.scan(gameRootDir, files)
        }

    suspend fun downloadFiles(
        files: List<ManifestFileDto>,
        isPaused: () -> Boolean,
        onProgress: (DownloadProgressSnapshot) -> Unit,
    ): DownloadProgressSnapshot {
        val downloader = ResumableDeltaDownloader(okHttpClient, gameRootDir, stagingDir)
        val result = downloader.downloadBatch(files, isPaused, onProgress)
        if (result.phase == DownloadPhase.COMPLETED) {
            val now = System.currentTimeMillis()
            files.forEach { file ->
                database.manifestDao().markVerified(file.path, file.sha256, now)
            }
        }
        return result
    }

    suspend fun sendTelemetry(
        apiBaseUrl: String,
        eventType: String,
        manifestVersion: String,
        filePath: String? = null,
        errorDetail: String? = null,
        appVersion: String,
    ) = withContext(Dispatchers.IO) {
        val api = LauncherNetworkClient.createService(apiBaseUrl, okHttpClient) ?: return@withContext
        try {
            api.reportDownloadTelemetry(
                TelemetryEventRequest(
                    eventType = eventType,
                    manifestVersion = manifestVersion,
                    filePath = filePath,
                    errorDetail = errorDetail,
                    appVersion = appVersion,
                ),
            )
        } catch (_: Exception) {
            // Best-effort telemetry; never disrupt user flow
        }
    }

    suspend fun markVersionInstalled(version: String) = withContext(Dispatchers.IO) {
        database.versionHistoryDao().markInstalledVersion(version)
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        if (stagingDir.exists()) {
            stagingDir.listFiles()?.forEach { it.deleteRecursively() }
        }
        context.cacheDir.listFiles()?.forEach {
            if (it.name != "image_cache") it.deleteRecursively()
        }
    }
}
