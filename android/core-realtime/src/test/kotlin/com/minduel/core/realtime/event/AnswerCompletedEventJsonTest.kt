package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

public class AnswerCompletedEventJsonTest {
    @Test public fun parsesSharedGoldenAndClosesMatchingImmutableTurn(): Unit {
        val event = AnswerCompletedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableAnswerTurnState(
            event.battleId, event.roundNumber, event.answerTurnId, event.speakerSeat,
            OffsetDateTime.parse("2026-07-19T00:08:00Z"),
            OffsetDateTime.parse("2026-07-19T00:07:50Z"), true, 7,
        )
        val reduced = AnswerCompletedEventReducer.reduce(original, event)
        assertFalse(reduced.active)
        assertEquals(8L, reduced.lastSequence)
        assertTrue(original.active)
    }

    @Test public fun goldenExcludesAudioScoreAndRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("audio", "audioReference", "transcript", "score", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/answer-completed.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared answer-completed golden fixture not found")
    }
}
