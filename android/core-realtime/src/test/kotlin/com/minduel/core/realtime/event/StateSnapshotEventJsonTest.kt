package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

public class StateSnapshotEventJsonTest {
    @Test public fun parsesSharedGoldenAndReplacesImmutableBattleState(): Unit {
        val json = Files.readString(findFixture())
        val event = StateSnapshotEvent.fromJsonString(json)
        val original = ImmutableBattleState()
        val reduced = StateSnapshotEventReducer.reduce(original, event)
        assertEquals(15L, reduced.sequence)
        assertEquals("ACTIVE", reduced.state)
        assertEquals(2, reduced.roundNumber)
        assertEquals("BlueFalcon", reduced.opponentAlias)
        assertEquals(8, reduced.ownSubmittedScore)
        assertNull(reduced.receivedScore)
        assertEquals(-1L, original.sequence)
    }

    @Test public fun goldenExcludesRecipientForbiddenFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes", "opponentSubmittedScore")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/state-snapshot.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared state-snapshot golden fixture not found")
    }
}
