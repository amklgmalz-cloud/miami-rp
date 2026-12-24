package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedNewsEntity::class,
        ManifestFileEntity::class,
        VersionHistoryEntity::class,
        DownloadTaskEntity::class,
        ServerBrandingEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun newsDao(): NewsDao
    abstract fun manifestDao(): ManifestDao
    abstract fun versionHistoryDao(): VersionHistoryDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun brandingDao(): BrandingDao

    companion object {
        @Volatile
        private var instance: LauncherDatabase? = null

        fun getInstance(context: Context): LauncherDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherDatabase::class.java,
                    "miami_rp_launcher.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
