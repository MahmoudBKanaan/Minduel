package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("QUEUE_JOINED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record QueueJoinedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public QueueJoinedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.QUEUE_JOINED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid QUEUE_JOINED event required");
        }
    }

    public enum Type { QUEUE_JOINED }
    public enum Mode { RANDOM, COMPETITION }
    public enum Status { WAITING }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            UUID queueMembershipId,
            Mode mode,
            String partition,
            OffsetDateTime joinedAt,
            Status status) {
        public Payload {
            if (queueMembershipId == null
                    || mode == null
                    || partition == null
                    || partition.isBlank()
                    || partition.length() > 128
                    || joinedAt == null
                    || status == null) {
                throw new IllegalArgumentException("Valid QUEUE_JOINED payload required");
            }
        }
    }
}
