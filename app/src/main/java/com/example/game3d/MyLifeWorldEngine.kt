package com.example.game3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class BoxCollider(
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float,
    val topY: Float,
)

data class WorldBox(
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val colorRgb: Int,
    val collide: Boolean = true,
)

data class WorldLandmark(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val x: Float,
    val z: Float,
    val colorRgb: Int,
)

data class ParkedCarState(
    val index: Int,
    val nameAr: String,
    val nameEn: String,
    val topSpeed: Float,
    val colorRgb: Int,
    var x: Float,
    var z: Float,
    var yaw: Float,
    var speed: Float = 0f,
    var wheelSpin: Float = 0f,
    val modelKind: String = "sedan",
    val tintBody: Boolean = false,
)

data class ModelPlacement(
    val kind: String,
    val x: Float,
    val z: Float,
    val yawDeg: Float = 0f,
    val size: Float = 6.5f,
)

data class HudSnapshot(
    val x: Float,
    val y: Float,
    val z: Float,
    val playerYaw: Float,
    val speedKmh: Int,
    val ridingCarNameAr: String?,
    val ridingCarNameEn: String?,
    val nearbyCarNameAr: String?,
    val nearbyCarNameEn: String?,
    val landmarkNameAr: String,
    val landmarkNameEn: String,
    val cash: Int,
    val health: Int,
    val fuel: Int,
    val hunger: Int,
    val shirtIndex: Int,
    val sprinting: Boolean,
    val cars: List<ParkedCarMini>,
)

data class ParkedCarMini(
    val x: Float,
    val z: Float,
    val colorRgb: Int,
    val active: Boolean,
)

data class RemotePlayerRenderState(
    val playerId: String,
    val name: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val yaw: Float,
    val shirtIndex: Int,
    val carIndex: Int,
)

/**
 * Pure-Kotlin 3D world layout and physics engine mirroring MIAMI-RP/GAME/main.gd (MyLife-v16).
 * Kept free of Android/OpenGL imports so physics, collisions, and driving are unit-testable on JVM.
 */
class MyLifeWorldEngine {

    companion object {
        const val WORLD_HALF = 198f
        const val PLAYER_RADIUS = 0.48f
        const val CAR_RADIUS = 1.45f
        const val GRAVITY = 24f
        const val JUMP_SPEED = 9.4f
        const val WALK_SPEED = 7.6f
        const val SPRINT_SPEED = 12.6f
        const val CAR_INTERACT_DIST = 5.0f

        val ROADS = listOf(-160, -120, -80, -40, 0, 40, 80, 120, 160)

        val SHIRT_COLORS = intArrayOf(
            0xF5F5F5, // WHITE_SMOKE
            0xE53935, // RED
            0x1E88E5, // BLUE
            0x212121, // BLACK
            0xFFD700, // GOLD
            0xFF69B4, // HOT_PINK
            0x32CD32, // LIME_GREEN
        )

        val LANDMARKS = listOf(
            WorldLandmark("downtown", "وسط المدينة", "Downtown", 0f, 0f, 0xFF8A00),
            WorldLandmark("hospital", "المستشفى", "Hospital", 30f, -30f, 0xEF5350),
            WorldLandmark("police", "قسم الشرطة", "Police HQ", 30f, -12f, 0x3B82F6),
            WorldLandmark("market", "السوبر ماركت", "Supermarket", -30f, 30f, 0x4CAF50),
            WorldLandmark("home", "البيت", "Home", 30f, 30f, 0xFFCC80),
            WorldLandmark("jail", "السجن", "Jail", 20f, 20f, 0x90A4AE),
            WorldLandmark("gas", "محطة البنزين", "Gas Station", 32f, 14f, 0xFFB74D),
            WorldLandmark("restaurant", "المطعم", "Restaurant", -10f, 28f, 0xFF7043),
            WorldLandmark("biz", "حي التجارة", "Business District", 60f, 20f, 0x26C6DA),
            WorldLandmark("houses", "الحي السكني", "Housing District", -60f, 20f, 0xB8F53B),
            WorldLandmark("pitch", "ملعب ميامي", "Miami Pitch", 100f, 20f, 0x22C55E),
            WorldLandmark("ferris", "ملاهي ميامي", "Ferris Park", -100f, 20f, 0xEC4899),
            WorldLandmark("beach", "شاطئ ميامي", "Miami Beach", 20f, 100f, 0x06B6D4),
        )

        private val PASTEL_PAINTS = intArrayOf(
            0xF7B2C4, // PINK
            0x7FFFD4, // AQUAMARINE
            0xFFDAB9, // PEACH_PUFF
            0x87CEFA, // LIGHT_SKY_BLUE
            0xDDA0DD, // PLUM
            0xFFFACD, // LEMON_CHIFFON
            0xFF8F70, // CORAL
            0xEFEFEF, // WHITE_SMOKE
        )

        private val BIZ_AT = listOf(
            Pair(51f, 11f),
            Pair(69f, 11f),
            Pair(51f, 29f),
            Pair(69f, 29f),
        )

        private val HOUSE_AT = listOf(
            Pair(-69f, 11f),
            Pair(-51f, 11f),
            Pair(-69f, 29f),
            Pair(-51f, 29f),
        )

        private val PALM_COORDS = buildList {
            for (z in listOf(-35f, -21f, -7f, 7f, 21f, 35f)) {
                add(Pair(-5.5f, z))
                add(Pair(5.5f, z))
            }
        }

        val ATM_COORDS = listOf(
            Pair(-5.5f, 12f),
            Pair(34f, -5.5f),
            Pair(-45.5f, -34f),
        )
    }

