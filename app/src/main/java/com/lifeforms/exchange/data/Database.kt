package com.lifeforms.exchange.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import kotlinx.coroutines.flow.Flow

@Dao
interface SpeciesDao {
    @Query("SELECT * FROM species ORDER BY addedAt DESC") fun all(): Flow<List<SpeciesEntity>>
    @Query("SELECT * FROM species") suspend fun allOnce(): List<SpeciesEntity>
    @Query("SELECT * FROM species WHERE id = :id") suspend fun get(id: String): SpeciesEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: SpeciesEntity): Long
    @Query("DELETE FROM species WHERE id = :id") suspend fun delete(id: String)
    @Query("SELECT COUNT(*) FROM species") suspend fun count(): Int
}

@Dao
interface EcosystemDao {
    @Query("SELECT * FROM ecosystems ORDER BY updatedAt DESC") fun all(): Flow<List<EcosystemEntity>>
    @Query("SELECT * FROM ecosystems WHERE id = :id") suspend fun get(id: Long): EcosystemEntity?
    @Insert suspend fun insert(e: EcosystemEntity): Long
    @Query("UPDATE ecosystems SET stateJson = :state, simTime = :t, updatedAt = :now WHERE id = :id")
    suspend fun saveState(id: Long, state: String, t: Float, now: Long)
    @Query("UPDATE ecosystems SET challengeDone = 1 WHERE id = :id") suspend fun markDone(id: Long)
    @Query("DELETE FROM ecosystems WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT COUNT(*) FROM ecosystems") suspend fun count(): Int
}

@Dao
interface EvolutionDao {
    @Insert suspend fun insert(e: EvolutionEntity)
    @Query("SELECT * FROM evolution WHERE ecosystemId = :eco ORDER BY id DESC LIMIT 300")
    fun forEcosystem(eco: Long): Flow<List<EvolutionEntity>>
    @Query("DELETE FROM evolution WHERE ecosystemId = :eco") suspend fun deleteFor(eco: Long)
}

@Dao
interface ExportDao {
    @Insert suspend fun insert(e: ExportEntity)
    @Query("SELECT * FROM exports ORDER BY id DESC LIMIT 200") fun all(): Flow<List<ExportEntity>>
}

@Database(entities = [SpeciesEntity::class, EcosystemEntity::class, EvolutionEntity::class, ExportEntity::class],
    version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun species(): SpeciesDao
    abstract fun ecosystems(): EcosystemDao
    abstract fun evolution(): EvolutionDao
    abstract fun exports(): ExportDao

    companion object {
        fun build(ctx: Context): AppDatabase =
            Room.databaseBuilder(ctx, AppDatabase::class.java, "lifeforms.db")
                .addMigrations(*Migrations.ALL)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
    }
}

/** Add a Migration here whenever the schema version is raised. */
object Migrations {
    val ALL: Array<Migration> = arrayOf()
}
