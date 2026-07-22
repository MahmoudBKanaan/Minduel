package com.minduel.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "battle_history")
data class BattleHistoryEntity(
    @PrimaryKey val battleId: String,
    val resultVersionId: String,
    val completedAtEpochMillis: Long,
)

@Dao
interface BattleHistoryDao {
    @Query("SELECT * FROM battle_history WHERE battleId = :battleId")
    suspend fun findById(battleId: String): BattleHistoryEntity?
}

@Database(
    entities = [BattleHistoryEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class MinduelDatabase : RoomDatabase() {
    abstract fun battleHistoryDao(): BattleHistoryDao
}