    val staticBoxes = mutableListOf<WorldBox>()
    val colliders = mutableListOf<BoxCollider>()
    val palmPositions = PALM_COORDS
    val parkedCars = mutableListOf<ParkedCarState>()
    // MyLife-v23 KayKit CityBits 3D model placements
    val v23Buildings = mutableListOf<ModelPlacement>()
    val streetLights = mutableListOf<ModelPlacement>()
    val parkBenches = mutableListOf<ModelPlacement>()
    val parkBushes = mutableListOf<ModelPlacement>()
    @Volatile var remotePlayers: List<RemotePlayerRenderState> = emptyList()

    // Player state
    var playerX = 0f
    var playerY = 0f
    var playerZ = 18f
    var playerVelY = 0f
    var playerYaw = 0f
    var onFloor = true
    var walkPhase = 0f
    var isMoving = false
    var sprinting = false
    var shirtIndex = 0
    var ridingCarIndex = -1

    // Camera orbit state
    var camYaw = 0f
    var camPitch = 0.34f

    // Player RP stats
    var cash = 500
    var fuel = 100f
    var health = 100f
    var hunger = 100f

    // MyLife-v22 animated landmarks (spinning Ferris wheel & kickable soccer ball)
    var ferrisAngle = 0f
    var ballX = 100f
    var ballZ = 20f
    var ballVx = 0f
    var ballVz = 0f

    init {
        buildStaticWorld()
        spawnCars()
    }

    private fun addBox(
        cx: Float,
        cy: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        colorRgb: Int,
        collide: Boolean = true,
    ) {
        staticBoxes.add(WorldBox(cx, cy, cz, sx, sy, sz, colorRgb, collide))
        if (collide) {
            colliders.add(
                BoxCollider(
                    minX = cx - sx * 0.5f,
                    maxX = cx + sx * 0.5f,
                    minZ = cz - sz * 0.5f,
                    maxZ = cz + sz * 0.5f,
                    topY = cy + sy * 0.5f,
                ),
            )
        }
    }

