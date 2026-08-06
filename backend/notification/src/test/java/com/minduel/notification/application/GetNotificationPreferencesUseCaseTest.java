package com.minduel.notification.application;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GetNotificationPreferencesUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        GetNotificationPreferencesUseCase u = (q, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.get(
                        new GetNotificationPreferencesQuery(),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsNegativeVersion() {
        GetNotificationPreferencesUseCase u =
                (q, a) -> new NotificationPreferencesResult(true, true, true, true, false, -1);
        assertThrows(StateConflictException.class, () -> u.get(new GetNotificationPreferencesQuery(), actor()));
    }

    @Test
    void mandatoryDeliveryIsIndependentFromPreferences() {
        assertTrue(GetNotificationPreferencesUseCase.MANDATORY_DELIVERY_POLICY.accountSecurity());
        assertTrue(GetNotificationPreferencesUseCase.MANDATORY_DELIVERY_POLICY.moderation());
        assertTrue(GetNotificationPreferencesUseCase.MANDATORY_DELIVERY_POLICY.operations());
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
