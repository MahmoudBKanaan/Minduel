package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GetBattleSnapshotUseCaseTest {
    @Test
    void requiresAuthenticatedParticipant() {
        GetBattleSnapshotUseCase useCase = (query, actor) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.get(
                        new GetBattleSnapshotQuery(UUID.randomUUID(), null),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsNegativeAfterSequence() {
        assertThrows(IllegalArgumentException.class, () -> new GetBattleSnapshotQuery(UUID.randomUUID(), -1L));
    }

    @Test
    void rejectsProjectionForAnotherBattle() {
        GetBattleSnapshotUseCase useCase = (query, actor) -> validResult(UUID.randomUUID(), 2);
        assertThrows(
                StateConflictException.class,
                () -> useCase.get(new GetBattleSnapshotQuery(UUID.randomUUID(), null), authenticatedActor()));
    }

    @Test
    void rejectsProjectionThatDoesNotAdvanceRequestedSequence() {
        UUID battleId = UUID.randomUUID();
        GetBattleSnapshotUseCase useCase = (query, actor) -> validResult(battleId, 4);
        assertThrows(
                StateConflictException.class,
                () -> useCase.get(new GetBattleSnapshotQuery(battleId, 4L), authenticatedActor()));
    }

    @Test
    void rejectsUnsafeOpponentProjection() {
        UUID battleId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        GetBattleSnapshotUseCase useCase = (query, actor) -> new BattleSnapshotResult(
                battleId,
                BattleSnapshotResult.State.ACTIVE,
                5,
                OffsetDateTime.now().plusSeconds(30),
                new BattleSnapshotResult.ParticipantState(participantId, true, true, false),
                new BattleSnapshotResult.SafeOpponent(participantId, "Alias", "avatar", true, true));
        assertThrows(
                StateConflictException.class,
                () -> useCase.get(new GetBattleSnapshotQuery(battleId, null), authenticatedActor()));
    }

    private BattleSnapshotResult validResult(UUID battleId, long sequence) {
        return new BattleSnapshotResult(
                battleId,
                BattleSnapshotResult.State.ACTIVE,
                sequence,
                OffsetDateTime.now().plusSeconds(30),
                new BattleSnapshotResult.ParticipantState(UUID.randomUUID(), true, true, false),
                new BattleSnapshotResult.SafeOpponent(UUID.randomUUID(), "Alias", "avatar", true, true));
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
