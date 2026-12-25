package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.LauncherConfig
import com.example.core.SecurityUtils
import com.example.data.MiamiRpCatalogLoader
import com.example.network.MiamiRpHealthClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MiamiRpGameTest {

    @Test
    fun `default server config has no legacy SA-MP ip or port`() {
        assertEquals("127.0.0.1", LauncherConfig.DEFAULT_SERVER_HOST)
        assertEquals(8080, LauncherConfig.DEFAULT_SERVER_PORT)
        assertTrue("45.154.98.154" in LauncherConfig.LEGACY_REMOVED_HOSTS)
    }

    @Test
    fun `health client builds safe http url for local and https url for remote hosts`() {
        assertEquals("http://127.0.0.1:8080/api/health", MiamiRpHealthClient.buildHealthUrl("127.0.0.1", 8080))
        assertEquals("https://rp.example.com/api/health", MiamiRpHealthClient.buildHealthUrl("rp.example.com", 443))
        assertEquals("https://rp.example.com:8443/api/health", MiamiRpHealthClient.buildHealthUrl("rp.example.com", 8443))
        assertNull(MiamiRpHealthClient.buildHealthUrl("   ", 8080))
    }

    @Test
    fun `health client parses valid MIAMI RP server response and rejects others`() {
        val valid = """{"ok":true,"service":"miami-rp-server","phase":"5","latestVersion":"0.5.0-alpha","onlinePlayers":7,"maintenanceMode":false}"""
        val parsed = MiamiRpHealthClient.parseHealthJson(valid, pingMs = 38)
        assertNotNull(parsed)
        assertTrue(parsed!!.online)
        assertEquals("5", parsed.phase)
        assertEquals(7, parsed.onlinePlayers)
        assertEquals(38, parsed.pingMs)

        val wrongService = """{"ok":true,"service":"other"}"""
        assertNull(MiamiRpHealthClient.parseHealthJson(wrongService, pingMs = 12))
    }

    @Test
    fun `catalog parser reads districts jobs vehicles properties and shop items`() {
        val sample = """
            {
              "gameName": "MIAMI RP",
              "version": "0.5.0-alpha",
              "startingCash": 1500,
              "startingBank": 5000,
              "districts": [
                {"code":"downtown","nameAr":"وسط المدينة","nameEn":"Downtown","x":0.0,"z":0.0,"color":"#00D2FF"},
                {"code":"beach","nameAr":"الشاطئ","nameEn":"Beach","x":260.0,"z":150.0,"color":"#38BDF8"}
              ],
              "factions": [{"code":"mrpd","nameAr":"شرطة","nameEn":"Police","type":"police"}],
              "jobs": [{"code":"taxi","nameAr":"تاكسي","nameEn":"Taxi","salary":250,"minLevel":1,"district":"downtown"}],
              "vehicles": [{"modelCode":"miami_sedan","category":"sedan","nameAr":"سيدان","nameEn":"Sedan","price":3500,"fuelRate":2}],
              "properties": [{"code":"dt_apt_101","type":"apartment","district":"downtown","price":25000,"rent":450,"x":18.0,"z":-14.0}],
              "shopItems": [{"id":"bandage","nameAr":"ضمادة","nameEn":"Bandage","category":"consumable","price":80,"weight":0.2}]
            }
        """.trimIndent()
        val catalog = MiamiRpCatalogLoader.parseJson(sample)
        assertEquals(2, catalog.districts.size)
        assertEquals("beach", catalog.nearestDistrict(250f, 145f)?.code)
        assertEquals("downtown", catalog.nearestDistrict(5f, -5f)?.code)
        assertEquals(1, catalog.factions.size)
        assertEquals(1, catalog.jobs.size)
        assertEquals(1, catalog.vehicles.size)
        assertEquals(1, catalog.properties.size)
        assertEquals(1, catalog.shopItems.size)
    }

    @Test
    fun `bundled miami_rp game_data asset contains all real districts and catalogs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val catalog = MiamiRpCatalogLoader.load(context)
        assertEquals("MIAMI RP", catalog.gameName)
        assertEquals(LauncherConfig.BUNDLED_GAME_VERSION, catalog.version)
        assertEquals(10, catalog.districts.size)
        assertEquals(3, catalog.factions.size)
        assertEquals(10, catalog.jobs.size)
        assertEquals(6, catalog.vehicles.size)
        assertEquals(10, catalog.properties.size)
        assertEquals(9, catalog.shopItems.size)
    }

    @Test
    fun `player name validator enforces ascii length limits`() {
        assertTrue(SecurityUtils.isValidPlayerName("Omar_RP"))
        assertFalse(SecurityUtils.isValidPlayerName("ab"))
        assertFalse(SecurityUtils.isValidPlayerName("bad name!"))
    }
}
