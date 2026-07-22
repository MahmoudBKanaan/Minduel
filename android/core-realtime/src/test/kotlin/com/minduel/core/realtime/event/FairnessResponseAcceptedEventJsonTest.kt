package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class FairnessResponseAcceptedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableFairnessState(): Unit {
        val event = FairnessResponseAcceptedEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableFairnessResponseState()
        val reduced = FairnessResponseAcceptedEventReducer.reduce(original, event)
        assertTrue(reduced.accepted)
        assertEquals(AcceptedFairnessResponse.UNFAIR, reduced.response)
        assertEquals(12L, reduced.lastSequence)
        assertNull(original.response)
    }

    @Test public fun goldenExcludesStrikeAndRecipientSensitiveFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("strikeCreated", "strikeCount", "strikeTotal", "vector", "privateIdentity", "reportNotes")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/fairness-response-accepted.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared fairness-response-accepted golden fixture not found")
    }
}
