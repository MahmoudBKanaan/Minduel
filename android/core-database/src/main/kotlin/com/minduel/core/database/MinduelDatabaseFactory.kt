package com.minduel.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

public object MinduelDatabaseFactory {
    public fun create(context: Context): MinduelDatabase =
        Room
            .databaseBuilder(context.applicationContext, MinduelDatabase::class.java, "minduel-local.db")
            .addMigrations(Migration1To2)
            .build()

    private val Migration1To2 =
        object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `assessment_draft` (`assessmentVersionId` TEXT NOT NULL, `answersJson` TEXT NOT NULL, `clientRevision` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`assessmentVersionId`))""",
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `catalogue_cache` (`cacheKey` TEXT NOT NULL, `approvedVersion` TEXT NOT NULL, `language` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `expiresAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`))""",
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `active_battle_recovery` (`battleId` TEXT NOT NULL, `lastAcknowledgedSequence` INTEGER NOT NULL, `controlEndpointKey` TEXT NOT NULL, `mediaParticipantIdentity` TEXT, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`battleId`))""",
                )
            }
        }
}
