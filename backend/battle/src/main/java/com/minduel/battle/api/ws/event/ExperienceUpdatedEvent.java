package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = false)
public record ExperienceUpdatedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public ExperienceUpdatedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.EXPERIENCE_UPDATED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid EXPERIENCE_UPDATED event required");
        }
    }

    public enum Type {
        EXPERIENCE_UPDATED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(long previousTotal, long gain, long newTotal, String titleKey, String progressionVersion) {
        public Payload {
            if (previousTotal < 0
                    || gain < 0
                    || newTotal != Math.addExact(previousTotal, gain)
                    || titleKey == null
                    || !titleKey.matches("^[a-z][a-z0-9]*(?:[._-][a-z0-9]+)*$")
                    || titleKey.length() > 100
                    || progressionVersion == null
                    || !progressionVersion.matches("^[1-9][0-9]*\\.[0-9]+(?:\\.[0-9]+)?$")
                    || progressionVersion.length() > 32) {
                throw new IllegalArgumentException("Consistent versioned experience update required");
            }
        }
    }
}