    private fun buildStaticWorld() {
        // Ground slab — warm olive grass matching main.gd v23 Color(0.33, 0.45, 0.28)
        addBox(0f, -0.5f, 0f, 400f, 1f, 400f, 0x547347, collide = false)

        // Roads, concrete sidewalks (±4.8m, 1.6m wide), and dashed lane markings (main.gd v23)
        for (r in ROADS) {
            val rf = r.toFloat()
            addBox(rf, 0.01f, 0f, 8f, 0.02f, 400f, 0x383A42, collide = false)
            addBox(0f, 0.02f, rf, 400f, 0.02f, 8f, 0x383A42, collide = false)
            for (side in listOf(-4.8f, 4.8f)) {
                addBox(rf + side, 0.006f, 0f, 1.6f, 0.02f, 400f, 0xA6A199, collide = false)
                addBox(0f, 0.009f, rf + side, 400f, 0.02f, 1.6f, 0xA6A199, collide = false)
            }
            var d = -195f
            while (d <= 195f) {
                addBox(rf, 0.04f, d, 0.32f, 0.02f, 3.0f, 0xF1F5F9, collide = false)
                addBox(d, 0.04f, rf, 3.0f, 0.02f, 0.32f, 0xF1F5F9, collide = false)
                d += 12f
            }
        }

        // Perimeter walls at +/-200
        for (edge in listOf(-200f, 200f)) {
            addBox(edge, 2f, 0f, 2f, 4f, 400f, 0x7A828E, collide = false)
            addBox(0f, 2f, edge, 400f, 4f, 2f, 0x7A828E, collide = false)
        }

        // 13 central buildings matching `spots` in main.gd v23 (rendered as real KayKit glTF models!)
        val buildingNames = arrayOf("A", "B", "C", "D", "E", "F", "G", "H")
        val spots = listOf(
            Pair(-10f, -28f), Pair(10f, -28f),
            Pair(-10f, -14f), Pair(10f, -14f),
            Pair(-10f, 14f), Pair(10f, 14f),
            Pair(-22f, -28f), Pair(22f, -28f),
            Pair(-22f, -14f), Pair(22f, -14f),
            Pair(-22f, 14f),
            Pair(-10f, 28f), Pair(10f, 28f),
        )
        v23Buildings.clear()
        spots.forEachIndexed { idx, (bx, bz) ->
            val kind = "building_${buildingNames[idx % buildingNames.size]}"
            val yaw = if (bx < 0f) 90f else -90f
            v23Buildings.add(ModelPlacement(kind = kind, x = bx, z = bz, yawDeg = yaw, size = 6.5f))
            // Keep exact 6x6 physics collider matching playerCannotPassThroughCentralShopCollider
            colliders.add(
                BoxCollider(
                    minX = bx - 3.0f,
                    maxX = bx + 3.0f,
                    minZ = bz - 3.0f,
                    maxZ = bz + 3.0f,
                    topY = 6.5f,
                ),
            )
        }

        // Curved KayKit streetlights along downtown & cross avenues (avoiding intersections)
        streetLights.clear()
        for (r in listOf(-40f, 0f, 40f)) {
            for (d in listOf(-30f, -16f, -8f, 8f, 16f, 30f)) {
                streetLights.add(ModelPlacement("streetlight", r + 4.3f, d, yawDeg = 0f, size = 1.3f))
                streetLights.add(ModelPlacement("streetlight", d, r + 4.3f, yawDeg = -90f, size = 1.3f))
            }
        }

        // Key rooms: Hospital, Police, Supermarket
        addLandmarkRoom(30f, -30f, 0xF8FAFC, 0xE53935) // Hospital
        addBox(30f, 4.2f, -30f, 1.2f, 0.25f, 3.0f, 0xE53935, collide = false) // Cross
        addBox(30f, 4.2f, -30f, 3.0f, 0.25f, 1.2f, 0xE53935, collide = false)

        addLandmarkRoom(30f, -12f, 0x87CEEB, 0x1E3A8A) // Police HQ
        addLandmarkRoom(-30f, 30f, 0xE6D89B, 0x1B5E20) // Supermarket

        // Home at (30, 0, 30) with open front + bed + sofa + TV + fridge
        addBox(30f, 0.05f, 30f, 9f, 0.1f, 9f, 0xCD853F, collide = false)
        addBox(30f, 1.25f, 34.5f, 9f, 2.5f, 0.35f, 0xF5F5DC)
        addBox(25.5f, 1.25f, 30f, 0.35f, 2.5f, 9f, 0xF5F5DC)
        addBox(34.5f, 1.25f, 30f, 0.35f, 2.5f, 9f, 0xF5F5DC)
        addBox(27f, 1.25f, 25.5f, 3f, 2.5f, 0.35f, 0xF5F5DC)
        addBox(33f, 1.25f, 25.5f, 3f, 2.5f, 0.35f, 0xF5F5DC)
        addBox(27f, 0.35f, 32.8f, 2f, 0.7f, 3f, 0x4169E1)
        addBox(27f, 0.78f, 33.8f, 1.6f, 0.25f, 0.8f, 0xFFFFFF, collide = false)
        addBox(33.5f, 1f, 33.5f, 1.2f, 2f, 1.2f, 0xF5F5F5)

        // Jail gate at (24, 0, 20)
        addBox(20f, 0.04f, 20f, 7f, 0.08f, 7f, 0x374151, collide = false)
        addBox(24f, 1.5f, 20f, 0.8f, 3f, 6f, 0x1F2937)

        // Gas station canopy & pump at (32, 0, 14)
        addBox(32f, 0.04f, 14f, 8f, 0.08f, 8f, 0x52525B, collide = false)
        addBox(32f, 4.2f, 14f, 8f, 0.45f, 8f, 0xF97316, collide = false)
        addBox(29f, 2.1f, 11f, 0.45f, 4.2f, 0.45f, 0xCBD5E1)
        addBox(35f, 2.1f, 11f, 0.45f, 4.2f, 0.45f, 0xCBD5E1)
        addBox(29f, 2.1f, 17f, 0.45f, 4.2f, 0.45f, 0xCBD5E1)
        addBox(35f, 2.1f, 17f, 0.45f, 4.2f, 0.45f, 0xCBD5E1)
        addBox(32f, 1.0f, 14f, 1.2f, 2.0f, 0.9f, 0xEF4444)

        // Business storefronts (BIZ_AT)
        val bizColors = intArrayOf(0x00BCD4, 0xAB47BC, 0xFF9800, 0xFFD54F)
        BIZ_AT.forEachIndexed { i, (bx, bz) ->
            addBox(bx, 2.4f, bz, 7f, 4.8f, 7f, bizColors[i])
            addBox(bx, 4.95f, bz, 7.5f, 0.35f, 7.5f, 0x1E293B, collide = false)
        }

        // Player houses (HOUSE_AT)
        HOUSE_AT.forEach { (hx, hz) ->
            addBox(hx, 1.8f, hz, 6.5f, 3.6f, 6.5f, 0xF5E6CA)
            addBox(hx, 3.85f, hz, 7.2f, 0.55f, 7.2f, 0xA13D2D, collide = false)
        }

        // ATMs
        ATM_COORDS.forEach { (ax, az) ->
            addBox(ax, 1.0f, az, 0.8f, 2.0f, 0.7f, 0x1E293B)
            addBox(ax, 1.35f, az + 0.38f, 0.5f, 0.45f, 0.08f, 0x22C55E, collide = false)
        }

        // Palm trees (trunk + frond canopy boxes for crisp fast GL batching)
        palmPositions.forEach { (px, pz) ->
            addBox(px, 2.2f, pz, 0.55f, 4.4f, 0.55f, 0x8D6E63)
            addBox(px, 4.55f, pz, 3.6f, 0.55f, 1.1f, 0x2E7D32, collide = false)
            addBox(px, 4.55f, pz, 1.1f, 0.55f, 3.6f, 0x388E3C, collide = false)
            addBox(px, 4.95f, pz, 1.8f, 0.55f, 1.8f, 0x43A047, collide = false)
        }

        // MyLife-v22 New Landmarks: Soccer Pitch (100,20), Ferris A-frame base (-100,20), Miami Beach (20,100)
        // 1. Soccer Pitch (30x22 forest green turf, white lines, 2 goals)
        addBox(100f, 0.06f, 20f, 30f, 0.08f, 22f, 0x228B22, collide = false)
        addBox(100f, 0.11f, 20f, 0.35f, 0.03f, 22f, 0xFFFFFF, collide = false)
        for (side in listOf(-1f, 1f)) {
            addBox(100f, 0.11f, 20f + side * 11f, 30f, 0.03f, 0.35f, 0xFFFFFF, collide = false)
            addBox(100f + side * 15f, 0.11f, 20f, 0.35f, 0.03f, 22f, 0xFFFFFF, collide = false)
            for (post in listOf(-3f, 3f)) {
                addBox(100f + side * 14.5f, 1.2f, 20f + post, 0.25f, 2.4f, 0.25f, 0xFFFFFF)
            }
            addBox(100f + side * 14.5f, 2.4f, 20f, 0.25f, 0.25f, 6.25f, 0xFFFFFF, collide = false)
        }

        // 2. Ferris Wheel support base at (-100, 20) (rotating wheel drawn dynamically in MyLife3DRenderer)
        addBox(-100f, 0.06f, 20f, 18f, 0.12f, 14f, 0x475569, collide = false)
        addBox(-103f, 6.0f, 21.4f, 0.8f, 12.0f, 0.8f, 0xCBD5E1)
        addBox(-97f, 6.0f, 21.4f, 0.8f, 12.0f, 0.8f, 0xCBD5E1)
        addBox(-103f, 6.0f, 18.6f, 0.8f, 12.0f, 0.8f, 0xCBD5E1)
        addBox(-97f, 6.0f, 18.6f, 0.8f, 12.0f, 0.8f, 0xCBD5E1)

        // 3. Miami Beach at (20, 100) (golden sand, turquoise ocean, umbrellas, loungers, palms)
        addBox(20f, 0.05f, 100f, 32f, 0.08f, 32f, 0xF4D5A6, collide = false)
        addBox(20f, 0.10f, 106f, 32f, 0.06f, 18f, 0x00A8B5, collide = false)
        for (ux in listOf(-12f, -4f, 4f, 12f)) {
            addBox(20f + ux, 1.1f, 92f, 0.2f, 2.2f, 0.2f, 0xF8FAFC)
            addBox(20f + ux, 2.25f, 92f, 3.0f, 0.35f, 3.0f, 0xFF7F50, collide = false)
            addBox(20f + ux, 0.3f, 94.5f, 1.1f, 0.35f, 2.2f, 0x2563EB, collide = false)
        }
        for (px in listOf(-15f, 15f)) {
            addBox(20f + px, 2.2f, 87f, 0.55f, 4.4f, 0.55f, 0x8D6E63)
            addBox(20f + px, 4.55f, 87f, 3.6f, 0.55f, 1.1f, 0x2E7D32, collide = false)
            addBox(20f + px, 4.55f, 87f, 1.1f, 0.55f, 3.6f, 0x388E3C, collide = false)
        }

        // Deterministic pastel Miami towers & parks (matching seed = 12345 from main.gd v23)
        parkBenches.clear()
        parkBushes.clear()
        val rng = Random(12345)
        val centers = listOf(-140, -100, -60, -20, 20, 60, 100, 140)
        for (cx in centers) {
            for (cz in centers) {
                if (abs(cx) == 20 && abs(cz) == 20) continue
                if ((abs(cx) == 60 || abs(cx) == 100) && cz == 20) continue
                if (cx == 20 && cz == 100) continue
                if (rng.nextFloat() < 0.18f) {
                    // Mini park block with fountain, benches, bushes, and clustered trees (v23)
                    addBox(cx.toFloat(), 0.05f, cz.toFloat(), 30f, 0.08f, 30f, 0x55A630, collide = false)
                    addBox(cx.toFloat(), 0.15f, cz.toFloat(), 8f, 0.22f, 8f, 0x00BFFF, collide = false)
                    addBox(cx.toFloat(), 1.2f, cz.toFloat(), 0.45f, 2.4f, 0.45f, 0x8B4513)
                    addBox(cx.toFloat(), 2.9f, cz.toFloat(), 2.4f, 1.4f, 2.4f, 0x388033, collide = false)
                    addBox(cx.toFloat(), 3.65f, cz.toFloat(), 1.5f, 0.9f, 1.5f, 0x4C9A2A, collide = false)
                    parkBenches.add(ModelPlacement("bench", cx - 6f, cz.toFloat(), yawDeg = 90f, size = 2.0f))
                    parkBenches.add(ModelPlacement("bench", cx + 6f, cz.toFloat(), yawDeg = -90f, size = 2.0f))
                    parkBushes.add(ModelPlacement("bush", cx + 2.2f, cz + 2.0f, yawDeg = 0f, size = 1.2f))
                    parkBushes.add(ModelPlacement("bush", cx - 2.6f, cz - 2.4f, yawDeg = 45f, size = 1.2f))
                    continue
                }
                for (dx in listOf(-8, 8)) {
                    for (dz in listOf(-8, 8)) {
                        val height = rng.nextInt(4, 15).toFloat()
                        val color = PASTEL_PAINTS[abs(rng.nextInt()) % PASTEL_PAINTS.size]
                        val tx = (cx + dx).toFloat()
                        val tz = (cz + dz).toFloat()
                        addBox(tx, height * 0.5f, tz, 9.2f, height, 9.2f, color)
                        // Rooftop parapet trim
                        addBox(tx, height + 0.25f, tz, 9.6f, 0.5f, 9.6f, 0x334155, collide = false)
                    }
                }
            }
        }
    }

