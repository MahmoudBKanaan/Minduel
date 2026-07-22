package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class RoundDiscussionStartedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableDiscussionState(): Unit {
        val event = RoundDiscussionStartedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableRoundDiscussionState()
        val reduced = RoundDiscussionStartedEventReducer.reduce(original, event)
        assertTrue(reduced.active)
        assertEquals(1, reduced.roundNumber)
        assertEquals(13L, reduced.lastSequence)
        assertNull(original.startedAt)
    }

    @Test public fun goldenExcludesRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/round-discussion-started.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared round-discussion-started golden fixture not found")
    }
}
