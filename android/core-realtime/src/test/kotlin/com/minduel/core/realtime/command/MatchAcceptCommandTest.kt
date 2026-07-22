package com.minduel.core.realtime.command

import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

public class MatchAcceptCommandTest {
    @Test
    public fun serialisesExactMatchAcceptEnvelope(): Unit {
        val command = command()
        val json = Json.parseToJsonElement(command.toJsonString()).jsonObject
        assertEquals(setOf("schemaVersion", "clientCommandId", "type", "battleId", "expectedSequence", "sentAt", "payload"), json.keys)
        assertEquals("MATCH_ACCEPT", json.getValue("type").jsonPrimitive.content)
        assertEquals(command.clientCommandId.toString(), json.getValue("clientCommandId").jsonPrimitive.content)
        assertEquals("2", json.getValue("expectedSequence").jsonPrimitive.content)
        assertFalse(json.containsKey("eventId"))
    }

    @Test(expected = IllegalArgumentException::class)
    public fun rejectsNegativeExpectedSequence(): Unit {
        command().copy(expectedSequence = -1)
    }

    private fun command(): MatchAcceptCommand = MatchAcceptCommand(
        schemaVersion = "1.0",
        clientCommandId = UUID.randomUUID(),
        battleId = UUID.randomUUID(),
        expectedSequence = 2,
        sentAt = OffsetDateTime.parse("2026-07-19T00:00:00Z"),
        decision = MatchAcceptCommand.Decision.ACCEPT,
        matchId = UUID.randomUUID(),
        expectedLeaseVersion = 1,
    )
}
