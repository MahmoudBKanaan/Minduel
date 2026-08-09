package com.minduel.core.realtime.command

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.util.UUID

public enum class HeartbeatClientState { ACTIVE, BACKGROUND, RECONNECTING }

public data class HeartbeatCommand(
    public val schemaVersion: String,
    public val clientCommandId: UUID,
    public val battleId: UUID,
    public val expectedSequence: Long,
    public val sentAt: OffsetDateTime,
    public val lastReceivedSequence: Long,
    public val clientState: HeartbeatClientState,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(expectedSequence >= 0)
        require(lastReceivedSequence >= 0)
    }

    public fun toJsonString(): String {
        val envelope: JsonElement =
            buildJsonObject {
                put("schemaVersion", schemaVersion)
                put("clientCommandId", clientCommandId.toString())
                put("type", "HEARTBEAT")
                put("battleId", battleId.toString())
                put("expectedSequence", expectedSequence)
                put("sentAt", sentAt.toString())
                put(
                    "payload",
                    buildJsonObject {
                        put("lastReceivedSequence", lastReceivedSequence)
                        put("clientState", clientState.name)
                    },
                )
            }
        return Json.encodeToString(JsonElement.serializer(), envelope)
    }
}
