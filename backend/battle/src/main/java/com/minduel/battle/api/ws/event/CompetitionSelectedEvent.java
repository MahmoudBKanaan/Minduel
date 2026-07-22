package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("COMPETITION_SELECTED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record CompetitionSelectedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public CompetitionSelectedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.COMPETITION_SELECTED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid COMPETITION_SELECTED event required");
        }
    }

    public enum Type {
        COMPETITION_SELECTED
    }

    public enum SelectionReason {
        COMMON,
        FALLBACK
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(UUID competitionVersionId, String title, SelectionReason selectionReason) {
        public Payload {
            if (competitionVersionId == null
                    || title == null
                    || title.isBlank()
                    || title.length() > 200
                    || selectionReason == null) {
                throw new IllegalArgumentException("Valid COMPETITION_SELECTED payload required");
            }
        }
    }
}
