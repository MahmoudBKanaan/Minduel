package com.minduel.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "battle_history")
public data class BattleHistoryEntity(
    @PrimaryKey public val battleId: String,
    public val resultVersionId: String,
    public val completedAtEpochMillis: Long,
)

@Dao
public interface BattleHistoryDao {
    @Query("SELECT * FROM battle_history WHERE battleId = :battleId")
    public suspend fun findById(battleId: String): BattleHistoryEntity?
}

@Database(
    entities = [BattleHistoryEntity::class],
    version = 1,
    exportSchema = true,
)
public abstract class MinduelDatabase : RoomDatabase() {
    public abstract fun battleHistoryDao(): BattleHistoryDao
}
