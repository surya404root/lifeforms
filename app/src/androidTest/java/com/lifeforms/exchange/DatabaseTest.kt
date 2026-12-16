package com.lifeforms.exchange

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifeforms.exchange.data.*
import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.SpeciesFactory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import kotlinx.coroutines.flow.first
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = Repository(db)
    }

    @After fun close() = db.close()

    private fun sample() = SpeciesFactory.fromSeed(77).let { (n, p, g) -> SpeciesFactory.build(n, 77, p, g, 0, emptyList(), "Test", 1L) }

    @Test fun speciesRoundTripAndDuplicate() = runBlocking {
        val sp = sample()
        assertTrue(repo.upsertSpecies(sp, "created"))
        assertFalse(repo.upsertSpecies(sp, "imported"))
        assertEquals(sp, repo.getSpecies(sp.id))
        repo.deleteSpecies(sp.id)
        assertNull(repo.getSpecies(sp.id))
    }

    @Test fun ecosystemStateSaves() = runBlocking {
        val w = World(1L, Biome.AZURE_ATOLLS, Modifiers())
        val id = repo.insertEcosystem(EcosystemEntity(name = "T", biome = w.biome.name, seed = 1L, createdAt = 1L, updatedAt = 1L, simTime = 0f,
            tempOffset = 0f, dryness = 0f, volatility = 0f, challengeType = "NONE", challengeTarget = 0, challengeDone = false, stateJson = WorldCodec.encode(w)))
        repo.saveState(id, "{}", 12f)
        assertEquals(12f, repo.getEcosystem(id)!!.simTime, 0.001f)
        repo.deleteEcosystem(id)
        assertNull(repo.getEcosystem(id))
    }

    @Test fun exportHistory() = runBlocking {
        val sp = sample(); repo.addExport(sp, "FILE", "x")
        assertEquals(1, db.exports().all().let { f -> runBlocking { f.first().size } })
    }
}
