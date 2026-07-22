package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

public class CompetitionSelectedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableSelectionState(): Unit {
        val event = CompetitionSelectedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableCompetitionSelectionState()
        val reduced = CompetitionSelectedEventReducer.reduce(original, event)
        assertEquals("Design a kinder city", reduced.title)
        assertEquals(CompetitionSelectionReason.COMMON, reduced.selectionReason)
        assertEquals(5L, reduced.lastSequence)
        assertNull(original.competitionVersionId)
    }

    @Test public fun goldenExcludesForbiddenRecipientFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("matchingRationale", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/competition-selected.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared competition-selected golden fixture not found")
    }
}
