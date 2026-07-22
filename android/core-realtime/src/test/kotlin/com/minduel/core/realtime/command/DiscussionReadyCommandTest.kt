package com.minduel.core.realtime.command

import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

public class DiscussionReadyCommandTest {
    @Test
    public fun serialisesExactDiscussionReadyEnvelope(): Unit {
        val command = command()
        val json = Json.parseToJsonElement(command.toJsonString()).jsonObject
        assertEquals(
            setOf("schemaVersion", "clientCommandId", "type", "battleId", "expectedSequence", "sentAt", "payload"),
            json.keys,
        )
        assertEquals("DISCUSSION_READY", json.getValue("type").jsonPrimitive.content)
        assertEquals(command.clientCommandId.toString(), json.getValue("clientCommandId").jsonPrimitive.content)
        assertEquals("7", json.getValue("expectedSequence").jsonPrimitive.content)
        assertEquals("true", json.getValue("payload").jsonObject.getValue("ready").jsonPrimitive.content)
    }

    @Test(expected = IllegalArgumentException::class)
    public fun rejectsNegativeSequence(): Unit { command().copy(expectedSequence = -1) }

    @Test(expected = IllegalArgumentException::class)
    public fun rejectsRoundOutsideContract(): Unit { command().copy(roundNumber = 11) }

    private fun command(): DiscussionReadyCommand = DiscussionReadyCommand(
        "1.0", UUID.randomUUID(), UUID.randomUUID(), 7,
        OffsetDateTime.parse("2026-07-19T00:00:00Z"), 3, true, false,
    )
}
