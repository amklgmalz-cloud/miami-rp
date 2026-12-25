package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class RemotePlayerDto(
    val playerId: String,
    val name: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val yaw: Float,
    val shirt: Int,
    val carIndex: Int,
)

sealed interface CloudHostResult {
    data class Connected(
        val players: Int,
        val maxPlayers: Int,
        val motd: String,
        val others: List<RemotePlayerDto>,
    ) : CloudHostResult

    data class HostOffline(
        val maxPlayers: Int,
        val message: String,
    ) : CloudHostResult

    data class ServerFull(
        val players: Int,
        val maxPlayers: Int,
        val message: String,
    ) : CloudHostResult

    data class Unreachable(val message: String) : CloudHostResult
}

/**
 * Lightweight HTTPS client talking to the live 50-player Cloudflare Worker host
 * (`/api/v1/server/join`, `/heartbeat`, `/leave`).
 */
object CloudHostClient {

    suspend fun join(
        baseUrl: String,
        playerId: String,
        name: String,
        x: Float,
        y: Float,
        z: Float,
        yaw: Float,
        shirt: Int,
        carIndex: Int,
    ): CloudHostResult = postSync(
        baseUrl = baseUrl,
        path = "/api/v1/server/join",
        playerId = playerId,
        name = name,
        x = x,
        y = y,
        z = z,
        yaw = yaw,
        shirt = shirt,
        carIndex = carIndex,
    )

    suspend fun heartbeat(
        baseUrl: String,
        playerId: String,
        name: String,
        x: Float,
        y: Float,
        z: Float,
        yaw: Float,
        shirt: Int,
        carIndex: Int,
    ): CloudHostResult = postSync(
        baseUrl = baseUrl,
        path = "/api/v1/server/heartbeat",
        playerId = playerId,
        name = name,
        x = x,
        y = y,
        z = z,
        yaw = yaw,
        shirt = shirt,
        carIndex = carIndex,
    )

    suspend fun leave(baseUrl: String, playerId: String) = withContext(Dispatchers.IO) {
        try {
            val endpoint = baseUrl.trimEnd('/') + "/api/v1/server/leave"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3000
                readTimeout = 3000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            val payload = JSONObject().put("playerId", playerId).toString()
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            conn.responseCode
            conn.disconnect()
        } catch (_: Exception) {
            // Best-effort leave; Worker TTL auto-expires inactive players after 25s
        }
    }

    private suspend fun postSync(
        baseUrl: String,
        path: String,
        playerId: String,
        name: String,
        x: Float,
        y: Float,
        z: Float,
        yaw: Float,
        shirt: Int,
        carIndex: Int,
    ): CloudHostResult = withContext(Dispatchers.IO) {
        try {
            val endpoint = baseUrl.trimEnd('/') + path
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4500
                readTimeout = 4500
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            val bodyJson = JSONObject()
                .put("playerId", playerId)
                .put("name", name)
                .put("x", x.toDouble())
                .put("y", y.toDouble())
                .put("z", z.toDouble())
                .put("yaw", yaw.toDouble())
                .put("shirt", shirt)
                .put("carIndex", carIndex)
                .toString()
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(bodyJson) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            conn.disconnect()

            parseSyncResponse(code, raw)
        } catch (_: Exception) {
            CloudHostResult.Unreachable("تعذر الاتصال بالهوست الآن")
        }
    }

    fun parseSyncResponse(code: Int, rawJson: String): CloudHostResult {
        return try {
            val obj = JSONObject(rawJson)
            val maxPlayers = obj.optInt("maxPlayers", 50).coerceIn(1, 50)
            val players = obj.optInt("players", 0).coerceAtLeast(0)
            val error = obj.optString("error", "")
            val msg = obj.optString("message", "")
            when {
                code in 200..299 && obj.optBoolean("ok", false) -> {
                    val othersArr = obj.optJSONArray("others") ?: JSONArray()
                    val others = buildList {
                        for (i in 0 until othersArr.length()) {
                            val p = othersArr.optJSONObject(i) ?: continue
                            add(
                                RemotePlayerDto(
                                    playerId = p.optString("playerId", ""),
                                    name = p.optString("name", "Player"),
                                    x = p.optDouble("x", 0.0).toFloat(),
                                    y = p.optDouble("y", 0.0).toFloat(),
                                    z = p.optDouble("z", 0.0).toFloat(),
                                    yaw = p.optDouble("yaw", 0.0).toFloat(),
                                    shirt = p.optInt("shirt", 0),
                                    carIndex = p.optInt("carIndex", -1),
                                ),
                            )
                        }
                    }
                    CloudHostResult.Connected(
                        players = players,
                        maxPlayers = maxPlayers,
                        motd = obj.optString("motd", ""),
                        others = others,
                    )
                }

                code == 403 || error == "HOST_OFFLINE" -> CloudHostResult.HostOffline(
                    maxPlayers = maxPlayers,
                    message = msg.ifBlank { "الهوست مغلق الآن — انتظر تشغيل السيرفر من الإدارة" },
                )

                code == 409 || error == "SERVER_FULL" -> CloudHostResult.ServerFull(
                    players = players,
                    maxPlayers = maxPlayers,
                    message = msg.ifBlank { "السيرفر ممتلئ ($players/$maxPlayers)" },
                )

                else -> CloudHostResult.Unreachable(msg.ifBlank { "تعذر الاتصال بالهوست الآن" })
            }
        } catch (_: Exception) {
            CloudHostResult.Unreachable("استجابة غير صالحة من الهوست")
        }
    }
}
