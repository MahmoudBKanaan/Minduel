package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

public class RoundStartedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableRoundState(): Unit {
        val event = RoundStartedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableRoundState()
        val reduced = RoundStartedEventReducer.reduce(original, event)
        assertEquals(1, reduced.roundNumber)
        assertEquals(ParticipantSeat.A, reduced.firstSpeakerSeat)
        assertEquals(6L, reduced.lastSequence)
        assertNull(original.questionVersionId)
    }

    @Test public fun goldenExcludesHiddenScoringAndRecipientFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("hiddenRubric", "answerKey", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/round-started.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared round-started golden fixture not found")
    }
}
