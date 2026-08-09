package com.minduel.core.realtime.command

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.util.UUID

public data class MatchAcceptCommand(
    public val schemaVersion: String,
    public val clientCommandId: UUID,
    public val battleId: UUID,
    public val expectedSequence: Long,
    public val sentAt: OffsetDateTime,
    public val decision: Decision,
    public val matchId: UUID,
    public val expectedLeaseVersion: Long,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(expectedSequence >= 0)
        require(expectedLeaseVersion >= 0)
    }

    public enum class Decision { ACCEPT, DECLINE }

    public fun toJsonString(): String {
        val envelope: JsonElement =
            buildJsonObject {
                put("schemaVersion", schemaVersion)
                put("clientCommandId", clientCommandId.toString())
                put("type", "MATCH_ACCEPT")
                put("battleId", battleId.toString())
                put("expectedSequence", expectedSequence)
                put("sentAt", sentAt.toString())
                put(
                    "payload",
                    buildJsonObject {
                        put("decision", decision.name)
                        put("matchId", matchId.toString())
                        put("expectedLeaseVersion", expectedLeaseVersion)
                    },
                )
            }
        return Json.encodeToString(JsonElement.serializer(), envelope)
    }
}
