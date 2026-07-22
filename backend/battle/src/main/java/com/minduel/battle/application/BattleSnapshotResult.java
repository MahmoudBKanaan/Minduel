package com.minduel.battle.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record BattleSnapshotResult(
        UUID battleId,
        State state,
        long sequence,
        OffsetDateTime deadline,
        ParticipantState participant,
        SafeOpponent opponent) {
    public enum State {
        LOBBY,
        ACTIVE,
        SCORING,
        COMPLETED,
        CANCELLED
    }

    public record ParticipantState(
            UUID participantId, boolean ready, boolean connected, boolean submittedCurrentAction) {}

    public record SafeOpponent(UUID participantId, String alias, String avatarId, boolean ready, boolean connected) {}
}
