package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("ANSWER_TURN_STARTED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record AnswerTurnStartedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public AnswerTurnStartedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.ANSWER_TURN_STARTED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid ANSWER_TURN_STARTED event required");
        }
    }

    public enum Type {
        ANSWER_TURN_STARTED
    }

    public enum Seat {
        A,
        B
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            int roundNumber, UUID answerTurnId, Seat speakerSeat, OffsetDateTime deadline, OffsetDateTime warningAt) {
        public Payload {
            if (roundNumber < 1
                    || roundNumber > 10
                    || answerTurnId == null
                    || speakerSeat == null
                    || deadline == null
                    || warningAt == null
                    || warningAt.isAfter(deadline)) {
                throw new IllegalArgumentException("Valid ANSWER_TURN_STARTED payload required");
            }
        }
    }
}
