package com.minduel.privacy.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GetDeletionStatusUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        GetDeletionStatusUseCase u = (q, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.get(
                        new GetDeletionStatusQuery(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void completedRequiresRequestAndTimestamp() {
        GetDeletionStatusUseCase u = (q, a) -> new DeletionStatusResult(
                null, DeletionStatusResult.Status.COMPLETED, List.of("legal hold"), OffsetDateTime.now());
        assertThrows(StateConflictException.class, () -> u.get(new GetDeletionStatusQuery(), actor()));
    }

    @Test
    void noneCannotRetainScope() {
        GetDeletionStatusUseCase u =
                (q, a) -> new DeletionStatusResult(null, DeletionStatusResult.Status.NONE, List.of("unexpected"), null);
        assertThrows(StateConflictException.class, () -> u.get(new GetDeletionStatusQuery(), actor()));
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
