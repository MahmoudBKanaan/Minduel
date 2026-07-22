package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class BothScoresLockedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableLockState(): Unit {
        val event = BothScoresLockedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableScoreLockState()
        val reduced = BothScoresLockedEventReducer.reduce(original, event)
        assertTrue(reduced.bothScoresLocked)
        assertEquals(10L, reduced.lastSequence)
        assertNull(original.lockedAt)
    }

    @Test public fun goldenExcludesScoresAndRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("score", "seatAScore", "seatBScore", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/both-scores-locked.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared both-scores-locked golden fixture not found")
    }
}
