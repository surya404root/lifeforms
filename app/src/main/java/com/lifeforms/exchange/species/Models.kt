package com.lifeforms.exchange.species

import com.lifeforms.exchange.sim.Biome
import kotlin.math.roundToInt

enum class BodyShape(val label: String) { BLOB("Rounded"), CAPSULE("Elongated"), SEGMENTED("Segmented"), DISC("Disc"), SPINDLE("Spindle") }
enum class Pattern(val label: String) { SOLID("Solid"), STRIPES("Rings"), SPOTS("Spots"), BANDS("Bands"), GRADIENT("Gradient"), SPECKLE("Speckle") }
enum class Movement(val label: String, val speedFactor: Float) {
    WALK("Walk", 1f), HOP("Hop", 0.9f), SLITHER("Slither", 0.75f), GLIDE("Glide", 1.1f)
}
enum class Behavior(val label: String) { CALM("Calm"), SOCIAL("Social"), SOLITARY("Solitary"), SKITTISH("Skittish") }

fun q3(x: Float): Float = (x * 1000f).roundToInt() / 1000f
fun Float.milli(): Int = (this * 1000f).roundToInt()
fun Float.c01(): Float = coerceIn(0f, 1f)

/** Gene indices. */
object G {
    const val SPEED = 0; const val ENERGY = 1; const val TOL = 2; const val GROWTH = 3
    const val FERT = 4; const val TEMP = 5; const val WATER = 6; const val HARD = 7
}

data class Genome(
    val speed: Float, val energyUse: Float, val tolerance: Float, val growth: Float,
    val fertility: Float, val tempPref: Float, val waterDep: Float, val hardiness: Float
) {
    fun toArray() = floatArrayOf(speed, energyUse, tolerance, growth, fertility, tempPref, waterDep, hardiness)
    fun quantized() = Genome(q3(speed.c01()), q3(energyUse.c01()), q3(tolerance.c01()), q3(growth.c01()),
        q3(fertility.c01()), q3(tempPref.c01()), q3(waterDep.c01()), q3(hardiness.c01()))
    fun canonical() = toArray().joinToString(",") { it.milli().toString() }

    companion object {
        val NAMES = listOf("Movement speed", "Energy use", "Tolerance", "Growth rate",
            "Fertility", "Temperature pref.", "Water dependency", "Hardiness")
        fun of(a: FloatArray) = Genome(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7])
    }
}

data class BodyPlan(
    val shape: BodyShape, val length: Float, val width: Float, val height: Float, val limbs: Int,
    val hue: Float, val hue2: Float, val pattern: Pattern, val patternScale: Float, val gloss: Float,
    val movement: Movement, val habitat: Biome, val behavior: Behavior
) {
    fun quantized() = copy(
        length = q3(length.coerceIn(0.5f, 1.6f)), width = q3(width.coerceIn(0.5f, 1.6f)),
        height = q3(height.coerceIn(0.5f, 1.6f)), limbs = limbs.coerceIn(0, 8),
        hue = q3(((hue % 1f) + 1f) % 1f), hue2 = q3(((hue2 % 1f) + 1f) % 1f),
        patternScale = q3(patternScale.coerceIn(0.4f, 3.5f)), gloss = q3(gloss.c01())
    )
    fun canonical() = "${shape.name},${length.milli()},${width.milli()},${height.milli()},$limbs,${hue.milli()}," +
        "${hue2.milli()},${pattern.name},${patternScale.milli()},${gloss.milli()},${movement.name},${habitat.name},${behavior.name}"
}

data class Species(
    val id: String, val name: String, val seed: Long, val generation: Int, val parentIds: List<String>,
    val origin: String, val createdAt: Long, val body: BodyPlan, val genome: Genome
) {
    fun fullPayload() = SpeciesFactory.payload(name, seed, generation, parentIds, body, genome) + "|" + origin + "|" + createdAt
}
