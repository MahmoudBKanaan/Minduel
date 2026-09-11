package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public enum class CompetitionSelectionReason { COMMON, FALLBACK }

public data class CompetitionSelectedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val competitionVersionId: UUID,
    public val title: String,
    public val selectionReason: CompetitionSelectionReason,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(title.isNotBlank() && title.length <= 200)
    }

    public companion object {
        public fun fromJsonString(value: String): CompetitionSelectedEvent {
            val envelope = Json.parseToJsonElement(value).jsonObject
            require(
                envelope.keys ==
                    setOf(
                        "schemaVersion",
                        "eventId",
                        "type",
                        "battleId",
                        "sequence",
                        "serverTime",
                        "correlationId",
                        "payload",
                    ),
            )
            require(envelope.getValue("type").jsonPrimitive.content == "COMPETITION_SELECTED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("competitionVersionId", "title", "selectionReason"))
            return CompetitionSelectedEvent(
                envelope.getValue("schemaVersion").jsonPrimitive.content,
                UUID.fromString(envelope.getValue("eventId").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                OffsetDateTime.parse(envelope.getValue("serverTime").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("correlationId").jsonPrimitive.content),
                UUID.fromString(payload.getValue("competitionVersionId").jsonPrimitive.content),
                payload.getValue("title").jsonPrimitive.content,
                CompetitionSelectionReason.valueOf(payload.getValue("selectionReason").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableCompetitionSelectionState(
    public val battleId: UUID? = null,
    public val competitionVersionId: UUID? = null,
    public val title: String? = null,
    public val selectionReason: CompetitionSelectionReason? = null,
    public val lastSequence: Long = -1,
)

public object CompetitionSelectedEventReducer {
    public fun reduce(
        state: ImmutableCompetitionSelectionState,
        event: CompetitionSelectedEvent,
    ): ImmutableCompetitionSelectionState {
        require(state.battleId == null || state.battleId == event.battleId) { "Competition battle mismatch" }
        require(event.sequence > state.lastSequence) { "Competition selection sequence must advance" }
        return ImmutableCompetitionSelectionState(
            event.battleId,
            event.competitionVersionId,
            event.title,
            event.selectionReason,
            event.sequence,
        )
    }
}
