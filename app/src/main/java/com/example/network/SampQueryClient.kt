package com.example.network

import com.example.core.LauncherConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real UDP SA-MP Query Protocol client (`SAMP` + IPv4 bytes + port LE + opcode 'i').
 * Queries live SA-MP servers directly for real player count, max players, hostname,
 * gamemode, and measured round-trip ping. Returns null on timeout/offline.
 */
data class SampServerInfo(
    val online: Boolean,
    val passworded: Boolean,
    val players: Int,
    val maxPlayers: Int,
    val hostname: String,
    val gamemode: String,
    val language: String,
    val pingMs: Int,
)

object SampQueryClient {

    fun buildInfoQueryPacket(ipBytes: ByteArray, port: Int): ByteArray {
        require(ipBytes.size == 4) { "SA-MP UDP query requires a 4-byte IPv4 address" }
        val packet = ByteArray(11)
        packet[0] = 'S'.code.toByte()
        packet[1] = 'A'.code.toByte()
        packet[2] = 'M'.code.toByte()
        packet[3] = 'P'.code.toByte()
        packet[4] = ipBytes[0]
        packet[5] = ipBytes[1]
        packet[6] = ipBytes[2]
        packet[7] = ipBytes[3]
        packet[8] = (port and 0xFF).toByte()
        packet[9] = ((port ushr 8) and 0xFF).toByte()
        packet[10] = 'i'.code.toByte()
        return packet
    }

    fun parseInfoResponse(data: ByteArray, length: Int, pingMs: Int): SampServerInfo? {
        if (length < 16) return null
        if (data[0] != 'S'.code.toByte() ||
            data[1] != 'A'.code.toByte() ||
            data[2] != 'M'.code.toByte() ||
            data[3] != 'P'.code.toByte() ||
            data[10] != 'i'.code.toByte()
        ) {
            return null
        }

        val buffer = ByteBuffer.wrap(data, 11, length - 11).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.remaining() < 9) return null
        val passworded = buffer.get().toInt() != 0
        val players = buffer.short.toInt() and 0xFFFF
        val maxPlayers = buffer.short.toInt() and 0xFFFF

        val hostname = readLengthPrefixedString(buffer) ?: return null
        val gamemode = readLengthPrefixedString(buffer) ?: return null
        val language = readLengthPrefixedString(buffer) ?: ""

        return SampServerInfo(
            online = true,
            passworded = passworded,
            players = players,
            maxPlayers = maxPlayers,
            hostname = hostname,
            gamemode = gamemode,
            language = language,
            pingMs = pingMs,
        )
    }

    private fun readLengthPrefixedString(buffer: ByteBuffer): String? {
        if (buffer.remaining() < 4) return null
        val strLen = buffer.int
        if (strLen < 0 || strLen > buffer.remaining() || strLen > 256) return null
        val bytes = ByteArray(strLen)
        buffer.get(bytes)
        return String(bytes, Charsets.ISO_8859_1)
    }

    suspend fun query(
        host: String,
        port: Int,
        timeoutMs: Int = LauncherConfig.UDP_QUERY_TIMEOUT_MS,
    ): SampServerInfo? = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || port !in 1..65535) return@withContext null
        try {
            val address = InetAddress.getByName(cleanHost)
            val ipBytes = address.address
            if (ipBytes.size != 4) return@withContext null

            val payload = buildInfoQueryPacket(ipBytes, port)
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val startNs = System.nanoTime()
                socket.send(DatagramPacket(payload, payload.size, address, port))

                val recvBuf = ByteArray(2048)
                val response = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(response)
                val pingMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                parseInfoResponse(response.data, response.length, pingMs)
            }
        } catch (_: Exception) {
            null
        }
    }
}