    private fun addLandmarkRoom(cx: Float, cz: Float, wallColor: Int, roofColor: Int) {
        addBox(cx, 2.0f, cz, 8f, 4.0f, 8f, wallColor)
        addBox(cx, 4.18f, cz, 8.6f, 0.36f, 8.6f, roofColor, collide = false)
    }

    private fun spawnCars() {
        parkedCars.clear()
        // Matches CAR_LOOKS in main.gd v23: ["hatchback", "sedan", "stationwagon", "sedan", "sedan"]
        parkedCars.add(ParkedCarState(0, "فيات", "Fiat", 16f, 0xDC143C, 2.4f, 10f, 0f, modelKind = "hatchback", tintBody = false))
        parkedCars.add(ParkedCarState(1, "ملاكي", "Sedan", 20f, 0x4169E1, -2.4f, -10f, PI.toFloat(), modelKind = "sedan", tintBody = false))
        parkedCars.add(ParkedCarState(2, "جيب", "Jeep", 24f, 0x556B2F, 34f, 2.4f, (PI / 2).toFloat(), modelKind = "stationwagon", tintBody = false))
        parkedCars.add(ParkedCarState(3, "سبور", "Sports", 29f, 0xFF4500, -34f, -2.4f, (-PI / 2).toFloat(), modelKind = "sedan", tintBody = true))
        parkedCars.add(ParkedCarState(4, "سوبر", "Supercar", 36f, 0xFFD700, 42.4f, 30f, 0f, modelKind = "taxi", tintBody = false))
    }

