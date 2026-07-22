package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("PEER_SCORE_ACCEPTED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PeerScoreAcceptedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public PeerScoreAcceptedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.PEER_SCORE_ACCEPTED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid PEER_SCORE_ACCEPTED event required");
        }
    }

    public enum Type {
        PEER_SCORE_ACCEPTED
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            int roundNumber, UUID submittedScoreId, OffsetDateTime acceptedAt, Integer ownSubmittedScore) {
        public Payload {
            if (roundNumber < 1
                    || roundNumber > 10
                    || submittedScoreId == null
                    || acceptedAt == null
                    || (ownSubmittedScore != null && (ownSubmittedScore < 0 || ownSubmittedScore > 10))) {
                throw new IllegalArgumentException("Valid PEER_SCORE_ACCEPTED payload required");
            }
        }
    }
}
