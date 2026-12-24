package com.example.updater

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.LauncherConfig
import com.example.database.DownloadTaskEntity
import com.example.database.LauncherDatabase
import com.example.network.LauncherNetworkClient
import com.example.network.ManifestFileDto
import java.io.File

/**
 * WorkManager background worker ensuring interrupted updates resume cleanly
 * following Android background execution rules (without disabling OS controls).
 */
class UpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = LauncherDatabase.getInstance(applicationContext)
        val manifestEntities = db.manifestDao().getFilesSnapshot()
        if (manifestEntities.isEmpty()) {
            return Result.success()
        }

        val gameDir = File(applicationContext.getExternalFilesDir(null) ?: applicationContext.filesDir, LauncherConfig.GAME_DATA_DIR_NAME)
        val updatesDir = File(applicationContext.filesDir, LauncherConfig.UPDATES_DIR_NAME)

        val dtos = manifestEntities.map {
            ManifestFileDto(
                path = it.relativePath,
                sha256 = it.sha256,
                sizeBytes = it.sizeBytes,
                url = it.downloadUrl,
                fileType = it.fileType,
                required = it.isRequired,
            )
        }

        val scan = IntegrityScanner.scan(gameDir, dtos)
        if (scan.filesNeedingDownload.isEmpty()) {
            return Result.success()
        }

        val downloader = ResumableDeltaDownloader(
            okHttpClient = LauncherNetworkClient.createOkHttpClient(),
            gameRootDir = gameDir,
            stagingDir = updatesDir,
        )

        val outcome = downloader.downloadBatch(
            files = scan.filesNeedingDownload,
            isPaused = { isStopped },
            onProgress = { snapshot ->
                setProgressAsync(
                    Data.Builder()
                        .putInt(KEY_PERCENT, snapshot.percent)
                        .putLong(KEY_DOWNLOADED, snapshot.downloadedBytes)
                        .putLong(KEY_TOTAL, snapshot.totalBytes)
                        .putLong(KEY_SPEED, snapshot.speedBytesPerSec)
                        .putString(KEY_FILE, snapshot.currentFile)
                        .putInt(KEY_REMAINING, snapshot.remainingFiles)
                        .build(),
                )
            },
        )

        val now = System.currentTimeMillis()
        db.downloadTaskDao().upsertAll(
            scan.filesNeedingDownload.map { file ->
                DownloadTaskEntity(
                    relativePath = file.path,
                    targetUrl = file.url,
                    expectedSha256 = file.sha256,
                    totalBytes = file.sizeBytes,
                    downloadedBytes = if (outcome.phase == DownloadPhase.COMPLETED) file.sizeBytes else 0L,
                    status = outcome.phase.name,
                    errorMessage = outcome.errorMessage,
                    updatedAt = now,
                )
            },
        )

        return when (outcome.phase) {
            DownloadPhase.COMPLETED -> Result.success()
            DownloadPhase.PAUSED -> Result.retry()
            DownloadPhase.FAILED -> Result.retry()
            DownloadPhase.ROLLED_BACK -> Result.failure()
            else -> Result.success()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "miami_rp_delta_update"
        const val KEY_PERCENT = "percent"
        const val KEY_DOWNLOADED = "downloaded"
        const val KEY_TOTAL = "total"
        const val KEY_SPEED = "speed"
        const val KEY_FILE = "file"
        const val KEY_REMAINING = "remaining"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<UpdateWorker>()
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
