package com.example.network

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ServerStatusResponse(
    val online: Boolean = false,
    val serverName: String = "",
    val host: String = "",
    val port: Int = 8080,
    val players: Int = 0,
    val maxPlayers: Int = 0,
    val gamemode: String = "",
    val pingMs: Int? = null,
    val updatedAt: String = "",
)

@JsonClass(generateAdapter = true)
data class ManifestFileDto(
    val path: String,
    val sha256: String,
    val sizeBytes: Long,
    val url: String,
    val fileType: String = "DATA",
    val required: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class UpdateManifestResponse(
    val version: String,
    val minAppVersion: String = "1.0.0",
    val releaseType: String = "optional", // mandatory | optional | urgent
    val titleAr: String = "تحديث جديد",
    val titleEn: String = "New Update",
    val notesAr: String = "",
    val notesEn: String = "",
    val totalSizeBytes: Long = 0L,
    val releasedAt: String = "",
    val files: List<ManifestFileDto> = emptyList(),
    val signature: String? = null,
    val publicKey: String? = null,
)

@JsonClass(generateAdapter = true)
data class NewsItemDto(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val bodyAr: String,
    val bodyEn: String,
    val category: String = "announcement",
    val imageUrl: String? = null,
    val publishedAt: String = "",
    val pinned: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class BrandingConfigDto(
    val serverName: String,
    val serverHost: String,
    val serverPort: Int = 8080,
    val logoUrl: String? = null,
    val splashBgUrl: String? = null,
    val homeBgUrl: String? = null,
    val discordUrl: String,
    val websiteUrl: String,
    val supportUrl: String,
    val latestManifestVersion: String = "0.0.0",
)

@JsonClass(generateAdapter = true)
data class VersionHistoryDto(
    val version: String,
    val releaseType: String = "optional",
    val notesAr: String = "",
    val notesEn: String = "",
    val totalSizeBytes: Long = 0L,
    val releasedAt: String = "",
)

@JsonClass(generateAdapter = true)
data class TelemetryEventRequest(
    val eventType: String, // download_complete | download_failed | rollback | repair_complete
    val manifestVersion: String,
    val filePath: String? = null,
    val errorDetail: String? = null,
    val appVersion: String,
)
