package com.lifeforms.exchange.sim

const val PIF = 3.1415927f
const val TWO_PI = 6.2831855f

fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Converts a packed 0xRRGGBB sRGB colour to linear floats. */
fun srgbToLinear(c: Int, out: FloatArray) {
    out[0] = Math.pow(((c shr 16) and 255) / 255.0, 2.2).toFloat()
    out[1] = Math.pow(((c shr 8) and 255) / 255.0, 2.2).toFloat()
    out[2] = Math.pow((c and 255) / 255.0, 2.2).toFloat()
}
