package com.minduel.consent.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsentRecordRepository {
    ConsentRecord record(ConsentRecord consent);

    Optional<ConsentRecord> findLatest(UUID accountId, String consentType);

    List<ConsentRecord> findHistory(UUID accountId, String consentType);
}
