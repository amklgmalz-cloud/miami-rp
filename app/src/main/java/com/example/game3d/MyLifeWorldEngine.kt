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
    val y: Float = 0f,
)

data class TrafficCarState(
    val modelKind: String,
    val colorRgb: Int,
    val tintBody: Boolean,
    val axisX: Boolean,
    val roadCoord: Float,
    val dir: Float,
    val speed: Float,
    var pos: Float,
) {
    val x: Float get() = if (axisX) pos else roadCoord + (if (dir > 0f) 2.0f else -2.0f)
    val z: Float get() = if (axisX) roadCoord + (if (dir > 0f) -2.0f else 2.0f) else pos
    val yawRad: Float
        get() = if (axisX) {
            if (dir > 0f) (-PI / 2.0).toFloat() else (PI / 2.0).toFloat()
        } else {
            if (dir > 0f) PI.toFloat() else 0f
        }
}

data class PedestrianState(
    val axisX: Boolean,
    val sidewalkCoord: Float,
    val minPos: Float,
    val maxPos: Float,
    var pos: Float,
    var dir: Float,
    val speed: Float,
    val shirtIndex: Int,
    val hatIndex: Int,
    var walkPhase: Float = 0f,
) {
    val x: Float get() = if (axisX) pos else sidewalkCoord
    val z: Float get() = if (axisX) sidewalkCoord else pos
    val yawRad: Float
        get() = if (axisX) {
            if (dir > 0f) (-PI / 2.0).toFloat() else (PI / 2.0).toFloat()
        } else {
            if (dir > 0f) PI.toFloat() else 0f
        }
}

