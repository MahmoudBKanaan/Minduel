package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CreateAppealUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        CreateAppealUseCase useCase = (command, actor) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.create(command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsBlankStatement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CreateAppealCommand(UUID.randomUUID(), " ", "create-appeal-key-01"));
    }

    @Test
    void rejectsInvalidPersistedState() {
        CreateAppealUseCase useCase = (command, actor) ->
                new CreateAppealResult(null, CreateAppealResult.Status.SUBMITTED, OffsetDateTime.now());
        assertThrows(StateConflictException.class, () -> useCase.create(command(), actor()));
    }

    private CreateAppealCommand command() {
        return new CreateAppealCommand(UUID.randomUUID(), "Please review this action.", "create-appeal-key-01");
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
