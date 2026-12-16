package com.lifeforms.exchange.render

import com.lifeforms.exchange.sim.*
import kotlin.math.*

/** Time-of-day and weather driven lighting and sky colours (all linear RGB). */
class Atmosphere {
    val horizon = FloatArray(3); val zenith = FloatArray(3); val sunDir = FloatArray(3); val keyDir = FloatArray(3)
    val keyCol = FloatArray(3); val skyAmb = FloatArray(3); val gndAmb = FloatArray(3); val fogCol = FloatArray(3)
    val sunCol = FloatArray(3); val cloudTint = FloatArray(3); val shallow = FloatArray(3); val deep = FloatArray(3)
    var night = 0f; var fog = 0.012f; var cloud = 0.25f; var exposure = 1f; var elev = 1f
    private val tmp = FloatArray(3)

    private fun mix(o: FloatArray, a: FloatArray, b: FloatArray, t: Float) { for (i in 0..2) o[i] = a[i] + (b[i] - a[i]) * t }

    fun update(day: Float, biome: Biome, cloudAmt: Float, rain: Float) {
        val a = TWO_PI * (day - 0.25f)
        val e = sin(a)
        elev = e
        var sx = cos(a) * 0.9f; var sy = e; var sz = 0.4f
        val l = sqrt(sx * sx + sy * sy + sz * sz); sx /= l; sy /= l; sz /= l
        sunDir[0] = sx; sunDir[1] = sy; sunDir[2] = sz
        val dayK = smooth(-0.08f, 0.25f, e)
        val duskK = (1f - smooth(0.0f, 0.4f, abs(e))) * 0.85f
        val hDay = FloatArray(3); val zDay = FloatArray(3)
        srgbToLinear(biome.horizon, hDay); srgbToLinear(biome.zenith, zDay)
        val hNight = floatArrayOf(0.004f, 0.006f, 0.02f); val zNight = floatArrayOf(0.001f, 0.002f, 0.008f)
        val hDusk = floatArrayOf(0.9f, 0.32f, 0.12f); val zDusk = floatArrayOf(0.12f, 0.1f, 0.25f)
        mix(horizon, hNight, hDay, dayK); mix(zenith, zNight, zDay, dayK)
        mix(tmp, horizon, hDusk, duskK); tmp.copyInto(horizon)
        mix(tmp, zenith, zDusk, duskK * 0.6f); tmp.copyInto(zenith)
        val gray = floatArrayOf(0.35f, 0.38f, 0.42f)
        val over = (cloudAmt * 0.5f + rain * 0.3f)
        val g2 = floatArrayOf(gray[0] * (0.2f + 0.8f * dayK), gray[1] * (0.2f + 0.8f * dayK), gray[2] * (0.2f + 0.8f * dayK))
        mix(tmp, horizon, g2, over); tmp.copyInto(horizon)
        mix(tmp, zenith, g2, over * 0.8f); tmp.copyInto(zenith)
        val warm = floatArrayOf(1.0f, 0.5f, 0.25f); val white = floatArrayOf(1.0f, 0.95f, 0.86f)
        mix(sunCol, warm, white, smooth(0f, 0.5f, e))
        for (i in 0..2) sunCol[i] *= 3.0f * smooth(0f, 0.15f, e)
        night = 1f - smooth(-0.15f, 0.05f, e)
        if (e >= 0f) {
            keyDir.indices.forEach { keyDir[it] = sunDir[it] }
            for (i in 0..2) keyCol[i] = sunCol[i] * (1f - over * 0.75f)
        } else {
            for (i in 0..2) keyDir[i] = -sunDir[i]
            val m = smooth(0f, 0.25f, -e) * 0.35f
            keyCol[0] = 0.4f * m; keyCol[1] = 0.55f * m; keyCol[2] = 0.9f * m
        }
        for (i in 0..2) { skyAmb[i] = horizon[i] * 0.55f + zenith[i] * 0.45f + 0.012f; gndAmb[i] = horizon[i] * 0.22f + 0.006f }
        horizon.copyInto(fogCol)
        fog = 0.011f + 0.02f * over
        cloud = cloudAmt
        for (i in 0..2) cloudTint[i] = (0.55f + 0.5f * dayK) * (0.45f + 0.55f * horizon[i].coerceAtMost(1.5f)) + 0.05f
        srgbToLinear(biome.water, shallow); srgbToLinear(biome.deep, deep)
        val d = 0.25f + 0.75f * dayK
        for (i in 0..2) { shallow[i] *= d; deep[i] *= d }
        exposure = 1.05f
    }
}