    fun rotateCamera(deltaYawRad: Float, deltaPitchRad: Float) {
        camYaw += deltaYawRad
        camPitch = (camPitch + deltaPitchRad).coerceIn(0.16f, 1.05f)
    }

    fun resetCamera() {
        camYaw = if (ridingCarIndex >= 0) parkedCars[ridingCarIndex].yaw else playerYaw
        camPitch = 0.34f
    }

    fun cycleShirt() {
        shirtIndex = (shirtIndex + 1) % SHIRT_COLORS.size
    }

    fun triggerJump() {
        if (ridingCarIndex < 0 && onFloor) {
            playerVelY = JUMP_SPEED
            onFloor = false
        }
    }

    fun toggleSprint() {
        sprinting = !sprinting
    }

    fun teleportTo(tx: Float, tz: Float) {
        if (ridingCarIndex >= 0) {
            val car = parkedCars[ridingCarIndex]
            car.x = tx
            car.z = tz
            car.speed = 0f
        }
        playerX = tx
        playerZ = tz
        playerY = 0f
        playerVelY = 0f
        onFloor = true
    }

    fun isNearBeach(): Boolean = abs(playerX - 20f) <= 17f && abs(playerZ - 106f) <= 13f

    fun fishAtBeach(): Int {
        if (!isNearBeach()) return -1
        val prizes = intArrayOf(0, 10, 25, 40, 60, 150)
        val won = prizes[Random.nextInt(prizes.size)]
        cash += won
        return won
    }

