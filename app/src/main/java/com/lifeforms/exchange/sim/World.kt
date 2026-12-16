package com.lifeforms.exchange.sim

import com.lifeforms.exchange.species.*
import kotlin.math.*

enum class Weather(val label: String) { CLEAR("Clear"), CLOUDY("Cloudy"), RAIN("Rain"), WINDY("Windy") }

class Modifiers(val tempOffset: Float = 0f, val dryness: Float = 0f, val volatility: Float = 0f)

class Agent {
    var id = 0; var sp = 0
    var x = 0f; var z = 0f; var px = 0f; var pz = 0f; var h = 0f; var ph = 0f
    var energy = 0.5f; var age = 0f; var cooldown = 0f; var gen = 0
    val g = FloatArray(8)
    var tx = 0f; var tz = 0f; var hasT = false; var think = 0f; var moving = false; var phase = 0f
}

sealed class WorldEvent {
    class Divergence(val sp: Int, val mean: FloatArray, val gen: Int, val pop: Int) : WorldEvent()
    class Extinction(val sp: Int) : WorldEvent()
    class Introduced(val sp: Int, val count: Int) : WorldEvent()
}

class StatSample(val t: Float, val pop: Int, val veg: Float, val water: Float, val temp: Float, val stability: Float)

/** Immutable per-tick view of the world handed to the renderer and UI. */
class WorldFrame(
    val tick: Long, val simTime: Float, val day: Float, val weather: Weather, val wind: Float,
    val water: Float, val seaOffset: Float, val temperature: Float, val humidity: Float,
    val tickMs: Int, val stampNanos: Long,
    val count: Int, val ax: FloatArray, val az: FloatArray, val apx: FloatArray, val apz: FloatArray,
    val ah: FloatArray, val aph: FloatArray, val aSp: IntArray, val aId: IntArray,
    val aScale: FloatArray, val aMoving: BooleanArray, val aPhase: FloatArray, val aSpeed: FloatArray,
    val speciesIds: Array<String>, val biomass: FloatArray
)

class World(val seed: Long, val biome: Biome, val mods: Modifiers) {
    companion object {
        const val GRID = Terrain.GRID
        const val DAY_LEN = 300f
    }

    val R = Terrain.RADIUS
    val terrain = Terrain(seed, biome)
    val species = ArrayList<Species>()
    val baseline = ArrayList<FloatArray>()
    val lineage = ArrayList<String>()
    val everAlive = ArrayList<Boolean>()
    val extinctSent = ArrayList<Boolean>()
    val agents = ArrayList<Agent>()
    private val born = ArrayList<Agent>()
    private val pool = ArrayList<Agent>()
    var rng = SplitMix64(seed xor 0x1F2E3D4C5B6A7988L)
    var simTime = 0f; var tick = 0L; var day = 0.3f
    var water = 0.55f
    var weather = Weather.CLEAR; var weatherTimer = 20f; var weatherLock: Weather? = null
    var userTemp = 0f
    var temperature = biome.baseTemp; var humidity = biome.humidity
    val biomass = FloatArray(GRID * GRID)
    val cellFert = FloatArray(GRID * GRID)
    var stability = 1f; var stableTime = 0f; var vegAvg = 0f; var energyRes = 0f
    var nextId = 1; var generationMax = 0; var totalBorn = 0; var totalDied = 0
    var sampleTimer = 0f; var divTimer = 0f
    val events = ArrayList<WorldEvent>()
    val history = ArrayList<StatSample>()

    init {
        for (cz in 0 until GRID) for (cx in 0 until GRID) {
            val i = cz * GRID + cx
            cellFert[i] = terrain.fertility(Terrain.cellCenter(cx), Terrain.cellCenter(cz))
            biomass[i] = cellFert[i] * 0.6f
        }
        recompute()
    }

