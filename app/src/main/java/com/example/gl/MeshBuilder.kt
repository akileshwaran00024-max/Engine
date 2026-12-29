package com.example.gl

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight interleaved vertex mesh: [px, py, pz, nx, ny, nz] per vertex.
 */
class GlMesh(data: FloatArray) {
    val vertexCount: Int = data.size / 6
    private val buffer: FloatBuffer = ByteBuffer
        .allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(data)
            position(0)
        }

    fun draw(posLoc: Int, normLoc: Int, mode: Int = GLES20.GL_TRIANGLES) {
        val stride = 6 * 4
        buffer.position(0)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, stride, buffer)
        GLES20.glEnableVertexAttribArray(posLoc)

        buffer.position(3)
        GLES20.glVertexAttribPointer(normLoc, 3, GLES20.GL_FLOAT, false, stride, buffer)
        GLES20.glEnableVertexAttribArray(normLoc)

        GLES20.glDrawArrays(mode, 0, vertexCount)
    }
}

class MeshBuilder {
    private val floats = ArrayList<Float>(1024)

    private fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
        floats.add(x); floats.add(y); floats.add(z)
        floats.add(nx); floats.add(ny); floats.add(nz)
    }

    private fun tri(
        x1: Float, y1: Float, z1: Float, n1x: Float, n1y: Float, n1z: Float,
        x2: Float, y2: Float, z2: Float, n2x: Float, n2y: Float, n2z: Float,
        x3: Float, y3: Float, z3: Float, n3x: Float, n3y: Float, n3z: Float
    ) {
        v(x1, y1, z1, n1x, n1y, n1z)
        v(x2, y2, z2, n2x, n2y, n2z)
        v(x3, y3, z3, n3x, n3y, n3z)
    }

    private fun quad(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        x4: Float, y4: Float, z4: Float,
        nx: Float, ny: Float, nz: Float
    ) {
        tri(x1, y1, z1, nx, ny, nz, x2, y2, z2, nx, ny, nz, x3, y3, z3, nx, ny, nz)
        tri(x1, y1, z1, nx, ny, nz, x3, y3, z3, nx, ny, nz, x4, y4, z4, nx, ny, nz)
    }

    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float): MeshBuilder {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz
        // +Z front
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f)
        // -Z back
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f)
        // +X right
        quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f)
        // -X left
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f)
        // +Y top
        quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f)
        // -Y bottom
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f)
        return this
    }

    /** Cylinder centered at origin aligned along Y axis */
    fun addCylinderY(
        radiusBottom: Float,
        radiusTop: Float,
        height: Float,
        segments: Int = 28,
        capTop: Boolean = true,
        capBottom: Boolean = true,
        cy: Float = 0f
    ): MeshBuilder {
        val y0 = cy - height * 0.5f
        val y1 = cy + height * 0.5f
        val slope = (radiusBottom - radiusTop) / height
        val nLen = sqrt(1f + slope * slope)

        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            val x0b = radiusBottom * c0; val z0b = radiusBottom * s0
            val x1b = radiusBottom * c1; val z1b = radiusBottom * s1
            val x0t = radiusTop * c0; val z0t = radiusTop * s0
            val x1t = radiusTop * c1; val z1t = radiusTop * s1

            val n0x = c0 / nLen; val n0z = s0 / nLen
            val n1x = c1 / nLen; val n1z = s1 / nLen
            val ny = slope / nLen

            tri(x0b, y0, z0b, n0x, ny, n0z, x1b, y0, z1b, n1x, ny, n1z, x1t, y1, z1t, n1x, ny, n1z)
            tri(x0b, y0, z0b, n0x, ny, n0z, x1t, y1, z1t, n1x, ny, n1z, x0t, y1, z0t, n0x, ny, n0z)

            if (capTop && radiusTop > 0.001f) {
                tri(0f, y1, 0f, 0f, 1f, 0f, x1t, y1, z1t, 0f, 1f, 0f, x0t, y1, z0t, 0f, 1f, 0f)
            }
            if (capBottom && radiusBottom > 0.001f) {
                tri(0f, y0, 0f, 0f, -1f, 0f, x0b, y0, z0b, 0f, -1f, 0f, x1b, y0, z1b, 0f, -1f, 0f)
            }
        }
        return this
    }

    /** Cylinder centered at origin aligned along Z axis */
    fun addCylinderZ(
        radius: Float,
        length: Float,
        segments: Int = 24,
        cz: Float = 0f,
        cx: Float = 0f,
        cy: Float = 0f
    ): MeshBuilder {
        val z0 = cz - length * 0.5f
        val z1 = cz + length * 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val x0 = cx + radius * c0; val y0 = cy + radius * s0
            val x1 = cx + radius * c1; val y1 = cy + radius * s1

            tri(x0, y0, z0, c0, s0, 0f, x1, y1, z0, c1, s1, 0f, x1, y1, z1, c1, s1, 0f)
            tri(x0, y0, z0, c0, s0, 0f, x1, y1, z1, c1, s1, 0f, x0, y0, z1, c0, s0, 0f)

            tri(cx, cy, z1, 0f, 0f, 1f, x0, y0, z1, 0f, 0f, 1f, x1, y1, z1, 0f, 0f, 1f)
            tri(cx, cy, z0, 0f, 0f, -1f, x1, y1, z0, 0f, 0f, -1f, x0, y0, z0, 0f, 0f, -1f)
        }
        return this
    }

    /** Cylinder centered at origin aligned along X axis (e.g. side port pipes!) */
    fun addCylinderX(
        radius: Float,
        length: Float,
        segments: Int = 20,
        cx: Float = 0f,
        cy: Float = 0f,
        cz: Float = 0f
    ): MeshBuilder {
        val x0 = cx - length * 0.5f
        val x1 = cx + length * 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val y0 = cy + radius * c0; val z0 = cz + radius * s0
            val y1 = cy + radius * c1; val z1 = cz + radius * s1

            tri(x0, y0, z0, 0f, c0, s0, x1, y0, z0, 0f, c0, s0, x1, y1, z1, 0f, c1, s1)
            tri(x0, y0, z0, 0f, c0, s0, x1, y1, z1, 0f, c1, s1, x0, y1, z1, 0f, c1, s1)
            tri(x1, cy, cz, 1f, 0f, 0f, x1, y0, z0, 1f, 0f, 0f, x1, y1, z1, 1f, 0f, 0f)
            tri(x0, cy, cz, -1f, 0f, 0f, x0, y1, z1, -1f, 0f, 0f, x0, y0, z0, -1f, 0f, 0f)
        }
        return this
    }

    /**
     * Thick-walled arc cylinder shell along Y axis — perfect for cutaway cylinder barrels
     * so learners see real machined wall thickness!
     */
    fun addArcTubeY(
        innerR: Float,
        outerR: Float,
        height: Float,
        startAngleDeg: Float,
        sweepAngleDeg: Float,
        segments: Int = 32,
        cy: Float = 0f,
        includeCaps: Boolean = true
    ): MeshBuilder {
        val y0 = cy - height * 0.5f
        val y1 = cy + height * 0.5f
        val startRad = (startAngleDeg * PI / 180.0).toFloat()
        val sweepRad = (sweepAngleDeg * PI / 180.0).toFloat()

        for (i in 0 until segments) {
            val a0 = startRad + sweepRad * (i.toFloat() / segments)
            val a1 = startRad + sweepRad * ((i + 1).toFloat() / segments)
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            // Outer wall
            tri(outerR * c0, y0, outerR * s0, c0, 0f, s0, outerR * c1, y0, outerR * s1, c1, 0f, s1, outerR * c1, y1, outerR * s1, c1, 0f, s1)
            tri(outerR * c0, y0, outerR * s0, c0, 0f, s0, outerR * c1, y1, outerR * s1, c1, 0f, s1, outerR * c0, y1, outerR * s0, c0, 0f, s0)
            // Inner wall (normals inward)
            tri(innerR * c1, y0, innerR * s1, -c1, 0f, -s1, innerR * c0, y0, innerR * s0, -c0, 0f, -s0, innerR * c0, y1, innerR * s0, -c0, 0f, -s0)
            tri(innerR * c1, y0, innerR * s1, -c1, 0f, -s1, innerR * c0, y1, innerR * s0, -c0, 0f, -s0, innerR * c1, y1, innerR * s1, -c1, 0f, -s1)
            // Top rim
            tri(innerR * c0, y1, innerR * s0, 0f, 1f, 0f, outerR * c0, y1, outerR * s0, 0f, 1f, 0f, outerR * c1, y1, outerR * s1, 0f, 1f, 0f)
            tri(innerR * c0, y1, innerR * s0, 0f, 1f, 0f, outerR * c1, y1, outerR * s1, 0f, 1f, 0f, innerR * c1, y1, innerR * s1, 0f, 1f, 0f)
            // Bottom rim
            tri(outerR * c0, y0, outerR * s0, 0f, -1f, 0f, innerR * c0, y0, innerR * s0, 0f, -1f, 0f, innerR * c1, y0, innerR * s1, 0f, -1f, 0f)
            tri(outerR * c0, y0, outerR * s0, 0f, -1f, 0f, innerR * c1, y0, innerR * s1, 0f, -1f, 0f, outerR * c1, y0, outerR * s1, 0f, -1f, 0f)
        }

        if (includeCaps && kotlin.math.abs(sweepAngleDeg) < 359f) {
            addArcEndCapsY(innerR, outerR, height, startAngleDeg, sweepAngleDeg, cy)
        }
        return this
    }

    /** Standalone cutaway cross-section faces so barrel cut edges can be painted crisp engineering red */
    fun addArcEndCapsY(
        innerR: Float,
        outerR: Float,
        height: Float,
        startAngleDeg: Float,
        sweepAngleDeg: Float,
        cy: Float = 0f
    ): MeshBuilder {
        val y0 = cy - height * 0.5f
        val y1 = cy + height * 0.5f
        val startRad = (startAngleDeg * PI / 180.0).toFloat()
        val sweepRad = (sweepAngleDeg * PI / 180.0).toFloat()
        val cs = cos(startRad); val ss = sin(startRad)
        quad(
            innerR * cs, y0, innerR * ss,
            outerR * cs, y0, outerR * ss,
            outerR * cs, y1, outerR * ss,
            innerR * cs, y1, innerR * ss,
            ss, 0f, -cs
        )
        val ce = cos(startRad + sweepRad); val se = sin(startRad + sweepRad)
        quad(
            outerR * ce, y0, outerR * se,
            innerR * ce, y0, innerR * se,
            innerR * ce, y1, innerR * se,
            outerR * ce, y1, outerR * se,
            -se, 0f, ce
        )
        return this
    }

    /** Horizontal ring/torus around Y axis (for piston rings) */
    fun addTorusY(majorR: Float, minorR: Float, majorSegs: Int = 32, minorSegs: Int = 10, cy: Float = 0f): MeshBuilder {
        for (i in 0 until majorSegs) {
            val u0 = (i.toFloat() / majorSegs) * (2f * PI.toFloat())
            val u1 = ((i + 1).toFloat() / majorSegs) * (2f * PI.toFloat())
            val cu0 = cos(u0); val su0 = sin(u0)
            val cu1 = cos(u1); val su1 = sin(u1)

            for (j in 0 until minorSegs) {
                val v0 = (j.toFloat() / minorSegs) * (2f * PI.toFloat())
                val v1 = ((j + 1).toFloat() / minorSegs) * (2f * PI.toFloat())
                val cv0 = cos(v0); val sv0 = sin(v0)
                val cv1 = cos(v1); val sv1 = sin(v1)

                fun pt(cu: Float, su: Float, cv: Float, sv: Float) = floatArrayOf(
                    (majorR + minorR * cv) * cu,
                    cy + minorR * sv,
                    (majorR + minorR * cv) * su,
                    cv * cu, sv, cv * su
                )

                val p00 = pt(cu0, su0, cv0, sv0)
                val p10 = pt(cu1, su1, cv0, sv0)
                val p11 = pt(cu1, su1, cv1, sv1)
                val p01 = pt(cu0, su0, cv1, sv1)

                tri(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5],
                    p10[0], p10[1], p10[2], p10[3], p10[4], p10[5],
                    p11[0], p11[1], p11[2], p11[3], p11[4], p11[5])
                tri(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5],
                    p11[0], p11[1], p11[2], p11[3], p11[4], p11[5],
                    p01[0], p01[1], p01[2], p01[3], p01[4], p01[5])
            }
        }
        return this
    }

    /** 3D toothed spur gear aligned on Z axis */
    fun addSpurGearZ(
        pitchRadius: Float,
        thickness: Float,
        teeth: Int,
        toothHeight: Float = 0.11f,
        hubRadius: Float = pitchRadius * 0.34f
    ): MeshBuilder {
        val rootR = (pitchRadius - toothHeight * 0.55f).coerceAtLeast(0.08f)
        val tipR = pitchRadius + toothHeight * 0.5f
        addCylinderZ(rootR, thickness, segments = (teeth * 2).coerceAtLeast(18))
        if (hubRadius > 0.04f) {
            addCylinderZ(hubRadius, thickness * 1.45f, segments = 16)
        }
        // Add crisp teeth radiating around Z
        val toothWidth = ((2f * PI.toFloat() * pitchRadius) / teeth) * 0.44f
        val z0 = -thickness * 0.5f
        val z1 = thickness * 0.5f
        for (i in 0 until teeth) {
            val a = (i.toFloat() / teeth) * (2f * PI.toFloat())
            val ca = cos(a); val sa = sin(a)
            val tx = -sa * toothWidth * 0.5f
            val ty = ca * toothWidth * 0.5f
            val tipTx = tx * 0.72f
            val tipTy = ty * 0.72f

            val xA = rootR * ca - tx; val yA = rootR * sa - ty
            val xB = rootR * ca + tx; val yB = rootR * sa + ty
            val xC = tipR * ca + tipTx; val yC = tipR * sa + tipTy
            val xD = tipR * ca - tipTx; val yD = tipR * sa - tipTy

            // Front & back faces
            quad(xA, yA, z1, xB, yB, z1, xC, yC, z1, xD, yD, z1, 0f, 0f, 1f)
            quad(xB, yB, z0, xA, yA, z0, xD, yD, z0, xC, yC, z0, 0f, 0f, -1f)
            // Outer tip
            quad(xD, yD, z1, xC, yC, z1, xC, yC, z0, xD, yD, z0, ca, sa, 0f)
            // Sides
            quad(xB, yB, z1, xB, yB, z0, xC, yC, z0, xC, yC, z1, -sa, ca, 0f)
            quad(xA, yA, z0, xA, yA, z1, xD, yD, z1, xD, yD, z0, sa, -ca, 0f)
        }
        return this
    }

    /** Coiled helical valve spring along Y axis (unit height 1.0, scaled dynamically!) */
    fun addHelicalSpringY(coilR: Float, wireR: Float, turns: Float = 4.5f, steps: Int = 56, tubeSegs: Int = 6): MeshBuilder {
        val prev = Array(tubeSegs) { FloatArray(6) }
        val curr = Array(tubeSegs) { FloatArray(6) }
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val angle = t * turns * 2f * PI.toFloat()
            val cx = coilR * cos(angle)
            val cz = coilR * sin(angle)
            val cy = t // 0..1

            // Radial outward vector
            val rx = cos(angle); val rz = sin(angle)
            for (j in 0 until tubeSegs) {
                val phi = (j.toFloat() / tubeSegs) * 2f * PI.toFloat()
                val cp = cos(phi); val sp = sin(phi)
                val nx = rx * cp
                val ny = sp
                val nz = rz * cp
                curr[j][0] = cx + wireR * nx
                curr[j][1] = cy + wireR * ny
                curr[j][2] = cz + wireR * nz
                curr[j][3] = nx
                curr[j][4] = ny
                curr[j][5] = nz
            }
            if (i > 0) {
                for (j in 0 until tubeSegs) {
                    val jn = (j + 1) % tubeSegs
                    val a = prev[j]; val b = prev[jn]; val c = curr[jn]; val d = curr[j]
                    tri(a[0], a[1], a[2], a[3], a[4], a[5],
                        b[0], b[1], b[2], b[3], b[4], b[5],
                        c[0], c[1], c[2], c[3], c[4], c[5])
                    tri(a[0], a[1], a[2], a[3], a[4], a[5],
                        c[0], c[1], c[2], c[3], c[4], c[5],
                        d[0], d[1], d[2], d[3], d[4], d[5])
                }
            }
            for (j in 0 until tubeSegs) {
                System.arraycopy(curr[j], 0, prev[j], 0, 6)
            }
        }
        return this
    }

    /** UV Sphere centered at origin (for spark glow, particles, flame bubbles) */
    fun addSphere(radius: Float, stacks: Int = 8, slices: Int = 12): MeshBuilder {
        for (i in 0 until stacks) {
            val v0 = -PI.toFloat() * 0.5f + PI.toFloat() * i / stacks
            val v1 = -PI.toFloat() * 0.5f + PI.toFloat() * (i + 1) / stacks
            val cv0 = cos(v0); val sv0 = sin(v0)
            val cv1 = cos(v1); val sv1 = sin(v1)
            for (j in 0 until slices) {
                val u0 = 2f * PI.toFloat() * j / slices
                val u1 = 2f * PI.toFloat() * (j + 1) / slices
                val cu0 = cos(u0); val su0 = sin(u0)
                val cu1 = cos(u1); val su1 = sin(u1)

                val x00 = cv0 * cu0; val y00 = sv0; val z00 = cv0 * su0
                val x10 = cv0 * cu1; val y10 = sv0; val z10 = cv0 * su1
                val x11 = cv1 * cu1; val y11 = sv1; val z11 = cv1 * su1
                val x01 = cv1 * cu0; val y01 = sv1; val z01 = cv1 * su0

                tri(x00 * radius, y00 * radius, z00 * radius, x00, y00, z00,
                    x10 * radius, y10 * radius, z10 * radius, x10, y10, z10,
                    x11 * radius, y11 * radius, z11 * radius, x11, y11, z11)
                tri(x00 * radius, y00 * radius, z00 * radius, x00, y00, z00,
                    x11 * radius, y11 * radius, z11 * radius, x11, y11, z11,
                    x01 * radius, y01 * radius, z01 * radius, x01, y01, z01)
            }
        }
        return this
    }

    /** 3D Cone pointing toward +Y (for power-flow directional arrows) */
    fun addConeY(radius: Float, height: Float, segments: Int = 14, baseY: Float = 0f): MeshBuilder {
        val tipY = baseY + height
        val nLen = sqrt(radius * radius + height * height)
        val nr = height / nLen
        val ny = radius / nLen
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val x0 = radius * c0; val z0 = radius * s0
            val x1 = radius * c1; val z1 = radius * s1
            tri(x0, baseY, z0, nr * c0, ny, nr * s0,
                x1, baseY, z1, nr * c1, ny, nr * s1,
                0f, tipY, 0f, nr * (c0 + c1) * 0.5f, ny, nr * (s0 + s1) * 0.5f)
            tri(0f, baseY, 0f, 0f, -1f, 0f, x1, baseY, z1, 0f, -1f, 0f, x0, baseY, z0, 0f, -1f, 0f)
        }
        return this
    }

    /** Egg-shaped cam lobe extruded along Z */
    fun addCamLobeZ(baseR: Float, lobeExtra: Float, thickness: Float, segments: Int = 28): MeshBuilder {
        val z0 = -thickness * 0.5f
        val z1 = thickness * 0.5f
        fun rad(a: Float): Float {
            // Point lobe toward +Y (pi/2)
            val bump = (sin(a).coerceAtLeast(0f)).let { it * it * it }
            return baseR + lobeExtra * bump
        }
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val r0 = rad(a0); val r1 = rad(a1)
            val x0 = r0 * cos(a0); val y0 = r0 * sin(a0)
            val x1 = r1 * cos(a1); val y1 = r1 * sin(a1)
            val dx = x1 - x0; val dy = y1 - y0
            val nLen = sqrt(dx * dx + dy * dy).coerceAtLeast(0.0001f)
            val nx = dy / nLen; val ny = -dx / nLen

            quad(x0, y0, z0, x1, y1, z0, x1, y1, z1, x0, y0, z1, nx, ny, 0f)
            tri(0f, 0f, z1, 0f, 0f, 1f, x0, y0, z1, 0f, 0f, 1f, x1, y1, z1, 0f, 0f, 1f)
            tri(0f, 0f, z0, 0f, 0f, -1f, x1, y1, z0, 0f, 0f, -1f, x0, y0, z0, 0f, 0f, -1f)
        }
        return this
    }

    /** Heavy half-moon crankshaft counterweight web extruded along Z */
    fun addCrankWebZ(thickness: Float, topR: Float = 0.28f, botR: Float = 1.02f, topY: Float = 0.72f): MeshBuilder {
        val z0 = -thickness * 0.5f
        val z1 = thickness * 0.5f
        // Upper arm from (0,0) to crankpin at (0, topY)
        addBox(0f, topY * 0.5f, 0f, topR * 1.9f, topY, thickness)
        addCylinderZ(topR, thickness, segments = 18, cy = topY)
        // Lower fan counterweight opposing the crankpin (-Y side)
        val segs = 16
        val startA = (PI * 1.05).toFloat()
        val endA = (PI * 1.95).toFloat()
        for (i in 0 until segs) {
            val a0 = startA + (endA - startA) * (i.toFloat() / segs)
            val a1 = startA + (endA - startA) * ((i + 1).toFloat() / segs)
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val x0 = botR * c0; val y0 = botR * s0
            val x1 = botR * c1; val y1 = botR * s1
            quad(x0, y0, z0, x1, y1, z0, x1, y1, z1, x0, y0, z1, c0, s0, 0f)
            tri(0f, 0f, z1, 0f, 0f, 1f, x0, y0, z1, 0f, 0f, 1f, x1, y1, z1, 0f, 0f, 1f)
            tri(0f, 0f, z0, 0f, 0f, -1f, x1, y1, z0, 0f, 0f, -1f, x0, y0, z0, 0f, 0f, -1f)
        }
        return this
    }

    fun build(): GlMesh = GlMesh(floats.toFloatArray())
}
