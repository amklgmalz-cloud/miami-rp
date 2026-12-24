package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NewsDao {
    @Query("SELECT * FROM cached_news ORDER BY isPinned DESC, publishedAt DESC")
    fun observeAllNews(): Flow<List<CachedNewsEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedNewsEntity>)

    @Query("DELETE FROM cached_news")
    suspend fun clearAll()
}

@Dao
interface ManifestDao {
    @Query("SELECT * FROM manifest_files ORDER BY relativePath ASC")
    fun observeFiles(): Flow<List<ManifestFileEntity>>

    @Query("SELECT * FROM manifest_files ORDER BY relativePath ASC")
    suspend fun getFilesSnapshot(): List<ManifestFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(files: List<ManifestFileEntity>)

    @Query("UPDATE manifest_files SET installedSha256 = :sha, lastVerifiedAt = :ts WHERE relativePath = :path")
    suspend fun markVerified(path: String, sha: String, ts: Long)

    @Query("DELETE FROM manifest_files")
    suspend fun clearAll()
}

@Dao
interface VersionHistoryDao {
    @Query("SELECT * FROM version_history ORDER BY releasedAt DESC")
    fun observeHistory(): Flow<List<VersionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(versions: List<VersionHistoryEntity>)

    @Query("UPDATE version_history SET isInstalled = (version = :installedVersion)")
    suspend fun markInstalledVersion(installedVersion: String)
}

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY relativePath ASC")
    fun observeTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks ORDER BY relativePath ASC")
    suspend fun getTasksSnapshot(): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: DownloadTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<DownloadTaskEntity>)

    @Query("DELETE FROM download_tasks")
    suspend fun clearAll()
}

@Dao
interface BrandingDao {
    @Query("SELECT * FROM server_branding_cache WHERE id = 1")
    fun observeBranding(): Flow<ServerBrandingEntity?>

    @Query("SELECT * FROM server_branding_cache WHERE id = 1")
    suspend fun getBrandingSnapshot(): ServerBrandingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBranding(branding: ServerBrandingEntity)
}