    fun seaY(): Float = terrain.seaY + (water - 0.55f) * 0.8f
    private fun sun(): Float = max(0f, sin(TWO_PI * (day - 0.25f)))
    private fun cellIndex(x: Float, z: Float) = Terrain.cellOf(z) * GRID + Terrain.cellOf(x)

    fun ensureSpecies(sp: Species): Int {
        val i = species.indexOfFirst { it.id == sp.id }
        if (i >= 0) return i
        species.add(sp); baseline.add(sp.genome.toArray()); lineage.add(sp.id)
        everAlive.add(false); extinctSent.add(false)
        return species.size - 1
    }

    private fun obtain(): Agent = if (pool.isEmpty()) Agent() else pool.removeAt(pool.size - 1)

    fun introduce(sp: Species, count: Int) {
        val idx = ensureSpecies(sp)
        var placed = 0
        for (k in 0 until count) {
            if (agents.size + born.size >= Rules.MAX_POP) break
            var x = 0f; var z = 0f
            for (t in 0 until 60) {
                val r = R * 0.75f * sqrt(rng.nextFloat()); val th = rng.nextFloat() * TWO_PI
                x = r * cos(th); z = r * sin(th)
                if (terrain.height(x, z) > seaY() + 0.15f) break
            }
            val a = obtain()
            a.id = nextId++; a.sp = idx; a.x = x; a.z = z; a.px = x; a.pz = z
            a.h = rng.nextFloat() * TWO_PI; a.ph = a.h
            sp.genome.toArray().copyInto(a.g)
            a.energy = 0.65f; a.age = rng.nextFloat() * Rules.maturity(a.g[G.GROWTH], a.g[G.HARD])
            a.cooldown = rng.nextFloat() * 20f; a.gen = sp.generation
            a.hasT = false; a.think = rng.nextFloat(); a.moving = false; a.phase = rng.nextFloat() * 6f
            agents.add(a); placed++
            generationMax = max(generationMax, a.gen)
        }
        everAlive[idx] = placed > 0 || everAlive[idx]; extinctSent[idx] = false
        events.add(WorldEvent.Introduced(idx, placed))
    }

    fun nurture(x: Float, z: Float) {
        for (cz in 0 until GRID) for (cx in 0 until GRID) {
            val dx = Terrain.cellCenter(cx) - x; val dz = Terrain.cellCenter(cz) - z
            val d = sqrt(dx * dx + dz * dz)
            val i = cz * GRID + cx
            if (d < 3.4f && cellFert[i] > 0f) biomass[i] = min(1f, biomass[i] + 0.4f * (1f - d / 3.4f))
        }
    }

    fun addWater(amount: Float, x: Float, z: Float) {
        water = min(1f, water + amount)
        for (cz in 0 until GRID) for (cx in 0 until GRID) {
            val dx = Terrain.cellCenter(cx) - x; val dz = Terrain.cellCenter(cz) - z
            val i = cz * GRID + cx
            if (dx * dx + dz * dz < 16f && cellFert[i] > 0f) biomass[i] = min(1f, biomass[i] + 0.12f)
        }
    }

    fun beginBatch() { for (a in agents) { a.px = a.x; a.pz = a.z; a.ph = a.h } }

    fun step() {
        val dt = Rules.DT
        tick++; simTime += dt
        day = (day + dt / DAY_LEN) % 1f
        updateWeather(dt); updateClimate(dt); updateVegetation(dt); updateAgents(dt)
        sampleTimer += dt
        if (sampleTimer >= 5f) { sampleTimer = 0f; sample() }
        divTimer += dt
        if (divTimer >= 30f) { divTimer = 0f; checkDivergence() }
    }

    private fun pickWeather(): Weather {
        val r = rng.nextFloat()
        val pr = 0.08f + 0.45f * biome.humidity + mods.volatility * 0.1f
        return when {
            r < pr -> Weather.RAIN
            r < pr + 0.25f -> Weather.CLOUDY
            r < pr + 0.38f -> Weather.WINDY
            else -> Weather.CLEAR
        }
    }

