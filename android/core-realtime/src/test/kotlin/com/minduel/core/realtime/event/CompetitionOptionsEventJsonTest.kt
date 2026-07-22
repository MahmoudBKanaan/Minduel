package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

public class CompetitionOptionsEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableOptionsState(): Unit {
        val event = CompetitionOptionsEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableCompetitionOptionsState()
        val reduced = CompetitionOptionsEventReducer.reduce(original, event)
        assertEquals(2, reduced.options.size)
        assertEquals(1L, reduced.optionSetVersion)
        assertEquals(4L, reduced.lastSequence)
        assertEquals(0, original.options.size)
    }

    @Test public fun goldenExcludesForbiddenRecipientFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("alignmentScore", "vector", "strikeTotal", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/competition-options.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared competition-options golden fixture not found")
    }
}
