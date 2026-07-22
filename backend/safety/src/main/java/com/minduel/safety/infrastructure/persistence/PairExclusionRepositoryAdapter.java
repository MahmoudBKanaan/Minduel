package com.minduel.safety.infrastructure.persistence;

import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PairExclusionRepositoryAdapter implements PairExclusionRepository {
    private final SpringDataPairExclusionRepository exclusions;

    PairExclusionRepositoryAdapter(SpringDataPairExclusionRepository exclusions) {
        this.exclusions = exclusions;
    }

    @Override
    @Transactional
    public PairExclusion record(PairExclusion exclusion) {
        return toDomain(exclusions.saveAndFlush(new PairExclusionEntity(
                exclusion.id(),
                exclusion.accountLow(),
                exclusion.accountHigh(),
                exclusion.sourceCaseId(),
                exclusion.active(),
                exclusion.createdAt(),
                exclusion.expiresAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PairExclusion> findById(UUID id) {
        return exclusions.findById(id).map(PairExclusionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PairExclusion> findActivePair(UUID accountLow, UUID accountHigh) {
        return exclusions
                .findByAccountLowAndAccountHighAndActiveTrue(accountLow, accountHigh)
                .map(PairExclusionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PairExclusion> findActiveForAccount(UUID accountId, Instant at) {
        return exclusions.findActiveForAccount(accountId, at).stream()
                .map(PairExclusionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PairExclusion> findSourceCaseExclusions(UUID sourceCaseId) {
        return exclusions.findBySourceCaseIdOrderByCreatedAtDesc(sourceCaseId).stream()
                .map(PairExclusionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean deactivate(UUID id, Instant expectedCreatedAt) {
        return exclusions.deactivateIfActive(id, expectedCreatedAt) == 1;
    }

    private static PairExclusion toDomain(PairExclusionEntity entity) {
        return new PairExclusion(
                entity.getId(),
                entity.getAccountLow(),
                entity.getAccountHigh(),
                entity.getSourceCaseId(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getExpiresAt());
    }
}
