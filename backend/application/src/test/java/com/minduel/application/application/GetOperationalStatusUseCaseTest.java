package com.minduel.application.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GetOperationalStatusUseCaseTest {
    @Test
    void rejectsBlankProtocol() {
        assertThrows(IllegalArgumentException.class, () -> new GetOperationalStatusQuery(" "));
    }

    @Test
    void rejectsDuplicateDegradedFeatures() {
        GetOperationalStatusUseCase u = (q, a) -> new OperationalStatusResult(
                false, List.of("MEDIA", "MEDIA"), "1", OffsetDateTime.now(), "status.degraded");
        assertThrows(StateConflictException.class, () -> u.get(query(), actor()));
    }

    @Test
    void rejectsUnsafeMessageKey() {
        GetOperationalStatusUseCase u =
                (q, a) -> new OperationalStatusResult(false, List.of(), "1", OffsetDateTime.now(), "Internal detail!");
        assertThrows(StateConflictException.class, () -> u.get(query(), actor()));
    }

    private GetOperationalStatusQuery query() {
        return new GetOperationalStatusQuery("1");
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), "test");
    }
}
