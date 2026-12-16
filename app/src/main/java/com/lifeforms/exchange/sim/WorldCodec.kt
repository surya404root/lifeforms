package com.lifeforms.exchange.sim

import com.lifeforms.exchange.species.Species
import com.lifeforms.exchange.species.SplitMix64
import org.json.JSONArray
import org.json.JSONObject

/** Saves and restores the complete simulation state as JSON. */
object WorldCodec {
    fun encode(w: World): String {
        val o = JSONObject()
        o.put("seed", w.seed.toString()); o.put("biome", w.biome.name)
        o.put("mods", JSONArray().put(w.mods.tempOffset.toDouble()).put(w.mods.dryness.toDouble()).put(w.mods.volatility.toDouble()))
        o.put("simTime", w.simTime.toDouble()); o.put("tick", w.tick); o.put("day", w.day.toDouble())
        o.put("water", w.water.toDouble()); o.put("weather", w.weather.name); o.put("weatherTimer", w.weatherTimer.toDouble())
        o.put("lock", w.weatherLock?.name ?: ""); o.put("userTemp", w.userTemp.toDouble())
        o.put("rng", w.rng.state.toString()); o.put("nextId", w.nextId)
        o.put("stability", w.stability.toDouble()); o.put("stableTime", w.stableTime.toDouble())
        o.put("genMax", w.generationMax); o.put("born", w.totalBorn); o.put("died", w.totalDied)
        o.put("sampleTimer", w.sampleTimer.toDouble()); o.put("divTimer", w.divTimer.toDouble())
        val bm = JSONArray(); for (b in w.biomass) bm.put(b.toDouble()); o.put("biomass", bm)
        val ids = JSONArray(); val base = JSONArray(); val lin = JSONArray(); val flags = JSONArray()
        for (i in w.species.indices) {
            ids.put(w.species[i].id)
            val b = JSONArray(); for (v in w.baseline[i]) b.put(v.toDouble()); base.put(b)
            lin.put(w.lineage[i])
            flags.put(JSONArray().put(w.everAlive[i]).put(w.extinctSent[i]))
        }
        o.put("species", ids); o.put("baseline", base); o.put("lineage", lin); o.put("flags", flags)
        val ag = JSONArray()
        for (a in w.agents) {
            val r = JSONArray()
            r.put(a.id).put(a.sp).put(a.x.toDouble()).put(a.z.toDouble()).put(a.h.toDouble()).put(a.energy.toDouble())
                .put(a.age.toDouble()).put(a.cooldown.toDouble()).put(a.gen).put(a.tx.toDouble()).put(a.tz.toDouble())
                .put(if (a.hasT) 1 else 0).put(a.think.toDouble()).put(if (a.moving) 1 else 0).put(a.phase.toDouble())
            for (k in 0 until 8) r.put(a.g[k].toDouble())
            ag.put(r)
        }
        o.put("agents", ag)
        val hs = JSONArray()
        for (s in w.history) hs.put(JSONArray().put(s.t.toDouble()).put(s.pop).put(s.veg.toDouble()).put(s.water.toDouble()).put(s.temp.toDouble()).put(s.stability.toDouble()))
        o.put("history", hs)
        return o.toString()
    }

    fun decode(json: String, lookup: (String) -> Species?): World? = try {
        val o = JSONObject(json)
        val biome = Biome.parse(o.getString("biome")) ?: return null
        val m = o.getJSONArray("mods")
        val w = World(o.getString("seed").toLong(), biome, Modifiers(m.getDouble(0).toFloat(), m.getDouble(1).toFloat(), m.getDouble(2).toFloat()))
        w.simTime = o.getDouble("simTime").toFloat(); w.tick = o.getLong("tick"); w.day = o.getDouble("day").toFloat()
        w.water = o.getDouble("water").toFloat(); w.weather = Weather.valueOf(o.getString("weather"))
        w.weatherTimer = o.getDouble("weatherTimer").toFloat()
        w.weatherLock = o.getString("lock").let { if (it.isEmpty()) null else Weather.valueOf(it) }
        w.userTemp = o.getDouble("userTemp").toFloat()
        w.rng = SplitMix64(o.getString("rng").toLong()); w.nextId = o.getInt("nextId")
        w.stability = o.getDouble("stability").toFloat(); w.stableTime = o.getDouble("stableTime").toFloat()
        w.generationMax = o.getInt("genMax"); w.totalBorn = o.getInt("born"); w.totalDied = o.getInt("died")
        w.sampleTimer = o.getDouble("sampleTimer").toFloat(); w.divTimer = o.getDouble("divTimer").toFloat()
        val bm = o.getJSONArray("biomass")
        for (i in w.biomass.indices) w.biomass[i] = bm.getDouble(i).toFloat()
        val ids = o.getJSONArray("species"); val base = o.getJSONArray("baseline")
        val lin = o.getJSONArray("lineage"); val flags = o.getJSONArray("flags")
        val remap = IntArray(ids.length()) { -1 }
        for (i in 0 until ids.length()) {
            val sp = lookup(ids.getString(i)) ?: continue
            remap[i] = w.species.size
            w.species.add(sp)
            val b = base.getJSONArray(i)
            w.baseline.add(FloatArray(8) { b.getDouble(it).toFloat() })
            w.lineage.add(lin.getString(i))
            w.everAlive.add(flags.getJSONArray(i).getBoolean(0)); w.extinctSent.add(flags.getJSONArray(i).getBoolean(1))
        }
        val ag = o.getJSONArray("agents")
        for (i in 0 until ag.length()) {
            val r = ag.getJSONArray(i)
            val sp = remap[r.getInt(1)]
            if (sp < 0) continue
            val a = Agent()
            a.id = r.getInt(0); a.sp = sp; a.x = r.getDouble(2).toFloat(); a.z = r.getDouble(3).toFloat()
            a.px = a.x; a.pz = a.z; a.h = r.getDouble(4).toFloat(); a.ph = a.h
            a.energy = r.getDouble(5).toFloat(); a.age = r.getDouble(6).toFloat(); a.cooldown = r.getDouble(7).toFloat()
            a.gen = r.getInt(8); a.tx = r.getDouble(9).toFloat(); a.tz = r.getDouble(10).toFloat()
            a.hasT = r.getInt(11) == 1; a.think = r.getDouble(12).toFloat(); a.moving = r.getInt(13) == 1
            a.phase = r.getDouble(14).toFloat()
            for (k in 0 until 8) a.g[k] = r.getDouble(15 + k).toFloat()
            w.agents.add(a)
        }
        val hs = o.getJSONArray("history")
        for (i in 0 until hs.length()) {
            val r = hs.getJSONArray(i)
            w.history.add(StatSample(r.getDouble(0).toFloat(), r.getInt(1), r.getDouble(2).toFloat(),
                r.getDouble(3).toFloat(), r.getDouble(4).toFloat(), r.getDouble(5).toFloat()))
        }
        w
    } catch (e: Exception) { null }
}
