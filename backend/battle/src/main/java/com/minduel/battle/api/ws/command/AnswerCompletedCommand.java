package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("ANSWER_COMPLETED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record AnswerCompletedCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public AnswerCompletedCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.ANSWER_COMPLETED
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid ANSWER_COMPLETED envelope required");
        }
    }

    public enum Type {
        ANSWER_COMPLETED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, UUID answerTurnId) {
        public Payload {
            if (roundNumber < 1 || roundNumber > 10 || answerTurnId == null) {
                throw new IllegalArgumentException("Valid ANSWER_COMPLETED payload required");
            }
        }
    }
}
