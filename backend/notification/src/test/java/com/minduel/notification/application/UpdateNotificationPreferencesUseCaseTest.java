package com.minduel.notification.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class UpdateNotificationPreferencesUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        UpdateNotificationPreferencesUseCase u = (c, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.update(command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsNegativeExpectedVersion() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PatchNotificationPreferencesCommand(
                        true, true, true, true, false, -1, "patch-notification-01"));
    }

    @Test
    void resultMustAdvanceVersionAndMatchRequestedValues() {
        UpdateNotificationPreferencesUseCase u =
                (c, a) -> new UpdatedNotificationPreferencesResult(false, true, true, true, false, 2);
        assertThrows(StateConflictException.class, () -> u.update(command(), actor()));
    }

    private PatchNotificationPreferencesCommand command() {
        return new PatchNotificationPreferencesCommand(true, true, true, true, false, 2, "patch-notification-01");
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
