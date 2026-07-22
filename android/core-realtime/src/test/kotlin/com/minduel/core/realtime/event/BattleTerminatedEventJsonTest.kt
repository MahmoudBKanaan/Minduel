package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

public class BattleTerminatedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableTermination(): Unit {
        val event = BattleTerminatedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableBattleTerminationState()
        val reduced = BattleTerminatedEventReducer.reduce(original, event)
        assertTrue(reduced.terminated)
        assertEquals("SAFETY", reduced.reason)
        assertEquals("NOT_AVAILABLE", reduced.resultStatus)
        assertTrue(reduced.reportAllowed)
        assertFalse(reduced.experienceAwarded)
        assertEquals(-1L, original.lastSequence)
    }

    @Test public fun goldenExcludesRecipientForbiddenFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes", "moderationReason", "reporterAccountId")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/battle-terminated.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared battle-terminated golden fixture not found")
    }
}