data class ProjectedNameTag(
    val playerId: String,
    val name: String,
    val xPx: Float,
    val yPx: Float,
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
    val hatIndex: Int,
    val rainEnabled: Boolean,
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
    val hatIndex: Int = 0,
    val carIndex: Int = -1,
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

        val HAT_NAMES_AR = arrayOf(
            "بدون",
            "كاب",
            "طربوش",
            "خوذة",
            "برنيطة",
            "تاج",
        )

        val HAT_NAMES_EN = arrayOf(
            "None",
            "Cap",
            "Fez",
            "Helmet",
            "Top Hat",
            "Crown",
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
    // MyLife-v23/v24 KayKit CityBits 3D model placements
    val v23Buildings = mutableListOf<ModelPlacement>()
    val streetLights = mutableListOf<ModelPlacement>()
    val parkBenches = mutableListOf<ModelPlacement>()
    val parkBushes = mutableListOf<ModelPlacement>()
    val v24Props = mutableListOf<ModelPlacement>()
    val fountainCenters = mutableListOf<Pair<Float, Float>>()
    val trafficCars = mutableListOf<TrafficCarState>()
    val pedestrians = mutableListOf<PedestrianState>()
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
    var hatIndex = 0
    var rainEnabled = false
    var ridingCarIndex = -1
    var kickTimer = 0f
    var punchTimer = 0f

    // Camera orbit state
    var camYaw = 0f
    var camPitch = 0.34f

    // Player RP stats
    var cash = 500
    var fuel = 100f
    var health = 100f
    var hunger = 100f

    // MyLife-v22/v24 animated landmarks (spinning Ferris wheel, fountain spray, kickable soccer ball)
    var ferrisAngle = 0f
    var fountainPhase = 0f
    var ballX = 100f
    var ballZ = 20f
    var ballVx = 0f
    var ballVz = 0f

    init {
        buildStaticWorld()
        spawnCars()
        spawnTrafficAndPedestrians()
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
        // Ground slab — vibrant sunny Miami grass matching Godot v23 screenshot
        addBox(0f, -0.5f, 0f, 400f, 1f, 400f, 0x4E8538, collide = false)

        // Roads, crisp neutral concrete sidewalks (±4.8m, 1.6m wide), and dashed lane markings
        for (r in ROADS) {
            val rf = r.toFloat()
            addBox(rf, 0.01f, 0f, 8f, 0.02f, 400f, 0x3A3D42, collide = false)
            addBox(0f, 0.02f, rf, 400f, 0.02f, 8f, 0x3A3D42, collide = false)
            for (side in listOf(-4.8f, 4.8f)) {
                addBox(rf + side, 0.006f, 0f, 1.6f, 0.02f, 400f, 0xC8C4BC, collide = false)
                addBox(0f, 0.009f, rf + side, 400f, 0.02f, 1.6f, 0xC8C4BC, collide = false)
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

        // MyLife-v24 real KayKit street props: traffic lights, hydrants, dumpsters, trash bins, crates, rooftop water towers
        v24Props.clear()
        val intersectionCoords = listOf(-40f, 0f, 40f)
        for (ix in intersectionCoords) {
            for (iz in intersectionCoords) {
                v24Props.add(ModelPlacement("trafficlight_A", ix + 4.6f, iz + 4.6f, yawDeg = 180f, size = 2.6f))
                v24Props.add(ModelPlacement("trafficlight_B", ix - 4.6f, iz - 4.6f, yawDeg = 0f, size = 2.6f))
                if (ix == 0f || iz == 0f) {
                    v24Props.add(ModelPlacement("trafficlight_C", ix + 4.6f, iz - 4.6f, yawDeg = -90f, size = 2.6f))
                    v24Props.add(ModelPlacement("firehydrant", ix - 4.9f, iz + 7.2f, yawDeg = 0f, size = 0.85f))
                }
            }
        }
        // Dumpsters, trash bins, and delivery crates near downtown shops, supermarket, restaurant & gas station
        val trashSpots = listOf(
            Triple("trash_A", -5.2f, 14.5f),
            Triple("trash_B", 5.2f, 14.5f),
            Triple("trash_A", -5.2f, -12.5f),
            Triple("trash_B", 5.2f, -12.5f),
            Triple("trash_A", -25.2f, 28.0f),
            Triple("trash_B", 26.5f, 12.0f),
            Triple("firehydrant", 4.9f, 22.0f),
            Triple("firehydrant", -4.9f, 22.0f),
            Triple("firehydrant", 4.9f, -22.0f),
            Triple("firehydrant", 25.0f, -12.0f),
        )
        for ((kind, tx, tz) in trashSpots) {
            v24Props.add(ModelPlacement(kind, tx, tz, yawDeg = 0f, size = 0.9f))
        }
        val alleyProps = listOf(
            Triple("dumpster", -14.2f, -14.5f),
            Triple("dumpster", 14.2f, -14.5f),
            Triple("dumpster", -14.2f, 14.5f),
            Triple("dumpster", -34.2f, 27.5f),
            Triple("dumpster", 34.5f, 17.5f),
            Triple("box_A", -7.2f, 26.2f),
            Triple("box_B", -8.1f, 26.2f),
            Triple("box_A", 7.2f, 26.4f),
            Triple("box_B", 54.5f, 14.0f),
            Triple("box_A", 65.5f, 26.0f),
            Triple("box_B", -26.0f, 33.5f),
        )
        for ((kind, ax, az) in alleyProps) {
            val sz = if (kind == "dumpster") 1.85f else 0.95f
            val yaw = if (ax < 0f) 90f else -90f
            v24Props.add(ModelPlacement(kind, ax, az, yawDeg = yaw, size = sz))
        }
        // Rooftop water towers crowning downtown & business buildings
        val waterTowerSpots = listOf(
            Triple(-10f, -28f, 6.2f),
            Triple(10f, -14f, 6.2f),
            Triple(-22f, -14f, 6.2f),
            Triple(22f, -28f, 6.2f),
            Triple(51f, 11f, 4.95f),
            Triple(69f, 29f, 4.95f),
        )
        for ((wx, wz, wy) in waterTowerSpots) {
            v24Props.add(ModelPlacement("watertower", wx, wz, yawDeg = 20f, size = 2.6f, y = wy))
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

        // Palm trees: slim physics colliders only (rendered smoothly with tapered cylinder + 7 curved fronds in MyLife3DRenderer)
        palmPositions.forEach { (px, pz) ->
            colliders.add(
                BoxCollider(
                    minX = px - 0.25f,
                    maxX = px + 0.25f,
                    minZ = pz - 0.25f,
                    maxZ = pz + 0.25f,
                    topY = 4.2f,
                ),
            )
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
            colliders.add(
                BoxCollider(
                    minX = 20f + px - 0.25f,
                    maxX = 20f + px + 0.25f,
                    minZ = 87f - 0.25f,
                    maxZ = 87f + 0.25f,
                    topY = 4.2f,
                ),
            )
        }

        // Deterministic pastel Miami towers & parks (matching seed = 12345 from main.gd v23)
        parkBenches.clear()
        parkBushes.clear()
        fountainCenters.clear()
        val rng = Random(12345)
        val centers = listOf(-140, -100, -60, -20, 20, 60, 100, 140)
        for (cx in centers) {
            for (cz in centers) {
                if (abs(cx) == 20 && abs(cz) == 20) continue
                if ((abs(cx) == 60 || abs(cx) == 100) && cz == 20) continue
                if (cx == 20 && cz == 100) continue
                if (rng.nextFloat() < 0.18f) {
                    // Mini park block with animated fountain, benches, bushes, trash bin, and clustered trees (v24)
                    addBox(cx.toFloat(), 0.05f, cz.toFloat(), 30f, 0.08f, 30f, 0x55A630, collide = false)
                    addBox(cx.toFloat(), 0.15f, cz.toFloat(), 8f, 0.22f, 8f, 0x00BFFF, collide = false)
                    addBox(cx.toFloat(), 0.25f, cz.toFloat(), 8.6f, 0.28f, 0.45f, 0xE2E8F0, collide = false)
                    addBox(cx.toFloat(), 0.25f, cz.toFloat() + 4.1f, 8.6f, 0.28f, 0.45f, 0xE2E8F0, collide = false)
                    addBox(cx.toFloat(), 0.25f, cz.toFloat() - 4.1f, 8.6f, 0.28f, 0.45f, 0xE2E8F0, collide = false)
                    addBox(cx.toFloat(), 1.2f, cz.toFloat(), 0.45f, 2.4f, 0.45f, 0x8B4513)
                    addBox(cx.toFloat(), 2.9f, cz.toFloat(), 2.4f, 1.4f, 2.4f, 0x388033, collide = false)
                    addBox(cx.toFloat(), 3.65f, cz.toFloat(), 1.5f, 0.9f, 1.5f, 0x4C9A2A, collide = false)
                    fountainCenters.add(Pair(cx.toFloat(), cz.toFloat()))
                    parkBenches.add(ModelPlacement("bench", cx - 6f, cz.toFloat(), yawDeg = 90f, size = 2.0f))
                    parkBenches.add(ModelPlacement("bench", cx + 6f, cz.toFloat(), yawDeg = -90f, size = 2.0f))
                    parkBushes.add(ModelPlacement("bush", cx + 2.2f, cz + 2.0f, yawDeg = 0f, size = 1.2f))
                    parkBushes.add(ModelPlacement("bush", cx - 2.6f, cz - 2.4f, yawDeg = 45f, size = 1.2f))
                    v24Props.add(ModelPlacement("trash_A", cx - 6.8f, cz + 2.8f, yawDeg = 0f, size = 0.85f))
                    continue
                }
                for (dx in listOf(-8, 8)) {
                    for (dz in listOf(-8, 8)) {
                        val height = rng.nextInt(4, 15).toFloat()
                        val color = PASTEL_PAINTS[abs(rng.nextInt()) % PASTEL_PAINTS.size]
                        val tx = (cx + dx).toFloat()
                        val tz = (cz + dz).toFloat()
                        addBox(tx, height * 0.5f, tz, 9.2f, height, 9.2f, color)
                        // Vertical glass window bands matching build_tower() in main.gd v23
                        val winH = max(height - 3.2f, 1.0f)
                        val winY = 2.6f + winH * 0.5f
                        for (off in listOf(-2.8f, 0f, 2.8f)) {
                            addBox(tx + off, winY, tz, 1.45f, winH, 9.36f, 0x8EC5E8, collide = false)
                            addBox(tx, winY, tz + off, 9.36f, winH, 1.45f, 0x8EC5E8, collide = false)
                        }
                        // Rooftop parapet trim + AC box
                        addBox(tx, height + 0.25f, tz, 9.8f, 0.5f, 9.8f, 0x3B4754, collide = false)
                        addBox(tx + 1.8f, height + 0.9f, tz - 1.8f, 2.2f, 1.0f, 1.8f, 0xCBD5E1, collide = false)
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
        // Matches CAR_LOOKS in main.gd v23/v24 + drivable Police cruiser near Police HQ
        parkedCars.add(ParkedCarState(0, "فيات", "Fiat", 16f, 0xDC143C, 2.4f, 10f, 0f, modelKind = "hatchback", tintBody = false))
        parkedCars.add(ParkedCarState(1, "ملاكي", "Sedan", 20f, 0x4169E1, -2.4f, -10f, PI.toFloat(), modelKind = "sedan", tintBody = false))
        parkedCars.add(ParkedCarState(2, "جيب", "Jeep", 24f, 0x556B2F, 34f, 2.4f, (PI / 2).toFloat(), modelKind = "stationwagon", tintBody = false))
        parkedCars.add(ParkedCarState(3, "سبور", "Sports", 29f, 0xFF4500, -34f, -2.4f, (-PI / 2).toFloat(), modelKind = "sedan", tintBody = true))
        parkedCars.add(ParkedCarState(4, "تاكسي", "Taxi", 36f, 0xFFD700, 42.4f, 30f, 0f, modelKind = "taxi", tintBody = false))
        parkedCars.add(ParkedCarState(5, "شرطة", "Police", 32f, 0x2563EB, 24.5f, -12f, (-PI / 2).toFloat(), modelKind = "police", tintBody = false))
    }

    private fun spawnTrafficAndPedestrians() {
        trafficCars.clear()
        trafficCars.add(TrafficCarState("taxi", 0xFFD700, false, axisX = true, roadCoord = 0f, dir = 1f, speed = 8.5f, pos = -72f))
        trafficCars.add(TrafficCarState("police", 0x2563EB, false, axisX = true, roadCoord = 0f, dir = -1f, speed = 9.5f, pos = 86f))
        trafficCars.add(TrafficCarState("hatchback", 0xDC143C, false, axisX = false, roadCoord = 0f, dir = -1f, speed = 7.8f, pos = 68f))
        trafficCars.add(TrafficCarState("stationwagon", 0x16A34A, false, axisX = false, roadCoord = 40f, dir = 1f, speed = 7.2f, pos = -60f))
        trafficCars.add(TrafficCarState("sedan", 0x3B82F6, false, axisX = true, roadCoord = 40f, dir = -1f, speed = 8.8f, pos = 45f))
        trafficCars.add(TrafficCarState("taxi", 0xFFD700, false, axisX = false, roadCoord = -40f, dir = -1f, speed = 8.0f, pos = 40f))
        trafficCars.add(TrafficCarState("sedan", 0xF97316, true, axisX = true, roadCoord = -40f, dir = 1f, speed = 9.2f, pos = -55f))
        trafficCars.add(TrafficCarState("police", 0x2563EB, false, axisX = false, roadCoord = 40f, dir = -1f, speed = 9.8f, pos = 110f))

        pedestrians.clear()
        pedestrians.add(PedestrianState(axisX = false, sidewalkCoord = -4.8f, minPos = -36f, maxPos = 36f, pos = 6f, dir = 1f, speed = 1.9f, shirtIndex = 1, hatIndex = 1))
        pedestrians.add(PedestrianState(axisX = false, sidewalkCoord = 4.8f, minPos = -36f, maxPos = 36f, pos = -10f, dir = -1f, speed = 1.7f, shirtIndex = 2, hatIndex = 0))
        pedestrians.add(PedestrianState(axisX = false, sidewalkCoord = -4.8f, minPos = -34f, maxPos = 34f, pos = -22f, dir = 1f, speed = 1.8f, shirtIndex = 5, hatIndex = 2))
        pedestrians.add(PedestrianState(axisX = true, sidewalkCoord = 4.8f, minPos = -34f, maxPos = 34f, pos = -12f, dir = 1f, speed = 2.0f, shirtIndex = 4, hatIndex = 3))
        pedestrians.add(PedestrianState(axisX = true, sidewalkCoord = -4.8f, minPos = -34f, maxPos = 34f, pos = 18f, dir = -1f, speed = 1.6f, shirtIndex = 6, hatIndex = 4))
        pedestrians.add(PedestrianState(axisX = true, sidewalkCoord = 44.8f, minPos = -24f, maxPos = 32f, pos = 4f, dir = 1f, speed = 1.9f, shirtIndex = 3, hatIndex = 0))
        pedestrians.add(PedestrianState(axisX = false, sidewalkCoord = 35.2f, minPos = -28f, maxPos = 32f, pos = -8f, dir = 1f, speed = 1.7f, shirtIndex = 1, hatIndex = 5))
        pedestrians.add(PedestrianState(axisX = true, sidewalkCoord = -35.2f, minPos = -30f, maxPos = 30f, pos = 12f, dir = -1f, speed = 1.8f, shirtIndex = 2, hatIndex = 1))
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

    fun cycleHat() {
        hatIndex = (hatIndex + 1) % HAT_NAMES_AR.size
    }

    fun toggleRain() {
        rainEnabled = !rainEnabled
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

    fun triggerKick() {
        if (ridingCarIndex >= 0) return
        kickTimer = 0.36f
        val d = hypot(ballX - playerX, ballZ - playerZ)
        if (d < 4.5f) {
            val fx = -sin(playerYaw)
            val fz = -cos(playerYaw)
            ballVx = fx * 14f
            ballVz = fz * 14f
        }
    }

    fun triggerPunch() {
        if (ridingCarIndex >= 0) return
        punchTimer = 0.30f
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
        if (kickTimer > 0f) kickTimer = max(0f, kickTimer - dt)
        if (punchTimer > 0f) punchTimer = max(0f, punchTimer - dt)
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

        // MyLife-v22/v24 animated spinning Ferris wheel, park fountains & kickable soccer ball
        ferrisAngle += dt * 0.35f
        fountainPhase += dt * 4.5f

        // Advance AI traffic cars smoothly along Miami avenue lanes
        for (tc in trafficCars) {
            tc.pos += tc.dir * tc.speed * dt
            if (tc.pos > 176f) tc.pos = -176f
            if (tc.pos < -176f) tc.pos = 176f
        }

        // Advance walking pedestrians back & forth along concrete sidewalks
        for (ped in pedestrians) {
            ped.pos += ped.dir * ped.speed * dt
            if (ped.pos >= ped.maxPos) {
                ped.pos = ped.maxPos
                ped.dir = -1f
            } else if (ped.pos <= ped.minPos) {
                ped.pos = ped.minPos
                ped.dir = 1f
            }
            ped.walkPhase += dt * 7.8f
        }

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
            hatIndex = hatIndex,
            rainEnabled = rainEnabled,
            sprinting = sprinting,
            cars = parkedCars.map { ParkedCarMini(it.x, it.z, it.colorRgb, it.index == ridingCarIndex) },
        )
    }
}
