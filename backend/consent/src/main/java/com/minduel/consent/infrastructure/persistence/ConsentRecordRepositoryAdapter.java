package com.minduel.consent.infrastructure.persistence;

import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ConsentRecordRepositoryAdapter implements ConsentRecordRepository {
    private final SpringDataConsentRecordRepository records;
    private final EntityManager entityManager;

    ConsentRecordRepositoryAdapter(SpringDataConsentRecordRepository records, EntityManager entityManager) {
        this.records = records;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public ConsentRecord record(ConsentRecord consent) {
        ConsentRecordEntity entity = new ConsentRecordEntity(
                consent.id(),
                consent.accountId(),
                consent.consentType(),
                consent.policyDocumentId().orElse(null),
                consent.decision(),
                consent.language(),
                consent.recordedAt(),
                consent.source(),
                consent.evidenceJson());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ConsentRecord> findLatest(UUID accountId, String consentType) {
        return records.findFirstByAccountIdAndConsentTypeOrderByRecordedAtDesc(accountId, consentType)
                .map(ConsentRecordRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsentRecord> findHistory(UUID accountId, String consentType) {
        return records.findByAccountIdAndConsentTypeOrderByRecordedAtDesc(accountId, consentType).stream()
                .map(ConsentRecordRepositoryAdapter::toDomain)
                .toList();
    }

    private static ConsentRecord toDomain(ConsentRecordEntity entity) {
        return new ConsentRecord(
                entity.getId(),
                entity.getAccountId(),
                entity.getConsentType(),
                Optional.ofNullable(entity.getPolicyDocumentId()),
                entity.getDecision(),
                entity.getLanguage(),
                entity.getRecordedAt(),
                entity.getSource(),
                entity.getEvidenceJson());
    }
}
