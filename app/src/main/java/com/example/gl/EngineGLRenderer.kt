package com.example.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.engine.EngineGeometry
import com.example.engine.EngineKinematics
import com.example.engine.EnginePartId
import com.example.engine.EngineType
import com.example.engine.GearRatio
import com.example.engine.KinematicState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class CameraPreset(
    val label: String,
    val yaw: Float,
    val pitch: Float,
    val distance: Float,
    val tx: Float,
    val ty: Float,
    val tz: Float
) {
    HERO("3/4 Hero", 42f, 16f, 12.2f, 0.20f, 2.0f, -1.0f),
    CUTAWAY("Cutaway", 6f, 8f, 9.6f, 0.0f, 2.65f, 0.0f),
    TIMING("Timing 2:1", 4f, 6f, 10.6f, 0.0f, 2.8f, 0.8f),
    GEARBOX("Gearbox", 122f, 18f, 10.4f, 0.55f, 0.15f, -2.55f),
    VALVES("Top Head", 34f, 44f, 9.0f, 0.0f, 4.1f, 0.0f),
}

data class ProjectedLabel(
    val partId: EnginePartId,
    val text: String,
    val normX: Float, // 0..1 across viewport width
    val normY: Float, // 0..1 across viewport height
)

data class EngineRenderParams(
    val engineType: EngineType = EngineType.FOUR_STROKE,
    val isPlaying: Boolean = true,
    val rpm: Float = 42f,
    val isCutaway: Boolean = true,
    val explodedAmount: Float = 0f,
    val isClutchEngaged: Boolean = true,
    val selectedGear: GearRatio = GearRatio.FIRST,
    val isPowerFlowActive: Boolean = false,
    val selectedPartId: EnginePartId? = null,
    val showLabels: Boolean = true
)

data class TelemetrySnapshot(
    val crankAngleDeg: Float,
    val outputRpm: Float,
    val powerFlowStep: Int,
    val labels: List<ProjectedLabel>
)

private class HitSphere(val partId: EnginePartId, val cx: Float, val cy: Float, val cz: Float, val r: Float)

private class FlowParticle(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 1f,
    var kind: Int = 0
)

