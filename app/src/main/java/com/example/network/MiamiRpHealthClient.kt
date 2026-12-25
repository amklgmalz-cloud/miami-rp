package com.example.network

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class MiamiRpServerHealth(
    val online: Boolean,
    val service: String,
    val phase: String,
    val latestVersion: String,
    val onlinePlayers: Int,
    val maxPlayers: Int,
    val maintenanceMode: Boolean,
    val pingMs: Int,
)

/**
 * Direct HTTP health client for the standalone MIAMI RP Node.js server (`GET /api/health`).
 * Reports honest offline state when no VPS or local server is reachable.
 */
object MiamiRpHealthClient {

    fun buildHealthUrl(host: String, port: Int): String? {
        val cleanHost = host.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .trim()
        if (cleanHost.isEmpty() || cleanHost.contains(" ")) return null
        val safePort = port.coerceIn(1, 65535)
        val isLocal = cleanHost == "127.0.0.1" || cleanHost == "localhost" || cleanHost == "10.0.2.2"
        val scheme = if (isLocal) "http" else "https"
        val showPort = (scheme == "http" && safePort != 80) || (scheme == "https" && safePort != 443)
        return if (showPort) "$scheme://$cleanHost:$safePort/api/health" else "$scheme://$cleanHost/api/health"
    }

    fun parseHealthJson(rawJson: String, pingMs: Int): MiamiRpServerHealth? {
        return try {
            val obj = JSONObject(rawJson)
            if (!obj.optBoolean("ok", false)) return null
            val service = obj.optString("service", "")
            if (service != "miami-rp-server") return null
            MiamiRpServerHealth(
                online = !obj.optBoolean("maintenanceMode", false),
                service = service,
                phase = obj.optString("phase", "5"),
                latestVersion = obj.optString("latestVersion", "0.5.0-alpha"),
                onlinePlayers = obj.optInt("onlinePlayers", 0).coerceAtLeast(0),
                maxPlayers = obj.optInt("maxPlayers", 200).coerceAtLeast(1),
                maintenanceMode = obj.optBoolean("maintenanceMode", false),
                pingMs = pingMs.coerceAtLeast(0),
            )
        } catch (_: Exception) {
            null
        }
    }

    fun query(host: String, port: Int, baseClient: OkHttpClient): MiamiRpServerHealth? {
        val url = buildHealthUrl(host, port) ?: return null
        val client = baseClient.newBuilder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
        val request = Request.Builder().url(url).get().build()
        val startNs = System.nanoTime()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val pingMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                parseHealthJson(body, pingMs)
            }
        } catch (_: Exception) {
            null
        }
    }
}
