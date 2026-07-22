package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class RoundCompletedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableRoundCompletion(): Unit {
        val event = RoundCompletedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableRoundCompletionState()
        val reduced = RoundCompletedEventReducer.reduce(original, event)
        assertTrue(reduced.roundCompleted)
        assertEquals(1, reduced.completedRoundNumber)
        assertEquals(2, reduced.nextRoundNumber)
        assertEquals(14L, reduced.lastSequence)
        assertNull(original.completedRoundNumber)
    }

    @Test public fun goldenExcludesScoresAndRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("seatAScore", "seatBScore", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/round-completed.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared round-completed golden fixture not found")
    }
}
