package com.minduel.privacy.application;

public interface RequestExportUseCase {
    default RequestExportResult request(RequestExportCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        RequestExportResult result = requestOwnedExportAfterRecentAuthenticationIdempotently(command, actor);
        if (result == null
                || result.requestId() == null
                || result.status() != RequestExportResult.Status.REQUESTED
                || result.requestedAt() == null) throw new StateConflictException();
        return result;
    }

    RequestExportResult requestOwnedExportAfterRecentAuthenticationIdempotently(
            RequestExportCommand command, ActorContext actor);
}
