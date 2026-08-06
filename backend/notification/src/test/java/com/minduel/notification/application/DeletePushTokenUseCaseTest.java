package com.minduel.notification.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class DeletePushTokenUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        DeletePushTokenUseCase u = (c, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.delete(
                        new DeletePushTokenCommand(UUID.randomUUID()),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsMissingTokenIdentifier() {
        assertThrows(IllegalArgumentException.class, () -> new DeletePushTokenCommand(null));
    }

    @Test
    void permitsIdempotentAlreadyDeletedResult() {
        DeletePushTokenUseCase u = (c, a) -> new DeletePushTokenResult(false);
        DeletePushTokenResult result = u.delete(new DeletePushTokenCommand(UUID.randomUUID()), actor());
        assertFalse(result.deleted());
    }

    @Test
    void rejectsMissingPersistenceResult() {
        DeletePushTokenUseCase u = (c, a) -> null;
        assertThrows(
                StateConflictException.class, () -> u.delete(new DeletePushTokenCommand(UUID.randomUUID()), actor()));
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
