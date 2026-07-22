package com.minduel.core.database
import androidx.room.RoomDatabase
import org.junit.Assert.assertTrue
import org.junit.Test
class MinduelDatabaseTest {
    @Test fun invariantHolds() {
        assertTrue(RoomDatabase::class.java.isAssignableFrom(MinduelDatabase::class.java))
    }
}

