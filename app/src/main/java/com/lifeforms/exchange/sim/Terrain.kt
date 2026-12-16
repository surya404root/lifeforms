package com.lifeforms.exchange.sim

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/** Deterministic procedural island terrain. Pure functions of (seed, biome). */
class Terrain(val seed: Long, val biome: Biome) {
    companion object {
        const val RADIUS = 20f
        const val GRID = 24
        const val CELL = 2f * RADIUS / GRID
        fun cellCenter(i: Int): Float = -RADIUS + (i + 0.5f) * CELL
        fun cellOf(v: Float): Int = ((v + RADIUS) / CELL).toInt().coerceIn(0, GRID - 1)
    }

    val seaY: Float = biome.seaY
    private val s0 = (seed xor (seed ushr 32)).toInt()
    private val ox = (s0 and 0xFFFF) / 97f
    private val oz = ((s0 ushr 16) and 0xFFFF) / 89f
    private val s1 = s0 * 31 + 7
    private val s2 = s0 * 131 + 11

    private fun hash(ix: Int, iz: Int, s: Int): Float {
        var h = ix * 374761393 + iz * 668265263 + s * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    private fun vnoise(x: Float, z: Float, s: Int): Float {
        val ix = floor(x).toInt(); val iz = floor(z).toInt()
        val fx = x - ix; val fz = z - iz
        val ux = fx * fx * (3f - 2f * fx); val uz = fz * fz * (3f - 2f * fz)
        val a = hash(ix, iz, s); val b = hash(ix + 1, iz, s)
        val c = hash(ix, iz + 1, s); val d = hash(ix + 1, iz + 1, s)
        return a + (b - a) * ux + (c - a) * uz + (a - b - c + d) * ux * uz
    }

    private fun fbm(x: Float, z: Float, s: Int): Float {
        var amp = 0.5f; var f = 1f; var sum = 0f; var tot = 0f
        for (o in 0 until 4) {
            sum += vnoise(x * f, z * f, s + o * 17) * amp
            tot += amp; amp *= 0.5f; f *= 2.03f
        }
        return sum / tot
    }

    fun height(x: Float, z: Float): Float {
        val d = sqrt(x * x + z * z) / RADIUS
        val n = fbm(x * 0.10f + ox, z * 0.10f + oz, s1)
        val ridge = abs(fbm(x * 0.045f + oz, z * 0.045f + ox, s2) - 0.5f) * 2f
        var h = (n - 0.5f) * 2f * biome.relief * 3.0f + (1f - ridge) * biome.relief * 0.8f
        h += 0.9f * (1f - d * d)
        h -= smooth(0.80f, 1.0f, d) * 2.2f
        return h
    }

    /** Low-frequency patchiness used for colouring and fertility. */
    fun patch(x: Float, z: Float): Float = vnoise(x * 0.27f + oz, z * 0.27f + ox, s2 + 5)

    /** Static fertility 0..1 (0 under water or near the rim). */
    fun fertility(x: Float, z: Float): Float {
        val r = sqrt(x * x + z * z) / RADIUS
        if (r > 0.93f) return 0f
        val rel = height(x, z) - seaY
        if (rel < 0.12f) return 0f
        val moist = (1f - rel / 3.8f).coerceIn(0.08f, 1f)
        return (moist * (0.55f + 0.45f * patch(x, z)) * biome.flora * 1.1f).coerceIn(0f, 1f)
    }
}