    private fun updateWeather(dt: Float) {
        weatherTimer -= dt
        val lock = weatherLock
        if (lock != null) { weather = lock; if (weatherTimer < 5f) weatherTimer = 5f; return }
        if (weatherTimer <= 0f) { weather = pickWeather(); weatherTimer = 40f + rng.nextFloat() * 70f }
    }

    private fun recompute() {
        val s = sun()
        temperature = biome.baseTemp + mods.tempOffset + userTemp + 5f * sin(TWO_PI * (day - 0.3f)) -
            (if (weather == Weather.RAIN) 3f else 0f)
        humidity = (biome.humidity * 0.6f + water * 0.45f + (if (weather == Weather.RAIN) 0.15f else 0f)).coerceIn(0f, 1f)
    }

    private fun updateClimate(dt: Float) {
        val s = sun()
        if (weather == Weather.RAIN) water += (0.002f + 0.004f * biome.humidity) * dt
        val evap = (0.0006f + 0.0025f * s * (0.6f + max(0f, temperature) / 50f)) * (1.4f - biome.humidity) + mods.dryness * 0.001f
        water -= evap * dt
        water -= agents.size * 0.00003f * dt
        water = water.coerceIn(0.04f, 1f)
        recompute()
    }

    private fun updateVegetation(dt: Float) {
        val t = (temperature - 20f) / 20f
        val tSuit = max(0.03f, exp(-t * t))
        val light = 0.15f + 0.85f * sun()
        val wet = 0.3f + 0.7f * water
        for (i in biomass.indices) {
            val f = cellFert[i]
            if (f <= 0f) continue
            var b = biomass[i]
            val cap = min(1f, 0.25f + f)
            b += 0.02f * dt * light * tSuit * wet * max(0f, cap - b)
            if (water < 0.25f) b -= 0.003f * dt * (0.25f - water) / 0.25f * b
            biomass[i] = b.coerceIn(0f, 1f)
        }
    }

    private fun updateAgents(dt: Float) {
        val sea = seaY()
        var i = 0
        while (i < agents.size) {
            val a = agents[i]
            val sp = species[a.sp]
            val g = a.g
            a.age += dt; a.cooldown -= dt
            a.energy -= Rules.drain(g, Rules.stress(g, temperature), water, a.moving) * dt
            a.think -= dt
            if (a.think <= 0f) think(a, sp, sea)
            move(a, sp, dt, sea)
            graze(a, dt)
            if (a.age > Rules.maturity(g[G.GROWTH], g[G.HARD]) && a.energy > 0.72f && a.cooldown <= 0f &&
                agents.size + born.size < Rules.MAX_POP) {
                if (rng.nextFloat() < dt * (0.15f + 0.5f * g[G.FERT])) spawnChild(a, sea)
            }
            if (a.energy <= 0f || a.age > Rules.lifespan(g[G.HARD])) {
                agents.removeAt(i); pool.add(a); totalDied++
                continue
            }
            i++
        }
        for (b in born) agents.add(b)
        born.clear()
    }

