package com.example

import com.example.network.SampQueryClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SampQueryProtocolTest {

    @Test
    fun `buildInfoQueryPacket encodes SAMP header ip port and opcode i`() {
        val packet = SampQueryClient.buildInfoQueryPacket(
            byteArrayOf(45, 154.toByte(), 98, 154.toByte()),
            7793,
        )
        assertEquals(11, packet.size)
        assertEquals("SAMP", String(packet, 0, 4, Charsets.US_ASCII))
        assertEquals(45, packet[4].toInt() and 0xFF)
        assertEquals(154, packet[7].toInt() and 0xFF)
        val port = (packet[8].toInt() and 0xFF) or ((packet[9].toInt() and 0xFF) shl 8)
        assertEquals(7793, port)
        assertEquals('i'.code.toByte(), packet[10])
    }

    @Test
    fun `parseInfoResponse decodes real SA-MP binary info payload`() {
        val host = "Miami RP".toByteArray(Charsets.ISO_8859_1)
        val mode = "Roleplay v2".toByteArray(Charsets.ISO_8859_1)
        val lang = "Arabic/EN".toByteArray(Charsets.ISO_8859_1)

        val buf = ByteBuffer.allocate(11 + 1 + 2 + 2 + 4 + host.size + 4 + mode.size + 4 + lang.size)
            .order(ByteOrder.LITTLE_ENDIAN)
        buf.put("SAMP".toByteArray(Charsets.US_ASCII))
        buf.put(byteArrayOf(45, 154.toByte(), 98, 154.toByte()))
        buf.putShort(7793)
        buf.put('i'.code.toByte())
        buf.put(0) // not passworded
        buf.putShort(52)
        buf.putShort(200)
        buf.putInt(host.size).put(host)
        buf.putInt(mode.size).put(mode)
        buf.putInt(lang.size).put(lang)

        val parsed = SampQueryClient.parseInfoResponse(buf.array(), buf.position(), pingMs = 42)
        assertNotNull(parsed)
        assertTrue(parsed!!.online)
        assertEquals(52, parsed.players)
        assertEquals(200, parsed.maxPlayers)
        assertEquals("Miami RP", parsed.hostname)
        assertEquals("Roleplay v2", parsed.gamemode)
        assertEquals("Arabic/EN", parsed.language)
        assertEquals(42, parsed.pingMs)
    }

    @Test
    fun `parseInfoResponse rejects invalid header`() {
        val bad = "XXXX1234567890123456".toByteArray()
        assertNull(SampQueryClient.parseInfoResponse(bad, bad.size, 10))
    }
}
