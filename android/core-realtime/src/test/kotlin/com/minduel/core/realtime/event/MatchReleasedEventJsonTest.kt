package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

public class MatchReleasedEventJsonTest {
    @Test public fun parsesSharedGoldenAndClearsImmutableMatchState(): Unit {
        val event = MatchReleasedEvent.fromJsonString(Files.readString(findFixture()))
        val state = MatchmakingState(match = ImmutableMatchState(matchId = event.matchId, lastSequence = 1))
        val reduced = MatchReleasedEventReducer.reduce(state, event)
        assertNull(reduced.match.matchId)
        assertEquals(MatchReleaseReason.EXPIRED, reduced.release.reason)
        assertEquals(2L, reduced.release.lastSequence)
        assertEquals(event.matchId, state.match.matchId)
    }

    @Test public fun goldenExcludesForbiddenRecipientFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/match-released.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared match-released golden fixture not found")
    }
}
