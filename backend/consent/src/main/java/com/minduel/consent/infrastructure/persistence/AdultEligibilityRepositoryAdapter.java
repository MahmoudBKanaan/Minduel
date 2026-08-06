package com.minduel.consent.infrastructure.persistence;

import com.minduel.consent.domain.AdultEligibility;
import com.minduel.consent.domain.AdultEligibilityRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AdultEligibilityRepositoryAdapter implements AdultEligibilityRepository {
    private final SpringDataAdultEligibilityRepository eligibility;
    private final EntityManager entityManager;

    AdultEligibilityRepositoryAdapter(SpringDataAdultEligibilityRepository eligibility, EntityManager entityManager) {
        this.eligibility = eligibility;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public AdultEligibility establish(AdultEligibility value) {
        AdultEligibilityEntity entity = new AdultEligibilityEntity(
                value.accountId(),
                value.eligible(),
                value.method(),
                value.verifiedAt(),
                value.expiresAt().orElse(null),
                value.evidenceReference().orElse(null));
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdultEligibility> findByAccountId(UUID accountId) {
        return eligibility.findByAccountId(accountId).map(AdultEligibilityRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEligibleAt(UUID accountId, Instant at) {
        return eligibility.isEligibleAt(accountId, at);
    }

    @Override
    @Transactional
    public boolean replaceIfNewer(AdultEligibility value) {
        return eligibility.replaceIfVerificationIsNewer(
                        value.accountId(),
                        value.eligible(),
                        value.method(),
                        value.verifiedAt(),
                        value.expiresAt().orElse(null),
                        value.evidenceReference().orElse(null))
                == 1;
    }

    private static AdultEligibility toDomain(AdultEligibilityEntity entity) {
        return new AdultEligibility(
                entity.getAccountId(),
                entity.isEligible(),
                entity.getMethod(),
                entity.getVerifiedAt(),
                Optional.ofNullable(entity.getExpiresAt()),
                Optional.ofNullable(entity.getEvidenceReference()));
    }
}
