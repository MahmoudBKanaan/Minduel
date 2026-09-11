package com.minduel.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert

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

    @Upsert
    public suspend fun upsert(item: BattleHistoryEntity)

    @Query("DELETE FROM battle_history WHERE completedAtEpochMillis < :cutoffEpochMillis")
    public suspend fun deleteOlderThan(cutoffEpochMillis: Long)
}

@Entity(tableName = "assessment_draft")
public data class AssessmentDraftEntity(
    @PrimaryKey public val assessmentVersionId: String,
    public val answersJson: String,
    public val clientRevision: Long,
    public val updatedAtEpochMillis: Long,
)

@Dao
public interface AssessmentDraftDao {
    @Query("SELECT * FROM assessment_draft LIMIT 1")
    public suspend fun load(): AssessmentDraftEntity?

    @Upsert
    public suspend fun upsert(draft: AssessmentDraftEntity)

    @Query("DELETE FROM assessment_draft")
    public suspend fun clear()
}

@Entity(tableName = "catalogue_cache")
public data class CatalogueCacheEntity(
    @PrimaryKey public val cacheKey: String,
    public val approvedVersion: String,
    public val language: String,
    public val payloadJson: String,
    public val expiresAtEpochMillis: Long,
)

@Dao
public interface CatalogueCacheDao {
    @Query("SELECT * FROM catalogue_cache WHERE cacheKey = :cacheKey AND expiresAtEpochMillis > :nowEpochMillis")
    public suspend fun findFresh(
        cacheKey: String,
        nowEpochMillis: Long,
    ): CatalogueCacheEntity?

    @Upsert
    public suspend fun upsert(entry: CatalogueCacheEntity)

    @Query("DELETE FROM catalogue_cache WHERE expiresAtEpochMillis <= :nowEpochMillis")
    public suspend fun deleteExpired(nowEpochMillis: Long)
}

@Entity(tableName = "active_battle_recovery")
public data class ActiveBattleRecoveryEntity(
    @PrimaryKey public val battleId: String,
    public val lastAcknowledgedSequence: Long,
    public val controlEndpointKey: String,
    public val mediaParticipantIdentity: String?,
    public val updatedAtEpochMillis: Long,
)

@Dao
public interface ActiveBattleRecoveryDao {
    @Query("SELECT * FROM active_battle_recovery LIMIT 1")
    public suspend fun load(): ActiveBattleRecoveryEntity?

    @Upsert
    public suspend fun upsert(metadata: ActiveBattleRecoveryEntity)

    @Query("DELETE FROM active_battle_recovery")
    public suspend fun clear()
}

@Database(
    entities = [
        BattleHistoryEntity::class,
        AssessmentDraftEntity::class,
        CatalogueCacheEntity::class,
        ActiveBattleRecoveryEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
public abstract class MinduelDatabase : RoomDatabase() {
    public abstract fun battleHistoryDao(): BattleHistoryDao

    public abstract fun assessmentDraftDao(): AssessmentDraftDao

    public abstract fun catalogueCacheDao(): CatalogueCacheDao

    public abstract fun activeBattleRecoveryDao(): ActiveBattleRecoveryDao
}
