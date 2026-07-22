package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("SUBMIT_FAIRNESS_RESPONSE")
@JsonIgnoreProperties(ignoreUnknown = false)
public record SubmitFairnessResponseCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public SubmitFairnessResponseCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.SUBMIT_FAIRNESS_RESPONSE
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid SUBMIT_FAIRNESS_RESPONSE envelope required");
        }
    }

    public enum Type {
        SUBMIT_FAIRNESS_RESPONSE
    }

    public enum Response {
        FAIR,
        UNFAIR
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, UUID receivedScoreId, Response response) {
        public Payload {
            if (roundNumber < 1 || roundNumber > 10 || receivedScoreId == null || response == null) {
                throw new IllegalArgumentException("Valid SUBMIT_FAIRNESS_RESPONSE payload required");
            }
        }
    }
}
