package com.minduel.privacy.application;

public interface GetDeletionStatusUseCase {
    /** Repeating this owned status query is side-effect free and idempotent. */
    default DeletionStatusResult get(GetDeletionStatusQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Query and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        DeletionStatusResult result = getOwnedDeletionStatus(query, actor);
        if (result == null
                || result.status() == null
                || result.retainedScopeSummary() == null
                || result.retainedScopeSummary().size() > 20
                || result.retainedScopeSummary().stream()
                        .anyMatch(value -> value == null || value.isBlank() || value.length() > 200))
            throw new StateConflictException();
        boolean completed = result.status() == DeletionStatusResult.Status.COMPLETED;
        if (completed != (result.completedAt() != null) || (completed && result.requestId() == null)) {
            throw new StateConflictException();
        }
        if (result.status() == DeletionStatusResult.Status.NONE
                && (result.requestId() != null || !result.retainedScopeSummary().isEmpty())) {
            throw new StateConflictException();
        }
        return result;
    }

    DeletionStatusResult getOwnedDeletionStatus(GetDeletionStatusQuery query, ActorContext actor);
}
