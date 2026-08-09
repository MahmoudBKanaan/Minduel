package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public enum class CompetitionOptionDifficulty { BEGINNER, INTERMEDIATE, ADVANCED }

public enum class CompetitionActivityBucket { QUIET, MODERATE, ACTIVE }

public data class CompetitionOption(
    public val id: UUID,
    public val title: String,
    public val warnings: List<String>,
    public val difficulty: CompetitionOptionDifficulty,
    public val activityBucket: CompetitionActivityBucket,
) {
    init {
        require(title.isNotBlank() && title.length <= 200)
        require(warnings.size <= 20)
    }
}

public data class CompetitionOptionsEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val optionSetVersion: Long,
    public val options: List<CompetitionOption>,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(optionSetVersion >= 0)
        require(options.size in 1..4)
        require(options.map { it.id }.distinct().size == options.size)
    }

    public companion object {
        public fun fromJsonString(value: String): CompetitionOptionsEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "COMPETITION_OPTIONS")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("optionSetVersion", "options"))
            val options =
                payload.getValue("options").jsonArray.map { element ->
                    val option = element.jsonObject
                    require(option.keys == setOf("id", "title", "warnings", "difficulty", "activityBucket"))
                    CompetitionOption(
                        UUID.fromString(option.getValue("id").jsonPrimitive.content),
                        option.getValue("title").jsonPrimitive.content,
                        option.getValue("warnings").jsonArray.map { it.jsonPrimitive.content },
                        CompetitionOptionDifficulty.valueOf(option.getValue("difficulty").jsonPrimitive.content),
                        CompetitionActivityBucket.valueOf(option.getValue("activityBucket").jsonPrimitive.content),
                    )
                }
            return CompetitionOptionsEvent(
                envelope.getValue("schemaVersion").jsonPrimitive.content,
                UUID.fromString(envelope.getValue("eventId").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                OffsetDateTime.parse(envelope.getValue("serverTime").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("correlationId").jsonPrimitive.content),
                payload
                    .getValue("optionSetVersion")
                    .jsonPrimitive.content
                    .toLong(),
                options,
            )
        }
    }
}

public data class ImmutableCompetitionOptionsState(
    public val battleId: UUID? = null,
    public val optionSetVersion: Long? = null,
    public val options: List<CompetitionOption> = emptyList(),
    public val lastSequence: Long = -1,
)

public object CompetitionOptionsEventReducer {
    public fun reduce(
        state: ImmutableCompetitionOptionsState,
        event: CompetitionOptionsEvent,
    ): ImmutableCompetitionOptionsState {
        require(state.battleId == null || state.battleId == event.battleId) { "Competition battle mismatch" }
        require(event.sequence > state.lastSequence) { "Competition options sequence must advance" }
        return ImmutableCompetitionOptionsState(
            event.battleId,
            event.optionSetVersion,
            event.options.toList(),
            event.sequence,
        )
    }
}
