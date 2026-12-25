package com.example.core

/**
 * Runtime launcher configuration defaults.
 * No secrets or admin credentials are stored in the player APK.
 * Server name, logo URL, backgrounds, social links, and game server IP/port
 * are fetched dynamically from the LauncherAPI backend and cached in Room.
 */
object LauncherConfig {
    const val DEFAULT_API_BASE_URL = "https://miami-rp.amklgmalz.workers.dev/"
    const val DEFAULT_SERVER_NAME = "ميامي ار بي"
    const val DEFAULT_SERVER_NAME_EN = "Miami RP"
    const val DEFAULT_SERVER_HOST = "127.0.0.1"
    const val DEFAULT_SERVER_PORT = 8080
    const val DEFAULT_MAX_PLAYERS = 50
    val LEGACY_REMOVED_HOSTS = setOf("45.154.98.154")
    const val BUNDLED_GAME_VERSION = "1.0.8-mylife-v24"
    const val DEFAULT_DISCORD_URL = "https://discord.gg/pQWK9BeSw"
    const val DEFAULT_WEBSITE_URL = "https://discord.gg/pQWK9BeSw"
    const val DEFAULT_SUPPORT_URL = "https://discord.gg/pQWK9BeSw"
    const val DEFAULT_PLAYER_NAME = "Player_1"
    const val STATUS_POLL_INTERVAL_MS = 15_000L
    const val GAME_DATA_DIR_NAME = "game_data"
    const val UPDATES_DIR_NAME = "updates"
    const val TEMP_SUFFIX = ".tmp"
    const val BACKUP_SUFFIX = ".bak"
    const val MAX_PLAYER_NAME_LENGTH = 24
    const val HTTP_CONNECT_TIMEOUT_SEC = 5L
    const val HTTP_READ_TIMEOUT_SEC = 15L
}

enum class AppLanguage(val code: String, val displayName: String, val isRtl: Boolean) {
    ARABIC("ar", "العربية", true),
    ENGLISH("en", "English", false);

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ARABIC
        }
    }
}
