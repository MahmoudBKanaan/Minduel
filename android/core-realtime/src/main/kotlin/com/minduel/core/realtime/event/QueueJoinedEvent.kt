package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public enum class QueueMode { RANDOM, COMPETITION }

public enum class QueueStatus { WAITING }

public data class QueueJoinedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val queueMembershipId: UUID,
    public val mode: QueueMode,
    public val partition: String,
    public val joinedAt: OffsetDateTime,
    public val status: QueueStatus,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(partition.isNotBlank() && partition.length <= 128)
    }

    public companion object {
        public fun fromJsonString(value: String): QueueJoinedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "QUEUE_JOINED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("queueMembershipId", "mode", "partition", "joinedAt", "status"))
            return QueueJoinedEvent(
                envelope.getValue("schemaVersion").jsonPrimitive.content,
                UUID.fromString(envelope.getValue("eventId").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                OffsetDateTime.parse(envelope.getValue("serverTime").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("correlationId").jsonPrimitive.content),
                UUID.fromString(payload.getValue("queueMembershipId").jsonPrimitive.content),
                QueueMode.valueOf(payload.getValue("mode").jsonPrimitive.content),
                payload.getValue("partition").jsonPrimitive.content,
                OffsetDateTime.parse(payload.getValue("joinedAt").jsonPrimitive.content),
                QueueStatus.valueOf(payload.getValue("status").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableQueueState(
    public val membershipId: UUID? = null,
    public val mode: QueueMode? = null,
    public val partition: String? = null,
    public val joinedAt: OffsetDateTime? = null,
    public val status: QueueStatus? = null,
    public val lastSequence: Long = -1,
)

public object QueueJoinedEventReducer {
    public fun reduce(
        state: ImmutableQueueState,
        event: QueueJoinedEvent,
    ): ImmutableQueueState {
        require(event.sequence > state.lastSequence) { "Queue event sequence must advance" }
        return state.copy(
            membershipId = event.queueMembershipId,
            mode = event.mode,
            partition = event.partition,
            joinedAt = event.joinedAt,
            status = event.status,
            lastSequence = event.sequence,
        )
    }
}
