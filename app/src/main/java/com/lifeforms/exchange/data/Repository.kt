package com.lifeforms.exchange.data

import com.lifeforms.exchange.exchange.ParseResult
import com.lifeforms.exchange.exchange.Passport
import com.lifeforms.exchange.species.Species
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class Repository(val db: AppDatabase) {
    fun speciesFlow(): Flow<List<SpeciesEntity>> = db.species().all()
    fun ecosystems(): Flow<List<EcosystemEntity>> = db.ecosystems().all()
    fun evolution(eco: Long): Flow<List<EvolutionEntity>> = db.evolution().forEcosystem(eco)
    fun exports(): Flow<List<ExportEntity>> = db.exports().all()

    suspend fun getSpecies(id: String): Species? = db.species().get(id)?.let { toSpecies(it) }
    suspend fun speciesOnce(): List<Species> = db.species().allOnce().mapNotNull { toSpecies(it) }
    suspend fun hasSpecies(id: String) = db.species().get(id) != null

    /** Returns false when a species with the same id already exists. */
    suspend fun upsertSpecies(sp: Species, source: String): Boolean =
        db.species().insert(SpeciesEntity(sp.id, sp.name, sp.generation, sp.parentIds.joinToString(","), sp.origin,
            sp.createdAt, source, System.currentTimeMillis(), Passport.toJson(sp))) != -1L

    suspend fun deleteSpecies(id: String) = db.species().delete(id)
    suspend fun getEcosystem(id: Long) = db.ecosystems().get(id)
    suspend fun insertEcosystem(e: EcosystemEntity) = db.ecosystems().insert(e)
    suspend fun saveState(id: Long, json: String, t: Float) = db.ecosystems().saveState(id, json, t, System.currentTimeMillis())
    suspend fun markChallengeDone(id: Long) = db.ecosystems().markDone(id)
    suspend fun deleteEcosystem(id: Long) { db.ecosystems().delete(id); db.evolution().deleteFor(id) }
    suspend fun addEvolution(e: EvolutionEntity) = db.evolution().insert(e)
    suspend fun addExport(sp: Species, kind: String, detail: String) =
        db.exports().insert(ExportEntity(speciesId = sp.id, speciesName = sp.name, kind = kind, detail = detail, createdAt = System.currentTimeMillis()))
    suspend fun clearAll() { withContext(Dispatchers.IO) { db.clearAllTables() } }

    companion object {
        fun toSpecies(e: SpeciesEntity): Species? = (Passport.parse(e.json) as? ParseResult.Ok)?.species
    }
}

fun Flow<List<SpeciesEntity>>.asSpecies(): Flow<List<Pair<Species, String>>> =
    map { list -> list.mapNotNull { e -> Repository.toSpecies(e)?.let { it to e.source } } }
