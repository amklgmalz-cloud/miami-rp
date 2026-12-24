package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_news")
data class CachedNewsEntity(
    @PrimaryKey val id: String,
    val titleAr: String,
    val titleEn: String,
    val bodyAr: String,
    val bodyEn: String,
    val category: String, // update, event, contest, maintenance, announcement
    val imageUrl: String?,
    val publishedAt: String,
    val isPinned: Boolean = false,
)

@Entity(tableName = "manifest_files")
data class ManifestFileEntity(
    @PrimaryKey val relativePath: String,
    val sha256: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val versionTag: String,
    val fileType: String = "DATA", // DATA or APK
    val isRequired: Boolean = true,
    val installedSha256: String? = null,
    val lastVerifiedAt: Long = 0L,
)

@Entity(tableName = "version_history")
data class VersionHistoryEntity(
    @PrimaryKey val version: String,
    val releaseType: String, // mandatory, optional, urgent
    val notesAr: String,
    val notesEn: String,
    val totalSizeBytes: Long,
    val releasedAt: String,
    val isInstalled: Boolean = false,
)

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val relativePath: String,
    val targetUrl: String,
    val expectedSha256: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val status: String, // PENDING, DOWNLOADING, PAUSED, VERIFIED, FAILED, ROLLED_BACK
    val errorMessage: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "server_branding_cache")
data class ServerBrandingEntity(
    @PrimaryKey val id: Int = 1,
    val serverName: String,
    val serverHost: String,
    val serverPort: Int,
    val logoUrl: String?,
    val splashBgUrl: String?,
    val homeBgUrl: String?,
    val discordUrl: String,
    val websiteUrl: String,
    val supportUrl: String,
    val currentManifestVersion: String,
    val updatedAt: Long = System.currentTimeMillis(),
)
