package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(name = "miami_rp_prefs")

data class LauncherPreferences(
    val language: AppLanguage = AppLanguage.ARABIC,
    val playerName: String = LauncherConfig.DEFAULT_PLAYER_NAME,
    val autoUpdateEnabled: Boolean = true,
    val apiBaseUrl: String = LauncherConfig.DEFAULT_API_BASE_URL,
    val serverHost: String = LauncherConfig.DEFAULT_SERVER_HOST,
    val serverPort: Int = LauncherConfig.DEFAULT_SERVER_PORT,
    val installedFilesVersion: String = "0.0.0",
)

class LauncherPreferencesStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val PLAYER_NAME = stringPreferencesKey("player_name")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val API_BASE_URL = stringPreferencesKey("api_base_url")
        val SERVER_HOST = stringPreferencesKey("server_host")
        val SERVER_PORT = intPreferencesKey("server_port")
        val INSTALLED_FILES_VERSION = stringPreferencesKey("installed_files_version")
    }

    val preferencesFlow: Flow<LauncherPreferences> = context.launcherDataStore.data.map { prefs ->
        val rawHost = prefs[Keys.SERVER_HOST]?.trim().orEmpty()
        val isLegacyHost = rawHost.isEmpty() || rawHost in LauncherConfig.LEGACY_REMOVED_HOSTS
        val resolvedHost = if (isLegacyHost) LauncherConfig.DEFAULT_SERVER_HOST else rawHost
        val rawPort = prefs[Keys.SERVER_PORT]
        val resolvedPort = if (isLegacyHost || rawPort == null || rawPort !in 1..65535) {
            LauncherConfig.DEFAULT_SERVER_PORT
        } else {
            rawPort
        }
        LauncherPreferences(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            playerName = prefs[Keys.PLAYER_NAME] ?: LauncherConfig.DEFAULT_PLAYER_NAME,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE] ?: true,
            apiBaseUrl = LauncherConfig.DEFAULT_API_BASE_URL,
            serverHost = resolvedHost,
            serverPort = resolvedPort,
            installedFilesVersion = prefs[Keys.INSTALLED_FILES_VERSION]
                ?.takeIf { it != "0.0.0" }
                ?: LauncherConfig.BUNDLED_GAME_VERSION,
        )
    }

    suspend fun snapshot(): LauncherPreferences = preferencesFlow.first()

    suspend fun setLanguage(language: AppLanguage) {
        context.launcherDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setPlayerName(name: String) {
        context.launcherDataStore.edit { it[Keys.PLAYER_NAME] = name.trim() }
    }

    suspend fun setAutoUpdate(enabled: Boolean) {
        context.launcherDataStore.edit { it[Keys.AUTO_UPDATE] = enabled }
    }

    suspend fun setApiBaseUrl(url: String) {
        val normalized = SecurityUtils.normalizeApiBaseUrl(url) ?: return
        context.launcherDataStore.edit { it[Keys.API_BASE_URL] = normalized }
    }

    suspend fun setServerAddress(host: String, port: Int) {
        context.launcherDataStore.edit {
            it[Keys.SERVER_HOST] = host.trim()
            it[Keys.SERVER_PORT] = port.coerceIn(1, 65535)
        }
    }

    suspend fun setInstalledFilesVersion(version: String) {
        context.launcherDataStore.edit { it[Keys.INSTALLED_FILES_VERSION] = version }
    }
}
