package com.lifeforms.exchange.engine

import android.os.SystemClock
import com.lifeforms.exchange.data.*
import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap

enum class Tool(val label: String) { INSPECT("Inspect"), NURTURE("Nurture"), WATER("Rain") }

class SpeciesStat(val id: String, val name: String, val count: Int, val hue: Float)
class SelectedInfo(val agentId: Int, val speciesId: String, val name: String, val energy: Float, val age: Float,
                   val generation: Int, val genome: FloatArray)
class GroundInfo(val height: Float, val vegetation: Float, val aboveWater: Float)
class ChallengeStatus(val text: String, val progress: Float, val done: Boolean)

class Hud(
    val ready: Boolean = false, val ecoId: Long = -1, val ecoName: String = "", val biome: Biome = Biome.VERDANT_BASIN,
    val pop: Int = 0, val species: List<SpeciesStat> = emptyList(), val generation: Int = 0,
    val temp: Float = 0f, val humidity: Float = 0f, val water: Float = 0f, val vegetation: Float = 0f,
    val stability: Float = 0f, val energyRes: Float = 0f, val weather: Weather = Weather.CLEAR, val day: Float = 0f,
    val speed: Int = 1, val selected: SelectedInfo? = null, val ground: GroundInfo? = null,
    val challenge: ChallengeStatus? = null, val tool: Tool = Tool.INSPECT, val history: List<StatSample> = emptyList(),
    val simTime: Float = 0f, val born: Int = 0, val died: Int = 0, val weatherLocked: Boolean = false, val tempOffset: Float = 0f
)

