package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

public class ExperienceUpdatedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableProgression(): Unit {
        val event = ExperienceUpdatedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableProgressionState()
        val reduced = ExperienceUpdatedEventReducer.reduce(original, event)
        assertEquals(1000L, reduced.experienceTotal)
        assertEquals(120L, reduced.lastGain)
        assertEquals("progression.conversation_pathfinder", reduced.titleKey)
        assertEquals("1.0", reduced.progressionVersion)
        assertEquals(-1L, original.lastSequence)
    }

    @Test public fun goldenExcludesRecipientForbiddenFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes", "otherParticipantTotals")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/experience-updated.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared experience-updated golden fixture not found")
    }
}
