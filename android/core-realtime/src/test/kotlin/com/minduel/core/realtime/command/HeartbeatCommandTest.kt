package com.minduel.core.realtime.command

import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

public class HeartbeatCommandTest {
    @Test public fun serialisesExactHeartbeatEnvelope(): Unit {
        val command = command()
        val json = Json.parseToJsonElement(command.toJsonString()).jsonObject
        assertEquals(
            setOf("schemaVersion", "clientCommandId", "type", "battleId", "expectedSequence", "sentAt", "payload"),
            json.keys,
        )
        assertEquals("HEARTBEAT", json.getValue("type").jsonPrimitive.content)
        assertEquals(command.clientCommandId.toString(), json.getValue("clientCommandId").jsonPrimitive.content)
        assertEquals("7", json.getValue("expectedSequence").jsonPrimitive.content)
        assertEquals("RECONNECTING", json.getValue("payload").jsonObject.getValue("clientState").jsonPrimitive.content)
    }

    @Test(expected = IllegalArgumentException::class)
    public fun rejectsNegativeExpectedSequence(): Unit { command().copy(expectedSequence = -1) }

    @Test(expected = IllegalArgumentException::class)
    public fun rejectsNegativeLastReceivedSequence(): Unit { command().copy(lastReceivedSequence = -1) }

    private fun command(): HeartbeatCommand = HeartbeatCommand(
        "1.0", UUID.randomUUID(), UUID.randomUUID(), 7,
        OffsetDateTime.parse("2026-07-19T00:00:00Z"), 6, HeartbeatClientState.RECONNECTING,
    )
}
