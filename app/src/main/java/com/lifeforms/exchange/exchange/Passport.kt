package com.lifeforms.exchange.exchange

import com.lifeforms.exchange.sim.Biome
import com.lifeforms.exchange.sim.Rules
import com.lifeforms.exchange.species.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.CRC32

sealed class ParseResult {
    class Ok(val species: Species) : ParseResult()
    class Fail(val errors: List<String>) : ParseResult()
}

class CompatReport(val score: Float, val notes: List<String>)

/** Versioned, validated species passport format. */
object Passport {
    const val SCHEMA = "lifeforms.species-passport"
    const val VERSION = 1
    const val MAX_CHARS = 20000

    fun checksum(sp: Species): String {
        val c = CRC32(); c.update(sp.fullPayload().toByteArray(Charsets.UTF_8))
        return String.format("%08X", c.value)
    }

    private fun d(x: Float): Double = x.milli() / 1000.0

    fun toJson(sp: Species, pretty: Boolean = false): String {
        val b = sp.body; val g = sp.genome
        val body = JSONObject().put("shape", b.shape.name).put("length", d(b.length)).put("width", d(b.width))
            .put("height", d(b.height)).put("limbs", b.limbs).put("hue", d(b.hue)).put("hue2", d(b.hue2))
            .put("pattern", b.pattern.name).put("patternScale", d(b.patternScale)).put("gloss", d(b.gloss))
            .put("movement", b.movement.name).put("habitat", b.habitat.name).put("behavior", b.behavior.name)
        val genome = JSONObject().put("speed", d(g.speed)).put("energyUse", d(g.energyUse)).put("tolerance", d(g.tolerance))
            .put("growth", d(g.growth)).put("fertility", d(g.fertility)).put("tempPref", d(g.tempPref))
            .put("waterDep", d(g.waterDep)).put("hardiness", d(g.hardiness))
        val parents = JSONArray(); sp.parentIds.forEach { parents.put(it) }
        val s = JSONObject().put("id", sp.id).put("name", sp.name).put("seed", sp.seed.toString())
            .put("generation", sp.generation).put("parents", parents).put("origin", sp.origin)
            .put("createdAt", sp.createdAt).put("body", body).put("genome", genome)
        val root = JSONObject().put("schema", SCHEMA).put("schemaVersion", VERSION).put("species", s).put("checksum", checksum(sp))
        return if (pretty) root.toString(2) else root.toString()
    }

