package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Authoritative state and deadlines for one numbered battle round. */
public record BattleRound(
        UUID id,
        UUID battleId,
        int roundNumber,
        UUID questionVersionId,
        String firstSpeakerSeat,
        String state,
        Instant startedAt,
        Instant completedAt,
        Instant answerDeadline,
        Instant scoreDeadline,
        Instant fairnessDeadline,
        Instant discussionDeadline,
        Instant readinessDeadline) {
    private static final Set<String> STATES = Set.of(
            "PENDING", "ANSWERING", "SCORING", "FAIRNESS", "DISCUSSION", "READY", "COMPLETED", "TERMINATED");

    public BattleRound {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(questionVersionId, "questionVersionId");
        Objects.requireNonNull(firstSpeakerSeat, "firstSpeakerSeat");
        Objects.requireNonNull(state, "state");
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber must be between 1 and 10");
        }
        if (!Set.of("A", "B").contains(firstSpeakerSeat)) {
            throw new IllegalArgumentException("firstSpeakerSeat must be A or B");
        }
        if (!STATES.contains(state)) {
            throw new IllegalArgumentException("unsupported round state");
        }
        if (completedAt != null && (startedAt == null || completedAt.isBefore(startedAt))) {
            throw new IllegalArgumentException("completedAt requires and cannot precede startedAt");
        }
    }
}
