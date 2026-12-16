package com.lifeforms.exchange

import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.*
import org.junit.Assert.*
import org.junit.Test

class WorldTest {
    private fun species(seed: Long, biome: Biome = Biome.VERDANT_BASIN): Species {
        val (n, p, g) = SpeciesFactory.fromSeed(seed, biome)
        return SpeciesFactory.build(n, seed, p, g, 0, emptyList(), "Test", 1L)
    }

    private fun world(): World {
        val w = World(1234L, Biome.VERDANT_BASIN, Modifiers())
        w.introduce(species(1), 6); w.introduce(species(2), 6)
        w.events.clear()
        return w
    }

    private fun run(w: World, steps: Int) { repeat(steps) { w.step(); w.events.clear() } }

    private fun signature(w: World): String =
        "${w.agents.size}|${w.generationMax}|${w.agents.sumOf { (it.x + it.z).toDouble() }}|${w.water}|${w.biomass.sum()}"

    @Test fun deterministic() {
        val a = world(); val b = world()
        run(a, 600); run(b, 600)
        assertEquals(signature(a), signature(b))
    }

    @Test fun saveAndRestoreContinuesIdentically() {
        val list = listOf(species(1), species(2)).associateBy { it.id }
        val a = world(); run(a, 300)
        val json = WorldCodec.encode(a)
        val b = WorldCodec.decode(json) { list[it] }!!
        run(a, 300); run(b, 300)
        assertEquals(signature(a), signature(b))
    }

    @Test fun valuesStayFinite() {
        val w = world(); run(w, 1500)
        assertTrue(w.agents.all { it.x.isFinite() && it.z.isFinite() && it.energy.isFinite() })
        assertTrue(w.agents.size <= Rules.MAX_POP)
        assertTrue(w.water in 0f..1f)
    }

    @Test fun vegetationDependsOnWater() {
        val wet = World(5L, Biome.VERDANT_BASIN, Modifiers()); val dry = World(5L, Biome.VERDANT_BASIN, Modifiers(dryness = 1.5f))
        wet.weatherLock = Weather.RAIN; dry.weatherLock = Weather.CLEAR
        run(wet, 2000); run(dry, 2000)
        assertTrue(wet.water > dry.water)
    }

    @Test fun trialIsRepeatable() {
        val sp = species(3)
        val a = TrialRunner.run(sp, Biome.VERDANT_BASIN, 9L, 800)
        val b = TrialRunner.run(sp, Biome.VERDANT_BASIN, 9L, 800)
        assertEquals(a.finalPop, b.finalPop)
        assertEquals(a.peakPop, b.peakPop)
    }

    @Test fun discoveryIsStable() {
        assertEquals(Discovery.page(2).map { it.seed }, Discovery.page(2).map { it.seed })
    }
}
