package com.minduel.profile.application.port;

import java.util.Optional;
import java.util.UUID;

/** Principal-and-operation-scoped idempotent replay for profile mutations. */
public interface ProfileIdempotencyPort {
    <T> Optional<T> find(UUID accountId, String operation, String idempotencyKey, Class<T> type);

    void store(UUID accountId, String operation, String idempotencyKey, Object result);
}