/** Owns the running world. Simulation ticks on a background coroutine; the renderer reads immutable frames. */
class SimulationHost(private val repo: Repository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private var world: World? = null
    private var ecoId = -1L
    private var ecoName = ""
    private var challenge = Challenge(ChallengeType.NONE, 0)
    private var challengeDone = false
    private var ground: GroundInfo? = null
    private var job: Job? = null

    @Volatile var frame: WorldFrame? = null
    @Volatile var selectedId = -1
    @Volatile var tool = Tool.INSPECT
    @Volatile var follow = false
    @Volatile var speed = 1
    @Volatile var ecoMode = false
    @Volatile var sceneKey = ""
    @Volatile var sceneSeed = 0L
    @Volatile var sceneBiome = Biome.VERDANT_BASIN
    @Volatile private var foreground = false
    val species = ConcurrentHashMap<String, Species>()
    val hud = MutableStateFlow(Hud())

    fun setSpecies(list: List<Species>) { list.forEach { species[it.id] = it } }

    suspend fun create(name: String, biome: Biome, seed: Long, mods: Modifiers, ch: Challenge, founders: List<Species>): Long {
        val w = withContext(Dispatchers.Default) {
            World(seed, biome, mods).also { for (s in founders) { species[s.id] = s; it.introduce(s, 6) }; it.events.clear() }
        }
        val now = System.currentTimeMillis()
        return repo.insertEcosystem(EcosystemEntity(name = name.ifBlank { "Ecosystem" }, biome = biome.name, seed = seed, createdAt = now,
            updatedAt = now, simTime = 0f, tempOffset = mods.tempOffset, dryness = mods.dryness, volatility = mods.volatility,
            challengeType = ch.type.name, challengeTarget = ch.target, challengeDone = false, stateJson = WorldCodec.encode(w)))
    }

    suspend fun load(id: Long) {
        saveNow()
        val e = repo.getEcosystem(id) ?: return
        setSpecies(repo.speciesOnce())
        val biome = Biome.parse(e.biome) ?: Biome.VERDANT_BASIN
        val w = withContext(Dispatchers.Default) {
            WorldCodec.decode(e.stateJson) { species[it] } ?: World(e.seed, biome, Modifiers(e.tempOffset, e.dryness, e.volatility))
        }
        synchronized(lock) {
            world = w; ecoId = id; ecoName = e.name; selectedId = -1; ground = null
            challenge = Challenge(runCatching { ChallengeType.valueOf(e.challengeType) }.getOrDefault(ChallengeType.NONE), e.challengeTarget)
            challengeDone = e.challengeDone
            sceneSeed = w.seed; sceneBiome = w.biome; sceneKey = "$id:${w.seed}"
            frame = w.frame(100, System.nanoTime())
        }
        publish()
        if (foreground) start()
    }

    fun unload() {
        job?.cancel(); job = null
        synchronized(lock) { world = null; frame = null; sceneKey = ""; selectedId = -1; ecoId = -1 }
        hud.value = Hud()
    }

    fun onForeground() { foreground = true; if (world != null) start() }
    fun onBackground() { foreground = false; job?.cancel(); job = null; scope.launch { saveNow() } }

    private fun start() {
        job?.cancel()
        job = scope.launch {
            var lastSave = SystemClock.elapsedRealtime()
            var n = 0
            while (isActive) {
                val interval = if (ecoMode) 200 else 100
                val t0 = SystemClock.elapsedRealtime()
                var events: List<WorldEvent> = emptyList(); var w: World? = null
                synchronized(lock) {
                    w = world
                    val ww = w
                    if (ww != null) {
                        ww.beginBatch()
                        repeat(speed.coerceAtLeast(0) * (interval / 100)) { ww.step() }
                        frame = ww.frame(interval, System.nanoTime())
                        events = ArrayList(ww.events); ww.events.clear()
                    }
                }
                if (events.isNotEmpty()) processEvents(w!!, events)
                if (++n % 3 == 0) publish()
                if (t0 - lastSave > 20000) { lastSave = t0; saveNow() }
                delay((interval - (SystemClock.elapsedRealtime() - t0)).coerceAtLeast(5))
            }
        }
    }

    private suspend fun processEvents(w: World, events: List<WorldEvent>) {
        for (ev in events) {
            when (ev) {
                is WorldEvent.Divergence -> {
                    var child: Species? = null
                    synchronized(lock) {
                        val parent = species[w.lineage[ev.sp]] ?: w.species[ev.sp]
                        val base = parent.name.replace(Regex(" G\\d+$"), "")
                        val c = SpeciesFactory.child(parent, "$base G${ev.gen}", Genome.of(ev.mean), ev.gen, System.currentTimeMillis(), ecoName)
                        species[c.id] = c; w.lineage[ev.sp] = c.id; child = c
                    }
                    child?.let {
                        repo.upsertSpecies(it, "evolved")
                        record("DIVERGENCE", it.id, ev.gen, ev.pop, ev.mean, "Traits drifted; a descendant lineage was recorded.")
                    }
                }
                is WorldEvent.Extinction -> {
                    val sp = w.species[ev.sp]
                    record("EXTINCTION", sp.id, 0, 0, sp.genome.toArray(), "${sp.name} died out in this ecosystem.")
                }
                is WorldEvent.Introduced -> if (ev.count > 0) {
                    val sp = w.species[ev.sp]
                    record("INTRODUCED", sp.id, sp.generation, ev.count, sp.genome.toArray(), "${ev.count} individuals of ${sp.name} introduced.")
                }
            }
        }
    }

    private suspend fun record(kind: String, speciesId: String, gen: Int, pop: Int, genome: FloatArray, note: String) {
        val t = world?.simTime ?: 0f
        repo.addEvolution(EvolutionEntity(ecosystemId = ecoId, simTime = t, speciesId = speciesId, kind = kind, generation = gen,
            population = pop, genome = genome.joinToString(",") { "%.3f".format(it) }, note = note, createdAt = System.currentTimeMillis()))
    }

    private fun publish() {
        var h: Hud? = null
        var done: Pair<Long, Boolean>? = null
        synchronized(lock) {
            val w = world ?: return
            val counts = IntArray(w.species.size)
            for (a in w.agents) counts[a.sp]++
            val stats = w.species.indices.map { SpeciesStat(w.species[it].id, w.species[it].name, counts[it], w.species[it].body.hue) }
            var sel: SelectedInfo? = null
            if (selectedId >= 0) {
                val a = w.agents.firstOrNull { it.id == selectedId }
                if (a != null) sel = SelectedInfo(a.id, w.species[a.sp].id, w.species[a.sp].name, a.energy, a.age, a.gen, a.g.copyOf())
                else selectedId = -1
            }
            var ch: ChallengeStatus? = null
            if (challenge.type != ChallengeType.NONE) {
                val p = challenge.progress(w)
                if (!challengeDone && p >= 1f) { challengeDone = true; done = ecoId to true }
                ch = ChallengeStatus(challenge.describe(), p, challengeDone)
            }
            h = Hud(true, ecoId, ecoName, w.biome, w.agents.size, stats, w.generationMax, w.temperature, w.humidity, w.water,
                w.vegAvg, w.stability, w.energyRes, w.weather, w.day, speed, sel, ground, ch, tool, ArrayList(w.history), w.simTime,
                w.totalBorn, w.totalDied, w.weatherLock != null, w.userTemp)
        }
        hud.value = h!!
        done?.let { scope.launch { repo.markChallengeDone(it.first) } }
    }

    suspend fun saveNow() {
        val json: String; val id: Long; val t: Float
        synchronized(lock) {
            val w = world ?: return
            json = WorldCodec.encode(w); id = ecoId; t = w.simTime
        }
        withContext(Dispatchers.IO) { repo.saveState(id, json, t) }
    }

    // ---- user actions ----
    fun select(id: Int) { selectedId = id; ground = null; publish() }
    fun setTool(t: Tool) { tool = t; publish() }
    fun setSpeed(s: Int) { speed = s; publish() }
    fun setWeather(w: Weather?) { synchronized(lock) { world?.weatherLock = w; if (w != null) world?.weather = w }; publish() }
    fun setTempOffset(v: Float) { synchronized(lock) { world?.userTemp = v }; publish() }
    fun setDay(v: Float) { synchronized(lock) { world?.day = v.coerceIn(0f, 0.999f) }; publish() }

    fun groundTap(x: Float, z: Float) {
        synchronized(lock) {
            val w = world ?: return
            when (tool) {
                Tool.NURTURE -> w.nurture(x, z)
                Tool.WATER -> w.addWater(0.05f, x, z)
                Tool.INSPECT -> {
                    val h = w.terrain.height(x, z)
                    ground = GroundInfo(h, w.biomass[Terrain.cellOf(z) * Terrain.GRID + Terrain.cellOf(x)], h - w.seaY())
                }
            }
        }
        publish()
    }

    fun place(sp: Species, count: Int) {
        synchronized(lock) { species[sp.id] = sp; world?.introduce(sp, count) }
    }

    fun resetEcosystem() {
        synchronized(lock) {
            val w = world ?: return
            val founders = w.species.toList()
            val nw = World(w.seed, w.biome, w.mods)
            for (s in founders) nw.introduce(s, 6)
            nw.events.clear()
            world = nw; selectedId = -1
        }
        publish()
    }

    fun currentSpeciesIds(): List<String> = synchronized(lock) { world?.species?.map { it.id } ?: emptyList() }
}
