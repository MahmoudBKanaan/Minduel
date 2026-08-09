package com.minduel.core.database

import androidx.room.RoomDatabase
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Test

class MinduelDatabaseTest {
    @Test
    fun invariantHolds() {
        assertTrue(RoomDatabase::class.java.isAssignableFrom(MinduelDatabase::class.java))
        val source = Path.of("src/main/kotlin/com/minduel/core/database/MinduelDatabase.kt").toFile().readText()
        listOf(
            "AssessmentDraftEntity::class",
            "CatalogueCacheEntity::class",
            "ActiveBattleRecoveryEntity::class",
            "BattleHistoryEntity::class",
        ).forEach { assertTrue("Missing Room entity $it", source.contains(it)) }
    }
}