    fun findNearestCarIndex(): Int {
        var bestIdx = -1
        var bestDist = CAR_INTERACT_DIST
        for (car in parkedCars) {
            val d = hypot(car.x - playerX, car.z - playerZ)
            if (d < bestDist) {
                bestDist = d
                bestIdx = car.index
            }
        }
        return bestIdx
    }

    fun toggleCar(): Boolean {
        if (ridingCarIndex >= 0) {
            val car = parkedCars[ridingCarIndex]
            car.speed = 0f
            // Step out to the left side of the car
            val sideX = -cos(car.yaw) * 2.2f
            val sideZ = sin(car.yaw) * 2.2f
            val resolved = resolveCollision(car.x + sideX, car.z + sideZ, PLAYER_RADIUS)
            playerX = resolved.first
            playerZ = resolved.second
            playerY = 0f
            playerVelY = 0f
            onFloor = true
            ridingCarIndex = -1
            return true
        }
        val nearest = findNearestCarIndex()
        if (nearest >= 0) {
            ridingCarIndex = nearest
            val car = parkedCars[nearest]
            playerX = car.x
            playerZ = car.z
            playerY = 0f
            playerYaw = car.yaw
            camYaw = car.yaw
            return true
        }
        return false
    }

    /**
     * Advances simulation by [rawDt] seconds.
     * @param joyX horizontal stick [-1..1] (+right)
     * @param joyY vertical stick [-1..1] (+forward/up)
     */
    fun step(rawDt: Float, joyX: Float, joyY: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        val inputX = joyX.coerceIn(-1f, 1f)
        val inputY = joyY.coerceIn(-1f, 1f)

        if (ridingCarIndex >= 0) {
            val car = parkedCars[ridingCarIndex]
            val throttle = inputY
            val steer = inputX
            val accel = if (throttle >= 0f) 18f else 22f
            if (abs(throttle) > 0.06f && fuel > 0f) {
                car.speed = (car.speed + throttle * accel * dt)
                    .coerceIn(-car.topSpeed * 0.45f, car.topSpeed)
                fuel = (fuel - abs(throttle) * 0.45f * dt).coerceAtLeast(0f)
            } else {
                // Smooth drag
                car.speed *= max(0f, 1f - 3.6f * dt)
                if (abs(car.speed) < 0.08f) car.speed = 0f
            }

            if (abs(car.speed) > 0.25f) {
                val reverseSign = if (car.speed >= 0f) 1f else -1f
                car.yaw -= steer * 2.1f * reverseSign * dt
                // Gently follow behind vehicle
                val yawDiff = wrapAngle(car.yaw - camYaw)
                camYaw += yawDiff * min(1f, 2.2f * dt)
            }

            val fwdX = -sin(car.yaw)
            val fwdZ = -cos(car.yaw)
            val candX = car.x + fwdX * car.speed * dt
            val candZ = car.z + fwdZ * car.speed * dt
            val resolved = resolveCollision(candX, candZ, CAR_RADIUS)
            if (hypot(resolved.first - candX, resolved.second - candZ) > 0.05f) {
                car.speed *= 0.2f
            }
            car.x = resolved.first
            car.z = resolved.second
            car.wheelSpin += car.speed * dt * 2.2f

            // Refuel near gas station (32, 14)
            if (hypot(car.x - 32f, car.z - 14f) < 6.5f) {
                fuel = (fuel + 25f * dt).coerceAtMost(100f)
            }

            playerX = car.x
            playerZ = car.z
            playerYaw = car.yaw
            isMoving = abs(car.speed) > 0.4f
        } else {
            val mag = hypot(inputX, inputY)
            if (mag > 0.08f) {
                val clamped = min(1f, mag)
                val nx = inputX / mag
                val ny = inputY / mag
                val fwdX = -sin(camYaw)
                val fwdZ = -cos(camYaw)
                val rightX = cos(camYaw)
                val rightZ = -sin(camYaw)
                val worldDirX = fwdX * ny + rightX * nx
                val worldDirZ = fwdZ * ny + rightZ * nx
                val speed = (if (sprinting) SPRINT_SPEED else WALK_SPEED) * clamped
                val candX = playerX + worldDirX * speed * dt
                val candZ = playerZ + worldDirZ * speed * dt
                val resolved = resolveCollision(candX, candZ, PLAYER_RADIUS)
                playerX = resolved.first
                playerZ = resolved.second

                val targetYaw = atan2(-worldDirX, -worldDirZ)
                playerYaw += wrapAngle(targetYaw - playerYaw) * min(1f, 12f * dt)
                isMoving = true
                walkPhase += dt * (if (sprinting) 13.5f else 9.2f)
                hunger = (hunger - 0.06f * dt).coerceAtLeast(10f)
            } else {
                isMoving = false
            }

            // Vertical jump & gravity
            if (!onFloor || playerVelY > 0f) {
                playerVelY -= GRAVITY * dt
                playerY += playerVelY * dt
                if (playerY <= 0f) {
                    playerY = 0f
                    playerVelY = 0f
                    onFloor = true
                }
            }
        }

        // MyLife-v22 animated spinning Ferris wheel & kickable soccer ball
        ferrisAngle += dt * 0.35f
        val distBall = hypot(ballX - playerX, ballZ - playerZ)
        val kickRadius = if (ridingCarIndex >= 0) 2.2f else 1.25f
        if (distBall < kickRadius && distBall > 0.001f) {
            val nx = (ballX - playerX) / distBall
            val nz = (ballZ - playerZ) / distBall
            val kickForce = if (ridingCarIndex >= 0) 14f else 9f
            ballVx = nx * kickForce
            ballVz = nz * kickForce
        }
        if (abs(ballVx) > 0.02f || abs(ballVz) > 0.02f) {
            ballX += ballVx * dt
            ballZ += ballVz * dt
            if (ballX < 86f || ballX > 114f) {
                ballX = ballX.coerceIn(86f, 114f)
                ballVx *= -0.7f
            }
            if (ballZ < 10f || ballZ > 30f) {
                ballZ = ballZ.coerceIn(10f, 30f)
                ballVz *= -0.7f
            }
            val damp = max(0f, 1f - 2.4f * dt)
            ballVx *= damp
            ballVz *= damp
        }
    }

