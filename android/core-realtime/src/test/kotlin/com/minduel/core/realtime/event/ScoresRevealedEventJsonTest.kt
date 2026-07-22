package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class ScoresRevealedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesParticipantSpecificReveal(): Unit {
        val event = ScoresRevealedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableScoreRevealState()
        val reduced = ScoresRevealedEventReducer.reduce(original, event)
        assertTrue(reduced.revealed)
        assertEquals(7, reduced.receivedScore)
        assertEquals(OpponentReceivedState.REVEALED, reduced.opponentReceivedState)
        assertEquals(11L, reduced.lastSequence)
        assertNull(original.receivedScore)
    }

    @Test public fun goldenExcludesOpponentScoreStrikesAndRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("opponentScore", "scorerAccountId", "strike", "strikeTotal", "vector", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/scores-revealed.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared scores-revealed golden fixture not found")
    }
}
