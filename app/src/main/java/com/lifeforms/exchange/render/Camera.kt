package com.lifeforms.exchange.render

import android.opengl.Matrix
import com.lifeforms.exchange.sim.Terrain
import kotlin.math.*

class OrbitCamera {
    @Volatile var goalYaw = 0.6f
    @Volatile var goalPitch = 0.62f
    @Volatile var goalDist = 30f
    @Volatile var goalTx = 0f
    @Volatile var goalTy = 0.5f
    @Volatile var goalTz = 0f
    var yaw = 0.6f; var pitch = 0.62f; var dist = 30f; var tx = 0f; var ty = 0.5f; var tz = 0f
    val eye = FloatArray(3)
    val view = FloatArray(16); val proj = FloatArray(16); val vp = FloatArray(16); val invVp = FloatArray(16)

    fun rotate(dx: Float, dy: Float) { goalYaw -= dx * 0.006f; goalPitch = (goalPitch + dy * 0.005f).coerceIn(0.12f, 1.45f) }
    fun zoom(f: Float) { goalDist = (goalDist / f.coerceIn(0.5f, 2f)).coerceIn(5f, 70f) }
    fun pan(dx: Float, dy: Float) {
        val s = goalDist * 0.0016f
        val rx = cos(yaw); val rz = -sin(yaw); val fx = -sin(yaw); val fz = -cos(yaw)
        var nx = goalTx - rx * dx * s + fx * dy * s; var nz = goalTz - rz * dx * s + fz * dy * s
        val r = sqrt(nx * nx + nz * nz); val lim = Terrain.RADIUS * 0.8f
        if (r > lim) { nx *= lim / r; nz *= lim / r }
        goalTx = nx; goalTz = nz
    }

    fun update(dt: Float, aspect: Float) {
        val k = 1f - exp(-dt * 10f)
        yaw += (goalYaw - yaw) * k; pitch += (goalPitch - pitch) * k; dist += (goalDist - dist) * k
        tx += (goalTx - tx) * k; ty += (goalTy - ty) * k; tz += (goalTz - tz) * k
        eye[0] = tx + dist * cos(pitch) * sin(yaw); eye[1] = ty + dist * sin(pitch); eye[2] = tz + dist * cos(pitch) * cos(yaw)
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], tx, ty, tz, 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, 45f, aspect, 0.3f, 220f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        Matrix.invertM(invVp, 0, vp, 0)
    }

    /** World-space ray through a screen point (origin, direction). */
    fun ray(sx: Float, sy: Float, w: Int, h: Int, out: FloatArray) {
        val nx = sx / w * 2f - 1f; val ny = 1f - sy / h * 2f
        val a = FloatArray(4); val b = FloatArray(4)
        Matrix.multiplyMV(a, 0, invVp, 0, floatArrayOf(nx, ny, -1f, 1f), 0)
        Matrix.multiplyMV(b, 0, invVp, 0, floatArrayOf(nx, ny, 1f, 1f), 0)
        for (i in 0..2) { a[i] /= a[3]; b[i] /= b[3] }
        var dx = b[0] - a[0]; var dy = b[1] - a[1]; var dz = b[2] - a[2]
        val l = sqrt(dx * dx + dy * dy + dz * dz); dx /= l; dy /= l; dz /= l
        out[0] = a[0]; out[1] = a[1]; out[2] = a[2]; out[3] = dx; out[4] = dy; out[5] = dz
    }
}

class Frustum {
    private val p = FloatArray(24)
    fun update(m: FloatArray) {
        fun set(i: Int, a: Float, b: Float, c: Float, d: Float) {
            val l = sqrt(a * a + b * b + c * c)
            p[i * 4] = a / l; p[i * 4 + 1] = b / l; p[i * 4 + 2] = c / l; p[i * 4 + 3] = d / l
        }
        set(0, m[3] + m[0], m[7] + m[4], m[11] + m[8], m[15] + m[12])
        set(1, m[3] - m[0], m[7] - m[4], m[11] - m[8], m[15] - m[12])
        set(2, m[3] + m[1], m[7] + m[5], m[11] + m[9], m[15] + m[13])
        set(3, m[3] - m[1], m[7] - m[5], m[11] - m[9], m[15] - m[13])
        set(4, m[3] + m[2], m[7] + m[6], m[11] + m[10], m[15] + m[14])
        set(5, m[3] - m[2], m[7] - m[6], m[11] - m[10], m[15] - m[14])
    }
    fun visible(x: Float, y: Float, z: Float, r: Float): Boolean {
        for (i in 0 until 6) if (p[i * 4] * x + p[i * 4 + 1] * y + p[i * 4 + 2] * z + p[i * 4 + 3] < -r) return false
        return true
    }
}
