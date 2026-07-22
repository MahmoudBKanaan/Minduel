package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Authoritative speaking turn within a battle round. */
public record AnswerTurn(
        UUID id,
        UUID battleRoundId,
        UUID speakerParticipantId,
        short ordinal,
        String state,
        Instant startedAt,
        Instant completedAt,
        boolean timedOut) {
    private static final Set<String> STATES = Set.of("PENDING", "STARTED", "COMPLETED", "TIMED_OUT");

    public AnswerTurn {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleRoundId, "battleRoundId");
        Objects.requireNonNull(speakerParticipantId, "speakerParticipantId");
        Objects.requireNonNull(state, "state");
        if (ordinal != 1 && ordinal != 2) {
            throw new IllegalArgumentException("ordinal must be 1 or 2");
        }
        if (!STATES.contains(state)) {
            throw new IllegalArgumentException("unsupported answer-turn state");
        }
        if (!state.equals("PENDING") && startedAt == null) {
            throw new IllegalArgumentException("a non-pending turn requires startedAt");
        }
        boolean terminal = state.equals("COMPLETED") || state.equals("TIMED_OUT");
        if (terminal != (completedAt != null)) {
            throw new IllegalArgumentException("terminal state and completedAt must agree");
        }
        if (completedAt != null && completedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("completedAt cannot precede startedAt");
        }
        if (timedOut != state.equals("TIMED_OUT")) {
            throw new IllegalArgumentException("timedOut must agree with state");
        }
    }
}
