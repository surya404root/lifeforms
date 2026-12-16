package com.lifeforms.exchange

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lifeforms.exchange.config.*
import com.lifeforms.exchange.data.*
import com.lifeforms.exchange.engine.SimulationHost
import com.lifeforms.exchange.exchange.*
import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class ImportPreview(val species: Species?, val errors: List<String>, val duplicate: Boolean, val sameName: Boolean, val compat: CompatReport?)

class SpeciesItem(val species: Species, val source: String)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val lf = app as LifeformsApp
    val repo: Repository = lf.repo
    val prefs: Prefs = lf.prefs
    val host: SimulationHost = lf.host
    val audio = lf.audio

    val appPrefs: StateFlow<AppPrefs?> = prefs.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val powerSave = MutableStateFlow(false)
    val graphics: StateFlow<GraphicsSettings> = combine(prefs.flow, powerSave) { p, ps ->
        if (p.batteryAware && ps) GraphicsSettings.forPreset(GraphicsPreset.BATTERY_SAVER, true) else p.graphics
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GraphicsSettings())

    val species: StateFlow<List<SpeciesItem>> = repo.speciesFlow().asSpecies()
        .map { l -> l.map { SpeciesItem(it.first, it.second) } }
        .onEach { l -> host.setSpecies(l.map { it.species }) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val ecosystems: StateFlow<List<EcosystemEntity>> = repo.ecosystems().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val exports: StateFlow<List<ExportEntity>> = repo.exports().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val hud = host.hud
    val evolution: StateFlow<List<EvolutionEntity>> = appPrefs.map { it?.activeEco ?: -1L }.distinctUntilChanged()
        .flatMapLatest { repo.evolution(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            appPrefs.filterNotNull().map { it.activeEco }.distinctUntilChanged().collect { id ->
                if (id > 0) host.load(id)
            }
        }
        viewModelScope.launch {
            appPrefs.filterNotNull().collect { p ->
                audio.enabled = p.sound.enabled; audio.master = p.sound.master; audio.ambience = p.sound.ambience
                audio.creatures = p.sound.creatures; audio.ui = p.sound.ui
                host.speed = p.simSpeed
            }
        }
        viewModelScope.launch {
            // remember the GPU once a context exists so the auto preset can use it
            while (GpuInfo.renderer.isEmpty()) delay(500)
            if (appPrefs.value?.gpu != GpuInfo.renderer) prefs.setGpu(GpuInfo.renderer)
        }
    }

    fun setPowerSave(on: Boolean) { powerSave.value = on; host.ecoMode = on && (appPrefs.value?.batteryAware ?: true) }
    fun click() = audio.click(0)

    // ---- first run ----
    fun completeOnboarding() = viewModelScope.launch {
        if (repo.speciesOnce().isEmpty()) {
            val base = System.nanoTime()
            for (i in 0 until 3) {
                val seed = base + i * 7919L
                val (name, plan, genome) = SpeciesFactory.fromSeed(seed, if (i == 0) Biome.VERDANT_BASIN else null)
                repo.upsertSpecies(SpeciesFactory.build(name, seed, plan, genome, 0, emptyList(), "Home Terrarium", System.currentTimeMillis()), "starter")
            }
        }
        if (ecosystems.value.isEmpty()) {
            val founders = repo.speciesOnce().take(2)
            val id = host.create("Home Terrarium", Biome.VERDANT_BASIN, System.nanoTime(), Modifiers(), Challenge(ChallengeType.NONE, 0), founders)
            prefs.setActiveEco(id)
        }
        prefs.setOnboarded(true)
    }

    fun createEcosystem(name: String, biome: Biome, seed: Long, mods: Modifiers, ch: Challenge, founderIds: List<String>, onDone: () -> Unit = {}) =
        viewModelScope.launch {
            val founders = species.value.filter { it.species.id in founderIds }.map { it.species }
            val id = host.create(name, biome, seed, mods, ch, founders)
            prefs.setActiveEco(id); onDone()
        }

    fun switchEcosystem(id: Long) = viewModelScope.launch { prefs.setActiveEco(id) }
    fun deleteEcosystem(id: Long) = viewModelScope.launch {
        val wasActive = appPrefs.value?.activeEco == id
        repo.deleteEcosystem(id)
        if (wasActive) {
            val next = ecosystems.value.firstOrNull { it.id != id }?.id ?: -1L
            if (next < 0) host.unload()
            prefs.setActiveEco(next)
        }
    }

    // ---- species ----
    fun saveSpecies(sp: Species, source: String = "created", onDone: (Boolean) -> Unit = {}) = viewModelScope.launch { onDone(repo.upsertSpecies(sp, source)) }
    fun deleteSpecies(id: String) = viewModelScope.launch { repo.deleteSpecies(id) }
    fun place(sp: Species, count: Int = 4) { host.place(sp, count); audio.click(1) }

    fun preview(text: String): ImportPreview {
        return when (val r = Passport.parse(text)) {
            is ParseResult.Fail -> ImportPreview(null, r.errors, false, false, null)
            is ParseResult.Ok -> {
                val sp = r.species
                val dup = species.value.any { it.species.id == sp.id }
                val sameName = species.value.any { it.species.name.equals(sp.name, true) && it.species.id != sp.id }
                ImportPreview(sp, emptyList(), dup, sameName, Passport.compatibility(sp, hud.value.biome))
            }
        }
    }

    fun commitImport(sp: Species, place: Boolean) = viewModelScope.launch {
        repo.upsertSpecies(sp, "imported"); repo.addExport(sp, "IMPORT", "Imported from ${sp.origin}")
        if (place) host.place(sp, 4)
    }

    fun logExport(sp: Species, kind: String, detail: String) = viewModelScope.launch { repo.addExport(sp, kind, detail) }

    suspend fun runTrial(sp: Species, biome: Biome, progress: (Float) -> Unit): TrialResult =
        withContext(Dispatchers.Default) { TrialRunner.run(sp, biome, sp.seed xor biome.ordinal.toLong(), 3000, progress) }

    // ---- settings ----
    fun setGraphics(g: GraphicsSettings) = viewModelScope.launch { prefs.setGraphics(g) }
    fun setSound(s: SoundSettings) = viewModelScope.launch { prefs.setSound(s) }
    fun setBatteryAware(v: Boolean) = viewModelScope.launch { prefs.setBatteryAware(v) }
    fun setSpeed(v: Int) { host.setSpeed(v); viewModelScope.launch { prefs.setSpeed(v) } }
    fun deleteAllData() = viewModelScope.launch {
        host.unload(); repo.clearAll(); prefs.clear()
    }
}
