package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

public class BattleResultReadyEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableFinalResult(): Unit {
        val event = BattleResultReadyEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableBattleResultState()
        val reduced = BattleResultReadyEventReducer.reduce(original, event)
        assertEquals(true, reduced.resultReady)
        assertEquals("WIN", reduced.outcome)
        assertEquals(74.0, reduced.participantAdjustedScore)
        assertEquals(2, reduced.opponentStrikeTotal)
        assertEquals(120, reduced.experienceAward)
        assertEquals(-1L, original.lastSequence)
    }

    @Test public fun goldenExcludesActiveAndInternalFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes", "moderationData")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/battle-result-ready.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared battle-result-ready golden fixture not found")
    }
}
