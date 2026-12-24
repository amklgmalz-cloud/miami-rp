package com.example.updater

import com.example.core.LauncherConfig
import com.example.core.SecurityUtils
import com.example.network.ManifestFileDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile

data class DownloadProgressSnapshot(
    val currentFile: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val remainingFiles: Int,
    val totalFiles: Int,
    val phase: DownloadPhase,
    val downloadedApkFile: File? = null,
    val errorMessage: String? = null,
    val rolledBack: Boolean = false,
) {
    val percent: Int
        get() = if (totalBytes <= 0L) 0 else ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
}

enum class DownloadPhase {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    COMPLETED,
    PAUSED,
    FAILED,
    ROLLED_BACK,
}

/**
 * Real streaming HTTP/HTTPS delta downloader with:
 * - HTTP `Range` resume from existing `.tmp` partial files
 * - Live measured bytes-per-second calculation (no fake progress!)
 * - SHA-256 verification before atomic commit
 * - Full batch rollback from `.bak` copies if any required file fails verification
 */
class ResumableDeltaDownloader(
    private val okHttpClient: OkHttpClient,
    private val gameRootDir: File,
    private val stagingDir: File,
) {
    suspend fun downloadBatch(
        files: List<ManifestFileDto>,
        isPaused: () -> Boolean,
        onProgress: (DownloadProgressSnapshot) -> Unit,
    ): DownloadProgressSnapshot = withContext(Dispatchers.IO) {
        if (files.isEmpty()) {
            return@withContext DownloadProgressSnapshot(
                currentFile = "",
                downloadedBytes = 0L,
                totalBytes = 0L,
                speedBytesPerSec = 0L,
                remainingFiles = 0,
                totalFiles = 0,
                phase = DownloadPhase.COMPLETED,
            )
        }

        gameRootDir.mkdirs()
        stagingDir.mkdirs()

        val totalBytes = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }.coerceAtLeast(1L)
        var completedFilesBytes = 0L
        val committedFiles = mutableListOf<File>()
        var downloadedApk: File? = null

        val speedWindowStart = mutableListOf(System.nanoTime())
        val speedWindowBytes = mutableListOf(0L)
        var sessionBytes = 0L

        try {
            for ((index, entry) in files.withIndex()) {
                val remainingCount = files.size - index
                if (isPaused()) {
                    return@withContext DownloadProgressSnapshot(
                        currentFile = entry.path,
                        downloadedBytes = completedFilesBytes,
                        totalBytes = totalBytes,
                        speedBytesPerSec = 0L,
                        remainingFiles = remainingCount,
                        totalFiles = files.size,
                        phase = DownloadPhase.PAUSED,
                    )
                }

                if (!SecurityUtils.isSafeExternalUrl(entry.url)) {
                    throw SecurityException("Rejected unsafe download URL: ${entry.url}")
                }

                val targetRoot = if (entry.fileType.equals("APK", ignoreCase = true)) stagingDir else gameRootDir
                val finalFile = SecurityUtils.resolveSafePath(targetRoot, entry.path)
                val tmpFile = SecurityUtils.resolveSafePath(
                    stagingDir,
                    "${entry.path}${LauncherConfig.TEMP_SUFFIX}",
                )
                tmpFile.parentFile?.mkdirs()

                val existingLen = if (tmpFile.exists()) tmpFile.length() else 0L
                val requestBuilder = Request.Builder().url(entry.url)
                if (existingLen > 0L && (entry.sizeBytes <= 0L || existingLen < entry.sizeBytes)) {
                    requestBuilder.header("Range", "bytes=$existingLen-")
                }

                okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        throw IllegalStateException("HTTP ${response.code} for ${entry.path}")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty body for ${entry.path}")

                    val resumed = response.code == 206 && existingLen > 0L
                    var fileBytesRead = if (resumed) existingLen else 0L

                    RandomAccessFile(tmpFile, "rw").use { raf ->
                        if (resumed) {
                            raf.seek(existingLen)
                        } else {
                            raf.setLength(0L)
                        }

                        body.byteStream().use { input ->
                            val buffer = ByteArray(32 * 1024)
                            var lastEmitNs = 0L
                            while (true) {
                                if (isPaused()) {
                                    return@withContext DownloadProgressSnapshot(
                                        currentFile = entry.path,
                                        downloadedBytes = (completedFilesBytes + fileBytesRead).coerceAtMost(totalBytes),
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = 0L,
                                        remainingFiles = remainingCount,
                                        totalFiles = files.size,
                                        phase = DownloadPhase.PAUSED,
                                    )
                                }
                                val read = input.read(buffer)
                                if (read == -1) break
                                raf.write(buffer, 0, read)
                                fileBytesRead += read
                                sessionBytes += read

                                val nowNs = System.nanoTime()
                                if (nowNs - lastEmitNs >= 180_000_000L) {
                                    speedWindowStart += nowNs
                                    speedWindowBytes += sessionBytes
                                    while (speedWindowStart.size > 6) {
                                        speedWindowStart.removeAt(0)
                                        speedWindowBytes.removeAt(0)
                                    }
                                    val elapsedSec = ((nowNs - speedWindowStart.first()) / 1_000_000_000.0)
                                        .coerceAtLeast(0.1)
                                    val speed = ((sessionBytes - speedWindowBytes.first()) / elapsedSec).toLong()
                                    onProgress(
                                        DownloadProgressSnapshot(
                                            currentFile = entry.path,
                                            downloadedBytes = (completedFilesBytes + fileBytesRead).coerceAtMost(totalBytes),
                                            totalBytes = totalBytes,
                                            speedBytesPerSec = speed.coerceAtLeast(0L),
                                            remainingFiles = remainingCount,
                                            totalFiles = files.size,
                                            phase = DownloadPhase.DOWNLOADING,
                                        ),
                                    )
                                    lastEmitNs = nowNs
                                }
                            }
                        }
                    }
                }

                // SHA-256 verification before atomic swap
                onProgress(
                    DownloadProgressSnapshot(
                        currentFile = entry.path,
                        downloadedBytes = (completedFilesBytes + entry.sizeBytes).coerceAtMost(totalBytes),
                        totalBytes = totalBytes,
                        speedBytesPerSec = 0L,
                        remainingFiles = remainingCount,
                        totalFiles = files.size,
                        phase = DownloadPhase.VERIFYING,
                    ),
                )

                val committed = IntegrityScanner.commitTempFileWithBackup(
                    tmpFile = tmpFile,
                    destinationFile = finalFile,
                    expectedSha256 = entry.sha256,
                )
                if (!committed) {
                    tmpFile.delete()
                    // Roll back every file modified in this batch
                    committedFiles.forEach { IntegrityScanner.rollbackFromBackup(it) }
                    return@withContext DownloadProgressSnapshot(
                        currentFile = entry.path,
                        downloadedBytes = completedFilesBytes,
                        totalBytes = totalBytes,
                        speedBytesPerSec = 0L,
                        remainingFiles = remainingCount,
                        totalFiles = files.size,
                        phase = DownloadPhase.ROLLED_BACK,
                        rolledBack = true,
                        errorMessage = "SHA-256 verification failed for ${entry.path}",
                    )
                }

                committedFiles += finalFile
                if (entry.fileType.equals("APK", ignoreCase = true) || entry.path.endsWith(".apk", ignoreCase = true)) {
                    downloadedApk = finalFile
                }
                completedFilesBytes += entry.sizeBytes.coerceAtLeast(0L)
            }

            IntegrityScanner.cleanupBackups(committedFiles)
            DownloadProgressSnapshot(
                currentFile = "",
                downloadedBytes = totalBytes,
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                remainingFiles = 0,
                totalFiles = files.size,
                phase = DownloadPhase.COMPLETED,
                downloadedApkFile = downloadedApk,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            DownloadProgressSnapshot(
                currentFile = "",
                downloadedBytes = completedFilesBytes,
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                remainingFiles = files.size,
                totalFiles = files.size,
                phase = DownloadPhase.FAILED,
                errorMessage = e.localizedMessage ?: "Download error",
            )
        }
    }
}
