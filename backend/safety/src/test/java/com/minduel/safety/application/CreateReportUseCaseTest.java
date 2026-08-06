package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CreateReportUseCaseTest {
    @Test
    void requiresAuthenticatedReporter() {
        CreateReportUseCase useCase = (command, actor) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.create(command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void requiresBattleIdOnlyForBattleContext() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CreateReportCommand(
                        "ABUSE",
                        CreateReportCommand.ContextType.BATTLE,
                        null,
                        UUID.randomUUID(),
                        "",
                        false,
                        "create-report-key-01"));
    }

    @Test
    void requiresBlockResultWhenRequested() {
        CreateReportUseCase useCase = (command, actor) -> new CreateReportResult(
                UUID.randomUUID(), CreateReportResult.Status.SUBMITTED, OffsetDateTime.now(), null);
        CreateReportCommand command = new CreateReportCommand(
                "ABUSE",
                CreateReportCommand.ContextType.PROFILE,
                null,
                UUID.randomUUID(),
                "",
                true,
                "create-report-key-01");
        assertThrows(StateConflictException.class, () -> useCase.create(command, actor()));
    }

    @Test
    void rejectsReportNoteOverOneThousandGraphemes() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CreateReportCommand(
                        "ABUSE",
                        CreateReportCommand.ContextType.PROFILE,
                        null,
                        UUID.randomUUID(),
                        "a".repeat(1001),
                        false,
                        "create-report-key-01"));
    }

    private CreateReportCommand command() {
        return new CreateReportCommand(
                "ABUSE",
                CreateReportCommand.ContextType.PROFILE,
                null,
                UUID.randomUUID(),
                "",
                false,
                "create-report-key-01");
    }

    private ActorContext actor() {
        return new ActorContext(
                UUID.randomUUID(), Optional.of(UUID.randomUUID()), Optional.of(UUID.randomUUID()), "test");
    }
}
