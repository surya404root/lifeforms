package com.lifeforms.exchange.species

import com.lifeforms.exchange.sim.Biome

object SpeciesFactory {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    val ID_REGEX = Regex("^LF-[0-9A-Z]{5}-[0-9A-Z]{5}$")
    private val A = listOf("Aer", "Bal", "Cor", "Dun", "Eli", "Fen", "Gar", "Hy", "Ilo", "Jor", "Kel", "Lum", "Myr",
        "Nov", "Ore", "Pyr", "Qui", "Ras", "Sil", "Tor", "Umb", "Vel", "Wyn", "Xan", "Yl", "Zen")
    private val B = listOf("a", "o", "i", "ex", "ar", "is", "on", "um", "el", "un")
    private val C = listOf("id", "ix", "ope", "eon", "ura", "al", "oth", "ine", "ys", "ar")

    fun autoName(rng: SplitMix64): String = A[rng.nextInt(A.size)] + B[rng.nextInt(B.size)] + C[rng.nextInt(C.size)]

    fun cleanName(raw: String): String {
        val n = raw.trim().filter { !it.isISOControl() && it != '|' }.take(32).trim()
        return if (n.isEmpty()) "Unnamed" else n
    }

    fun payload(name: String, seed: Long, generation: Int, parents: List<String>, plan: BodyPlan, g: Genome) =
        "$name|$seed|$generation|${parents.joinToString(",")}|${plan.canonical()}|${g.canonical()}"

    fun fnv64(s: String): Long {
        var h = 0xcbf29ce484222325UL.toLong()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            h = h xor (b.toLong() and 0xff)
            h *= 1099511628211L
        }
        return h
    }

    fun idFor(name: String, seed: Long, generation: Int, parents: List<String>, plan: BodyPlan, g: Genome): String {
        var v = fnv64(payload(name, seed, generation, parents, plan, g)) ushr 14
        val sb = StringBuilder("LF-")
        for (i in 0 until 10) {
            sb.append(ALPHABET[(v and 31).toInt()])
            v = v ushr 5
            if (i == 4) sb.append('-')
        }
        return sb.toString()
    }

    fun build(name: String, seed: Long, plan: BodyPlan, genome: Genome, generation: Int,
              parents: List<String>, origin: String, createdAt: Long): Species {
        val p = plan.quantized(); val g = genome.quantized(); val n = cleanName(name)
        return Species(idFor(n, seed, generation, parents, p, g), n, seed, generation, parents,
            origin.take(48), createdAt, p, g)
    }

    fun randomPlan(seed: Long, habitat: Biome? = null): BodyPlan {
        val r = SplitMix64(seed xor 0x5EED5EED1234L)
        val hue = r.nextFloat()
        val limbOptions = intArrayOf(0, 2, 4, 4, 6, 8)
        return BodyPlan(
            BodyShape.values()[r.nextInt(BodyShape.values().size)],
            r.range(0.7f, 1.4f), r.range(0.7f, 1.4f), r.range(0.7f, 1.4f),
            limbOptions[r.nextInt(limbOptions.size)],
            hue, (hue + 0.15f + r.nextFloat() * 0.5f) % 1f,
            Pattern.values()[r.nextInt(Pattern.values().size)], r.range(0.8f, 2.6f), r.nextFloat(),
            Movement.values()[r.nextInt(Movement.values().size)],
            habitat ?: Biome.values()[r.nextInt(Biome.values().size)],
            Behavior.values()[r.nextInt(Behavior.values().size)]
        ).quantized()
    }

    fun defaultGenome(habitat: Biome, seed: Long): Genome {
        val r = SplitMix64(seed xor 0x6E6E6E6EL)
        fun v() = r.range(0.3f, 0.7f)
        return Genome(v(), v(), v(), v(), v(), ((habitat.baseTemp + 15f) / 60f + r.signed() * 0.05f),
            (habitat.humidity * 0.8f + r.signed() * 0.08f), v()).quantized()
    }

    /** Everything about a species that follows deterministically from a seed. */
    fun fromSeed(seed: Long, habitat: Biome? = null): Triple<String, BodyPlan, Genome> {
        val plan = randomPlan(seed, habitat)
        return Triple(autoName(SplitMix64(seed xor 0x4E414D45L)), plan, defaultGenome(plan.habitat, seed))
    }

    fun child(parent: Species, name: String, genome: Genome, generation: Int, createdAt: Long, origin: String): Species {
        val g = genome.quantized()
        val seed = fnv64(parent.seed.toString() + g.canonical())
        val shift = (g.tempPref - parent.genome.tempPref) * 0.15f
        val plan = parent.body.copy(hue = parent.body.hue + shift)
        return build(name, seed, plan, g, generation, listOf(parent.id), origin, createdAt)
    }
}
