package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Authoritative battle aggregate retaining the governing rule versions. */
public record Battle(
        UUID id,
        UUID matchReservationId,
        String language,
        UUID competitionVersionId,
        String state,
        int currentRound,
        long sequence,
        long version,
        String battleRuleVersion,
        String scoringRuleVersion,
        String progressionRuleVersion,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt,
        String terminationReason) {
    public Battle {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(matchReservationId, "matchReservationId");
        if (!"en".equals(language) && !"ar".equals(language)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        state = oneOf(
                state,
                // Rich lifecycle (BattleState / KB §14)
                "RESERVED",
                "CONNECTING_CONTROL",
                "CONNECTING_MEDIA",
                "NEGOTIATING_COMPETITION",
                "PREPARING_ROUNDS",
                "ACTIVE",
                "RECOVERING",
                "FINALISING",
                "COMPLETED",
                "TERMINATED",
                // Legacy persistence aliases still accepted
                "LOBBY",
                "SCORING",
                "CANCELLED");
        if (currentRound < 0 || currentRound > 10 || sequence < 0 || version < 0) {
            throw new IllegalArgumentException("round, sequence or version is outside its range");
        }
        battleRuleVersion = required(battleRuleVersion, "battleRuleVersion");
        scoringRuleVersion = required(scoringRuleVersion, "scoringRuleVersion");
        progressionRuleVersion = required(progressionRuleVersion, "progressionRuleVersion");
        Objects.requireNonNull(createdAt, "createdAt");
        if (startedAt != null && startedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("startedAt must not precede createdAt");
        }
        if (completedAt != null && completedAt.isBefore(startedAt == null ? createdAt : startedAt)) {
            throw new IllegalArgumentException("completedAt precedes the battle lifecycle");
        }
        if ((state.equals("COMPLETED")
                        || state.equals("CANCELLED")
                        || state.equals("TERMINATED"))
                && completedAt == null) {
            throw new IllegalArgumentException("final battle requires completedAt");
        }
    }

    public BattleState battleState() {
        return switch (state) {
            case "LOBBY" -> BattleState.RESERVED;
            case "SCORING" -> BattleState.ACTIVE;
            case "CANCELLED" -> BattleState.TERMINATED;
            default -> BattleState.parse(state);
        };
    }

    private static String required(String value, String name) {
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || normalized.length() > 40) {
            throw new IllegalArgumentException(name + " must contain 1 to 40 characters");
        }
        return normalized;
    }

    private static String oneOf(String value, String... allowed) {
        for (String candidate : allowed) {
            if (candidate.equals(value)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("unsupported state");
    }
}