    private fun think(a: Agent, sp: Species, sea: Float) {
        val g = a.g
        val beh = sp.body.behavior
        a.think = (if (beh == Behavior.SKITTISH) 0.6f else 1.2f) + rng.nextFloat()
        if (a.energy < 0.9f) {
            val rad = 4f + 6f * g[G.SPEED]
            var best = -1; var bestScore = 0f
            for (cz in 0 until GRID) for (cx in 0 until GRID) {
                val idx = cz * GRID + cx
                val b = biomass[idx]
                if (b < 0.22f || cellFert[idx] <= 0f) continue
                val dx = Terrain.cellCenter(cx) - a.x; val dz = Terrain.cellCenter(cz) - a.z
                val d2 = dx * dx + dz * dz
                if (d2 > rad * rad) continue
                val score = b / (1f + sqrt(d2))
                if (score > bestScore) { bestScore = score; best = idx }
            }
            if (best >= 0) {
                a.tx = Terrain.cellCenter(best % GRID) + rng.signed() * 0.5f
                a.tz = Terrain.cellCenter(best / GRID) + rng.signed() * 0.5f
                a.hasT = true
                return
            }
        }
        var ang = rng.nextFloat() * TWO_PI
        val dist = 2f + rng.nextFloat() * 4f
        if (beh == Behavior.SOCIAL) {
            var sx = 0f; var sz = 0f; var n = 0
            for (o in agents) if (o !== a && o.sp == a.sp) {
                val dx = o.x - a.x; val dz = o.z - a.z
                if (dx * dx + dz * dz < 81f) { sx += o.x; sz += o.z; n++ }
            }
            if (n > 0 && rng.nextFloat() < 0.6f) ang = atan2(sx / n - a.x, sz / n - a.z)
        } else if (beh == Behavior.SOLITARY) {
            var best: Agent? = null; var bd = 16f
            for (o in agents) if (o !== a) {
                val dx = o.x - a.x; val dz = o.z - a.z
                val d2 = dx * dx + dz * dz
                if (d2 < bd) { bd = d2; best = o }
            }
            if (best != null) ang = atan2(a.x - best.x, a.z - best.z)
        }
        a.tx = a.x + sin(ang) * dist; a.tz = a.z + cos(ang) * dist; a.hasT = true
    }

    private fun move(a: Agent, sp: Species, dt: Float, sea: Float) {
        a.moving = false
        if (!a.hasT) return
        val dx = a.tx - a.x; val dz = a.tz - a.z
        val d = sqrt(dx * dx + dz * dz)
        if (d < 0.35f) { a.hasT = false; return }
        var dh = atan2(dx, dz) - a.h
        while (dh > PIF) dh -= TWO_PI
        while (dh < -PIF) dh += TWO_PI
        val turn = 4.5f * dt
        a.h += dh.coerceIn(-turn, turn)
        val facing = max(0.15f, cos(dh))
        var spd = Rules.speedUnits(a.g[G.SPEED], sp.body.movement)
        if (sp.body.behavior == Behavior.SKITTISH) spd *= 1.25f
        val step = spd * dt * facing
        val nx = a.x + sin(a.h) * step; val nz = a.z + cos(a.h) * step
        val rr = sqrt(nx * nx + nz * nz)
        if (rr > R * 0.9f || (sp.body.movement != Movement.GLIDE && terrain.height(nx, nz) < sea - 0.12f)) {
            a.hasT = false; a.h += 1.2f + rng.nextFloat(); a.think = 0.25f
            return
        }
        a.x = nx; a.z = nz; a.moving = true; a.phase += dt * spd
    }

    private fun graze(a: Agent, dt: Float) {
        val idx = cellIndex(a.x, a.z)
        val b = biomass[idx]
        if (b > 0.03f && a.energy < 0.98f) {
            val bite = min(b, 0.08f * dt * (if (a.moving) 0.5f else 1f))
            biomass[idx] = b - bite
            a.energy = min(1f, a.energy + bite * 2f * Rules.intake(a.g, water))
        }
    }

    private fun spawnChild(a: Agent, sea: Float) {
        val c = obtain()
        c.id = nextId++; c.sp = a.sp
        var nx = a.x + rng.signed() * 0.6f; var nz = a.z + rng.signed() * 0.6f
        if (terrain.height(nx, nz) < sea - 0.12f) { nx = a.x; nz = a.z }
        c.x = nx; c.z = nz; c.px = nx; c.pz = nz
        c.h = rng.nextFloat() * TWO_PI; c.ph = c.h
        for (k in 0 until 8) c.g[k] = (a.g[k] + rng.signed() * Rules.MUTATION).coerceIn(0f, 1f)
        c.energy = 0.35f; c.age = 0f; c.cooldown = 40f; c.gen = a.gen + 1
        c.hasT = false; c.think = 0f; c.moving = false; c.phase = rng.nextFloat() * 6f
        a.energy -= 0.32f; a.cooldown = 25f + 50f * (1f - a.g[G.FERT])
        generationMax = max(generationMax, c.gen); totalBorn++
        born.add(c)
    }