    private fun resolveCollision(x: Float, z: Float, radius: Float): Pair<Float, Float> {
        var rx = x.coerceIn(-WORLD_HALF + radius, WORLD_HALF - radius)
        var rz = z.coerceIn(-WORLD_HALF + radius, WORLD_HALF - radius)
        for (box in colliders) {
            val closestX = rx.coerceIn(box.minX, box.maxX)
            val closestZ = rz.coerceIn(box.minZ, box.maxZ)
            val dx = rx - closestX
            val dz = rz - closestZ
            val distSq = dx * dx + dz * dz
            if (distSq < radius * radius) {
                if (distSq > 0.00001f) {
                    val dist = kotlin.math.sqrt(distSq)
                    val push = radius - dist
                    rx += (dx / dist) * push
                    rz += (dz / dist) * push
                } else {
                    // Push out along shallowest axis
                    val left = abs(rx - box.minX)
                    val right = abs(box.maxX - rx)
                    val top = abs(rz - box.minZ)
                    val bottom = abs(box.maxZ - rz)
                    val m = min(min(left, right), min(top, bottom))
                    when (m) {
                        left -> rx = box.minX - radius
                        right -> rx = box.maxX + radius
                        top -> rz = box.minZ - radius
                        else -> rz = box.maxZ + radius
                    }
                }
            }
        }
        return Pair(rx.coerceIn(-WORLD_HALF + radius, WORLD_HALF - radius), rz.coerceIn(-WORLD_HALF + radius, WORLD_HALF - radius))
    }

