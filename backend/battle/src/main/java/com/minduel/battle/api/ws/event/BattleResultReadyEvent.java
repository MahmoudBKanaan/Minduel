package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = false)
public record BattleResultReadyEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public BattleResultReadyEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.BATTLE_RESULT_READY
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid BATTLE_RESULT_READY event required");
        }
    }

    public enum Type {
        BATTLE_RESULT_READY
    }

    public enum Outcome {
        WIN,
        LOSS,
        DRAW,
        CANCELLED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            Outcome outcome,
            Aliases aliases,
            Scores rawScores,
            StrikeTotals strikeTotals,
            Penalties penalties,
            Scores adjustedScores,
            int experienceAward,
            String title) {
        public Payload {
            if (outcome == null
                    || aliases == null
                    || rawScores == null
                    || strikeTotals == null
                    || penalties == null
                    || adjustedScores == null
                    || experienceAward < 0
                    || title == null
                    || title.isBlank()
                    || title.length() > 100) {
                throw new IllegalArgumentException("Complete final battle result required");
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Aliases(String participant, String opponent) {
        public Aliases {
            validateAlias(participant);
            validateAlias(opponent);
        }

        private static void validateAlias(String alias) {
            if (alias == null || alias.length() < 3 || alias.length() > 30)
                throw new IllegalArgumentException("Valid result alias required");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Scores(double participant, double opponent) {
        public Scores {
            if (participant < 0 || opponent < 0) throw new IllegalArgumentException("Scores cannot be negative");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record StrikeTotals(int participant, int opponent) {
        public StrikeTotals {
            if (participant < 0 || opponent < 0) throw new IllegalArgumentException("Strike totals cannot be negative");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Penalties(int participant, int opponent) {
        public Penalties {
            if (participant < 0 || opponent < 0) throw new IllegalArgumentException("Penalties cannot be negative");
        }
    }
}
