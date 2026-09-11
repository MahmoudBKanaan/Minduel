package com.minduel.privacy.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class RequestDeletionUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        RequestDeletionUseCase u = (c, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.request(command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void requiresExactConfirmation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RequestDeletionCommand(null, "recent-proof", "delete my account", "request-deletion-01"));
    }

    @Test
    void recoveryMustFollowRestriction() {
        OffsetDateTime now = OffsetDateTime.now();
        RequestDeletionUseCase u = (c, a) ->
                new RequestDeletionResult(UUID.randomUUID(), RequestDeletionResult.Status.REQUESTED, now, now);
        assertThrows(StateConflictException.class, () -> u.request(command(), actor()));
    }

    private RequestDeletionCommand command() {
        return new RequestDeletionCommand(null, "recent-proof", "DELETE MY ACCOUNT", "request-deletion-01");
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
