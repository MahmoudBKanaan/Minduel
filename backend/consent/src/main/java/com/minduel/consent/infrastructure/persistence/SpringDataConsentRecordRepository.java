package com.minduel.consent.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal append-only persistence mechanism; domain callers use ConsentRecordRepository. */
interface SpringDataConsentRecordRepository extends Repository<ConsentRecordEntity, UUID> {
    ConsentRecordEntity saveAndFlush(ConsentRecordEntity consent);

    Optional<ConsentRecordEntity> findFirstByAccountIdAndConsentTypeOrderByRecordedAtDesc(
            UUID accountId, String consentType);

    List<ConsentRecordEntity> findByAccountIdAndConsentTypeOrderByRecordedAtDesc(
            UUID accountId, String consentType);
}
