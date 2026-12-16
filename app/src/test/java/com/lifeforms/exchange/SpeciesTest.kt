package com.lifeforms.exchange

import com.lifeforms.exchange.exchange.ParseResult
import com.lifeforms.exchange.exchange.Passport
import com.lifeforms.exchange.sim.Biome
import com.lifeforms.exchange.species.*
import org.junit.Assert.*
import org.junit.Test

class SpeciesTest {
    private fun make(seed: Long): Species {
        val (n, p, g) = SpeciesFactory.fromSeed(seed)
        return SpeciesFactory.build(n, seed, p, g, 0, emptyList(), "Test", 1000L)
    }

    @Test fun sameSeedSameSpecies() {
        assertEquals(make(42), make(42))
        assertNotEquals(make(42).id, make(43).id)
    }

    @Test fun idFormat() = assertTrue(SpeciesFactory.ID_REGEX.matches(make(7).id))

    @Test fun passportRoundTrip() {
        val sp = make(99)
        val r = Passport.parse(Passport.toJson(sp, true))
        assertTrue(r is ParseResult.Ok)
        assertEquals(sp, (r as ParseResult.Ok).species)
    }

    @Test fun tamperedPassportRejected() {
        val json = Passport.toJson(make(5)).replace("\"speed\":", "\"speed\":0.999,\"x\":")
        assertTrue(Passport.parse(json) is ParseResult.Fail)
    }

    @Test fun editedGenomeRejected() {
        val sp = make(11)
        val json = Passport.toJson(sp)
        val edited = json.replace("\"hardiness\":" + (sp.genome.hardiness.milli() / 1000.0), "\"hardiness\":0.001")
        if (edited != json) assertTrue(Passport.parse(edited) is ParseResult.Fail)
    }

    @Test fun newerSchemaRejected() {
        val json = Passport.toJson(make(5)).replace("\"schemaVersion\":1", "\"schemaVersion\":2")
        val r = Passport.parse(json)
        assertTrue(r is ParseResult.Fail)
    }

    @Test fun garbageRejected() {
        assertTrue(Passport.parse("hello") is ParseResult.Fail)
        assertTrue(Passport.parse("{}") is ParseResult.Fail)
        assertTrue(Passport.parse("") is ParseResult.Fail)
    }

    @Test fun habitatSetsTemperaturePreference() {
        val cold = SpeciesFactory.defaultGenome(Biome.FROST_REACH, 1).tempPref
        val hot = SpeciesFactory.defaultGenome(Biome.AMBER_DUNES, 1).tempPref
        assertTrue(cold < hot)
    }
}
