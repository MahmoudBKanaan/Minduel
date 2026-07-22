package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class PeerScoreAcceptedEventJsonTest {
    @Test public fun parsesScorerGoldenAndReducesImmutableSubmissionState(): Unit {
        val event = PeerScoreAcceptedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutablePeerScoreSubmissionState()
        val reduced = PeerScoreAcceptedEventReducer.reduce(original, event)
        assertTrue(reduced.accepted)
        assertEquals(8, reduced.ownSubmittedScore)
        assertEquals(9L, reduced.lastSequence)
        assertNull(original.submittedScoreId)
    }

    @Test public fun goldenExcludesOpponentAndRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("opponentScore", "scoredParticipantId", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/peer-score-accepted.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared peer-score-accepted golden fixture not found")
    }
}
