package com.minduel.notification.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class RegisterPushTokenUseCaseTest {
    @Test
    void requiresAuthenticatedDeviceOwner() {
        RegisterPushTokenUseCase u = (c, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.register(command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsTokenOver4096Utf8Bytes() {
        String multibyte = "€".repeat(1366);
        assertThrows(
                IllegalArgumentException.class,
                () -> new RegisterPushTokenCommand(
                        UUID.randomUUID(),
                        RegisterPushTokenCommand.Provider.FCM,
                        multibyte,
                        "1",
                        "register-push-key-01"));
    }

    @Test
    void requiresRegisteredTokenIdentifier() {
        RegisterPushTokenUseCase u = (c, a) -> new RegisterPushTokenResult(true, null);
        assertThrows(StateConflictException.class, () -> u.register(command(), actor()));
    }

    private RegisterPushTokenCommand command() {
        return new RegisterPushTokenCommand(
                UUID.randomUUID(), RegisterPushTokenCommand.Provider.FCM, "token", "1", "register-push-key-01");
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
