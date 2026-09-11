package com.minduel.privacy.application;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public interface GetExportStatusUseCase {
    /** Repeating the same owned status query is side-effect free and idempotent. */
    default ExportStatusResult get(GetExportStatusQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Query and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        ExportStatusResult result = getOwnedRequestOrLatest(query, actor);
        if (result == null || result.requestId() == null || result.status() == null || result.requestedAt() == null) {
            throw new StateConflictException();
        }
        if (query.requestId() != null && !query.requestId().equals(result.requestId())) {
            throw new ObjectForbiddenException();
        }
        boolean ready = result.status() == ExportStatusResult.Status.READY;
        if (ready != (result.downloadUrl() != null)
                || (ready
                        && (result.expiresAt() == null
                                || !"https"
                                        .equalsIgnoreCase(result.downloadUrl().getScheme())
                                || !result.expiresAt().isAfter(OffsetDateTime.now(ZoneOffset.UTC))))) {
            throw new StateConflictException();
        }
        return result;
    }

    ExportStatusResult getOwnedRequestOrLatest(GetExportStatusQuery query, ActorContext actor);
}
