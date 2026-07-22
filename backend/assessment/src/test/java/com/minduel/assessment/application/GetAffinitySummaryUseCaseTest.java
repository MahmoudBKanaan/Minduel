package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GetAffinitySummaryUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cf0");

    @Test
    void requiresAuthenticatedOwner() {
        GetAffinitySummaryUseCase useCase = (query, actor) -> validResult();
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.get(validQuery(), actor));
    }

    @Test
    void rejectsDuplicateBroadSummarySections() {
        GetAffinitySummaryResult.SummarySection section =
                new GetAffinitySummaryResult.SummarySection("SOCIAL_STYLE", "Social style", "Broad description");
        GetAffinitySummaryUseCase useCase = (query, actor) -> new GetAffinitySummaryResult(
                UUID.randomUUID(),
                List.of(section, section),
                GetAffinitySummaryResult.ConfidenceBand.HIGH,
                "This is not a diagnosis.",
                true,
                null);
        assertThrows(StateConflictException.class, () -> useCase.get(validQuery(), authenticatedActor()));
    }

    private static GetAffinitySummaryQuery validQuery() {
        return new GetAffinitySummaryQuery(GetAffinitySummaryQuery.Language.en);
    }

    private static ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(UUID.randomUUID()), "127.0.0.1");
    }

    private static GetAffinitySummaryResult validResult() {
        return new GetAffinitySummaryResult(
                UUID.randomUUID(),
                List.of(new GetAffinitySummaryResult.SummarySection(
                        "SOCIAL_STYLE", "Social style", "Broad description")),
                GetAffinitySummaryResult.ConfidenceBand.HIGH,
                "This is not a diagnosis.",
                true,
                null);
    }
}
