package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class AnswerTurnStartedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableAnswerTurnState(): Unit {
        val event = AnswerTurnStartedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableAnswerTurnState()
        val reduced = AnswerTurnStartedEventReducer.reduce(original, event)
        assertTrue(reduced.active)
        assertEquals(ParticipantSeat.A, reduced.speakerSeat)
        assertEquals(7L, reduced.lastSequence)
        assertNull(original.answerTurnId)
    }

    @Test public fun goldenExcludesAudioAndRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("audio", "audioTrackId", "recordingReference", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/answer-turn-started.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared answer-turn-started golden fixture not found")
    }
}