    private fun wrapAngle(a: Float): Float {
        var r = a
        val twoPi = (PI * 2.0).toFloat()
        while (r > PI.toFloat()) r -= twoPi
        while (r < -PI.toFloat()) r += twoPi
        return r
    }

    fun nearestLandmark(): WorldLandmark {
        return LANDMARKS.minByOrNull { hypot(it.x - playerX, it.z - playerZ) } ?: LANDMARKS.first()
    }

    fun snapshot(): HudSnapshot {
        val landmark = nearestLandmark()
        val riding = if (ridingCarIndex >= 0) parkedCars[ridingCarIndex] else null
        val nearby = if (ridingCarIndex < 0) findNearestCarIndex().takeIf { it >= 0 }?.let { parkedCars[it] } else null
        return HudSnapshot(
            x = playerX,
            y = playerY,
            z = playerZ,
            playerYaw = playerYaw,
            speedKmh = if (riding != null) abs(riding.speed * 3.6f).toInt() else 0,
            ridingCarNameAr = riding?.nameAr,
            ridingCarNameEn = riding?.nameEn,
            nearbyCarNameAr = nearby?.nameAr,
            nearbyCarNameEn = nearby?.nameEn,
            landmarkNameAr = landmark.nameAr,
            landmarkNameEn = landmark.nameEn,
            cash = cash,
            health = health.toInt(),
            fuel = fuel.toInt(),
            hunger = hunger.toInt(),
            shirtIndex = shirtIndex,
            sprinting = sprinting,
            cars = parkedCars.map { ParkedCarMini(it.x, it.z, it.colorRgb, it.index == ridingCarIndex) },
        )
    }
}
