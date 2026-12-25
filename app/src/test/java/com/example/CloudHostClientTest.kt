package com.example

import com.example.network.CloudHostClient
import com.example.network.CloudHostResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudHostClientTest {

    @Test
    fun `parseSyncResponse handles connected state with remote players`() {
        val raw = """
            {"ok":true,"online":true,"players":2,"maxPlayers":50,"motd":"Welcome",
             "others":[{"playerId":"p2","name":"Ahmed","x":4.5,"y":0,"z":12.0,"yaw":1.2,"shirt":3,"carIndex":-1}]}
        """.trimIndent()
        val res = CloudHostClient.parseSyncResponse(200, raw)
        assertTrue(res is CloudHostResult.Connected)
        val ok = res as CloudHostResult.Connected
        assertEquals(2, ok.players)
        assertEquals(50, ok.maxPlayers)
        assertEquals(1, ok.others.size)
        assertEquals("Ahmed", ok.others[0].name)
        assertEquals(3, ok.others[0].shirt)
    }

    @Test
    fun `parseSyncResponse handles host offline disconnect`() {
        val raw = """{"ok":false,"online":false,"error":"HOST_OFFLINE","players":0,"maxPlayers":50,"message":"الهوست مغلق الآن"}"""
        val res = CloudHostClient.parseSyncResponse(403, raw)
        assertTrue(res is CloudHostResult.HostOffline)
        val off = res as CloudHostResult.HostOffline
        assertEquals(50, off.maxPlayers)
        assertEquals("الهوست مغلق الآن", off.message)
    }

    @Test
    fun `parseSyncResponse handles 50-player full server`() {
        val raw = """{"ok":false,"online":true,"error":"SERVER_FULL","players":50,"maxPlayers":50,"message":"السيرفر ممتلئ (50/50)"}"""
        val res = CloudHostClient.parseSyncResponse(409, raw)
        assertTrue(res is CloudHostResult.ServerFull)
        val full = res as CloudHostResult.ServerFull
        assertEquals(50, full.players)
        assertEquals(50, full.maxPlayers)
    }
}
