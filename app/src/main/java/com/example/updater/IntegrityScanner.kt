package com.example.updater

import com.example.core.LauncherConfig
import com.example.core.SecurityUtils
import com.example.network.ManifestFileDto
import java.io.File

enum class FileIntegrityStatus {
    VERIFIED,
    MISSING,
    MODIFIED_OR_CORRUPTED,
}

data class FileCheckEntry(
    val manifestFile: ManifestFileDto,
    val status: FileIntegrityStatus,
    val localSha256: String?,
)

data class IntegrityScanReport(
    val totalFiles: Int,
    val verifiedCount: Int,
    val missingCount: Int,
    val corruptedCount: Int,
    val entries: List<FileCheckEntry>,
    val scannedAtMillis: Long = System.currentTimeMillis(),
) {
    val filesNeedingDownload: List<ManifestFileDto>
        get() = entries.filter { it.status != FileIntegrityStatus.VERIFIED }.map { it.manifestFile }

    val totalDownloadBytes: Long
        get() = filesNeedingDownload.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    val isHealthy: Boolean
        get() = totalFiles > 0 && missingCount == 0 && corruptedCount == 0
}

/**
 * Pure filesystem delta & SHA-256 integrity scanner.
 * Skips files whose local SHA-256 matches the manifest so unchanged files are never re-downloaded.
 * Enforces path traversal protection on every manifest entry.
 */
object IntegrityScanner {

    fun scan(gameRootDir: File, manifestFiles: List<ManifestFileDto>): IntegrityScanReport {
        val entries = mutableListOf<FileCheckEntry>()
        var verified = 0
        var missing = 0
        var corrupted = 0

        for (item in manifestFiles) {
            val target = try {
                SecurityUtils.resolveSafePath(gameRootDir, item.path)
            } catch (_: SecurityException) {
                corrupted++
                entries += FileCheckEntry(item, FileIntegrityStatus.MODIFIED_OR_CORRUPTED, null)
                continue
            }

            if (!target.exists() || !target.isFile) {
                missing++
                entries += FileCheckEntry(item, FileIntegrityStatus.MISSING, null)
                continue
            }

            val localHash = try {
                SecurityUtils.sha256(target)
            } catch (_: Exception) {
                null
            }

            if (localHash != null && SecurityUtils.constantTimeEquals(localHash, item.sha256.trim().lowercase())) {
                verified++
                entries += FileCheckEntry(item, FileIntegrityStatus.VERIFIED, localHash)
            } else {
                corrupted++
                entries += FileCheckEntry(item, FileIntegrityStatus.MODIFIED_OR_CORRUPTED, localHash)
            }
        }

        return IntegrityScanReport(
            totalFiles = manifestFiles.size,
            verifiedCount = verified,
            missingCount = missing,
            corruptedCount = corrupted,
            entries = entries,
        )
    }

    /**
     * Atomically promotes a verified `.tmp` file to its final destination, creating a `.bak`
     * backup first so a failed batch update can be rolled back cleanly.
     */
    fun commitTempFileWithBackup(
        tmpFile: File,
        destinationFile: File,
        expectedSha256: String,
    ): Boolean {
        if (!SecurityUtils.verifySha256(tmpFile, expectedSha256)) {
            return false
        }

        destinationFile.parentFile?.mkdirs()
        val backupFile = File(destinationFile.path + LauncherConfig.BACKUP_SUFFIX)

        return try {
            if (destinationFile.exists()) {
                if (backupFile.exists()) backupFile.delete()
                destinationFile.copyTo(backupFile, overwrite = true)
            }

            if (destinationFile.exists() && !destinationFile.delete()) {
                tmpFile.copyTo(destinationFile, overwrite = true)
                tmpFile.delete()
            } else if (!tmpFile.renameTo(destinationFile)) {
                tmpFile.copyTo(destinationFile, overwrite = true)
                tmpFile.delete()
            }

            if (!SecurityUtils.verifySha256(destinationFile, expectedSha256)) {
                rollbackFromBackup(destinationFile)
                false
            } else {
                true
            }
        } catch (_: Exception) {
            rollbackFromBackup(destinationFile)
            false
        }
    }

    fun rollbackFromBackup(destinationFile: File): Boolean {
        val backupFile = File(destinationFile.path + LauncherConfig.BACKUP_SUFFIX)
        if (!backupFile.exists()) return false
        return try {
            backupFile.copyTo(destinationFile, overwrite = true)
            backupFile.delete()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun cleanupBackups(files: List<File>) {
        files.forEach { file ->
            val bak = File(file.path + LauncherConfig.BACKUP_SUFFIX)
            if (bak.exists()) bak.delete()
        }
    }
}
