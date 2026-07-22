package com.minduel.common.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GlobalProblemHandlerTest {
    private final GlobalProblemHandler handler = new GlobalProblemHandler();

    @Test
    void mapsStableSafeFailureCategories() {
        assertMapping(new GlobalProblemHandler.ValidationFailure(), ErrorCode.VALIDATION_FAILED);
        assertMapping(new GlobalProblemHandler.AuthenticationFailure(), ErrorCode.AUTH_REQUIRED);
        assertMapping(new GlobalProblemHandler.AuthorizationFailure(), ErrorCode.OBJECT_FORBIDDEN);
        assertMapping(new GlobalProblemHandler.DomainConflict(), ErrorCode.BATTLE_STATE_CONFLICT);
        assertMapping(new GlobalProblemHandler.RateLimitFailure(), ErrorCode.RATE_LIMITED);
        assertMapping(new GlobalProblemHandler.DependencyFailure(), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    void preservesExplicitDomainClassificationWithoutLeakingExceptionData() {
        final class QueueConflict extends RuntimeException implements GlobalProblemHandler.ClassifiedProblem {
            @Override
            public ErrorCode errorCode() {
                return ErrorCode.QUEUE_CONFLICT;
            }
        }
        ProblemDetails problem = handler.handle(new QueueConflict(), UUID.randomUUID());
        assertEquals("QUEUE_CONFLICT", problem.code());
        assertEquals(409, problem.status());
    }

    @Test
    void rejectsUnclassifiedFailuresInsteadOfLeakingAnAdHocProblem() {
        assertThrows(
                GlobalProblemHandler.UnclassifiedFailureException.class,
                () -> handler.handle(new RuntimeException("secret database detail"), UUID.randomUUID()));
    }

    private void assertMapping(Throwable failure, ErrorCode expected) {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = handler.handle(failure, correlationId);
        assertEquals(expected.name(), problem.code());
        assertEquals(expected.httpStatus(), problem.status());
        assertEquals(expected.retryable(), problem.retryable());
        assertEquals(expected.localisationKey(), problem.title());
        assertEquals(correlationId, problem.correlationId());
    }
}
