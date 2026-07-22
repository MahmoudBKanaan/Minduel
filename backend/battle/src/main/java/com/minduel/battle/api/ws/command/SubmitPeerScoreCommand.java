package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("SUBMIT_PEER_SCORE")
@JsonIgnoreProperties(ignoreUnknown = false)
public record SubmitPeerScoreCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public SubmitPeerScoreCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.SUBMIT_PEER_SCORE
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid SUBMIT_PEER_SCORE envelope required");
        }
    }

    public enum Type {
        SUBMIT_PEER_SCORE
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, UUID answerTurnId, int score) {
        public Payload {
            if (roundNumber < 1 || roundNumber > 10
                    || answerTurnId == null
                    || score < 0
                    || score > 10) {
                throw new IllegalArgumentException("Valid SUBMIT_PEER_SCORE payload required");
            }
        }
    }
}
