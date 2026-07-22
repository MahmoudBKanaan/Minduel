package com.minduel.consent.application.port;

import com.minduel.consent.application.RecordConsentResult;
import java.util.Optional;
import java.util.UUID;

/** Principal-and-operation-scoped idempotent replay for consent mutations. */
public interface ConsentIdempotencyPort {
    Optional<RecordConsentResult> find(UUID accountId, String operation, String idempotencyKey);

    void store(UUID accountId, String operation, String idempotencyKey, RecordConsentResult result);
}