    private fun sample() {
        var sum = 0f; var cap = 0f; var n = 0
        for (i in biomass.indices) if (cellFert[i] > 0f) { sum += biomass[i]; cap += min(1f, 0.25f + cellFert[i]); n++ }
        vegAvg = if (n > 0) sum / n else 0f
        energyRes = if (cap > 0f) sum / cap else 0f
        val pop = agents.size
        val popTerm = if (pop == 0) 0f else (1f - abs(pop / 60f - 0.55f) * 1.4f).coerceIn(0f, 1f)
        val target = (0.45f * vegAvg.coerceIn(0f, 1f) * 1.4f + 0.25f * water + 0.30f * popTerm).coerceIn(0f, 1f)
        stability += (target - stability) * 0.3f
        if (stability >= 0.6f) stableTime += 5f else stableTime = 0f
        history.add(StatSample(simTime, pop, vegAvg, water, temperature, stability))
        if (history.size > 200) history.removeAt(0)
    }

    private fun checkDivergence() {
        val n = species.size
        val sums = Array(n) { FloatArray(8) }; val cnt = IntArray(n); val gens = IntArray(n)
        for (a in agents) { cnt[a.sp]++; gens[a.sp] = max(gens[a.sp], a.gen); for (k in 0 until 8) sums[a.sp][k] += a.g[k] }
        for (s in 0 until n) {
            if (cnt[s] > 0) everAlive[s] = true
            if (cnt[s] == 0 && everAlive[s] && !extinctSent[s]) { extinctSent[s] = true; events.add(WorldEvent.Extinction(s)); continue }
            if (cnt[s] < 4) continue
            val mean = FloatArray(8) { sums[s][it] / cnt[s] }
            var d = 0f
            for (k in 0 until 8) d += (mean[k] - baseline[s][k]).let { it * it }
            if (sqrt(d) > 0.2f) { baseline[s] = mean.copyOf(); events.add(WorldEvent.Divergence(s, mean, gens[s], cnt[s])) }
        }
    }

    fun frame(tickMs: Int, stamp: Long): WorldFrame {
        val n = agents.size
        val ax = FloatArray(n); val az = FloatArray(n); val apx = FloatArray(n); val apz = FloatArray(n)
        val ah = FloatArray(n); val aph = FloatArray(n); val sp = IntArray(n); val id = IntArray(n)
        val sc = FloatArray(n); val mv = BooleanArray(n); val ph = FloatArray(n); val spd = FloatArray(n)
        for (i in 0 until n) {
            val a = agents[i]
            ax[i] = a.x; az[i] = a.z; apx[i] = a.px; apz[i] = a.pz; ah[i] = a.h; aph[i] = a.ph
            sp[i] = a.sp; id[i] = a.id
            val mat = Rules.maturity(a.g[G.GROWTH], a.g[G.HARD])
            val body = species[a.sp].body
            sc[i] = (0.45f + 0.55f * min(1f, a.age / mat)) * (0.75f + 0.25f * (body.length + body.width) / 2f)
            mv[i] = a.moving; ph[i] = a.phase; spd[i] = Rules.speedUnits(a.g[G.SPEED], body.movement)
        }
        val wind = when (weather) { Weather.WINDY -> 1f; Weather.RAIN -> 0.5f; Weather.CLOUDY -> 0.3f; Weather.CLEAR -> 0.15f }
        return WorldFrame(tick, simTime, day, weather, wind, water, seaY() - terrain.seaY, temperature, humidity,
            tickMs, stamp, n, ax, az, apx, apz, ah, aph, sp, id, sc, mv, ph, spd,
            Array(species.size) { species[it].id }, biomass.copyOf())
    }
}