    fun parse(text: String): ParseResult {
        val errors = ArrayList<String>()
        val t = text.trim().removePrefix("\uFEFF")
        if (t.isEmpty()) return ParseResult.Fail(listOf("Nothing to import."))
        if (t.length > MAX_CHARS) return ParseResult.Fail(listOf("File is too large to be a species passport."))
        val root = try { JSONObject(t) } catch (e: Exception) { return ParseResult.Fail(listOf("This is not valid passport data.")) }
        if (root.optString("schema") != SCHEMA) return ParseResult.Fail(listOf("Not a Lifeforms species passport."))
        val ver = root.optInt("schemaVersion", -1)
        if (ver < 1) return ParseResult.Fail(listOf("Missing or invalid schema version."))
        if (ver > VERSION) return ParseResult.Fail(listOf("Created by a newer version of Lifeforms (schema $ver)."))
        val s = root.optJSONObject("species") ?: return ParseResult.Fail(listOf("Missing species data."))
        val body = s.optJSONObject("body"); val gen = s.optJSONObject("genome")
        if (body == null || gen == null) return ParseResult.Fail(listOf("Missing body or genome section."))

        fun num(o: JSONObject, k: String, lo: Double, hi: Double): Float {
            val v = o.optDouble(k, Double.NaN)
            if (v.isNaN() || v < lo || v > hi) { errors.add("Field '$k' is missing or out of range."); return 0f }
            return q3(v.toFloat())
        }
        fun <T : Enum<T>> en(o: JSONObject, k: String, vals: Array<T>): T? {
            val v = vals.firstOrNull { it.name == o.optString(k) }
            if (v == null) errors.add("Field '$k' has an unknown value."); return v
        }
        val id = s.optString("id")
        if (!SpeciesFactory.ID_REGEX.matches(id)) errors.add("Invalid species identifier.")
        val name = s.optString("name")
        if (name.isBlank() || name.length > 32 || name.contains('|')) errors.add("Invalid species name.")
        val seed = s.optString("seed").toLongOrNull().also { if (it == null) errors.add("Invalid seed.") } ?: 0L
        val generation = s.optInt("generation", -1)
        if (generation < 0 || generation > 9999) errors.add("Invalid generation number.")
        val parents = ArrayList<String>()
        val pa = s.optJSONArray("parents")
        if (pa == null || pa.length() > 2) errors.add("Invalid parent list.") else
            for (i in 0 until pa.length()) { val p = pa.optString(i); if (!SpeciesFactory.ID_REGEX.matches(p)) errors.add("Invalid parent identifier.") else parents.add(p) }
        val origin = s.optString("origin")
        if (origin.length > 48) errors.add("Origin name is too long.")
        val created = s.optLong("createdAt", -1)
        if (created < 0) errors.add("Invalid creation date.")

        val shape = en(body, "shape", BodyShape.values()); val pattern = en(body, "pattern", Pattern.values())
        val movement = en(body, "movement", Movement.values()); val habitat = en(body, "habitat", Biome.values())
        val behavior = en(body, "behavior", Behavior.values())
        val limbs = body.optInt("limbs", -1)
        if (limbs !in 0..8) errors.add("Limb count must be 0 to 8.")
        val length = num(body, "length", 0.5, 1.6); val width = num(body, "width", 0.5, 1.6); val height = num(body, "height", 0.5, 1.6)
        val hue = num(body, "hue", 0.0, 1.0); val hue2 = num(body, "hue2", 0.0, 1.0)
        val ps = num(body, "patternScale", 0.4, 3.5); val gloss = num(body, "gloss", 0.0, 1.0)
        val genome = Genome(num(gen, "speed", 0.0, 1.0), num(gen, "energyUse", 0.0, 1.0), num(gen, "tolerance", 0.0, 1.0),
            num(gen, "growth", 0.0, 1.0), num(gen, "fertility", 0.0, 1.0), num(gen, "tempPref", 0.0, 1.0),
            num(gen, "waterDep", 0.0, 1.0), num(gen, "hardiness", 0.0, 1.0))
        if (errors.isNotEmpty()) return ParseResult.Fail(errors.distinct())

        val plan = BodyPlan(shape!!, length, width, height, limbs, hue, hue2, pattern!!, ps, gloss, movement!!, habitat!!, behavior!!)
        val sp = Species(id, name, seed, generation, parents, origin, created, plan, genome)
        if (SpeciesFactory.idFor(name, seed, generation, parents, plan, genome) != id) errors.add("Identifier does not match the species data.")
        if (!root.optString("checksum").equals(checksum(sp), ignoreCase = true)) errors.add("Checksum mismatch: the passport was altered or damaged.")
        return if (errors.isEmpty()) ParseResult.Ok(sp) else ParseResult.Fail(errors)
    }

    /** How well a species suits a given biome. */
    fun compatibility(sp: Species, biome: Biome): CompatReport {
        val notes = ArrayList<String>()
        val g = sp.genome.toArray()
        val pref = Rules.prefTempC(g[G.TEMP]); val tol = Rules.tolDeg(g[G.TOL])
        val diff = biome.baseTemp - pref
        if (kotlin.math.abs(diff) > tol) notes.add("Prefers ${"%.0f".format(pref)}°C; this biome averages ${"%.0f".format(biome.baseTemp)}°C.")
        else notes.add("Temperature is within its tolerance.")
        if (g[G.WATER] > biome.humidity * 1.2f) notes.add("Depends on more water than this biome usually offers.")
        if (sp.body.habitat != biome) notes.add("Native to ${sp.body.habitat.label}.")
        return CompatReport(Rules.comfort(sp.genome, biome), notes)
    }
}
