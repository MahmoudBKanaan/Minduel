package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class IssueMediaGrantUseCaseTest {
    @Test
    void requiresAuthenticatedActor() {
        IssueMediaGrantUseCase useCase = (command, actor) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.issue(command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsNonTlsMediaServer() {
        IssueMediaGrantUseCase useCase = (command, actor) -> new MediaGrantResult(
                URI.create("ws://media.invalid"),
                "room",
                "token",
                OffsetDateTime.now().plusMinutes(1),
                "envelope",
                List.of(new MediaGrantResult.IceServer(List.of(URI.create("turns:turn.invalid")), null, null)));
        assertThrows(StateConflictException.class, () -> useCase.issue(command(), actor()));
    }

    @Test
    void commandRequiresStrongE2eeKeyMaterial() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new GetMediaGrantCommand(
                        UUID.randomUUID(), UUID.randomUUID(), "1", "short", "media-grant-key-01"));
    }

    private GetMediaGrantCommand command() {
        return new GetMediaGrantCommand(
                UUID.randomUUID(), UUID.randomUUID(), "1", "p256." + "A".repeat(80), "media-grant-key-01");
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
