package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("SCORES_REVEALED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record ScoresRevealedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public ScoresRevealedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.SCORES_REVEALED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid SCORES_REVEALED event required");
        }
    }

    public enum Type {
        SCORES_REVEALED
    }

    public enum OpponentReceivedState {
        REVEALED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            int roundNumber, UUID receivedScoreId, int receivedScore, OpponentReceivedState opponentReceivedState) {
        public Payload {
            if (roundNumber < 1
                    || roundNumber > 10
                    || receivedScoreId == null
                    || receivedScore < 0
                    || receivedScore > 10
                    || opponentReceivedState != OpponentReceivedState.REVEALED) {
                throw new IllegalArgumentException("Valid SCORES_REVEALED payload required");
            }
        }
    }
}