class EngineGLRenderer(
    private val onTelemetry: (TelemetrySnapshot) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile var params: EngineRenderParams = EngineRenderParams()
    @Volatile private var pendingStepAngle: Float? = null

    // Camera state
    @Volatile private var camYaw = CameraPreset.HERO.yaw
    @Volatile private var camPitch = CameraPreset.HERO.pitch
    @Volatile private var camDistance = CameraPreset.HERO.distance
    @Volatile private var targetX = CameraPreset.HERO.tx
    @Volatile private var targetY = CameraPreset.HERO.ty
    @Volatile private var targetZ = CameraPreset.HERO.tz

    @Volatile private var animTarget: CameraPreset? = null

    private var viewportWidth = 1
    private var viewportHeight = 1
    private var aspect = 1f

    // Simulation state (GL thread)
    private var lastFrameNs = 0L
    private var crankAngleDeg = 42f
    private var clutchInputSpeedNorm = 1f
    private var inputShaftAngleDeg = 0f
    private var outputShaftAngleDeg = 0f
    private var smoothExploded = 0f
    private var smoothClutchZ = EngineGeometry.CLUTCH_ENGAGED_Z
    private var powerFlowTime = 0f
    private var telemetryTimer = 0f
    private var sparkJitterSeed = 0f
    private var currentState: KinematicState = EngineKinematics.solve(42f, EngineType.FOUR_STROKE)

    // Matrices
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val invVpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val projTmpIn = FloatArray(4)
    private val projTmpOut = FloatArray(4)
    private var camWorldX = 0f
    private var camWorldY = 0f
    private var camWorldZ = 0f

    // Shaders & Meshes
    private lateinit var shader: StudioShaderProgram
    private lateinit var backdropShader: BackdropShaderProgram
    private lateinit var backdropBuf: FloatBuffer

    private lateinit var unitBox: GlMesh
    private lateinit var unitSphere: GlMesh
    private lateinit var unitCylinderY: GlMesh
    private lateinit var unitCylinderZ: GlMesh
    private lateinit var unitCylinderX: GlMesh
    private lateinit var coneArrow: GlMesh
    private lateinit var barrelBackMesh: GlMesh
    private lateinit var barrelBackCapsMesh: GlMesh
    private lateinit var barrelFrontMesh: GlMesh
    private lateinit var coolingFinBackMesh: GlMesh
    private lateinit var coolingFinFrontMesh: GlMesh
    private lateinit var crankcaseBackMesh: GlMesh
    private lateinit var crankcaseBackCapsMesh: GlMesh
    private lateinit var crankcaseFrontMesh: GlMesh
    private lateinit var headGasketMesh: GlMesh
    private lateinit var pistonBodyMesh: GlMesh
    private lateinit var pistonRingMesh: GlMesh
    private lateinit var conRodBeamMesh: GlMesh
    private lateinit var crankWebMesh: GlMesh
    private lateinit var flywheelDiscMesh: GlMesh
    private lateinit var flywheelRimGear: GlMesh
    private lateinit var clutchPlateMesh: GlMesh
    private lateinit var crankSprocketMesh: GlMesh
    private lateinit var camSprocketMesh: GlMesh
    private lateinit var camLobeMesh: GlMesh
    private lateinit var valveMesh: GlMesh
    private lateinit var valveSpringMesh: GlMesh
    private lateinit var g1InMesh: GlMesh
    private lateinit var g1OutMesh: GlMesh
    private lateinit var g2InMesh: GlMesh
    private lateinit var g2OutMesh: GlMesh
    private lateinit var g3InMesh: GlMesh
    private lateinit var g3OutMesh: GlMesh
    private lateinit var sparkCeramicMesh: GlMesh
    private lateinit var sparkHexMesh: GlMesh
    private lateinit var floorGridMesh: GlMesh
    private lateinit var intakeBellMesh: GlMesh
    private lateinit var exhaustConeMesh: GlMesh

    private val particles = Array(64) { FlowParticle() }
    private val hitSpheres = ArrayList<HitSphere>(20)
    private val chainPositions = ArrayList<FloatArray>(44)
    private val labelAnchors = ArrayList<ProjectedLabel>(16)

    fun orbit(dx: Float, dy: Float) {
        animTarget = null
        camYaw -= dx * 0.34f
        camPitch = (camPitch + dy * 0.26f).coerceIn(-22f, 75f)
    }

    fun zoom(scaleFactor: Float) {
        animTarget = null
        camDistance = (camDistance / scaleFactor).coerceIn(4.8f, 24.0f)
    }

    fun pan(dx: Float, dy: Float) {
        animTarget = null
        val yawRad = (camYaw * PI / 180.0).toFloat()
        val rx = cos(yawRad); val rz = -sin(yawRad)
        val scale = camDistance * 0.0014f
        targetX -= rx * dx * scale
        targetZ -= rz * dx * scale
        targetY = (targetY + dy * scale).coerceIn(-1.5f, 6.0f)
    }

    fun moveToPreset(preset: CameraPreset) {
        animTarget = preset
    }

    fun stepToNextStroke() {
        pendingStepAngle = EngineKinematics.nextStrokeAngle(crankAngleDeg, params.engineType)
    }

    fun pickPart(screenX: Float, screenY: Float): EnginePartId? {
        if (viewportWidth <= 1 || viewportHeight <= 1) return null
        val ndcX = (2f * screenX / viewportWidth) - 1f
        val ndcY = 1f - (2f * screenY / viewportHeight)

        val worldNear = FloatArray(4)
        val worldFar = FloatArray(4)
        Matrix.multiplyMV(worldNear, 0, invVpMatrix, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
        Matrix.multiplyMV(worldFar, 0, invVpMatrix, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)
        if (worldNear[3] == 0f || worldFar[3] == 0f) return null

        val ox = worldNear[0] / worldNear[3]
        val oy = worldNear[1] / worldNear[3]
        val oz = worldNear[2] / worldNear[3]
        var dx = (worldFar[0] / worldFar[3]) - ox
        var dy = (worldFar[1] / worldFar[3]) - oy
        var dz = (worldFar[2] / worldFar[3]) - oz
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        dx /= len; dy /= len; dz /= len

        var bestPart: EnginePartId? = null
        var bestT = Float.MAX_VALUE
        synchronized(hitSpheres) {
            for (h in hitSpheres) {
                val mx = ox - h.cx; val my = oy - h.cy; val mz = oz - h.cz
                val b = mx * dx + my * dy + mz * dz
                val c = mx * mx + my * my + mz * mz - h.r * h.r
                val disc = b * b - c
                if (disc >= 0f) {
                    val t = -b - sqrt(disc)
                    if (t > 0.1f && t < bestT) {
                        bestT = t
                        bestPart = h.partId
                    }
                }
            }
        }
        return bestPart
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.032f, 0.048f, 0.090f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        shader = StudioShaderProgram()
        backdropShader = BackdropShaderProgram()
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        backdropBuf = ByteBuffer.allocateDirect(quad.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(quad); position(0)
            }

        buildAllMeshes()
        buildTimingChainPath()
        seedParticles()
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        Matrix.perspectiveM(projMatrix, 0, 40f, aspect, 0.2f, 70f)
    }

    private fun buildAllMeshes() {
        unitBox = MeshBuilder().addBox(0f, 0f, 0f, 1f, 1f, 1f).build()
        unitSphere = MeshBuilder().addSphere(1f, 10, 16).build()
        unitCylinderY = MeshBuilder().addCylinderY(1f, 1f, 1f, 32).build()
        unitCylinderZ = MeshBuilder().addCylinderZ(1f, 1f, 32).build()
        unitCylinderX = MeshBuilder().addCylinderX(1f, 1f, 24).build()
        coneArrow = MeshBuilder()
            .addCylinderY(0.11f, 0.11f, 0.36f, 14, cy = -0.18f)
            .addConeY(0.25f, 0.38f, 16, baseY = 0f)
            .build()

        val barrelH = EngineGeometry.BARREL_TOP_Y - EngineGeometry.BARREL_BOTTOM_Y
        barrelBackMesh = MeshBuilder()
            .addArcTubeY(EngineGeometry.BORE_RADIUS, EngineGeometry.BARREL_OUTER_RADIUS, barrelH, 125f, 210f, 36, includeCaps = false)
            .build()
        barrelBackCapsMesh = MeshBuilder()
            .addArcEndCapsY(EngineGeometry.BORE_RADIUS, EngineGeometry.BARREL_OUTER_RADIUS, barrelH, 125f, 210f)
            .build()
        barrelFrontMesh = MeshBuilder()
            .addArcTubeY(EngineGeometry.BORE_RADIUS, EngineGeometry.BARREL_OUTER_RADIUS, barrelH, -25f, 150f, 28, includeCaps = false)
            .build()

        val finBack = MeshBuilder()
        val finFront = MeshBuilder()
        for (i in 0..5) {
            val fy = -barrelH * 0.40f + i * (barrelH * 0.16f)
            finBack.addArcTubeY(EngineGeometry.BARREL_OUTER_RADIUS - 0.02f, EngineGeometry.BARREL_OUTER_RADIUS + 0.28f, 0.07f, 125f, 210f, 30, cy = fy)
            finFront.addArcTubeY(EngineGeometry.BARREL_OUTER_RADIUS - 0.02f, EngineGeometry.BARREL_OUTER_RADIUS + 0.28f, 0.07f, -25f, 150f, 24, cy = fy)
        }
        coolingFinBackMesh = finBack.build()
        coolingFinFrontMesh = finFront.build()

        // Machined copper head gasket ring between barrel & head!
        headGasketMesh = MeshBuilder()
            .addArcTubeY(EngineGeometry.BORE_RADIUS - 0.01f, EngineGeometry.BARREL_OUTER_RADIUS + 0.04f, 0.06f, 0f, 360f, 36)
            .build()

        crankcaseBackMesh = MeshBuilder()
            .addArcTubeY(1.22f, 1.38f, 2.30f, 125f, 210f, 30, includeCaps = false)
            .build()
        crankcaseBackCapsMesh = MeshBuilder()
            .addArcEndCapsY(1.22f, 1.38f, 2.30f, 125f, 210f)
            .build()
        crankcaseFrontMesh = MeshBuilder()
            .addArcTubeY(1.22f, 1.38f, 2.30f, -25f, 150f, 24, includeCaps = false)
            .build()

        // High-detail sculpted piston with bevel crown & ring lands
        pistonBodyMesh = MeshBuilder()
            .addCylinderY(EngineGeometry.PISTON_RADIUS, EngineGeometry.PISTON_RADIUS, 0.88f, 36, cy = -0.05f)
            .addCylinderY(EngineGeometry.PISTON_RADIUS, EngineGeometry.PISTON_RADIUS * 0.94f, 0.09f, 36, cy = 0.43f)
            .addCylinderZ(0.20f, EngineGeometry.PISTON_RADIUS * 2.04f, 20, cy = 0f)
            .build()

        pistonRingMesh = MeshBuilder()
            .addTorusY(EngineGeometry.PISTON_RADIUS + 0.018f, 0.036f, 36, 10)
            .build()

        // Sculpted forged I-beam connecting rod + big-end bearing cap bolts!
        val L = EngineGeometry.ROD_LENGTH
        conRodBeamMesh = MeshBuilder()
            .addBox(0f, L * 0.5f, 0f, 0.22f, L - 0.30f, 0.14f)
            .addBox(-0.14f, L * 0.5f, 0f, 0.08f, L - 0.32f, 0.26f)
            .addBox(0.14f, L * 0.5f, 0f, 0.08f, L - 0.32f, 0.26f)
            .addCylinderZ(0.35f, 0.32f, 28, cy = 0f)
            .addBox(-0.36f, 0.0f, 0f, 0.14f, 0.32f, 0.26f) // big-end bolt flange L
            .addBox(0.36f, 0.0f, 0f, 0.14f, 0.32f, 0.26f)  // big-end bolt flange R
            .addCylinderZ(0.22f, 0.30f, 22, cy = L)
            .build()

        crankWebMesh = MeshBuilder().addCrankWebZ(0.22f, 0.30f, 1.06f, EngineGeometry.CRANK_RADIUS).build()

        flywheelDiscMesh = MeshBuilder()
            .addCylinderZ(1.40f, 0.22f, 40)
            .addCylinderZ(0.48f, 0.34f, 24)
            .build()
        flywheelRimGear = MeshBuilder()
            .addSpurGearZ(1.50f, 0.18f, 40, toothHeight = 0.095f, hubRadius = 0.0f)
            .build()

        clutchPlateMesh = MeshBuilder()
            .addCylinderZ(1.18f, 0.16f, 36)
            .addCylinderZ(0.46f, 0.26f, 22)
            .build()

        crankSprocketMesh = MeshBuilder()
            .addSpurGearZ(EngineGeometry.CRANK_SPROCKET_RADIUS, 0.22f, 16, toothHeight = 0.075f)
            .build()
        camSprocketMesh = MeshBuilder()
            .addSpurGearZ(EngineGeometry.CAM_SPROCKET_RADIUS, 0.22f, 32, toothHeight = 0.075f)
            .build()

        camLobeMesh = MeshBuilder().addCamLobeZ(0.19f, 0.28f, 0.24f, 32).build()

        valveMesh = MeshBuilder()
            .addCylinderY(0.30f, 0.13f, 0.12f, 24, cy = 0.06f)
            .addCylinderY(0.056f, 0.056f, 1.24f, 16, cy = 0.68f)
            .addCylinderY(0.18f, 0.18f, 0.08f, 20, cy = 1.28f)
            .build()

        valveSpringMesh = MeshBuilder().addHelicalSpringY(0.15f, 0.030f, turns = 4.5f, steps = 54, tubeSegs = 7).build()

        g1InMesh = MeshBuilder().addSpurGearZ(0.40f, 0.28f, 12, toothHeight = 0.095f).build()
        g1OutMesh = MeshBuilder().addSpurGearZ(1.10f, 0.28f, 33, toothHeight = 0.095f).build()
        g2InMesh = MeshBuilder().addSpurGearZ(0.56f, 0.28f, 17, toothHeight = 0.095f).build()
        g2OutMesh = MeshBuilder().addSpurGearZ(0.94f, 0.28f, 28, toothHeight = 0.095f).build()
        g3InMesh = MeshBuilder().addSpurGearZ(0.75f, 0.28f, 22, toothHeight = 0.095f).build()
        g3OutMesh = MeshBuilder().addSpurGearZ(0.75f, 0.28f, 22, toothHeight = 0.095f).build()

        sparkCeramicMesh = MeshBuilder()
            .addCylinderY(0.11f, 0.10f, 0.72f, 20, cy = 0.56f)
            .addTorusY(0.118f, 0.022f, 20, 7, cy = 0.48f)
            .addTorusY(0.118f, 0.022f, 20, 7, cy = 0.62f)
            .addTorusY(0.118f, 0.022f, 20, 7, cy = 0.76f)
            .build()
        sparkHexMesh = MeshBuilder()
            .addCylinderY(0.165f, 0.165f, 0.26f, 6, cy = 0.14f)
            .addCylinderY(0.088f, 0.088f, 0.25f, 16, cy = -0.09f)
            .build()

        // Velocity-stack air intake bell & exhaust expansion cone
        intakeBellMesh = MeshBuilder()
            .addCylinderY(0.30f, 0.48f, 0.42f, 24)
            .addTorusY(0.47f, 0.045f, 24, 8, cy = 0.21f)
            .build()
        exhaustConeMesh = MeshBuilder()
            .addCylinderY(0.30f, 0.50f, 0.86f, 24)
            .build()

        // Clean architectural floor grid
        val grid = MeshBuilder()
        val floorY = -1.68f
        val half = 9f
        var p = -half
        while (p <= half + 0.01f) {
            val thick = if (kotlin.math.abs(p) < 0.05f) 0.042f else 0.02f
            grid.addBox(p, floorY, -1.0f, thick, 0.01f, half * 2f)
            grid.addBox(0f, floorY, p - 1.0f, half * 2f, 0.01f, thick)
            p += 1f
        }
        floorGridMesh = grid.build()
    }

    private fun buildTimingChainPath() {
        chainPositions.clear()
        val r1 = EngineGeometry.CRANK_SPROCKET_RADIUS + 0.045f
        val r2 = EngineGeometry.CAM_SPROCKET_RADIUS + 0.045f
        val cy2 = EngineGeometry.CAM_CENTER_Y
        val numLinks = 38

        val rawPts = ArrayList<FloatArray>()
        val sinAlpha = ((r2 - r1) / cy2).coerceIn(-0.99f, 0.99f)
        val alpha = kotlin.math.asin(sinAlpha)

        val topStart = PI.toFloat() + alpha
        val topEnd = -alpha
        for (i in 0..16) {
            val a = topStart + (topEnd - topStart) * (i / 16f)
            rawPts.add(floatArrayOf(r2 * cos(a), cy2 + r2 * sin(a)))
        }
        val botStart = -alpha
        val botEnd = -PI.toFloat() + alpha
        for (i in 0..12) {
            val a = botStart + (botEnd - botStart) * (i / 12f)
            rawPts.add(floatArrayOf(r1 * cos(a), r1 * sin(a)))
        }

        val cumLen = FloatArray(rawPts.size + 1)
        var total = 0f
        for (i in rawPts.indices) {
            val a = rawPts[i]
            val b = rawPts[(i + 1) % rawPts.size]
            total += sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]))
            cumLen[i + 1] = total
        }

        for (k in 0 until numLinks) {
            val targetD = total * k / numLinks
            var seg = 0
            while (seg < rawPts.size - 1 && cumLen[seg + 1] < targetD) seg++
            val segLen = (cumLen[seg + 1] - cumLen[seg]).coerceAtLeast(0.0001f)
            val f = (targetD - cumLen[seg]) / segLen
            val a = rawPts[seg]
            val b = rawPts[(seg + 1) % rawPts.size]
            chainPositions.add(
                floatArrayOf(
                    a[0] + (b[0] - a[0]) * f,
                    a[1] + (b[1] - a[1]) * f,
                    (atan2(b[1] - a[1], b[0] - a[0]) * 180.0 / PI).toFloat()
                )
            )
        }
    }

    private fun seedParticles() {
        for (i in particles.indices) {
            particles[i].kind = when {
                i < 24 -> 0
                i < 46 -> 1
                i < 55 -> 2
                else -> 3
            }
            particles[i].life = (i % 10) / 10f
            particles[i].maxLife = 1f
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000.0f).coerceIn(0f, 0.05f)
        lastFrameNs = now

        val p = params
        sparkJitterSeed += dt * 38f

        // Smooth camera preset transition
        animTarget?.let { tgt ->
            val k = (dt * 6.5f).coerceAtMost(1f)
            camYaw += (tgt.yaw - camYaw) * k
            camPitch += (tgt.pitch - camPitch) * k
            camDistance += (tgt.distance - camDistance) * k
            targetX += (tgt.tx - targetX) * k
            targetY += (tgt.ty - targetY) * k
            targetZ += (tgt.tz - targetZ) * k
            if (kotlin.math.abs(tgt.yaw - camYaw) < 0.25f && kotlin.math.abs(tgt.distance - camDistance) < 0.08f) {
                animTarget = null
            }
        }

        smoothExploded += (p.explodedAmount - smoothExploded) * (dt * 8f).coerceAtMost(1f)
        val targetClutchZ = if (p.isClutchEngaged) EngineGeometry.CLUTCH_ENGAGED_Z else EngineGeometry.CLUTCH_DISENGAGED_Z
        smoothClutchZ += (targetClutchZ - smoothClutchZ) * (dt * 9f).coerceAtMost(1f)

        val pending = pendingStepAngle
        if (pending != null) {
            crankAngleDeg = pending
            pendingStepAngle = null
        } else if (p.isPlaying) {
            val visualRpm = if (p.rpm <= 120f) p.rpm else 120f + (p.rpm - 120f) * 0.145f
            crankAngleDeg = (crankAngleDeg + visualRpm * 6f * dt) % p.engineType.cycleDegrees
        }

        currentState = EngineKinematics.solve(crankAngleDeg, p.engineType)

        val targetClutchFactor = if (p.isClutchEngaged && p.isPlaying) 1f else 0f
        clutchInputSpeedNorm += (targetClutchFactor - clutchInputSpeedNorm) * (dt * if (p.isClutchEngaged) 7f else 2.2f).coerceAtMost(1f)
        val visualRpmShaft = if (p.rpm <= 120f) p.rpm else 120f + (p.rpm - 120f) * 0.145f
        val inputDegDelta = if (p.isPlaying || clutchInputSpeedNorm > 0.01f) visualRpmShaft * 6f * dt * clutchInputSpeedNorm else 0f
        inputShaftAngleDeg = (inputShaftAngleDeg + inputDegDelta) % 36000f

        val outputRatio = p.selectedGear.ratio
        if (outputRatio > 0f) {
            outputShaftAngleDeg = (outputShaftAngleDeg + inputDegDelta / outputRatio) % 36000f
        }
        val realOutputRpm = if (p.isClutchEngaged && outputRatio > 0f) p.rpm / outputRatio else 0f

        powerFlowTime = if (p.isPowerFlowActive) (powerFlowTime + dt * 1.15f) % 7f else 0f
        updateParticles(dt, p.engineType, currentState)

        // Update Camera
        val yawRad = (camYaw * PI / 180.0).toFloat()
        val pitchRad = (camPitch * PI / 180.0).toFloat()
        camWorldX = targetX + camDistance * cos(pitchRad) * sin(yawRad)
        camWorldY = targetY + camDistance * sin(pitchRad)
        camWorldZ = targetZ + camDistance * cos(pitchRad) * cos(yawRad)

        Matrix.setLookAtM(viewMatrix, 0, camWorldX, camWorldY, camWorldZ, targetX, targetY, targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 0. Radial studio vignette backdrop
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(backdropShader.programId)
        GLES20.glUniform1f(backdropShader.uAspect, aspect)
        backdropBuf.position(0)
        GLES20.glVertexAttribPointer(backdropShader.aPos, 2, GLES20.GL_FLOAT, false, 0, backdropBuf)
        GLES20.glEnableVertexAttribArray(backdropShader.aPos)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDepthMask(true)

        // 1. Studio 3D scene
        GLES20.glUseProgram(shader.programId)
        GLES20.glUniform3f(shader.uCameraPos, camWorldX, camWorldY, camWorldZ)

        synchronized(hitSpheres) { hitSpheres.clear() }
        labelAnchors.clear()

        drawFloorGrid()

        val e = smoothExploded
        val st = currentState
        val is4S = p.engineType == EngineType.FOUR_STROKE
        val pfIdx = if (p.isPowerFlowActive) powerFlowTime.toInt().coerceIn(0, 6) else -1

        val expHeadY = e * 2.15f
        val expCamY = e * 3.15f
        val expBarrelY = e * 0.65f
        val expPistonY = e * 1.15f
        val expRingsY = e * 1.65f
        val expCrankY = -e * 0.65f
        val expFlywheelZ = -e * 1.15f
        val expClutchZ = -e * 2.10f
        val expGearboxZ = -e * 3.15f
        val expTimingZ = e * 1.25f

        drawCrankshaft(expCrankY, st, p.selectedPartId, pfIdx == 3)
        drawConnectingRod(expCrankY, expPistonY, st, p.selectedPartId, pfIdx == 2)
        drawPistonAndRings(expPistonY, expRingsY, st, p.selectedPartId, pfIdx == 1)
        drawCylinderBarrelOpaque(expBarrelY, p.selectedPartId)
        if (!is4S) {
            drawTwoStrokePorts(expBarrelY, st, p.selectedPartId)
        }
        drawCylinderHead(expHeadY, expBarrelY, is4S, p.selectedPartId)
        drawSparkPlug(expHeadY, st, p.selectedPartId, pfIdx == 0)

        if (is4S) {
            drawValvetrainAndCam(expHeadY, expCamY, st, p.selectedPartId)
            drawTimingChainSystem(expTimingZ, expCamY, expCrankY, st, p.selectedPartId)
        }

        drawFlywheel(expFlywheelZ, st, p.selectedPartId, pfIdx == 4)
        drawClutch(expClutchZ, p.isClutchEngaged, p.selectedPartId, pfIdx == 5)
        drawGearbox(expGearboxZ, p.selectedGear, p.selectedPartId, pfIdx == 6)

        if (p.isPowerFlowActive) {
            drawPowerFlowArrows(pfIdx, expPistonY, expFlywheelZ, expClutchZ, expGearboxZ)
        }

        // Transparent overlays: gases, flames, spark arc, glass barrel
        GLES20.glDepthMask(false)
        drawChamberEffects(expBarrelY, expPistonY, st, is4S)
        drawParticles(expBarrelY, expPistonY)
        if (st.sparkIntensity > 0.05f) {
            drawSparkArc(expHeadY, st.sparkIntensity)
        }
        if (p.isCutaway) {
            drawCylinderBarrelGlass(expBarrelY)
        } else {
            drawCylinderBarrelOpaqueFront(expBarrelY, p.selectedPartId)
        }
        GLES20.glDepthMask(true)

        // Emit throttled telemetry + projected 3D label positions (~20 Hz)
        telemetryTimer += dt
        if (telemetryTimer >= 0.05f) {
            telemetryTimer = 0f
            val labelsCopy = if (p.showLabels) labelAnchors.toList() else emptyList()
            onTelemetry(
                TelemetrySnapshot(
                    crankAngleDeg = currentState.crankAngleDeg,
                    outputRpm = realOutputRpm,
                    powerFlowStep = powerFlowTime.toInt().coerceIn(0, 6),
                    labels = labelsCopy
                )
            )
        }
    }

    private fun projectLabel(partId: EnginePartId, label: String, wx: Float, wy: Float, wz: Float) {
        projTmpIn[0] = wx; projTmpIn[1] = wy; projTmpIn[2] = wz; projTmpIn[3] = 1f
        Matrix.multiplyMV(projTmpOut, 0, vpMatrix, 0, projTmpIn, 0)
        val w = projTmpOut[3]
        if (w <= 0.1f) return
        val nx = (projTmpOut[0] / w) * 0.5f + 0.5f
        val ny = 1f - ((projTmpOut[1] / w) * 0.5f + 0.5f)
        if (nx in 0.04f..0.96f && ny in 0.10f..0.88f) {
            labelAnchors.add(ProjectedLabel(partId, label, nx, ny))
        }
    }

    private fun partHighlight(id: EnginePartId, selected: EnginePartId?, pf: Boolean = false): Float {
        if (pf) return 0.95f
        if (selected == id) return 0.85f
        return 0f
    }

    private fun recordHit(partId: EnginePartId, cx: Float, cy: Float, cz: Float, r: Float) {
        synchronized(hitSpheres) {
            hitSpheres.add(HitSphere(partId, cx, cy, cz, r))
        }
    }

    private fun drawMesh(
        mesh: GlMesh,
        r: Float, g: Float, b: Float,
        alpha: Float = 1f,
        specular: Float = 0.65f,
        shininess: Float = 44f,
        emissive: Float = 0f,
        highlight: Float = 0f,
        metalness: Float = 0.65f
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(shader.uColor, r, g, b)
        GLES20.glUniform1f(shader.uAlpha, alpha)
        GLES20.glUniform1f(shader.uSpecular, specular)
        GLES20.glUniform1f(shader.uShininess, shininess)
        GLES20.glUniform1f(shader.uEmissive, emissive)
        GLES20.glUniform1f(shader.uHighlight, highlight)
        GLES20.glUniform1f(shader.uMetalness, metalness)
        mesh.draw(shader.aPosition, shader.aNormal)
    }

    private fun drawFloorGrid() {
        Matrix.setIdentityM(modelMatrix, 0)
        drawMesh(floorGridMesh, 0.24f, 0.34f, 0.52f, alpha = 0.42f, specular = 0.1f, shininess = 8f, metalness = 0.0f)
    }

    private fun drawCrankshaft(expY: Float, st: KinematicState, selected: EnginePartId?, pf: Boolean) {
        val hl = partHighlight(EnginePartId.CRANKSHAFT, selected, pf)
        val rotZ = -st.crankAngleDeg
        recordHit(EnginePartId.CRANKSHAFT, 0f, expY, 0f, 1.05f)
        projectLabel(EnginePartId.CRANKSHAFT, "Crankshaft", -0.8f, expY - 0.85f, 0.3f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, expY, 0.56f)
        Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.25f, 0.25f, 0.92f)
        drawMesh(unitCylinderZ, 0.72f, 0.77f, 0.84f, specular = 0.95f, shininess = 72f, highlight = hl, metalness = 0.9f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, expY, -0.74f)
        Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.27f, 0.27f, 0.90f)
        drawMesh(unitCylinderZ, 0.72f, 0.77f, 0.84f, specular = 0.95f, shininess = 72f, highlight = hl, metalness = 0.9f)

        for (wz in floatArrayOf(0.28f, -0.28f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, expY, wz)
            Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
            drawMesh(crankWebMesh, 0.44f, 0.50f, 0.60f, specular = 0.78f, shininess = 40f, highlight = hl, metalness = 0.85f)
        }

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, st.crankPinX, expY + st.crankPinY, 0f)
        Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.21f, 0.21f, 0.70f)
        drawMesh(unitCylinderZ, 0.98f, 0.66f, 0.18f, specular = 0.95f, shininess = 80f, highlight = hl, metalness = 0.92f)
    }

    private fun drawConnectingRod(expCrankY: Float, expPistonY: Float, st: KinematicState, selected: EnginePartId?, pf: Boolean) {
        val hl = partHighlight(EnginePartId.CONNECTING_ROD, selected, pf)
        val avgY = (expCrankY + expPistonY) * 0.5f
        val midX = st.crankPinX * 0.5f
        val midY = (st.crankPinY + st.pistonPinY) * 0.5f + avgY
        recordHit(EnginePartId.CONNECTING_ROD, midX, midY, 0f, 0.8f)
        projectLabel(EnginePartId.CONNECTING_ROD, "Con-Rod", midX + 0.5f, midY, 0.2f)

        val rodAngleDeg = (st.rodAngleRad * 180.0 / PI).toFloat()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, st.crankPinX, st.crankPinY + avgY, 0f)
        Matrix.rotateM(modelMatrix, 0, rodAngleDeg, 0f, 0f, 1f)
        drawMesh(conRodBeamMesh, 0.90f, 0.62f, 0.22f, specular = 0.88f, shininess = 62f, highlight = hl, metalness = 0.88f)
    }

    private fun drawPistonAndRings(expPistonY: Float, expRingsY: Float, st: KinematicState, selected: EnginePartId?, pf: Boolean) {
        val pHl = partHighlight(EnginePartId.PISTON, selected, pf)
        val rHl = partHighlight(EnginePartId.PISTON_RINGS, selected)
        val py = st.pistonPinY + expPistonY
        recordHit(EnginePartId.PISTON, 0f, py, 0f, 0.96f)
        recordHit(EnginePartId.PISTON_RINGS, 0f, st.pistonPinY + expRingsY + 0.25f, 0f, 0.98f)
        projectLabel(EnginePartId.PISTON, "Piston", -0.85f, py + 0.1f, 0.45f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, py, 0f)
        drawMesh(pistonBodyMesh, 0.88f, 0.92f, 0.96f, specular = 0.96f, shininess = 84f, highlight = pHl, metalness = 0.92f)

        // Bright steel gudgeon pin
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, py, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.145f, 0.145f, 1.94f)
        drawMesh(unitCylinderZ, 0.56f, 0.64f, 0.74f, specular = 1.0f, shininess = 96f, highlight = pHl, metalness = 0.95f)

        // 2 cyan compression rings + 1 amber oil control ring
        val ringOffsets = floatArrayOf(0.36f, 0.24f, 0.12f)
        for ((idx, off) in ringOffsets.withIndex()) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, st.pistonPinY + expRingsY + off + (idx * (expRingsY - expPistonY) * 0.22f), 0f)
            if (idx < 2) {
                drawMesh(pistonRingMesh, 0.20f, 0.78f, 1.0f, specular = 0.95f, shininess = 84f, highlight = rHl, metalness = 0.88f)
            } else {
                drawMesh(pistonRingMesh, 0.98f, 0.70f, 0.18f, specular = 0.90f, shininess = 74f, highlight = rHl, metalness = 0.88f)
            }
        }
    }

    private fun drawCylinderBarrelOpaque(expBarrelY: Float, selected: EnginePartId?) {
        val hl = partHighlight(EnginePartId.CYLINDER_BARREL, selected)
        val centerBarrelY = (EngineGeometry.BARREL_BOTTOM_Y + EngineGeometry.BARREL_TOP_Y) * 0.5f + expBarrelY
        recordHit(EnginePartId.CYLINDER_BARREL, -0.7f, centerBarrelY, -0.6f, 1.25f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, centerBarrelY, 0f)
        drawMesh(barrelBackMesh, 0.36f, 0.43f, 0.54f, specular = 0.65f, shininess = 36f, highlight = hl, metalness = 0.68f)
        // Signature textbook engineering crimson cut-section faces!
        drawMesh(barrelBackCapsMesh, 0.86f, 0.22f, 0.24f, specular = 0.32f, shininess = 20f, metalness = 0.15f)
        drawMesh(coolingFinBackMesh, 0.28f, 0.36f, 0.47f, specular = 0.58f, shininess = 30f, highlight = hl, metalness = 0.65f)

        // Crankcase cutaway + red cut faces
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
        drawMesh(crankcaseBackMesh, 0.24f, 0.31f, 0.42f, alpha = 0.90f, specular = 0.5f, metalness = 0.55f)
        drawMesh(crankcaseBackCapsMesh, 0.78f, 0.20f, 0.22f, specular = 0.28f, metalness = 0.12f)
    }

    private fun drawCylinderBarrelGlass(expBarrelY: Float) {
        val centerBarrelY = (EngineGeometry.BARREL_BOTTOM_Y + EngineGeometry.BARREL_TOP_Y) * 0.5f + expBarrelY
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, centerBarrelY, 0f)
        drawMesh(barrelFrontMesh, 0.55f, 0.76f, 0.96f, alpha = 0.12f, specular = 0.95f, shininess = 96f, metalness = 0.4f)
        drawMesh(coolingFinFrontMesh, 0.50f, 0.72f, 0.92f, alpha = 0.08f, specular = 0.7f, shininess = 60f, metalness = 0.4f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
        drawMesh(crankcaseFrontMesh, 0.42f, 0.62f, 0.85f, alpha = 0.07f, specular = 0.5f, metalness = 0.3f)
    }

    private fun drawCylinderBarrelOpaqueFront(expBarrelY: Float, selected: EnginePartId?) {
        val hl = partHighlight(EnginePartId.CYLINDER_BARREL, selected)
        val centerBarrelY = (EngineGeometry.BARREL_BOTTOM_Y + EngineGeometry.BARREL_TOP_Y) * 0.5f + expBarrelY
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, centerBarrelY, 0f)
        drawMesh(barrelFrontMesh, 0.36f, 0.43f, 0.54f, alpha = 0.94f, specular = 0.62f, shininess = 34f, highlight = hl, metalness = 0.68f)
        drawMesh(coolingFinFrontMesh, 0.28f, 0.36f, 0.47f, alpha = 0.94f, specular = 0.55f, shininess = 28f, highlight = hl, metalness = 0.65f)
    }

    private fun drawTwoStrokePorts(expBarrelY: Float, st: KinematicState, selected: EnginePartId?) {
        val hl = partHighlight(EnginePartId.PORTS, selected)
        recordHit(EnginePartId.PORTS, -1.35f, 2.0f + expBarrelY, 0f, 0.9f)
        recordHit(EnginePartId.PORTS, 1.35f, 2.25f + expBarrelY, 0f, 0.8f)
        projectLabel(EnginePartId.PORTS, "Ports", -1.95f, 1.95f + expBarrelY, 0f)

        // Inlet Port + flared air bell
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -1.55f, 1.38f + expBarrelY, 0f)
        Matrix.scaleM(modelMatrix, 0, 1.25f, 0.28f, 0.28f)
        drawMesh(unitCylinderX, 0.16f, 0.72f, 1.0f, emissive = st.twoStrokeInletOpen * 0.45f, highlight = hl)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -2.35f, 1.38f + expBarrelY, 0f)
        Matrix.rotateM(modelMatrix, 0, 90f, 0f, 0f, 1f)
        drawMesh(intakeBellMesh, 0.28f, 0.76f, 0.98f, specular = 0.9f, metalness = 0.88f, highlight = hl)

        // Curved Transfer Port bypass
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -1.34f, 1.62f + expBarrelY, 0.28f)
        Matrix.scaleM(modelMatrix, 0, 0.28f, 1.56f, 0.32f)
        drawMesh(unitBox, 0.22f, 0.86f, 0.98f, emissive = st.twoStrokeTransferOpen * 0.55f, highlight = hl)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -1.16f, 2.26f + expBarrelY, 0.28f)
        Matrix.scaleM(modelMatrix, 0, 0.46f, 0.30f, 0.30f)
        drawMesh(unitBox, 0.22f, 0.86f, 0.98f, emissive = st.twoStrokeTransferOpen * 0.55f, highlight = hl)

        // Exhaust Expansion Cone
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 1.58f, 2.34f + expBarrelY, 0f)
        Matrix.scaleM(modelMatrix, 0, 1.25f, 0.34f, 0.34f)
        drawMesh(unitCylinderX, 0.86f, 0.50f, 0.28f, emissive = st.twoStrokeExhaustOpen * 0.55f, highlight = hl)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 2.45f, 2.34f + expBarrelY, 0f)
        Matrix.rotateM(modelMatrix, 0, -90f, 0f, 0f, 1f)
        drawMesh(exhaustConeMesh, 0.72f, 0.44f, 0.30f, specular = 0.88f, metalness = 0.88f, highlight = hl)
    }

    private fun drawCylinderHead(expHeadY: Float, expBarrelY: Float, is4S: Boolean, selected: EnginePartId?) {
        val hl = partHighlight(EnginePartId.CYLINDER_HEAD, selected)
        val hy = EngineGeometry.HEAD_DECK_Y + expHeadY
        recordHit(EnginePartId.CYLINDER_HEAD, 0f, hy + 0.45f, 0f, 1.2f)

        // Bright copper head gasket sitting squarely between barrel and head!
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, EngineGeometry.HEAD_DECK_Y + (expBarrelY + expHeadY) * 0.5f, 0f)
        drawMesh(headGasketMesh, 0.92f, 0.52f, 0.26f, specular = 0.95f, shininess = 80f, metalness = 0.95f)

        if (is4S) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, hy + 0.52f, -0.58f)
            Matrix.scaleM(modelMatrix, 0, 2.48f, 0.98f, 0.96f)
            drawMesh(unitBox, 0.40f, 0.47f, 0.58f, specular = 0.72f, shininess = 44f, highlight = hl, metalness = 0.72f)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, hy + 0.08f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.24f, 0.16f, 1.24f)
            drawMesh(unitCylinderY, 0.48f, 0.54f, 0.65f, specular = 0.68f, shininess = 36f, highlight = hl, metalness = 0.72f)

            // Intake runner + flared cyan velocity stack
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, -1.52f, hy + 0.48f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.98f, 0.29f, 0.29f)
            drawMesh(unitCylinderX, 0.22f, 0.72f, 0.98f, specular = 0.72f, highlight = hl, metalness = 0.78f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, -2.18f, hy + 0.48f, 0f)
            Matrix.rotateM(modelMatrix, 0, 90f, 0f, 0f, 1f)
            drawMesh(intakeBellMesh, 0.25f, 0.76f, 0.98f, specular = 0.9f, metalness = 0.88f, highlight = hl)

            // Exhaust header pipe + copper heat collar
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 1.56f, hy + 0.48f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.04f, 0.30f, 0.30f)
            drawMesh(unitCylinderX, 0.74f, 0.58f, 0.46f, specular = 0.82f, highlight = hl, metalness = 0.86f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 2.38f, hy + 0.48f, 0f)
            Matrix.rotateM(modelMatrix, 0, -90f, 0f, 0f, 1f)
            drawMesh(exhaustConeMesh, 0.70f, 0.48f, 0.36f, specular = 0.88f, metalness = 0.88f, highlight = hl)
        } else {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, hy + 0.28f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.22f, 0.48f, 1.22f)
            drawMesh(unitCylinderY, 0.44f, 0.51f, 0.62f, specular = 0.74f, shininess = 46f, highlight = hl, metalness = 0.75f)
            for (i in 0..2) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0f, hy + 0.16f + i * 0.18f, 0f)
                Matrix.scaleM(modelMatrix, 0, 1.46f - i * 0.12f, 0.08f, 1.46f - i * 0.12f)
                drawMesh(unitCylinderY, 0.35f, 0.42f, 0.52f, specular = 0.65f, highlight = hl, metalness = 0.7f)
            }
        }
    }

    private fun drawSparkPlug(expHeadY: Float, st: KinematicState, selected: EnginePartId?, pf: Boolean) {
        val hl = partHighlight(EnginePartId.SPARK_PLUG, selected, pf)
        val baseY = EngineGeometry.HEAD_DECK_Y + 0.06f + expHeadY
        recordHit(EnginePartId.SPARK_PLUG, 0f, baseY + 0.65f, 0f, 0.45f)
        projectLabel(EnginePartId.SPARK_PLUG, "Spark Plug", 0.15f, baseY + 1.38f, 0f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, baseY, 0f)
        drawMesh(sparkHexMesh, 0.78f, 0.82f, 0.88f, specular = 0.96f, shininess = 85f, highlight = hl, metalness = 0.95f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, baseY, 0f)
        drawMesh(sparkCeramicMesh, 0.97f, 0.98f, 0.99f, specular = 0.85f, shininess = 68f, emissive = st.sparkIntensity * 0.45f, highlight = hl, metalness = 0.1f)

        // Terminal cap & braided red high-tension ignition wire!
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, baseY + 1.02f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.09f, 0.18f, 0.09f)
        drawMesh(unitCylinderY, 0.96f, 0.82f, 0.25f, specular = 0.95f, emissive = st.sparkIntensity * 0.6f, highlight = hl, metalness = 0.9f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0.18f, baseY + 1.24f, -0.18f)
        Matrix.rotateM(modelMatrix, 0, -40f, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.055f, 0.52f, 0.055f)
        drawMesh(unitCylinderY, 0.92f, 0.26f, 0.22f, specular = 0.45f, metalness = 0.15f)
    }

    private fun drawValvetrainAndCam(expHeadY: Float, expCamY: Float, st: KinematicState, selected: EnginePartId?) {
        val inHl = partHighlight(EnginePartId.INLET_VALVE, selected)
        val exHl = partHighlight(EnginePartId.EXHAUST_VALVE, selected)
        val camHl = partHighlight(EnginePartId.CAMSHAFT, selected)
        val deckY = EngineGeometry.HEAD_DECK_Y + expHeadY
        val camY = EngineGeometry.CAM_CENTER_Y + expCamY

        val inBaseY = deckY - st.inletValveLift
        recordHit(EnginePartId.INLET_VALVE, EngineGeometry.INLET_VALVE_X, inBaseY + 0.6f, 0f, 0.45f)
        projectLabel(EnginePartId.INLET_VALVE, "Inlet Valve", EngineGeometry.INLET_VALVE_X - 0.65f, inBaseY + 0.85f, 0.25f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, EngineGeometry.INLET_VALVE_X, inBaseY, 0f)
        drawMesh(valveMesh, 0.24f, 0.76f, 1.0f, specular = 0.92f, shininess = 74f, highlight = inHl, metalness = 0.88f)

        val inSpringLen = (0.94f - st.inletValveLift).coerceAtLeast(0.45f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, EngineGeometry.INLET_VALVE_X, inBaseY + 0.34f, 0f)
        Matrix.scaleM(modelMatrix, 0, 1f, inSpringLen, 1f)
        drawMesh(valveSpringMesh, 0.72f, 0.86f, 0.98f, specular = 0.95f, highlight = inHl, metalness = 0.92f)

        val exBaseY = deckY - st.exhaustValveLift
        recordHit(EnginePartId.EXHAUST_VALVE, EngineGeometry.EXHAUST_VALVE_X, exBaseY + 0.6f, 0f, 0.45f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, EngineGeometry.EXHAUST_VALVE_X, exBaseY, 0f)
        drawMesh(valveMesh, 0.92f, 0.62f, 0.46f, specular = 0.92f, shininess = 74f, highlight = exHl, metalness = 0.88f)

        val exSpringLen = (0.94f - st.exhaustValveLift).coerceAtLeast(0.45f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, EngineGeometry.EXHAUST_VALVE_X, exBaseY + 0.34f, 0f)
        Matrix.scaleM(modelMatrix, 0, 1f, exSpringLen, 1f)
        drawMesh(valveSpringMesh, 0.94f, 0.74f, 0.62f, specular = 0.95f, highlight = exHl, metalness = 0.92f)

        val camDeg = -st.crankAngleDeg * 0.5f
        recordHit(EnginePartId.CAMSHAFT, 0f, camY, 0.1f, 0.7f)
        projectLabel(EnginePartId.CAMSHAFT, "Camshaft", 0.68f, camY + 0.45f, 0.25f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, camY, 0.35f)
        Matrix.scaleM(modelMatrix, 0, 0.15f, 0.15f, 1.50f)
        drawMesh(unitCylinderZ, 0.68f, 0.60f, 0.96f, specular = 0.94f, shininess = 76f, highlight = camHl, metalness = 0.9f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, EngineGeometry.INLET_VALVE_X, camY, 0f)
        Matrix.rotateM(modelMatrix, 0, camDeg + 225f, 0f, 0f, 1f)
        drawMesh(camLobeMesh, 0.64f, 0.52f, 0.98f, specular = 0.90f, shininess = 64f, highlight = camHl, metalness = 0.88f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, EngineGeometry.EXHAUST_VALVE_X, camY, 0f)
        Matrix.rotateM(modelMatrix, 0, camDeg + 135f, 0f, 0f, 1f)
        drawMesh(camLobeMesh, 0.86f, 0.52f, 0.80f, specular = 0.90f, shininess = 64f, highlight = camHl, metalness = 0.88f)
    }

    private fun drawTimingChainSystem(expTimingZ: Float, expCamY: Float, expCrankY: Float, st: KinematicState, selected: EnginePartId?) {
        val hl = partHighlight(EnginePartId.TIMING_CHAIN, selected)
        val z = EngineGeometry.TIMING_Z + expTimingZ
        recordHit(EnginePartId.TIMING_CHAIN, 0f, EngineGeometry.CAM_CENTER_Y * 0.5f, z, 1.25f)
        projectLabel(EnginePartId.TIMING_CHAIN, "Timing 2:1", -0.85f, 3.0f, z + 0.15f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, expCrankY, z)
        Matrix.rotateM(modelMatrix, 0, -st.crankAngleDeg, 0f, 0f, 1f)
        drawMesh(crankSprocketMesh, 0.96f, 0.76f, 0.24f, specular = 0.92f, shininess = 72f, highlight = hl, metalness = 0.92f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, EngineGeometry.CAM_CENTER_Y + expCamY, z)
        Matrix.rotateM(modelMatrix, 0, -st.crankAngleDeg * 0.5f, 0f, 0f, 1f)
        drawMesh(camSprocketMesh, 0.98f, 0.78f, 0.28f, specular = 0.92f, shininess = 72f, highlight = hl, metalness = 0.92f)

        // Bright red phase marker pins for counting 2:1 ratio
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0.28f * sin(st.crankRad), expCrankY + 0.28f * cos(st.crankRad), z + 0.15f)
        Matrix.scaleM(modelMatrix, 0, 0.08f, 0.08f, 0.08f)
        drawMesh(unitSphere, 1.0f, 0.24f, 0.24f, emissive = 0.75f, metalness = 0.2f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0.58f * sin(st.camRad), EngineGeometry.CAM_CENTER_Y + expCamY + 0.58f * cos(st.camRad), z + 0.15f)
        Matrix.scaleM(modelMatrix, 0, 0.10f, 0.10f, 0.10f)
        drawMesh(unitSphere, 1.0f, 0.24f, 0.24f, emissive = 0.75f, metalness = 0.2f)

        val linkCount = chainPositions.size
        val linkOffset = (st.crankAngleDeg / 360f) * 16f
        for (i in 0 until linkCount) {
            val fIdx = ((i + linkOffset) % linkCount + linkCount) % linkCount
            val i0 = fIdx.toInt() % linkCount
            val i1 = (i0 + 1) % linkCount
            val frac = fIdx - fIdx.toInt()
            val p0 = chainPositions[i0]; val p1 = chainPositions[i1]
            val px = p0[0] + (p1[0] - p0[0]) * frac
            val py = p0[1] + (p1[1] - p0[1]) * frac
            val avgExpY = expCrankY + (py / EngineGeometry.CAM_CENTER_Y).coerceIn(0f, 1f) * (expCamY - expCrankY)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py + avgExpY, z)
            Matrix.rotateM(modelMatrix, 0, p0[2], 0f, 0f, 1f)
            Matrix.scaleM(modelMatrix, 0, 0.25f, 0.10f, 0.17f)
            val even = (i % 2 == 0)
            drawMesh(unitBox, if (even) 0.96f else 0.40f, if (even) 0.76f else 0.45f, if (even) 0.28f else 0.54f, specular = 0.85f, highlight = hl, metalness = 0.9f)
        }
    }

    private fun drawFlywheel(expZ: Float, st: KinematicState, selected: EnginePartId?, pf: Boolean) {
        val hl = partHighlight(EnginePartId.FLYWHEEL, selected, pf)
        val z = EngineGeometry.FLYWHEEL_Z + expZ
        val rotZ = -st.crankAngleDeg
        recordHit(EnginePartId.FLYWHEEL, 0f, 0f, z, 1.54f)
        projectLabel(EnginePartId.FLYWHEEL, "Flywheel", -0.15f, 1.72f, z)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0f, z)
        Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        drawMesh(flywheelDiscMesh, 0.30f, 0.48f, 0.74f, specular = 0.88f, shininess = 56f, highlight = hl, metalness = 0.88f)
        drawMesh(flywheelRimGear, 0.58f, 0.72f, 0.90f, specular = 0.92f, shininess = 68f, highlight = hl, metalness = 0.92f)

        // Bright reference bolts + machined lightening bosses
        for (i in 0 until 6) {
            val a = rotZ * PI.toFloat() / 180f + i * (PI.toFloat() / 3f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0.94f * cos(a), 0.94f * sin(a), z - 0.14f)
            Matrix.scaleM(modelMatrix, 0, 0.15f, 0.15f, 0.08f)
            drawMesh(unitCylinderZ, 0.92f, 0.95f, 1.0f, specular = 0.98f, metalness = 0.95f)
        }
    }

    private fun drawClutch(expZ: Float, engaged: Boolean, selected: EnginePartId?, pf: Boolean) {
        val hl = partHighlight(EnginePartId.CLUTCH, selected, pf)
        val z = smoothClutchZ + expZ
        val rotZ = -inputShaftAngleDeg
        recordHit(EnginePartId.CLUTCH, 0f, 0f, z, 1.25f)
        projectLabel(EnginePartId.CLUTCH, if (engaged) "Clutch ON" else "Clutch OFF", 0.15f, 1.38f, z)

        val cr = if (engaged) 0.18f else 0.96f
        val cg = if (engaged) 0.86f else 0.38f
        val cb = if (engaged) 0.58f else 0.36f

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0f, z)
        Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        drawMesh(clutchPlateMesh, cr, cg, cb, specular = 0.80f, shininess = 46f, highlight = hl, metalness = 0.72f)

        // Diaphragm spring fingers
        for (i in 0 until 8) {
            val a = rotZ + i * 45f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, 0f, z - 0.14f)
            Matrix.rotateM(modelMatrix, 0, a, 0f, 0f, 1f)
            Matrix.translateM(modelMatrix, 0, 0.65f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.42f, 0.08f, 0.06f)
            drawMesh(unitBox, 0.82f, 0.86f, 0.92f, specular = 0.95f, metalness = 0.92f)
        }

        // Input spline shaft connecting clutch to gearbox
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0f, (z + EngineGeometry.GEARBOX_REAR_Z + expZ) * 0.5f)
        Matrix.scaleM(modelMatrix, 0, 0.17f, 0.17f, 2.38f)
        drawMesh(unitCylinderZ, 0.78f, 0.84f, 0.92f, specular = 0.95f, highlight = hl, metalness = 0.94f)
    }

    private fun drawGearbox(expZ: Float, selectedGear: GearRatio, selected: EnginePartId?, pf: Boolean) {
        val hl = partHighlight(EnginePartId.GEARBOX, selected, pf)
        val z1 = EngineGeometry.GEARBOX_FRONT_Z + expZ
        val z2 = EngineGeometry.GEARBOX_CENTER_Z + expZ
        val z3 = EngineGeometry.GEARBOX_REAR_Z + expZ
        val ox = EngineGeometry.OUTPUT_SHAFT_X
        val oy = EngineGeometry.OUTPUT_SHAFT_Y

        recordHit(EnginePartId.GEARBOX, ox * 0.5f, oy * 0.5f, z2, 1.85f)
        projectLabel(EnginePartId.GEARBOX, "Gearbox (${selectedGear.shortLabel})", ox, 0.95f, z2)

        // Output shaft
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, ox, oy, z2 - 0.25f)
        Matrix.rotateM(modelMatrix, 0, outputShaftAngleDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.19f, 0.19f, 2.40f)
        drawMesh(unitCylinderZ, 0.78f, 0.86f, 0.94f, specular = 0.95f, highlight = hl, metalness = 0.94f)

        // High-visibility output spin indicator blade
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, ox, oy, z3 - 0.65f)
        Matrix.rotateM(modelMatrix, 0, outputShaftAngleDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 0.90f, 0.15f, 0.13f)
        drawMesh(unitBox, 0.20f, 0.94f, 0.64f, emissive = if (selectedGear != GearRatio.NEUTRAL) 0.55f else 0f, highlight = hl)

        val inRot = -inputShaftAngleDeg
        fun drawPair(gz: Float, inMesh: GlMesh, outMesh: GlMesh, gear: GearRatio, outRatio: Float) {
            val active = (selectedGear == gear)
            val r = if (active) 0.20f else 0.50f
            val g = if (active) 0.90f else 0.56f
            val b = if (active) 0.62f else 0.68f
            val em = if (active) 0.30f else 0f
            val outRot = if (active && outRatio > 0f) outputShaftAngleDeg else -inRot * 0.45f

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, 0f, gz)
            Matrix.rotateM(modelMatrix, 0, inRot, 0f, 0f, 1f)
            drawMesh(inMesh, r, g, b, specular = 0.92f, shininess = 66f, emissive = em, highlight = hl, metalness = 0.9f)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, ox, oy, gz)
            Matrix.rotateM(modelMatrix, 0, outRot, 0f, 0f, 1f)
            drawMesh(outMesh, r, g, b, specular = 0.92f, shininess = 66f, emissive = em, highlight = hl, metalness = 0.9f)
        }

        drawPair(z1, g1InMesh, g1OutMesh, GearRatio.FIRST, GearRatio.FIRST.ratio)
        drawPair(z2, g2InMesh, g2OutMesh, GearRatio.SECOND, GearRatio.SECOND.ratio)
        drawPair(z3, g3InMesh, g3OutMesh, GearRatio.THIRD, GearRatio.THIRD.ratio)

        // Aluminum gearbox base plate & bearing mounts
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, ox * 0.5f, -1.58f, z2)
        Matrix.scaleM(modelMatrix, 0, 3.25f, 0.16f, 2.05f)
        drawMesh(unitBox, 0.24f, 0.30f, 0.42f, specular = 0.55f, metalness = 0.6f)
    }

    private fun drawPowerFlowArrows(pfIdx: Int, expPistonY: Float, expFlywheelZ: Float, expClutchZ: Float, expGearboxZ: Float) {
        val pulse = 0.78f + 0.24f * sin(powerFlowTime * 2f * PI.toFloat())
        val waypoints = arrayOf(
            floatArrayOf(0f, 3.65f + expPistonY * 0.5f, 0.65f, 180f),
            floatArrayOf(0.35f, 2.35f + expPistonY, 0.95f, 180f),
            floatArrayOf(0.45f, 1.15f, 0.75f, 155f),
            floatArrayOf(0f, -0.1f, -0.55f + expFlywheelZ * 0.3f, -90f),
            floatArrayOf(0f, 0.85f, EngineGeometry.FLYWHEEL_Z + expFlywheelZ, -90f),
            floatArrayOf(0f, 0.65f, smoothClutchZ + expClutchZ, -90f),
            floatArrayOf(EngineGeometry.OUTPUT_SHAFT_X, 0.65f, EngineGeometry.GEARBOX_CENTER_Z + expGearboxZ, -90f)
        )
        for ((i, wp) in waypoints.withIndex()) {
            val active = (i == pfIdx)
            val s = if (active) 1.40f * pulse else 0.78f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, wp[0], wp[1], wp[2])
            Matrix.rotateM(modelMatrix, 0, wp[3], 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            if (active) {
                drawMesh(coneArrow, 1.0f, 0.74f, 0.10f, emissive = 1.0f, highlight = 0.95f, metalness = 0.3f)
            } else {
                drawMesh(coneArrow, 0.98f, 0.62f, 0.18f, alpha = 0.45f, emissive = 0.38f, metalness = 0.3f)
            }
        }
    }

    private fun drawChamberEffects(expBarrelY: Float, expPistonY: Float, st: KinematicState, is4S: Boolean) {
        val topY = EngineGeometry.HEAD_DECK_Y + expBarrelY * 0.5f
        val botY = (st.pistonCrownY + expPistonY * 0.5f).coerceAtMost(topY - 0.12f)
        val midY = (topY + botY) * 0.5f
        val height = (topY - botY).coerceAtLeast(0.14f)

        var cr = 0f; var cg = 0f; var cb = 0f; var alpha = 0f; var em = 0f
        when {
            st.combustionIntensity > 0.04f -> {
                cr = 1.0f; cg = 0.40f + st.combustionIntensity * 0.40f; cb = 0.08f
                alpha = (st.combustionIntensity * 0.80f).coerceIn(0f, 0.82f)
                em = st.combustionIntensity * 1.25f
            }
            st.compressionIntensity > 0.05f -> {
                cr = 0.25f + st.compressionIntensity * 0.34f
                cg = 0.52f + st.compressionIntensity * 0.12f
                cb = 1.0f
                alpha = 0.20f + st.compressionIntensity * 0.48f
                em = st.compressionIntensity * 0.48f
            }
            st.intakeIntensity > 0.05f -> {
                cr = 0.16f; cg = 0.72f; cb = 1.0f
                alpha = st.intakeIntensity * 0.36f
                em = 0.30f
            }
            st.exhaustIntensity > 0.05f -> {
                cr = 0.58f; cg = 0.62f; cb = 0.68f
                alpha = st.exhaustIntensity * 0.44f
                em = 0.05f
            }
        }

        if (alpha > 0.02f) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, midY, 0f)
            Matrix.scaleM(modelMatrix, 0, EngineGeometry.BORE_RADIUS * 0.94f, height * 0.96f, EngineGeometry.BORE_RADIUS * 0.94f)
            drawMesh(unitCylinderY, cr, cg, cb, alpha = alpha, specular = 0.1f, emissive = em, metalness = 0f)
        }

        if (!is4S && st.crankcasePressure > 0.08f) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, 0.1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1.06f, 0.96f, 0.70f)
            drawMesh(unitCylinderZ, 0.18f, 0.78f, 1.0f, alpha = st.crankcasePressure * 0.28f, emissive = 0.34f, metalness = 0f)
        }
    }

    private fun drawSparkArc(expHeadY: Float, intensity: Float) {
        val sy = EngineGeometry.HEAD_DECK_Y - 0.10f + expHeadY
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, sy, 0f)
        val s = 0.22f + intensity * 0.34f
        Matrix.scaleM(modelMatrix, 0, s, s * 0.85f, s)
        drawMesh(unitSphere, 1.0f, 0.99f, 0.72f, alpha = intensity * 0.96f, emissive = 1.8f, metalness = 0f)

        for (i in 0 until 6) {
            val ang = sparkJitterSeed + i * 60f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, sy, 0f)
            Matrix.rotateM(modelMatrix, 0, ang, 0f, 0f, 1f)
            Matrix.translateM(modelMatrix, 0, 0.24f * intensity, 0f, 0.04f)
            Matrix.scaleM(modelMatrix, 0, 0.44f * intensity, 0.05f, 0.05f)
            drawMesh(unitBox, 0.72f, 0.96f, 1.0f, alpha = intensity, emissive = 2.0f, metalness = 0f)
        }
    }

    private fun updateParticles(dt: Float, type: EngineType, st: KinematicState) {
        val is4S = type == EngineType.FOUR_STROKE
        for ((idx, pt) in particles.withIndex()) {
            pt.life += dt * 1.48f
            if (pt.life >= pt.maxLife) {
                pt.life = 0f
                val jitterX = ((idx * 37) % 100) / 100f - 0.5f
                val jitterZ = ((idx * 61) % 100) / 100f - 0.5f
                when (pt.kind) {
                    0 -> if (is4S) {
                        pt.x = -2.15f; pt.y = EngineGeometry.HEAD_DECK_Y + 0.46f; pt.z = jitterZ * 0.24f
                        pt.vx = 2.35f; pt.vy = -1.35f; pt.vz = jitterZ * 0.4f
                    } else {
                        pt.x = -1.24f; pt.y = 1.95f; pt.z = 0.28f + jitterZ * 0.16f
                        pt.vx = 1.6f; pt.vy = 1.2f; pt.vz = jitterZ * 0.3f
                    }
                    1 -> if (is4S) {
                        pt.x = 0.36f + jitterX * 0.3f; pt.y = st.pistonCrownY + 0.35f; pt.z = jitterZ * 0.3f
                        pt.vx = 2.1f; pt.vy = 1.15f; pt.vz = jitterZ * 0.2f
                    } else {
                        pt.x = 0.92f; pt.y = 2.34f + jitterX * 0.15f; pt.z = jitterZ * 0.2f
                        pt.vx = 2.5f; pt.vy = 0.32f; pt.vz = jitterZ * 0.2f
                    }
                    2 -> {
                        pt.x = jitterX * 0.8f; pt.y = EngineGeometry.HEAD_DECK_Y - 0.25f; pt.z = jitterZ * 0.8f
                        pt.vx = jitterX * 0.5f; pt.vy = -1.9f; pt.vz = jitterZ * 0.5f
                    }
                    else -> {
                        pt.x = -2.1f; pt.y = 1.38f; pt.z = jitterZ * 0.2f
                        pt.vx = 1.85f; pt.vy = -0.55f; pt.vz = jitterZ * 0.35f
                    }
                }
            }
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.z += pt.vz * dt
        }
    }

    private fun drawParticles(expBarrelY: Float, expPistonY: Float) {
        val st = currentState
        val is4S = params.engineType == EngineType.FOUR_STROKE
        for (pt in particles) {
            val fade = (1f - pt.life).coerceIn(0f, 1f)
            when (pt.kind) {
                0 -> if (st.intakeIntensity > 0.08f) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pt.x, pt.y + expBarrelY * 0.3f, pt.z)
                    val s = 0.085f + fade * 0.085f
                    Matrix.scaleM(modelMatrix, 0, s, s, s)
                    drawMesh(unitSphere, 0.20f, 0.82f, 1.0f, alpha = fade * st.intakeIntensity * 0.88f, emissive = 0.55f, metalness = 0f)
                }
                1 -> if (st.exhaustIntensity > 0.08f) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pt.x, pt.y + expBarrelY * 0.3f, pt.z)
                    val s = 0.12f + pt.life * 0.15f
                    Matrix.scaleM(modelMatrix, 0, s, s, s)
                    drawMesh(unitSphere, 0.68f, 0.72f, 0.78f, alpha = fade * st.exhaustIntensity * 0.75f, metalness = 0f)
                }
                2 -> if (st.combustionIntensity > 0.12f) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pt.x, pt.y + expPistonY * 0.3f, pt.z)
                    val s = 0.15f + fade * 0.19f
                    Matrix.scaleM(modelMatrix, 0, s, s, s)
                    drawMesh(unitSphere, 1.0f, 0.54f, 0.08f, alpha = fade * st.combustionIntensity * 0.94f, emissive = 1.3f, metalness = 0f)
                }
                else -> if (!is4S && st.twoStrokeInletOpen > 0.08f) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pt.x, pt.y + expBarrelY * 0.2f, pt.z)
                    val s = 0.085f + fade * 0.075f
                    Matrix.scaleM(modelMatrix, 0, s, s, s)
                    drawMesh(unitSphere, 0.24f, 0.88f, 1.0f, alpha = fade * st.twoStrokeInletOpen * 0.8f, emissive = 0.45f, metalness = 0f)
                }
            }
        }
    }
}
