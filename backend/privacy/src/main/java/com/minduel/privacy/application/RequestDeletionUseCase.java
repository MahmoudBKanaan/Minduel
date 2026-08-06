package com.minduel.privacy.application;

public interface RequestDeletionUseCase {
    default RequestDeletionResult request(RequestDeletionCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        RequestDeletionResult result = requestOwnedDeletionAfterRecentAuthenticationIdempotently(command, actor);
        if (result == null
                || result.requestId() == null
                || result.status() != RequestDeletionResult.Status.REQUESTED
                || result.effectiveRestrictionAt() == null
                || result.recoveryWindowEndsAt() == null
                || !result.recoveryWindowEndsAt().isAfter(result.effectiveRestrictionAt())) {
            throw new StateConflictException();
        }
        return result;
    }

    RequestDeletionResult requestOwnedDeletionAfterRecentAuthenticationIdempotently(
            RequestDeletionCommand command, ActorContext actor);
}
