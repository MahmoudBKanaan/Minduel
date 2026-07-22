package com.minduel.battle.application;

public interface GetBattleSnapshotUseCase {
    /**
     * Returns a participant-specific projection without mutation. Repeating the same query at the
     * same authoritative sequence is idempotent; ownership and battle visibility are enforced by
     * the implementation of {@link #getOwnedParticipantProjection}.
     */
    default BattleSnapshotResult get(GetBattleSnapshotQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Query and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        BattleSnapshotResult result = getOwnedParticipantProjection(query, actor);
        if (result == null
                || !query.battleId().equals(result.battleId())
                || result.state() == null
                || result.sequence() < 0
                || result.participant() == null
                || result.opponent() == null) {
            throw new StateConflictException();
        }
        if (result.participant().participantId() == null
                || result.opponent().participantId() == null
                || result.participant().participantId().equals(result.opponent().participantId())
                || result.opponent().alias() == null
                || result.opponent().alias().isBlank()
                || result.opponent().avatarId() == null
                || result.opponent().avatarId().isBlank()) {
            throw new StateConflictException();
        }
        if ((result.state() == BattleSnapshotResult.State.ACTIVE
                        || result.state() == BattleSnapshotResult.State.SCORING)
                && result.deadline() == null) {
            throw new StateConflictException();
        }
        if (query.afterSequence() != null && result.sequence() <= query.afterSequence()) {
            throw new StateConflictException();
        }
        return result;
    }

    BattleSnapshotResult getOwnedParticipantProjection(GetBattleSnapshotQuery query, ActorContext actor);
}
