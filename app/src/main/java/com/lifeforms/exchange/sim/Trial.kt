package com.lifeforms.exchange.sim

import com.lifeforms.exchange.species.*

enum class ChallengeType(val label: String) { NONE("Free play"), POPULATION("Population"), GENERATION("Generations"), STABILITY("Stability") }

class Challenge(val type: ChallengeType, val target: Int) {
    fun describe(): String = when (type) {
        ChallengeType.NONE -> "Free play"
        ChallengeType.POPULATION -> "Reach a population of $target"
        ChallengeType.GENERATION -> "Reach generation $target"
        ChallengeType.STABILITY -> "Keep stability above 60% for ${target / 60} min of simulated time"
    }
    fun progress(w: World): Float = when (type) {
        ChallengeType.NONE -> 0f
        ChallengeType.POPULATION -> w.agents.size / target.toFloat()
        ChallengeType.GENERATION -> w.generationMax / target.toFloat()
        ChallengeType.STABILITY -> w.stableTime / target.toFloat()
    }.coerceIn(0f, 1f)
}

class TrialResult(
    val biome: Biome, val seconds: Float, val population: IntArray, val finalPop: Int, val peakPop: Int,
    val maxGeneration: Int, val extinctAtSec: Float?, val startGenome: FloatArray, val endGenome: FloatArray?,
    val verdict: String
)

/** Headless, deterministic run of one species in a biome. */
object TrialRunner {
    fun run(species: Species, biome: Biome, seed: Long, steps: Int = 3000, progress: ((Float) -> Unit)? = null): TrialResult {
        val w = World(seed, biome, Modifiers())
        w.introduce(species, 6); w.events.clear()
        val series = ArrayList<Int>()
        var peak = 6; var extinct: Float? = null
        for (s in 0 until steps) {
            w.step(); w.events.clear()
            if (s % 50 == 0) { series.add(w.agents.size); progress?.invoke(s / steps.toFloat()) }
            peak = maxOf(peak, w.agents.size)
            if (w.agents.isEmpty() && extinct == null) { extinct = w.simTime; series.add(0); break }
        }
        var end: FloatArray? = null
        if (w.agents.isNotEmpty()) {
            val m = FloatArray(8)
            for (a in w.agents) for (k in 0 until 8) m[k] += a.g[k]
            end = FloatArray(8) { m[it] / w.agents.size }
        }
        val comfort = Rules.comfort(species.genome, biome)
        val verdict = when {
            extinct != null -> if (comfort < 0.5f) "Did not survive: the climate is a poor match for its temperature and water needs."
                else "Did not survive: food ran short before the population could establish."
            w.agents.size >= 40 -> "Thrives here and fills the available habitat."
            w.agents.size >= 12 -> "Establishes a stable population."
            else -> "Survives, but the population stays small."
        }
        return TrialResult(biome, w.simTime, series.toIntArray(), w.agents.size, peak, w.generationMax, extinct,
            species.genome.toArray(), end, verdict)
    }
}

class DiscoveredEcosystem(val title: String, val biome: Biome, val seed: Long, val mods: Modifiers, val challenge: Challenge, val tags: List<String>)

/** Procedurally generated ecosystems; the same page always yields the same list. */
object Discovery {
    private val P = listOf("Kel", "Orun", "Vash", "Mira", "Tol", "Eshe", "Dran", "Lume", "Ny", "Sar", "Quor", "Ilt", "Bael", "Ume")
    private val S = listOf("Basin", "Reach", "Hollow", "Expanse", "Cradle", "Verge", "Drift", "Garden")

    fun page(index: Int, count: Int = 8): List<DiscoveredEcosystem> {
        val r = SplitMix64(index * 7919L + 13L)
        return List(count) {
            val biome = Biome.values()[r.nextInt(Biome.values().size)]
            val title = P[r.nextInt(P.size)] + "-" + P[r.nextInt(P.size)].lowercase() + " " + S[r.nextInt(S.size)]
            val experimental = r.nextFloat() < 0.4f
            val temp = if (experimental) r.range(-8f, 8f) else 0f
            val dry = if (experimental) r.range(0f, 1.5f) else 0f
            val vol = if (experimental) r.range(0f, 1.5f) else 0f
            val ch = when (r.nextInt(3)) {
                0 -> Challenge(ChallengeType.POPULATION, 40 + r.nextInt(31))
                1 -> Challenge(ChallengeType.GENERATION, 6 + r.nextInt(9))
                else -> Challenge(ChallengeType.STABILITY, 300 + 60 * r.nextInt(8))
            }
            val tags = ArrayList<String>()
            if (temp > 3f) tags.add("Heat wave"); if (temp < -3f) tags.add("Cold snap")
            if (dry > 0.8f) tags.add("Drought-prone"); if (vol > 0.8f) tags.add("Volatile weather")
            if (tags.isEmpty()) tags.add(if (experimental) "Experimental" else "Natural")
            DiscoveredEcosystem(title, biome, r.nextLong(), Modifiers(temp, dry, vol), ch, tags)
        }
    }
}
