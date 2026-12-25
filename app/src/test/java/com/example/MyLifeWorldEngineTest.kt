package com.example

import com.example.game3d.MyLifeWorldEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MyLifeWorldEngineTest {

    @Test
    fun walkingForwardMovesNegativeZ() {
        val engine = MyLifeWorldEngine()
        val startZ = engine.playerZ
        repeat(20) { engine.step(0.05f, 0f, 1f) }
        assertTrue("Expected player to move forward along -Z", engine.playerZ < startZ - 3f)
        assertTrue("Expected player marked moving", engine.isMoving)
    }

    @Test
    fun jumpAndGravityReturnPlayerToGround() {
        val engine = MyLifeWorldEngine()
        engine.triggerJump()
        assertFalse(engine.onFloor)
        engine.step(0.05f, 0f, 0f)
        assertTrue("Expected player to rise above ground", engine.playerY > 0.2f)
        repeat(40) { engine.step(0.05f, 0f, 0f) }
        assertEquals(0f, engine.playerY, 0.001f)
        assertTrue(engine.onFloor)
    }

    @Test
    fun playerCannotPassThroughCentralShopCollider() {
        val engine = MyLifeWorldEngine()
        // Central shop is centered at (10, z=14) with 6x6 footprint -> x in [7, 13], z in [11, 17]
        engine.playerX = 6.0f
        engine.playerZ = 14.0f
        engine.camYaw = (-Math.PI / 2).toFloat() // forward = +X
        repeat(40) { engine.step(0.05f, 0f, 1f) }
        assertTrue("Expected player stopped outside shop x=7.0, got ${engine.playerX}", engine.playerX < 7.0f)
    }

    @Test
    fun enterDriveAndExitParkedCar() {
        val engine = MyLifeWorldEngine()
        // Move next to red Fiat at (2.4, 10)
        engine.playerX = 2.4f
        engine.playerZ = 11.5f
        assertTrue("Expected to enter nearby Fiat", engine.toggleCar())
        assertEquals(0, engine.ridingCarIndex)

        val startZ = engine.playerZ
        val startFuel = engine.fuel
        repeat(30) { engine.step(0.05f, 0f, 1f) }
        assertTrue("Expected car to drive forward", engine.playerZ < startZ - 5f)
        assertTrue("Expected fuel consumed", engine.fuel < startFuel)

        assertTrue("Expected to exit car", engine.toggleCar())
        assertEquals(-1, engine.ridingCarIndex)
    }

    @Test
    fun cycleShirtWrapsAroundAllColors() {
        val engine = MyLifeWorldEngine()
        val count = MyLifeWorldEngine.SHIRT_COLORS.size
        repeat(count) { engine.cycleShirt() }
        assertEquals(0, engine.shirtIndex)
    }

    @Test
    fun worldHasDeterministicTowersAndCars() {
        val e1 = MyLifeWorldEngine()
        val e2 = MyLifeWorldEngine()
        assertEquals(6, e1.parkedCars.size)
        assertEquals("police", e1.parkedCars[5].modelKind)
        assertEquals(e1.staticBoxes.size, e2.staticBoxes.size)
        assertTrue("Expected rich city geometry", e1.staticBoxes.size > 200)
    }

    @Test
    fun v22LandmarksSpinBallKickAndBeachFish() {
        val engine = MyLifeWorldEngine()
        assertEquals(13, MyLifeWorldEngine.LANDMARKS.size)
        // Spinning Ferris wheel advances every frame
        engine.step(0.05f, 0f, 0f)
        assertTrue("Expected Ferris wheel rotation", engine.ferrisAngle > 0f)
        // Soccer ball moves when player approaches it
        engine.teleportTo(99.2f, 20f)
        engine.step(0.05f, 0f, 0f)
        assertTrue("Expected ball to roll when kicked", engine.ballX > 100f)
        // Fishing works at Miami Beach
        engine.teleportTo(20f, 100f)
        assertTrue(engine.isNearBeach())
        assertTrue(engine.fishAtBeach() >= 0)
    }

    @Test
    fun v23KayKitModelsAndSidewalksConfigured() {
        val engine = MyLifeWorldEngine()
        assertEquals(13, engine.v23Buildings.size)
        assertTrue("Expected curved streetlights along avenues", engine.streetLights.size >= 30)
        assertTrue("Expected park benches", engine.parkBenches.isNotEmpty())
        assertTrue("Expected park bushes", engine.parkBushes.isNotEmpty())
        assertEquals("hatchback", engine.parkedCars[0].modelKind)
        assertEquals("stationwagon", engine.parkedCars[2].modelKind)
        assertTrue("Expected sports car body tint enabled", engine.parkedCars[3].tintBody)
    }

    @Test
    fun v24PropsTrafficPedestriansHatsAndRain() {
        val engine = MyLifeWorldEngine()
        assertTrue("Expected v24 street props", engine.v24Props.size >= 40)
        val kinds = engine.v24Props.map { it.kind }.toSet()
        assertTrue(kinds.contains("trafficlight_A"))
        assertTrue(kinds.contains("firehydrant"))
        assertTrue(kinds.contains("dumpster"))
        assertTrue(kinds.contains("trash_A"))
        assertTrue(kinds.contains("box_A"))
        assertTrue(kinds.contains("watertower"))

        // AI traffic & pedestrians advance on step()
        val carStart = engine.trafficCars[0].pos
        val pedStart = engine.pedestrians[0].pos
        repeat(10) { engine.step(0.05f, 0f, 0f) }
        assertTrue("Expected AI traffic car to move", abs(engine.trafficCars[0].pos - carStart) > 1f)
        assertTrue("Expected pedestrian to walk", abs(engine.pedestrians[0].pos - pedStart) > 0.2f)

        // Hat cycling wraps around cleanly
        val hatCount = MyLifeWorldEngine.HAT_NAMES_AR.size
        repeat(hatCount) { engine.cycleHat() }
        assertEquals(0, engine.hatIndex)

        // Rain toggle flips cleanly
        assertFalse(engine.rainEnabled)
        engine.toggleRain()
        assertTrue(engine.rainEnabled)
    }
}
