package com.minduel.core.realtime.command

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.util.UUID

public enum class FairnessResponse { FAIR, UNFAIR }

public data class SubmitFairnessResponseCommand(
    public val schemaVersion: String,
    public val clientCommandId: UUID,
    public val battleId: UUID,
    public val expectedSequence: Long,
    public val sentAt: OffsetDateTime,
    public val roundNumber: Int,
    public val receivedScoreId: UUID,
    public val response: FairnessResponse,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(expectedSequence >= 0)
        require(roundNumber in 1..10)
    }

    public fun toJsonString(): String {
        val envelope: JsonElement =
            buildJsonObject {
                put("schemaVersion", schemaVersion)
                put("clientCommandId", clientCommandId.toString())
                put("type", "SUBMIT_FAIRNESS_RESPONSE")
                put("battleId", battleId.toString())
                put("expectedSequence", expectedSequence)
                put("sentAt", sentAt.toString())
                put(
                    "payload",
                    buildJsonObject {
                        put("roundNumber", roundNumber)
                        put("receivedScoreId", receivedScoreId.toString())
                        put("response", response.name)
                    },
                )
            }
        return Json.encodeToString(JsonElement.serializer(), envelope)
    }
}
