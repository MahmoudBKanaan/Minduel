package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GetHistoryUseCaseTest {
    @Test
    void requiresAuthenticatedOwner() {
        GetHistoryUseCase useCase = (query, actor) -> null;
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.get(query(), new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void rejectsPageLargerThanRequestedLimit() {
        GetHistoryUseCase useCase = (query, actor) -> new HistoryResult(List.of(item(), item()), null);
        assertThrows(
                StateConflictException.class,
                () -> useCase.get(new GetHistoryQuery(null, 1, GetHistoryQuery.Language.en), actor()));
    }

    @Test
    void rejectsNegativeOwnScore() {
        HistoryResult.HistoryBattle invalid = new HistoryResult.HistoryBattle(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Competition",
                OffsetDateTime.now(),
                HistoryResult.Outcome.LOSS,
                BigDecimal.valueOf(-1),
                BigDecimal.ZERO,
                null);
        GetHistoryUseCase useCase = (query, actor) -> new HistoryResult(List.of(invalid), null);
        assertThrows(StateConflictException.class, () -> useCase.get(query(), actor()));
    }

    private HistoryResult.HistoryBattle item() {
        return new HistoryResult.HistoryBattle(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Competition",
                OffsetDateTime.now(),
                HistoryResult.Outcome.WIN,
                BigDecimal.TEN,
                BigDecimal.TEN,
                "Alias");
    }

    private GetHistoryQuery query() {
        return new GetHistoryQuery(null, 20, GetHistoryQuery.Language.en);
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }
}
