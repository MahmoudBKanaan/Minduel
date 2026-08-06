package com.minduel.privacy.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GetExportStatusUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        GetExportStatusUseCase u = (q, a) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> u.get(
                        new GetExportStatusQuery(null), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsMismatchedOwnedRequest() {
        GetExportStatusUseCase u = (q, a) -> new ExportStatusResult(
                UUID.randomUUID(), ExportStatusResult.Status.PROCESSING, OffsetDateTime.now(), null, null);
        assertThrows(ObjectForbiddenException.class, () -> u.get(new GetExportStatusQuery(UUID.randomUUID()), actor()));
    }

    @Test
    void readyRequiresSecureUnexpiredDownload() {
        UUID id = UUID.randomUUID();
        GetExportStatusUseCase u = (q, a) -> new ExportStatusResult(
                id,
                ExportStatusResult.Status.READY,
                OffsetDateTime.now(),
                OffsetDateTime.now().minusSeconds(1),
                URI.create("https://download.invalid/export"));
        assertThrows(StateConflictException.class, () -> u.get(new GetExportStatusQuery(id), actor()));
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
