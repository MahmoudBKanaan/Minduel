package com.minduel.common.error;

import java.util.UUID;

/** Central safe exception classification policy used by transport-specific exception handlers. */
public final class GlobalProblemHandler {
    private final ProblemMapper problemMapper;

    public GlobalProblemHandler() {
        this(new ProblemMapper());
    }

    public GlobalProblemHandler(ProblemMapper problemMapper) {
        this.problemMapper = java.util.Objects.requireNonNull(problemMapper);
    }

    public ProblemDetails handle(Throwable failure, UUID correlationId) {
        if (failure == null || correlationId == null)
            throw new IllegalArgumentException("Failure and correlation ID required");
        ErrorCode code = classify(failure);
        return problemMapper.map(code, correlationId);
    }

    private ErrorCode classify(Throwable failure) {
        if (failure instanceof ClassifiedProblem classified) return classified.errorCode();
        if (failure instanceof ValidationFailure) return ErrorCode.VALIDATION_FAILED;
        if (failure instanceof AuthenticationFailure) return ErrorCode.AUTH_REQUIRED;
        if (failure instanceof AuthorizationFailure) return ErrorCode.OBJECT_FORBIDDEN;
        if (failure instanceof DomainConflict) return ErrorCode.BATTLE_STATE_CONFLICT;
        if (failure instanceof RateLimitFailure) return ErrorCode.RATE_LIMITED;
        if (failure instanceof DependencyFailure) return ErrorCode.DEPENDENCY_UNAVAILABLE;
        throw new UnclassifiedFailureException("Failure requires an explicit safe classification", failure);
    }

    public interface ClassifiedProblem {
        ErrorCode errorCode();
    }

    public static class ValidationFailure extends RuntimeException {
        public ValidationFailure() {
            super("Validation failed");
        }
    }

    public static class AuthenticationFailure extends RuntimeException {
        public AuthenticationFailure() {
            super("Authentication failed");
        }
    }

    public static class AuthorizationFailure extends RuntimeException {
        public AuthorizationFailure() {
            super("Authorization failed");
        }
    }

    public static class DomainConflict extends RuntimeException {
        public DomainConflict() {
            super("Domain conflict");
        }
    }

    public static class RateLimitFailure extends RuntimeException {
        public RateLimitFailure() {
            super("Rate limited");
        }
    }

    public static class DependencyFailure extends RuntimeException {
        public DependencyFailure() {
            super("Dependency unavailable");
        }
    }

    public static final class UnclassifiedFailureException extends RuntimeException {
        public UnclassifiedFailureException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
