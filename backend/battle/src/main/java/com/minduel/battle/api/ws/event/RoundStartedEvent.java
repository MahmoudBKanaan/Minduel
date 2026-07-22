package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("ROUND_STARTED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record RoundStartedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public RoundStartedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.ROUND_STARTED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid ROUND_STARTED event required");
        }
    }

    public enum Type {
        ROUND_STARTED
    }

    public enum Seat {
        A,
        B
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            int roundNumber,
            UUID questionVersionId,
            String wording,
            String scoringGuidance,
            Seat firstSpeakerSeat,
            OffsetDateTime deadline) {
        public Payload {
            if (roundNumber < 1
                    || roundNumber > 10
                    || questionVersionId == null
                    || wording == null
                    || wording.isBlank()
                    || wording.length() > 2000
                    || scoringGuidance == null
                    || scoringGuidance.isBlank()
                    || scoringGuidance.length() > 1000
                    || firstSpeakerSeat == null
                    || deadline == null) {
                throw new IllegalArgumentException("Valid ROUND_STARTED payload required");
            }
            Seat requiredSeat = roundNumber % 2 == 1 ? Seat.A : Seat.B;
            if (firstSpeakerSeat != requiredSeat) {
                throw new IllegalArgumentException("First speaker must alternate by round");
            }
        }
    }
}
