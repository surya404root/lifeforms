package com.lifeforms.exchange.sim

import com.lifeforms.exchange.species.*
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/** Transparent, rule-based ecology. Used by the simulation, the lab and the creator. */
object Rules {
    const val DT = 0.1f
    const val MAX_POP = 96
    const val MUTATION = 0.045f

    fun prefTempC(t: Float) = -15f + t * 60f
    fun tolDeg(t: Float) = 4f + t * 20f
    fun speedUnits(speed: Float, m: Movement) = (0.7f + 2.3f * speed) * m.speedFactor
    fun lifespan(hard: Float) = 420f + 520f * hard
    fun maturity(growth: Float, hard: Float) = 45f - 28f * growth + 22f * hard
    fun stress(g: FloatArray, temp: Float) = max(0f, abs(temp - prefTempC(g[G.TEMP])) - tolDeg(g[G.TOL])) / 10f

    fun drain(g: FloatArray, stress: Float, water: Float, moving: Boolean): Float {
        var d = 0.010f + 0.020f * g[G.ENERGY] + 0.006f * g[G.GROWTH] + 0.004f * g[G.TOL]
        if (moving) d += 0.004f + 0.020f * g[G.SPEED]
        d += 0.035f * stress
        d += g[G.WATER] * 0.06f * max(0f, 0.5f - water)
        d -= 0.006f * g[G.HARD]
        return max(0.004f, d)
    }

    fun intake(g: FloatArray, water: Float) = (0.7f + 0.6f * g[G.ENERGY] + 0.25f * g[G.WATER] * (water - 0.4f)).coerceIn(0.3f, 1.6f)

    /** 0..1 estimate of how comfortable a genome is in a biome's average conditions. */
    fun comfort(genome: Genome, biome: Biome): Float {
        val g = genome.toArray()
        val s = stress(g, biome.baseTemp)
        val thirst = max(0f, g[G.WATER] - biome.humidity * 1.2f)
        return (exp(-s * 1.4f) * (1f - 0.5f * thirst)).coerceIn(0f, 1f)
    }
}
