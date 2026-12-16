package com.lifeforms.exchange.species

/** Deterministic SplitMix64 generator; identical output on every device. */
class SplitMix64(seed: Long) {
    var state: Long = seed

    fun nextLong(): Long {
        state += GAMMA
        var z = state
        z = (z xor (z ushr 30)) * M1
        z = (z xor (z ushr 27)) * M2
        return z xor (z ushr 31)
    }

    fun nextFloat(): Float = (nextLong() ushr 40).toInt() / 16777216f
    fun nextInt(bound: Int): Int = ((nextLong() ushr 33) % bound).toInt()
    fun range(a: Float, b: Float): Float = a + (b - a) * nextFloat()
    fun signed(): Float = nextFloat() * 2f - 1f

    companion object {
        private val GAMMA = 0x9E3779B97F4A7C15UL.toLong()
        private val M1 = 0xBF58476D1CE4E5B9UL.toLong()
        private val M2 = 0x94D049BB133111EBUL.toLong()
    }
}
