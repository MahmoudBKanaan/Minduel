package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@JsonTypeName("COMPETITION_OPTIONS")
@JsonIgnoreProperties(ignoreUnknown = false)
public record CompetitionOptionsEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public CompetitionOptionsEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.COMPETITION_OPTIONS
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid COMPETITION_OPTIONS event required");
        }
    }

    public enum Type {
        COMPETITION_OPTIONS
    }

    public enum Difficulty {
        BEGINNER,
        INTERMEDIATE,
        ADVANCED
    }

    public enum ActivityBucket {
        QUIET,
        MODERATE,
        ACTIVE
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(long optionSetVersion, List<Option> options) {
        public Payload {
            if (optionSetVersion < 0 || options == null || options.isEmpty() || options.size() > 4) {
                throw new IllegalArgumentException("One to four competition options required");
            }
            options = List.copyOf(options);
            if (options.stream().map(Option::id).distinct().count() != options.size()) {
                throw new IllegalArgumentException("Competition option identifiers must be unique");
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Option(
            UUID id, String title, List<String> warnings, Difficulty difficulty, ActivityBucket activityBucket) {
        public Option {
            if (id == null
                    || title == null
                    || title.isBlank()
                    || title.length() > 200
                    || warnings == null
                    || warnings.size() > 20
                    || difficulty == null
                    || activityBucket == null) {
                throw new IllegalArgumentException("Safe competition option required");
            }
            warnings = List.copyOf(warnings);
        }
    }
}
