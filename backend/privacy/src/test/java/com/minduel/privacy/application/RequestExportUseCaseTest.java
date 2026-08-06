package com.minduel.privacy.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class RequestExportUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        RequestExportUseCase u = (c, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.request(command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void requiresRecentAuthenticationProof() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RequestExportCommand(RequestExportCommand.Format.JSON_ZIP, " ", "request-export-key-01"));
    }

    @Test
    void rejectsInvalidAcceptedState() {
        RequestExportUseCase u =
                (c, a) -> new RequestExportResult(null, RequestExportResult.Status.REQUESTED, OffsetDateTime.now());
        assertThrows(StateConflictException.class, () -> u.request(command(), actor()));
    }

    private RequestExportCommand command() {
        return new RequestExportCommand(RequestExportCommand.Format.JSON_ZIP, "recent-proof", "request-export-key-01");
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
