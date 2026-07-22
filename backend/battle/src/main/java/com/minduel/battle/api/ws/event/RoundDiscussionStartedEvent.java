package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("ROUND_DISCUSSION_STARTED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record RoundDiscussionStartedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public RoundDiscussionStartedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.ROUND_DISCUSSION_STARTED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid ROUND_DISCUSSION_STARTED event required");
        }
    }

    public enum Type {
        ROUND_DISCUSSION_STARTED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            int roundNumber, OffsetDateTime startedAt, OffsetDateTime softDeadline, OffsetDateTime maximumDeadline) {
        public Payload {
            if (roundNumber < 1
                    || roundNumber > 10
                    || startedAt == null
                    || softDeadline == null
                    || maximumDeadline == null
                    || softDeadline.isBefore(startedAt)
                    || maximumDeadline.isBefore(softDeadline)) {
                throw new IllegalArgumentException("Ordered round discussion deadlines required");
            }
        }
    }
}
