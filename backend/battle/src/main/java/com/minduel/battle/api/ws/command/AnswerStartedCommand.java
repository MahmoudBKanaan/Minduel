package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("ANSWER_STARTED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record AnswerStartedCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public AnswerStartedCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.ANSWER_STARTED
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid ANSWER_STARTED envelope required");
        }
    }

    public enum Type {
        ANSWER_STARTED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, UUID answerTurnId) {
        public Payload {
            if (roundNumber < 1 || roundNumber > 10 || answerTurnId == null) {
                throw new IllegalArgumentException("Valid ANSWER_STARTED payload required");
            }
        }
    }
}
