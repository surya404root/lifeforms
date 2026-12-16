package com.lifeforms.exchange.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "species")
data class SpeciesEntity(
    @PrimaryKey val id: String, val name: String, val generation: Int, val parentIds: String,
    val origin: String, val createdAt: Long, val source: String, val addedAt: Long, val json: String
)

@Entity(tableName = "ecosystems")
data class EcosystemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val biome: String, val seed: Long,
    val createdAt: Long, val updatedAt: Long, val simTime: Float, val tempOffset: Float, val dryness: Float,
    val volatility: Float, val challengeType: String, val challengeTarget: Int, val challengeDone: Boolean,
    val stateJson: String
)

@Entity(tableName = "evolution", indices = [Index("ecosystemId")])
data class EvolutionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val ecosystemId: Long, val simTime: Float,
    val speciesId: String, val kind: String, val generation: Int, val population: Int,
    val genome: String, val note: String, val createdAt: Long
)

@Entity(tableName = "exports")
data class ExportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val speciesId: String, val speciesName: String,
    val kind: String, val detail: String, val createdAt: Long
)
