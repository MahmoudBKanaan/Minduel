package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

public class MatchFoundEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableState(): Unit {
        val event = MatchFoundEvent.fromJsonString(Files.readString(findFixture()))
        val original = MatchmakingState()
        val reduced = MatchFoundEventReducer.reduce(original, event)
        assertEquals("CuriousFalcon", reduced.match.safeOpponent?.alias)
        assertEquals(QueueMode.RANDOM, reduced.match.mode)
        assertNull(reduced.queue.membershipId)
        assertEquals(-1L, original.match.lastSequence)
        assertEquals(1L, reduced.match.lastSequence)
    }

    @Test public fun goldenExcludesForbiddenRecipientFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/match-found.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared match-found golden fixture not found")
    }
}
