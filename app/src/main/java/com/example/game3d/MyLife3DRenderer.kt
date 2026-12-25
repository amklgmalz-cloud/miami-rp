package com.example.game3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated OpenGL ES 2.0 3D renderer for the MyLife-v16 Miami RP world.
 * Batches the entire static city into a single draw call and renders an articulated
 * 3rd-person player character plus 5 driveable 3D vehicles with directional sunlight
 * and sky-blue atmospheric distance fog.
 */
class MyLife3DRenderer(
    val engine: MyLifeWorldEngine,
    private val onHudSnapshot: (HudSnapshot) -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile var joyX: Float = 0f
    @Volatile var joyY: Float = 0f

    private var staticProgram = 0
    private var staticVbo = 0
    private var staticVertexCount = 0

    private var dynProgram = 0
    private var unitCubeVbo = 0

    // Shader handles (static batched world)
    private var sPosHandle = 0
    private var sNormHandle = 0
    private var sColHandle = 0
    private var sVpHandle = 0
    private var sCamPosHandle = 0

    // Shader handles (dynamic single-color boxes)
    private var dPosHandle = 0
    private var dNormHandle = 0
    private var dVpHandle = 0
    private var dModelHandle = 0
    private var dColorHandle = 0
    private var dCamPosHandle = 0

    // Reusable matrices (zero GC per frame)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val partMatrix = FloatArray(16)
    private val tmpMatrix = FloatArray(16)

    private var lastFrameNanos = 0L
    private var lastHudNanos = 0L

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.49f, 0.77f, 0.96f, 1.0f) // Sunny Miami sky blue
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

        uploadStaticCityVbo()
        uploadUnitCubeVbo()
        lastFrameNanos = System.nanoTime()
        lastHudNanos = 0L
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 58f, aspect, 0.35f, 340f)
    }

    override fun onDrawFrame(unused: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        lastFrameNanos = now

        engine.step(dt, joyX, joyY)

        // Smooth 3rd-person orbit camera behind player or driven car
        val riding = engine.ridingCarIndex >= 0
        val camDist = when {
            riding -> 11.8f
            engine.sprinting && engine.isMoving -> 9.2f
            else -> 7.8f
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

        // 1. Batched static Miami city (1 draw call!)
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

        // 2. Dynamic articulated 3D entities (5 parked/driven cars + player character)
        GLES20.glUseProgram(dynProgram)
        GLES20.glUniformMatrix4fv(dVpHandle, 1, false, vpMatrix, 0)
        GLES20.glUniform3f(dCamPosHandle, camX, camY, camZ)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, unitCubeVbo)
        val dStride = 6 * 4
        GLES20.glEnableVertexAttribArray(dPosHandle)
        GLES20.glVertexAttribPointer(dPosHandle, 3, GLES20.GL_FLOAT, false, dStride, 0)
        GLES20.glEnableVertexAttribArray(dNormHandle)
        GLES20.glVertexAttribPointer(dNormHandle, 3, GLES20.GL_FLOAT, false, dStride, 3 * 4)

        for (car in engine.parkedCars) {
            drawCar(car)
        }
        drawFerrisWheel()
        drawSoccerBall()
        val remotes = engine.remotePlayers
        for (rp in remotes) {
            drawCharacterAt(rp.x, rp.y, rp.z, rp.yaw, rp.shirtIndex, swinging = 0f)
        }
        if (!riding) {
            drawPlayer()
        }

        GLES20.glDisableVertexAttribArray(dPosHandle)
        GLES20.glDisableVertexAttribArray(dNormHandle)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        // Throttled HUD snapshot push (~15 Hz)
        if (now - lastHudNanos > 66_000_000L) {
            lastHudNanos = now
            onHudSnapshot(engine.snapshot())
        }
    }

    private fun drawBox(
        parent: FloatArray,
        lx: Float,
        ly: Float,
        lz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        colorRgb: Int,
        rotXDeg: Float = 0f,
    ) {
        Matrix.setIdentityM(partMatrix, 0)
        Matrix.translateM(partMatrix, 0, lx, ly, lz)
        if (rotXDeg != 0f) {
            Matrix.rotateM(partMatrix, 0, rotXDeg, 1f, 0f, 0f)
        }
        Matrix.scaleM(partMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(tmpMatrix, 0, parent, 0, partMatrix, 0)
        GLES20.glUniformMatrix4fv(dModelHandle, 1, false, tmpMatrix, 0)
        val r = ((colorRgb shr 16) and 0xFF) / 255f
        val g = ((colorRgb shr 8) and 0xFF) / 255f
        val b = (colorRgb and 0xFF) / 255f
        GLES20.glUniform3f(dColorHandle, r, g, b)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun drawPlayer() {
        val swing = if (engine.isMoving && engine.onFloor) sin(engine.walkPhase) * 34f else 0f
        drawCharacterAt(engine.playerX, engine.playerY, engine.playerZ, engine.playerYaw, engine.shirtIndex, swing)
    }

    private fun drawCharacterAt(
        px: Float,
        py: Float,
        pz: Float,
        yawRad: Float,
        shirtIdx: Int,
        swinging: Float,
    ) {
        val yawDeg = Math.toDegrees(yawRad.toDouble()).toFloat()
        val shirtColor = MyLifeWorldEngine.SHIRT_COLORS[kotlin.math.abs(shirtIdx) % MyLifeWorldEngine.SHIRT_COLORS.size]
        val skinColor = 0xDEB887
        val pantsColor = 0x1E3A5F
        val shoeColor = 0x14171D
        val hairColor = 0x24140A

        // Ground contact shadow pad
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, 0.055f, pz)
        val shadowScale = (1f - py * 0.14f).coerceIn(0.4f, 1f)
        drawBox(modelMatrix, 0f, 0f, 0f, 0.9f * shadowScale, 0.02f, 0.9f * shadowScale, 0x102A1A)

        // Character root transform (forward = -Z)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, py, pz)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        // Legs (pivoted around hip at y = 0.85)
        drawSwingingLimb(-0.18f, 0.85f, 0.24f, 0.72f, 0.24f, pantsColor, shoeColor, swinging)
        drawSwingingLimb(0.18f, 0.85f, 0.24f, 0.72f, 0.24f, pantsColor, shoeColor, -swinging)

        // Torso
        drawBox(modelMatrix, 0f, 1.24f, 0f, 0.68f, 0.76f, 0.36f, shirtColor)

        // Arms (pivoted around shoulder at y = 1.54)
        drawSwingingLimb(-0.46f, 1.54f, 0.2f, 0.62f, 0.2f, shirtColor, skinColor, -swinging)
        drawSwingingLimb(0.46f, 1.54f, 0.2f, 0.62f, 0.2f, shirtColor, skinColor, swinging)

        // Head, hair, eyes facing -Z
        drawBox(modelMatrix, 0f, 1.88f, 0f, 0.48f, 0.48f, 0.46f, skinColor)
        drawBox(modelMatrix, 0f, 2.08f, 0.03f, 0.51f, 0.18f, 0.5f, hairColor)
        drawBox(modelMatrix, -0.11f, 1.91f, -0.24f, 0.07f, 0.07f, 0.04f, 0x111111)
        drawBox(modelMatrix, 0.11f, 1.91f, -0.24f, 0.07f, 0.07f, 0.04f, 0x111111)
    }

    private fun drawSwingingLimb(
        px: Float,
        py: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        mainColor: Int,
        tipColor: Int,
        angleDeg: Float,
    ) {
        val pivot = FloatArray(16)
        Matrix.setIdentityM(pivot, 0)
        Matrix.translateM(pivot, 0, px, py, 0f)
        Matrix.rotateM(pivot, 0, angleDeg, 1f, 0f, 0f)
        val combined = FloatArray(16)
        Matrix.multiplyMM(combined, 0, modelMatrix, 0, pivot, 0)
        drawBox(combined, 0f, -sy * 0.5f, 0f, sx, sy, sz, mainColor)
        drawBox(combined, 0f, -sy - 0.05f, -0.04f, sx * 1.08f, 0.13f, sz * 1.25f, tipColor)
    }

    private fun drawCar(car: ParkedCarState) {
        val yawDeg = Math.toDegrees(car.yaw.toDouble()).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, car.x, 0f, car.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        // Ground shadow
        drawBox(modelMatrix, 0f, 0.055f, 0f, 2.3f, 0.02f, 4.4f, 0x11251A)

        // Main chassis (forward = -Z)
        drawBox(modelMatrix, 0f, 0.72f, 0f, 1.92f, 0.66f, 3.85f, car.colorRgb)
        // Hood front slope accent
        drawBox(modelMatrix, 0f, 0.92f, -1.2f, 1.75f, 0.25f, 1.15f, car.colorRgb)
        // Cabin / glass roof
        drawBox(modelMatrix, 0f, 1.28f, 0.22f, 1.56f, 0.54f, 1.85f, 0x9AD2EE)
        drawBox(modelMatrix, 0f, 1.58f, 0.22f, 1.48f, 0.1f, 1.72f, car.colorRgb)

        // 4 wheels + rims
        for (wx in listOf(-0.98f, 0.98f)) {
            for (wz in listOf(-1.18f, 1.18f)) {
                drawBox(modelMatrix, wx, 0.36f, wz, 0.32f, 0.68f, 0.68f, 0x14161A)
                drawBox(modelMatrix, wx + (if (wx > 0f) 0.05f else -0.05f), 0.36f, wz, 0.26f, 0.34f, 0.34f, 0xCBD5E1)
            }
        }

        // Front headlights (-Z) & rear brake lights (+Z)
        for (hx in listOf(-0.62f, 0.62f)) {
            drawBox(modelMatrix, hx, 0.75f, -1.94f, 0.36f, 0.18f, 0.08f, 0xFFF59D)
            drawBox(modelMatrix, hx, 0.75f, 1.94f, 0.38f, 0.18f, 0.08f, 0xEF4444)
        }
    }

    private fun drawFerrisWheel() {
        val paints = intArrayOf(0xE53935, 0xFFD700, 0x00BFFF, 0xFF69B4)
        val rotDeg = Math.toDegrees(engine.ferrisAngle.toDouble()).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -100f, 12f, 20f)
        Matrix.rotateM(modelMatrix, 0, rotDeg, 0f, 0f, 1f)
        // Center hub
        drawBox(modelMatrix, 0f, 0f, 0f, 1.6f, 1.6f, 3.2f, 0xFFFFFF)
        val spokes = 12
        for (i in 0 until spokes) {
            val angle = (i * 2.0 * Math.PI / spokes).toFloat()
            val gx = cos(angle) * 9.5f
            val gy = sin(angle) * 9.5f
            drawBox(modelMatrix, gx * 0.5f, gy * 0.5f, 0f, 0.3f, 0.3f, 0.3f, 0xFFFFFF)
            drawBox(modelMatrix, gx, gy, 0f, 1.7f, 1.5f, 1.8f, paints[i % paints.size])
        }
    }

    private fun drawSoccerBall() {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, engine.ballX, 0.55f, engine.ballZ)
        drawBox(modelMatrix, 0f, -0.49f, 0f, 0.9f, 0.02f, 0.9f, 0x14532D)
        drawBox(modelMatrix, 0f, 0f, 0f, 0.85f, 0.85f, 0.85f, 0xF8FAFC)
        drawBox(modelMatrix, 0f, 0.1f, 0f, 0.9f, 0.25f, 0.25f, 0x111827)
    }

    private fun uploadStaticCityVbo() {
        val boxes = engine.staticBoxes
        val floats = FloatArray(boxes.size * 36 * 9)
        var idx = 0
        for (b in boxes) {
            val r = ((b.colorRgb shr 16) and 0xFF) / 255f
            val g = ((b.colorRgb shr 8) and 0xFF) / 255f
            val bl = (b.colorRgb and 0xFF) / 255f
            val hx = b.sx * 0.5f
            val hy = b.sy * 0.5f
            val hz = b.sz * 0.5f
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
            // Keep hx/hy/hz referenced cleanly? No, directly using b.sx/sy/sz on unit cube [-0.5..0.5].
            val unused = hx + hy + hz
            if (unused < -999999f) break
        }
        staticVertexCount = boxes.size * 36
        val buf = toFloatBuffer(floats)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        staticVbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, staticVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, floats.size * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadUnitCubeVbo() {
        val buf = toFloatBuffer(UNIT_CUBE)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        unitCubeVbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, unitCubeVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, UNIT_CUBE.size * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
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

        private const val FRAG_SHADER = """
            precision mediump float;
            varying vec3 vColor;
            varying vec3 vNorm;
            varying float vDist;
            void main() {
                vec3 sunDir = normalize(vec3(0.45, 0.85, 0.35));
                float diff = max(dot(normalize(vNorm), sunDir), 0.0);
                float hemi = 0.50 + 0.14 * normalize(vNorm).y;
                vec3 lit = vColor * (hemi + diff * 0.56);
                vec3 fogColor = vec3(0.49, 0.77, 0.96);
                float fog = clamp((vDist - 85.0) / 185.0, 0.0, 0.85);
                gl_FragColor = vec4(mix(lit, fogColor, fog), 1.0);
            }
        """

        // Unit cube [-0.5..0.5] CCW outward triangles: x, y, z, nx, ny, nz
        private val UNIT_CUBE = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f,  0.5f, 0f, 0f, 1f,   0.5f, -0.5f,  0.5f, 0f, 0f, 1f,   0.5f,  0.5f,  0.5f, 0f, 0f, 1f,
            -0.5f, -0.5f,  0.5f, 0f, 0f, 1f,   0.5f,  0.5f,  0.5f, 0f, 0f, 1f,  -0.5f,  0.5f,  0.5f, 0f, 0f, 1f,
            // Back (-Z)
             0.5f, -0.5f, -0.5f, 0f, 0f,-1f,  -0.5f, -0.5f, -0.5f, 0f, 0f,-1f,  -0.5f,  0.5f, -0.5f, 0f, 0f,-1f,
             0.5f, -0.5f, -0.5f, 0f, 0f,-1f,  -0.5f,  0.5f, -0.5f, 0f, 0f,-1f,   0.5f,  0.5f, -0.5f, 0f, 0f,-1f,
            // Right (+X)
             0.5f, -0.5f,  0.5f, 1f, 0f, 0f,   0.5f, -0.5f, -0.5f, 1f, 0f, 0f,   0.5f,  0.5f, -0.5f, 1f, 0f, 0f,
             0.5f, -0.5f,  0.5f, 1f, 0f, 0f,   0.5f,  0.5f, -0.5f, 1f, 0f, 0f,   0.5f,  0.5f,  0.5f, 1f, 0f, 0f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f,-1f, 0f, 0f,  -0.5f, -0.5f,  0.5f,-1f, 0f, 0f,  -0.5f,  0.5f,  0.5f,-1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f,-1f, 0f, 0f,  -0.5f,  0.5f,  0.5f,-1f, 0f, 0f,  -0.5f,  0.5f, -0.5f,-1f, 0f, 0f,
            // Top (+Y)
            -0.5f,  0.5f,  0.5f, 0f, 1f, 0f,   0.5f,  0.5f,  0.5f, 0f, 1f, 0f,   0.5f,  0.5f, -0.5f, 0f, 1f, 0f,
            -0.5f,  0.5f,  0.5f, 0f, 1f, 0f,   0.5f,  0.5f, -0.5f, 0f, 1f, 0f,  -0.5f,  0.5f, -0.5f, 0f, 1f, 0f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f, 0f,-1f, 0f,   0.5f, -0.5f, -0.5f, 0f,-1f, 0f,   0.5f, -0.5f,  0.5f, 0f,-1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f,-1f, 0f,   0.5f, -0.5f,  0.5f, 0f,-1f, 0f,  -0.5f, -0.5f,  0.5f, 0f,-1f, 0f,
        )
    }
}
