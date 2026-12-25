package com.example.game3d

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated OpenGL ES 2.0 3D renderer for MyLife-v23 (Miami RP).
 *
 * Uses smooth procedural sphere/cylinder/disc meshes for the rounded character,
 * tapered palm trees with curved fronds, round soccer ball, and oval shadows —
 * paired with real KayKit CityBits textured glTF 2.0 3D models (`buildings/`,
 * `cars/`, `props/`) and bright sunny Miami daylight lighting matching Godot v23.
 */
class MyLife3DRenderer(
    val engine: MyLifeWorldEngine,
    private val assets: AssetManager? = null,
    private val onNameTags: ((List<ProjectedNameTag>) -> Unit)? = null,
    private val onHudSnapshot: (HudSnapshot) -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile var joyX: Float = 0f
    @Volatile var joyY: Float = 0f

    private var staticProgram = 0
    private var staticVbo = 0
    private var staticVertexCount = 0

    private var dynProgram = 0
    private var unitCubeVbo = 0
    private var sphereVbo = 0
    private var sphereVertexCount = 0
    private var cylinderVbo = 0
    private var cylinderVertexCount = 0
    private var taperedTrunkVbo = 0
    private var taperedTrunkVertexCount = 0

    // Textured KayKit glTF shader & atlas
    private var texProgram = 0
    private var cityAtlasTexId = 0
    private val gltfMeshes = HashMap<String, UploadedGltfMesh>()

    // Shader handles (static batched world)
    private var sPosHandle = 0
    private var sNormHandle = 0
    private var sColHandle = 0
    private var sVpHandle = 0
    private var sCamPosHandle = 0

    // Shader handles (dynamic single-color meshes)
    private var dPosHandle = 0
    private var dNormHandle = 0
    private var dVpHandle = 0
    private var dModelHandle = 0
    private var dColorHandle = 0
    private var dCamPosHandle = 0

    // Shader handles (textured KayKit glTF meshes)
    private var tPosHandle = 0
    private var tNormHandle = 0
    private var tUvHandle = 0
    private var tVpHandle = 0
    private var tModelHandle = 0
    private var tTintHandle = 0
    private var tCamPosHandle = 0
    private var tTexHandle = 0

    // Reusable matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val partMatrix = FloatArray(16)
    private val tmpMatrix = FloatArray(16)
    private val pivotMatrix = FloatArray(16)
    private val combinedMatrix = FloatArray(16)

    private var lastFrameNanos = 0L
    private var lastHudNanos = 0L
    private var viewportWidth = 1
    private var viewportHeight = 1
    private val projVecIn = FloatArray(4)
    private val projVecOut = FloatArray(4)

    private data class UploadedGltfMesh(
        val vbo: Int,
        val vertexCount: Int,
        val bodyVbo: Int = vbo,
        val bodyVertexCount: Int = vertexCount,
        val wheelVbo: Int = 0,
        val wheelVertexCount: Int = 0,
    )

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.62f, 0.85f, 0.99f, 1.0f) // Bright airy Miami sky blue
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        staticProgram = linkProgram(STATIC_VERT_SHADER, FRAG_SHADER)
        sPosHandle = GLES20.glGetAttribLocation(staticProgram, "aPos")
        sNormHandle = GLES20.glGetAttribLocation(staticProgram, "aNorm")
        sColHandle = GLES20.glGetAttribLocation(staticProgram, "aColor")
        sVpHandle = GLES20.glGetUniformLocation(staticProgram, "uVP")
        sCamPosHandle = GLES20.glGetUniformLocation(staticProgram, "uCamPos")

        dynProgram = linkProgram(DYN_VERT_SHADER, FRAG_SHADER)
        dPosHandle = GLES20.glGetAttribLocation(dynProgram, "aPos")
        dNormHandle = GLES20.glGetAttribLocation(dynProgram, "aNorm")
        dVpHandle = GLES20.glGetUniformLocation(dynProgram, "uVP")
        dModelHandle = GLES20.glGetUniformLocation(dynProgram, "uModel")
        dColorHandle = GLES20.glGetUniformLocation(dynProgram, "uColor")
        dCamPosHandle = GLES20.glGetUniformLocation(dynProgram, "uCamPos")

        texProgram = linkProgram(TEX_VERT_SHADER, TEX_FRAG_SHADER)
        tPosHandle = GLES20.glGetAttribLocation(texProgram, "aPos")
        tNormHandle = GLES20.glGetAttribLocation(texProgram, "aNorm")
        tUvHandle = GLES20.glGetAttribLocation(texProgram, "aUv")
        tVpHandle = GLES20.glGetUniformLocation(texProgram, "uVP")
        tModelHandle = GLES20.glGetUniformLocation(texProgram, "uModel")
        tTintHandle = GLES20.glGetUniformLocation(texProgram, "uTint")
        tCamPosHandle = GLES20.glGetUniformLocation(texProgram, "uCamPos")
        tTexHandle = GLES20.glGetUniformLocation(texProgram, "uTex")

        uploadStaticCityVbo()
        unitCubeVbo = uploadFloatArrayVbo(UNIT_CUBE)
        val sphere = buildUvSphere(latSegs = 10, lonSegs = 14)
        sphereVertexCount = sphere.size / 6
        sphereVbo = uploadFloatArrayVbo(sphere)

        val cyl = buildCylinder(segs = 12, topScale = 1.0f)
        cylinderVertexCount = cyl.size / 6
        cylinderVbo = uploadFloatArrayVbo(cyl)

        val trunk = buildCylinder(segs = 10, topScale = 0.6f)
        taperedTrunkVertexCount = trunk.size / 6
        taperedTrunkVbo = uploadFloatArrayVbo(trunk)

        loadKayKitAssets()
        lastFrameNanos = System.nanoTime()
        lastHudNanos = 0L
    }

    private fun loadKayKitAssets() {
        val am = assets ?: return
        gltfMeshes.clear()
        cityAtlasTexId = uploadTextureFromAssets(am, "miami_rp/models/citybits_texture.png")
        if (cityAtlasTexId == 0) return

        for (letter in arrayOf("A", "B", "C", "D", "E", "F", "G", "H")) {
            val key = "building_$letter"
            val data = GltfMeshLoader.loadFittedMesh(
                am,
                "miami_rp/models/buildings/$key.gltf",
                targetSize = 6.5f,
            ) ?: continue
            gltfMeshes[key] = UploadedGltfMesh(uploadFloatArrayVbo(data.vertices), data.vertexCount)
        }

        for (kind in arrayOf("hatchback", "sedan", "stationwagon", "taxi", "police")) {
            val data = GltfMeshLoader.loadFittedMesh(
                am,
                "miami_rp/models/cars/car_$kind.gltf",
                targetSize = 3.85f,
                rotateY180 = true,
                separateCarBody = true,
            ) ?: continue
            val allVbo = uploadFloatArrayVbo(data.vertices)
            val bodyVbo = uploadFloatArrayVbo(data.bodyVertices)
            val wheelVbo = if (data.wheelVertexCount > 0) uploadFloatArrayVbo(data.wheelVertices) else 0
            gltfMeshes["car_$kind"] = UploadedGltfMesh(
                vbo = allVbo,
                vertexCount = data.vertexCount,
                bodyVbo = bodyVbo,
                bodyVertexCount = data.bodyVertexCount,
                wheelVbo = wheelVbo,
                wheelVertexCount = data.wheelVertexCount,
            )
        }

        val props = listOf(
            Triple("streetlight", "miami_rp/models/props/streetlight.gltf", 1.3f),
            Triple("bench", "miami_rp/models/props/bench.gltf", 2.0f),
            Triple("bush", "miami_rp/models/props/bush.gltf", 1.2f),
            Triple("trafficlight_A", "miami_rp/models/props/trafficlight_A.gltf", 2.6f),
            Triple("trafficlight_B", "miami_rp/models/props/trafficlight_B.gltf", 2.6f),
            Triple("trafficlight_C", "miami_rp/models/props/trafficlight_C.gltf", 2.6f),
            Triple("firehydrant", "miami_rp/models/props/firehydrant.gltf", 0.85f),
            Triple("dumpster", "miami_rp/models/props/dumpster.gltf", 1.85f),
            Triple("trash_A", "miami_rp/models/props/trash_A.gltf", 0.9f),
            Triple("trash_B", "miami_rp/models/props/trash_B.gltf", 0.9f),
            Triple("box_A", "miami_rp/models/props/box_A.gltf", 0.95f),
            Triple("box_B", "miami_rp/models/props/box_B.gltf", 0.95f),
            Triple("watertower", "miami_rp/models/props/watertower.gltf", 2.6f),
        )
        for ((key, path, size) in props) {
            val data = GltfMeshLoader.loadFittedMesh(am, path, targetSize = size) ?: continue
            gltfMeshes[key] = UploadedGltfMesh(uploadFloatArrayVbo(data.vertices), data.vertexCount)
        }
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 58f, aspect, 0.35f, 380f)
    }

    override fun onDrawFrame(unused: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        lastFrameNanos = now

        engine.step(dt, joyX, joyY)

        val riding = engine.ridingCarIndex >= 0
        val camDist = when {
            riding -> 11.4f
            engine.sprinting && engine.isMoving -> 9.0f
            else -> 7.6f
        }
        val lookHeight = if (riding) 1.55f else 1.85f
        val targetX = engine.playerX
        val targetY = engine.playerY + lookHeight
        val targetZ = engine.playerZ
        val cosPitch = cos(engine.camPitch)
        val camX = targetX + sin(engine.camYaw) * cosPitch * camDist
        val camY = (targetY + sin(engine.camPitch) * camDist).coerceAtLeast(1.25f)
        val camZ = targetZ + cos(engine.camYaw) * cosPitch * camDist

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            targetX, targetY - 0.15f, targetZ,
            0f, 1f, 0f,
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Batched static city (grass, slate roads, bright concrete sidewalks, glass-banded towers)
        GLES20.glUseProgram(staticProgram)
        GLES20.glUniformMatrix4fv(sVpHandle, 1, false, vpMatrix, 0)
        GLES20.glUniform3f(sCamPosHandle, camX, camY, camZ)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, staticVbo)
        val stride = 9 * 4
        GLES20.glEnableVertexAttribArray(sPosHandle)
        GLES20.glVertexAttribPointer(sPosHandle, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glEnableVertexAttribArray(sNormHandle)
        GLES20.glVertexAttribPointer(sNormHandle, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
        GLES20.glEnableVertexAttribArray(sColHandle)
        GLES20.glVertexAttribPointer(sColHandle, 3, GLES20.GL_FLOAT, false, stride, 6 * 4)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, staticVertexCount)
        GLES20.glDisableVertexAttribArray(sPosHandle)
        GLES20.glDisableVertexAttribArray(sNormHandle)
        GLES20.glDisableVertexAttribArray(sColHandle)

        // 2. Real textured KayKit CityBits 3D models
        val hasAtlas = cityAtlasTexId != 0 && gltfMeshes.isNotEmpty()
        if (hasAtlas) {
            GLES20.glUseProgram(texProgram)
            GLES20.glUniformMatrix4fv(tVpHandle, 1, false, vpMatrix, 0)
            GLES20.glUniform3f(tCamPosHandle, camX, camY, camZ)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cityAtlasTexId)
            GLES20.glUniform1i(tTexHandle, 0)
            GLES20.glEnableVertexAttribArray(tPosHandle)
            GLES20.glEnableVertexAttribArray(tNormHandle)
            GLES20.glEnableVertexAttribArray(tUvHandle)

            for (b in engine.v23Buildings) {
                val mesh = gltfMeshes[b.kind] ?: continue
                drawTexturedMesh(mesh.vbo, mesh.vertexCount, b.x, 0f, b.z, b.yawDeg, 1f, 1f, 1f)
            }
            gltfMeshes["streetlight"]?.let { lamp ->
                for (p in engine.streetLights) {
                    drawTexturedMesh(lamp.vbo, lamp.vertexCount, p.x, 0f, p.z, p.yawDeg, 1f, 1f, 1f)
                }
            }
            gltfMeshes["bench"]?.let { bench ->
                for (p in engine.parkBenches) {
                    drawTexturedMesh(bench.vbo, bench.vertexCount, p.x, 0f, p.z, p.yawDeg, 1f, 1f, 1f)
                }
            }
            gltfMeshes["bush"]?.let { bush ->
                for (p in engine.parkBushes) {
                    drawTexturedMesh(bush.vbo, bush.vertexCount, p.x, 0f, p.z, p.yawDeg, 1f, 1f, 1f)
                }
            }
            // MyLife-v24 real KayKit props: traffic lights, hydrants, dumpsters, trash bins, crates, rooftop water towers
            for (p in engine.v24Props) {
                val mesh = gltfMeshes[p.kind] ?: continue
                drawTexturedMesh(mesh.vbo, mesh.vertexCount, p.x, p.y, p.z, p.yawDeg, 1f, 1f, 1f)
            }
            // Parked / drivable KayKit cars
            for (car in engine.parkedCars) {
                val mesh = gltfMeshes["car_${car.modelKind}"] ?: continue
                val yawDeg = Math.toDegrees(car.yaw.toDouble()).toFloat()
                if (car.tintBody && mesh.wheelVbo != 0) {
                    val r = ((car.colorRgb shr 16) and 0xFF) / 255f
                    val g = ((car.colorRgb shr 8) and 0xFF) / 255f
                    val bl = (car.colorRgb and 0xFF) / 255f
                    drawTexturedMesh(mesh.bodyVbo, mesh.bodyVertexCount, car.x, 0f, car.z, yawDeg, r, g, bl)
                    drawTexturedMesh(mesh.wheelVbo, mesh.wheelVertexCount, car.x, 0f, car.z, yawDeg, 1f, 1f, 1f)
                } else {
                    drawTexturedMesh(mesh.vbo, mesh.vertexCount, car.x, 0f, car.z, yawDeg, 1f, 1f, 1f)
                }
            }
            // Moving AI traffic cars along avenues
            for (tc in engine.trafficCars) {
                val mesh = gltfMeshes["car_${tc.modelKind}"] ?: continue
                val yawDeg = Math.toDegrees(tc.yawRad.toDouble()).toFloat()
                if (tc.tintBody && mesh.wheelVbo != 0) {
                    val r = ((tc.colorRgb shr 16) and 0xFF) / 255f
                    val g = ((tc.colorRgb shr 8) and 0xFF) / 255f
                    val bl = (tc.colorRgb and 0xFF) / 255f
                    drawTexturedMesh(mesh.bodyVbo, mesh.bodyVertexCount, tc.x, 0f, tc.z, yawDeg, r, g, bl)
                    drawTexturedMesh(mesh.wheelVbo, mesh.wheelVertexCount, tc.x, 0f, tc.z, yawDeg, 1f, 1f, 1f)
                } else {
                    drawTexturedMesh(mesh.vbo, mesh.vertexCount, tc.x, 0f, tc.z, yawDeg, 1f, 1f, 1f)
                }
            }

            GLES20.glDisableVertexAttribArray(tPosHandle)
            GLES20.glDisableVertexAttribArray(tNormHandle)
            GLES20.glDisableVertexAttribArray(tUvHandle)
        }

        // 3. Smooth procedural 3D entities (palms, rounded characters, hats, fountains, shadows, Ferris wheel, ball)
        GLES20.glUseProgram(dynProgram)
        GLES20.glUniformMatrix4fv(dVpHandle, 1, false, vpMatrix, 0)
        GLES20.glUniform3f(dCamPosHandle, camX, camY, camZ)
        GLES20.glEnableVertexAttribArray(dPosHandle)
        GLES20.glEnableVertexAttribArray(dNormHandle)

        // Smooth tapered palm trees + 7 curved forest-green fronds
        drawSmoothPalms()

        // Smooth rounded contact shadows for parked & moving AI cars
        bindMeshVbo(cylinderVbo)
        for (car in engine.parkedCars) {
            val yawDeg = Math.toDegrees(car.yaw.toDouble()).toFloat()
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, car.x, 0.045f, car.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            drawBoundMesh(modelMatrix, 0f, 0f, 0f, 2.05f, 0.02f, 3.85f, 0x1F2429, cylinderVertexCount)
        }
        for (tc in engine.trafficCars) {
            val yawDeg = Math.toDegrees(tc.yawRad.toDouble()).toFloat()
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, tc.x, 0.045f, tc.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            drawBoundMesh(modelMatrix, 0f, 0f, 0f, 2.05f, 0.02f, 3.85f, 0x1F2429, cylinderVertexCount)
        }

        if (!hasAtlas) {
            bindMeshVbo(unitCubeVbo)
            for (b in engine.v23Buildings) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, b.x, 0f, b.z)
                drawBoundMesh(modelMatrix, 0f, 3.0f, 0f, 6.0f, 6.0f, 6.0f, 0xD2B48C, 36)
            }
        }

        drawParkFountains()
        drawFerrisWheel()
        drawSoccerBall()

        // Walking pedestrians strolling along sidewalks
        for (ped in engine.pedestrians) {
            val swing = sin(ped.walkPhase) * 26f
            drawSmoothCharacter(ped.x, 0f, ped.z, ped.yawRad, ped.shirtIndex, ped.hatIndex, swinging = swing, kickDeg = 0f, punchDeg = 0f)
        }

        val remotes = engine.remotePlayers
        for (rp in remotes) {
            drawSmoothCharacter(rp.x, rp.y, rp.z, rp.yaw, rp.shirtIndex, rp.hatIndex, swinging = 0f, kickDeg = 0f, punchDeg = 0f)
        }
        if (!riding) {
            val swing = if (engine.isMoving && engine.onFloor) sin(engine.walkPhase) * 34f else 0f
            val kickDeg = if (engine.kickTimer > 0f) sin((engine.kickTimer / 0.36f) * PI).toFloat() * 72f else 0f
            val punchDeg = if (engine.punchTimer > 0f) sin((engine.punchTimer / 0.30f) * PI).toFloat() * 88f else 0f
            drawSmoothCharacter(engine.playerX, engine.playerY, engine.playerZ, engine.playerYaw, engine.shirtIndex, engine.hatIndex, swing, kickDeg, punchDeg)
        }

        GLES20.glDisableVertexAttribArray(dPosHandle)
        GLES20.glDisableVertexAttribArray(dNormHandle)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        if (now - lastHudNanos > 66_000_000L) {
            lastHudNanos = now
            if (onNameTags != null) {
                onNameTags.invoke(projectRemotePlayerTags(remotes))
            }
            onHudSnapshot(engine.snapshot())
        }
    }

    private fun projectRemotePlayerTags(remotes: List<RemotePlayerRenderState>): List<ProjectedNameTag> {
        if (remotes.isEmpty()) return emptyList()
        val out = ArrayList<ProjectedNameTag>(remotes.size)
        for (rp in remotes) {
            projVecIn[0] = rp.x
            projVecIn[1] = rp.y + 2.55f
            projVecIn[2] = rp.z
            projVecIn[3] = 1f
            Matrix.multiplyMV(projVecOut, 0, vpMatrix, 0, projVecIn, 0)
            val w = projVecOut[3]
            if (w <= 0.1f) continue
            val ndcX = projVecOut[0] / w
            val ndcY = projVecOut[1] / w
            if (ndcX !in -1.05f..1.05f || ndcY !in -1.05f..1.05f) continue
            val sx = (ndcX * 0.5f + 0.5f) * viewportWidth
            val sy = (1f - (ndcY * 0.5f + 0.5f)) * viewportHeight
            out.add(ProjectedNameTag(rp.playerId, rp.name, sx, sy))
        }
        return out
    }

    private fun drawParkFountains() {
        if (engine.fountainCenters.isEmpty()) return
        bindMeshVbo(sphereVbo)
        val p = engine.fountainPhase
        for ((fx, fz) in engine.fountainCenters) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, fx, 0.3f, fz)
            for (i in 0 until 6) {
                val angle = (i * (2.0 * PI / 6.0) + p * 0.35).toFloat()
                val t = ((p * 0.45f + i * 0.16f) % 1.0f)
                val r = t * 2.4f
                val h = sin(t * PI).toFloat() * 1.45f
                drawBoundMesh(modelMatrix, cos(angle) * r, h, sin(angle) * r, 0.28f, 0.28f, 0.28f, 0xE0F2FE, sphereVertexCount)
            }
        }
    }

    private fun drawSmoothPalms() {
        // Tapered trunks
        bindMeshVbo(taperedTrunkVbo)
        for ((px, pz) in engine.palmPositions) {
            drawPalmTrunk(px, pz)
        }
        drawPalmTrunk(5f, 87f)
        drawPalmTrunk(35f, 87f)

        // 7 curved soft fronds per palm (matching build_palm() in main.gd v23!)
        bindMeshVbo(sphereVbo)
        for ((px, pz) in engine.palmPositions) {
            drawPalmFronds(px, pz)
        }
        drawPalmFronds(5f, 87f)
        drawPalmFronds(35f, 87f)
    }

    private fun drawPalmTrunk(px: Float, pz: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, 2.0f, pz)
        drawBoundMesh(modelMatrix, 0f, 0f, 0f, 0.34f, 4.0f, 0.34f, 0xCD853F, taperedTrunkVertexCount)
    }

    private fun drawPalmFronds(px: Float, pz: Float) {
        for (i in 0 until 7) {
            val yawDeg = i * (360f / 7f)
            val rad = Math.toRadians(yawDeg.toDouble())
            val fx = sin(rad).toFloat() * 0.98f
            val fz = cos(rad).toFloat() * 0.98f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px + fx, 3.82f, pz + fz)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, 26f, 1f, 0f, 0f)
            drawBoundMesh(modelMatrix, 0f, 0f, 0f, 0.38f, 0.09f, 2.1f, 0x228B22, sphereVertexCount)
        }
    }

    private fun drawSmoothCharacter(
        px: Float,
        py: Float,
        pz: Float,
        yawRad: Float,
        shirtIdx: Int,
        hatIdx: Int,
        swinging: Float,
        kickDeg: Float,
        punchDeg: Float,
    ) {
        val yawDeg = Math.toDegrees(yawRad.toDouble()).toFloat()
        val shirtColor = MyLifeWorldEngine.SHIRT_COLORS[kotlin.math.abs(shirtIdx) % MyLifeWorldEngine.SHIRT_COLORS.size]
        val skinColor = 0xE6C296
        val pantsColor = 0x1D2D44
        val shoeColor = 0x181A1F
        val hairColor = 0x24140A

        // Soft round contact shadow (no square black pad!)
        bindMeshVbo(cylinderVbo)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, 0.048f, pz)
        val shadowScale = (1f - py * 0.14f).coerceIn(0.45f, 1f)
        drawBoundMesh(modelMatrix, 0f, 0f, 0f, 0.85f * shadowScale, 0.018f, 0.85f * shadowScale, 0x1E2528, cylinderVertexCount)

        // Character root transform (forward = -Z)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, py, pz)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        // Rounded cylindrical legs + shoes
        drawSmoothLimb(-0.16f, 0.84f, 0.25f, 0.68f, pantsColor, shoeColor, swinging)
        drawSmoothLimb(0.16f, 0.84f, 0.25f, 0.68f, pantsColor, shoeColor, -swinging - kickDeg)

        // Rounded torso capsule (flattened slightly front-to-back like Godot v23!)
        bindMeshVbo(sphereVbo)
        drawBoundMesh(modelMatrix, 0f, 1.24f, 0f, 0.66f, 0.90f, 0.44f, shirtColor, sphereVertexCount)

        // Rounded arms + hands
        drawSmoothLimb(-0.42f, 1.54f, 0.20f, 0.60f, shirtColor, skinColor, -swinging)
        drawSmoothLimb(0.42f, 1.54f, 0.20f, 0.60f, shirtColor, skinColor, swinging + punchDeg)

        // Round head + curved hair cap + eyes facing -Z
        bindMeshVbo(sphereVbo)
        drawBoundMesh(modelMatrix, 0f, 1.88f, 0f, 0.46f, 0.46f, 0.46f, skinColor, sphereVertexCount)
        drawBoundMesh(modelMatrix, 0f, 1.98f, 0.04f, 0.49f, 0.36f, 0.49f, hairColor, sphereVertexCount)
        drawBoundMesh(modelMatrix, -0.09f, 1.90f, -0.21f, 0.06f, 0.06f, 0.05f, 0x111111, sphereVertexCount)
        drawBoundMesh(modelMatrix, 0.09f, 1.90f, -0.21f, 0.06f, 0.06f, 0.05f, 0x111111, sphereVertexCount)

        // Selectable character hat / accessory
        drawHat(hatIdx)
    }

    private fun drawHat(hatIdx: Int) {
        when (kotlin.math.abs(hatIdx) % MyLifeWorldEngine.HAT_NAMES_AR.size) {
            1 -> { // Baseball Cap (red + visor facing -Z)
                bindMeshVbo(sphereVbo)
                drawBoundMesh(modelMatrix, 0f, 2.09f, 0.01f, 0.50f, 0.24f, 0.50f, 0xE53935, sphereVertexCount)
                bindMeshVbo(cylinderVbo)
                drawBoundMesh(modelMatrix, 0f, 2.03f, -0.24f, 0.40f, 0.045f, 0.26f, 0xB91C1C, cylinderVertexCount)
            }
            2 -> { // Fez / Tarboosh (crimson cylinder + gold tassel)
                bindMeshVbo(cylinderVbo)
                drawBoundMesh(modelMatrix, 0f, 2.20f, 0f, 0.34f, 0.24f, 0.34f, 0xB91C1C, cylinderVertexCount)
                bindMeshVbo(sphereVbo)
                drawBoundMesh(modelMatrix, 0.14f, 2.29f, 0.02f, 0.08f, 0.12f, 0.08f, 0xFFD700, sphereVertexCount)
            }
            3 -> { // Safety / Racing Helmet (sky blue dome + white stripe)
                bindMeshVbo(sphereVbo)
                drawBoundMesh(modelMatrix, 0f, 2.00f, 0.01f, 0.56f, 0.42f, 0.56f, 0x0EA5E9, sphereVertexCount)
                drawBoundMesh(modelMatrix, 0f, 2.13f, -0.02f, 0.12f, 0.20f, 0.52f, 0xF8FAFC, sphereVertexCount)
            }
            4 -> { // Classic Top Hat
                bindMeshVbo(cylinderVbo)
                drawBoundMesh(modelMatrix, 0f, 2.08f, 0f, 0.62f, 0.05f, 0.62f, 0x1E293B, cylinderVertexCount)
                drawBoundMesh(modelMatrix, 0f, 2.24f, 0f, 0.38f, 0.32f, 0.38f, 0x0F172A, cylinderVertexCount)
                drawBoundMesh(modelMatrix, 0f, 2.13f, 0f, 0.40f, 0.06f, 0.40f, 0xF59E0B, cylinderVertexCount)
            }
            5 -> { // Gold Crown
                bindMeshVbo(cylinderVbo)
                drawBoundMesh(modelMatrix, 0f, 2.15f, 0f, 0.42f, 0.18f, 0.42f, 0xFACC15, cylinderVertexCount)
                bindMeshVbo(sphereVbo)
                for (i in 0 until 5) {
                    val a = i * (2.0 * PI / 5.0)
                    drawBoundMesh(
                        modelMatrix,
                        (cos(a) * 0.17).toFloat(),
                        2.27f,
                        (sin(a) * 0.17).toFloat(),
                        0.09f,
                        0.12f,
                        0.09f,
                        if (i % 2 == 0) 0xFDE047 else 0xEF4444,
                        sphereVertexCount,
                    )
                }
            }
        }
    }

    private fun drawSmoothLimb(
        px: Float,
        py: Float,
        diameter: Float,
        length: Float,
        mainColor: Int,
        tipColor: Int,
        angleDeg: Float,
    ) {
        Matrix.setIdentityM(pivotMatrix, 0)
        Matrix.translateM(pivotMatrix, 0, px, py, 0f)
        Matrix.rotateM(pivotMatrix, 0, angleDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(combinedMatrix, 0, modelMatrix, 0, pivotMatrix, 0)

        bindMeshVbo(cylinderVbo)
        drawBoundMesh(combinedMatrix, 0f, -length * 0.5f, 0f, diameter, length, diameter, mainColor, cylinderVertexCount)
        bindMeshVbo(sphereVbo)
        drawBoundMesh(combinedMatrix, 0f, -length - 0.04f, -0.03f, diameter * 1.06f, 0.16f, diameter * 1.32f, tipColor, sphereVertexCount)
    }

    private fun drawFerrisWheel() {
        val paints = intArrayOf(0xE53935, 0xFFD700, 0x00BFFF, 0xFF69B4)
        val rotDeg = Math.toDegrees(engine.ferrisAngle.toDouble()).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -100f, 12f, 20f)
        Matrix.rotateM(modelMatrix, 0, rotDeg, 0f, 0f, 1f)
        bindMeshVbo(cylinderVbo)
        drawBoundMesh(modelMatrix, 0f, 0f, 0f, 1.7f, 1.7f, 3.2f, 0xFFFFFF, cylinderVertexCount)
        bindMeshVbo(sphereVbo)
        val spokes = 12
        for (i in 0 until spokes) {
            val angle = (i * 2.0 * Math.PI / spokes).toFloat()
            val gx = cos(angle) * 9.5f
            val gy = sin(angle) * 9.5f
            drawBoundMesh(modelMatrix, gx * 0.5f, gy * 0.5f, 0f, 0.32f, 0.32f, 0.32f, 0xFFFFFF, sphereVertexCount)
            drawBoundMesh(modelMatrix, gx, gy, 0f, 1.75f, 1.55f, 1.75f, paints[i % paints.size], sphereVertexCount)
        }
    }

    private fun drawSoccerBall() {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, engine.ballX, 0.45f, engine.ballZ)
        bindMeshVbo(cylinderVbo)
        drawBoundMesh(modelMatrix, 0f, -0.40f, 0f, 0.85f, 0.02f, 0.85f, 0x16532D, cylinderVertexCount)
        bindMeshVbo(sphereVbo)
        drawBoundMesh(modelMatrix, 0f, 0f, 0f, 0.84f, 0.84f, 0.84f, 0xF8FAFC, sphereVertexCount)
    }

    private fun bindMeshVbo(vbo: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        val dStride = 6 * 4
        GLES20.glVertexAttribPointer(dPosHandle, 3, GLES20.GL_FLOAT, false, dStride, 0)
        GLES20.glVertexAttribPointer(dNormHandle, 3, GLES20.GL_FLOAT, false, dStride, 3 * 4)
    }

    private fun drawBoundMesh(
        parent: FloatArray,
        lx: Float,
        ly: Float,
        lz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        colorRgb: Int,
        vertexCount: Int,
    ) {
        Matrix.setIdentityM(partMatrix, 0)
        Matrix.translateM(partMatrix, 0, lx, ly, lz)
        Matrix.scaleM(partMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(tmpMatrix, 0, parent, 0, partMatrix, 0)
        GLES20.glUniformMatrix4fv(dModelHandle, 1, false, tmpMatrix, 0)
        val r = ((colorRgb shr 16) and 0xFF) / 255f
        val g = ((colorRgb shr 8) and 0xFF) / 255f
        val b = (colorRgb and 0xFF) / 255f
        GLES20.glUniform3f(dColorHandle, r, g, b)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun drawTexturedMesh(
        vbo: Int,
        vertexCount: Int,
        x: Float,
        y: Float,
        z: Float,
        yawDeg: Float,
        tintR: Float,
        tintG: Float,
        tintB: Float,
    ) {
        if (vertexCount <= 0) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        }
        GLES20.glUniformMatrix4fv(tModelHandle, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(tTintHandle, tintR, tintG, tintB)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        val stride = 8 * 4
        GLES20.glVertexAttribPointer(tPosHandle, 3, GLES20.GL_FLOAT, false, stride, 0)
        GLES20.glVertexAttribPointer(tNormHandle, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
        GLES20.glVertexAttribPointer(tUvHandle, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    private fun uploadStaticCityVbo() {
        val boxes = engine.staticBoxes
        val floats = FloatArray(boxes.size * 36 * 9)
        var idx = 0
        for (b in boxes) {
            val r = ((b.colorRgb shr 16) and 0xFF) / 255f
            val g = ((b.colorRgb shr 8) and 0xFF) / 255f
            val bl = (b.colorRgb and 0xFF) / 255f
            for (i in 0 until 36) {
                val vi = i * 6
                floats[idx++] = b.cx + UNIT_CUBE[vi] * b.sx
                floats[idx++] = b.cy + UNIT_CUBE[vi + 1] * b.sy
                floats[idx++] = b.cz + UNIT_CUBE[vi + 2] * b.sz
                floats[idx++] = UNIT_CUBE[vi + 3]
                floats[idx++] = UNIT_CUBE[vi + 4]
                floats[idx++] = UNIT_CUBE[vi + 5]
                floats[idx++] = r
                floats[idx++] = g
                floats[idx++] = bl
            }
        }
        staticVertexCount = boxes.size * 36
        staticVbo = uploadFloatArrayVbo(floats)
    }

    private fun buildUvSphere(latSegs: Int, lonSegs: Int): FloatArray {
        val out = ArrayList<Float>(latSegs * lonSegs * 36)
        fun push(theta: Double, phi: Double) {
            val x = (sin(phi) * cos(theta)).toFloat()
            val y = cos(phi).toFloat()
            val z = (sin(phi) * sin(theta)).toFloat()
            out.add(x * 0.5f); out.add(y * 0.5f); out.add(z * 0.5f)
            out.add(x); out.add(y); out.add(z)
        }
        for (i in 0 until latSegs) {
            val phi0 = PI * i / latSegs
            val phi1 = PI * (i + 1) / latSegs
            for (j in 0 until lonSegs) {
                val th0 = 2.0 * PI * j / lonSegs
                val th1 = 2.0 * PI * (j + 1) / lonSegs
                push(th0, phi0); push(th1, phi0); push(th1, phi1)
                push(th0, phi0); push(th1, phi1); push(th0, phi1)
            }
        }
        return out.toFloatArray()
    }

    private fun buildCylinder(segs: Int, topScale: Float): FloatArray {
        val out = ArrayList<Float>(segs * 4 * 18)
        val rBot = 0.5f
        val rTop = 0.5f * topScale
        for (i in 0 until segs) {
            val a0 = 2.0 * PI * i / segs
            val a1 = 2.0 * PI * (i + 1) / segs
            val c0 = cos(a0).toFloat(); val s0 = sin(a0).toFloat()
            val c1 = cos(a1).toFloat(); val s1 = sin(a1).toFloat()
            // Side quad (CCW outward)
            out.add(c0 * rBot); out.add(-0.5f); out.add(s0 * rBot); out.add(c0); out.add(0f); out.add(s0)
            out.add(c1 * rBot); out.add(-0.5f); out.add(s1 * rBot); out.add(c1); out.add(0f); out.add(s1)
            out.add(c1 * rTop); out.add(0.5f); out.add(s1 * rTop); out.add(c1); out.add(0f); out.add(s1)

            out.add(c0 * rBot); out.add(-0.5f); out.add(s0 * rBot); out.add(c0); out.add(0f); out.add(s0)
            out.add(c1 * rTop); out.add(0.5f); out.add(s1 * rTop); out.add(c1); out.add(0f); out.add(s1)
            out.add(c0 * rTop); out.add(0.5f); out.add(s0 * rTop); out.add(c0); out.add(0f); out.add(s0)
            // Top cap (+Y)
            out.add(0f); out.add(0.5f); out.add(0f); out.add(0f); out.add(1f); out.add(0f)
            out.add(c1 * rTop); out.add(0.5f); out.add(s1 * rTop); out.add(0f); out.add(1f); out.add(0f)
            out.add(c0 * rTop); out.add(0.5f); out.add(s0 * rTop); out.add(0f); out.add(1f); out.add(0f)
        }
        return out.toFloatArray()
    }

    private fun uploadFloatArrayVbo(floats: FloatArray): Int {
        val buf = toFloatBuffer(floats)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        val vbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, floats.size * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return vbo
    }

    private fun uploadTextureFromAssets(am: AssetManager, path: String): Int {
        return try {
            val bmp = am.open(path).use { BitmapFactory.decodeStream(it) } ?: return 0
            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            val id = texIds[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            bmp.recycle()
            id
        } catch (_: Exception) {
            0
        }
    }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(arr)
                position(0)
            }
    }

    private fun compileShader(type: Int, code: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, code)
        GLES20.glCompileShader(s)
        return s
    }

    private fun linkProgram(vs: String, fs: String): Int {
        val v = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v)
        GLES20.glAttachShader(p, f)
        GLES20.glLinkProgram(p)
        return p
    }

    companion object {
        private const val STATIC_VERT_SHADER = """
            uniform mat4 uVP;
            uniform vec3 uCamPos;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            attribute vec3 aColor;
            varying vec3 vColor;
            varying vec3 vNorm;
            varying float vDist;
            void main() {
                gl_Position = uVP * vec4(aPos, 1.0);
                vColor = aColor;
                vNorm = aNorm;
                vDist = length(aPos - uCamPos);
            }
        """

        private const val DYN_VERT_SHADER = """
            uniform mat4 uVP;
            uniform mat4 uModel;
            uniform vec3 uColor;
            uniform vec3 uCamPos;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            varying vec3 vColor;
            varying vec3 vNorm;
            varying float vDist;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                gl_Position = uVP * worldPos;
                vColor = uColor;
                vNorm = normalize(mat3(uModel) * aNorm);
                vDist = length(worldPos.xyz - uCamPos);
            }
        """

        private const val TEX_VERT_SHADER = """
            uniform mat4 uVP;
            uniform mat4 uModel;
            uniform vec3 uCamPos;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            attribute vec2 aUv;
            varying vec3 vNorm;
            varying vec2 vUv;
            varying float vDist;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                gl_Position = uVP * worldPos;
                vNorm = normalize(mat3(uModel) * aNorm);
                vUv = aUv;
                vDist = length(worldPos.xyz - uCamPos);
            }
        """

        // Crisp sunny daylight lighting matching Godot MyLife-v23 (warm neutral sun, softer distant sky fog)
        private const val FRAG_SHADER = """
            precision mediump float;
            varying vec3 vColor;
            varying vec3 vNorm;
            varying float vDist;
            void main() {
                vec3 sunDir = normalize(vec3(0.45, 0.85, 0.35));
                vec3 n = normalize(vNorm);
                float diff = max(dot(n, sunDir), 0.0);
                float hemi = 0.60 + 0.14 * n.y;
                vec3 sunTint = vec3(1.0, 0.98, 0.93);
                vec3 lit = min(vColor * (hemi + diff * 0.48 * sunTint), vec3(1.0));
                vec3 fogColor = vec3(0.68, 0.87, 0.98);
                float fog = clamp((vDist - 150.0) / 260.0, 0.0, 0.72);
                gl_FragColor = vec4(mix(lit, fogColor, fog), 1.0);
            }
        """

        private const val TEX_FRAG_SHADER = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uTint;
            varying vec3 vNorm;
            varying vec2 vUv;
            varying float vDist;
            void main() {
                vec3 base = texture2D(uTex, vUv).rgb * uTint;
                vec3 sunDir = normalize(vec3(0.45, 0.85, 0.35));
                vec3 n = normalize(vNorm);
                float diff = max(dot(n, sunDir), 0.0);
                float hemi = 0.62 + 0.16 * n.y;
                vec3 sunTint = vec3(1.0, 0.98, 0.93);
                vec3 lit = min(base * (hemi + diff * 0.50 * sunTint), vec3(1.0));
                vec3 fogColor = vec3(0.68, 0.87, 0.98);
                float fog = clamp((vDist - 150.0) / 260.0, 0.0, 0.72);
                gl_FragColor = vec4(mix(lit, fogColor, fog), 1.0);
            }
        """

        private val UNIT_CUBE = floatArrayOf(
            -0.5f, -0.5f,  0.5f, 0f, 0f, 1f,   0.5f, -0.5f,  0.5f, 0f, 0f, 1f,   0.5f,  0.5f,  0.5f, 0f, 0f, 1f,
            -0.5f, -0.5f,  0.5f, 0f, 0f, 1f,   0.5f,  0.5f,  0.5f, 0f, 0f, 1f,  -0.5f,  0.5f,  0.5f, 0f, 0f, 1f,
             0.5f, -0.5f, -0.5f, 0f, 0f,-1f,  -0.5f, -0.5f, -0.5f, 0f, 0f,-1f,  -0.5f,  0.5f, -0.5f, 0f, 0f,-1f,
             0.5f, -0.5f, -0.5f, 0f, 0f,-1f,  -0.5f,  0.5f, -0.5f, 0f, 0f,-1f,   0.5f,  0.5f, -0.5f, 0f, 0f,-1f,
             0.5f, -0.5f,  0.5f, 1f, 0f, 0f,   0.5f, -0.5f, -0.5f, 1f, 0f, 0f,   0.5f,  0.5f, -0.5f, 1f, 0f, 0f,
             0.5f, -0.5f,  0.5f, 1f, 0f, 0f,   0.5f,  0.5f, -0.5f, 1f, 0f, 0f,   0.5f,  0.5f,  0.5f, 1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f,-1f, 0f, 0f,  -0.5f, -0.5f,  0.5f,-1f, 0f, 0f,  -0.5f,  0.5f,  0.5f,-1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f,-1f, 0f, 0f,  -0.5f,  0.5f,  0.5f,-1f, 0f, 0f,  -0.5f,  0.5f, -0.5f,-1f, 0f, 0f,
            -0.5f,  0.5f,  0.5f, 0f, 1f, 0f,   0.5f,  0.5f,  0.5f, 0f, 1f, 0f,   0.5f,  0.5f, -0.5f, 0f, 1f, 0f,
            -0.5f,  0.5f,  0.5f, 0f, 1f, 0f,   0.5f,  0.5f, -0.5f, 0f, 1f, 0f,  -0.5f,  0.5f, -0.5f, 0f, 1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f,-1f, 0f,   0.5f, -0.5f, -0.5f, 0f,-1f, 0f,   0.5f, -0.5f,  0.5f, 0f,-1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f,-1f, 0f,   0.5f, -0.5f,  0.5f, 0f,-1f, 0f,  -0.5f, -0.5f,  0.5f, 0f,-1f, 0f,
        )
    }
}
