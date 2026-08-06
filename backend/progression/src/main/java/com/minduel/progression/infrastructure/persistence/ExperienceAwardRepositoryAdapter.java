package com.minduel.progression.infrastructure.persistence;

import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ExperienceAwardRepositoryAdapter implements ExperienceAwardRepository {
    private final SpringDataExperienceAwardRepository awards;
    private final EntityManager entityManager;

    ExperienceAwardRepositoryAdapter(SpringDataExperienceAwardRepository awards, EntityManager entityManager) {
        this.awards = awards;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public ExperienceAward create(ExperienceAward award) {
        ExperienceAwardEntity entity = new ExperienceAwardEntity(
                award.id(),
                award.battleId(),
                award.accountId(),
                award.amount(),
                award.previousTotal(),
                award.newTotal(),
                award.status(),
                award.ruleVersion(),
                award.createdAt(),
                award.appliedAt());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (org.hibernate.exception.ConstraintViolationException ex) {
            throw new DataIntegrityViolationException("experience award already exists", ex);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
        return awards.findByBattleIdAndAccountId(battleId, accountId).map(ExperienceAwardRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExperienceAward> findAccountAwards(UUID accountId) {
        return awards.findByAccountIdOrderByCreatedAtDesc(accountId).stream()
                .map(ExperienceAwardRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExperienceAward> findPendingAwards() {
        return awards.findByStatusOrderByCreatedAtAsc("PENDING").stream()
                .map(ExperienceAwardRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt) {
        return awards.transitionIfCurrent(awardId, expectedStatus, nextStatus, appliedAt) == 1;
    }

    private static ExperienceAward toDomain(ExperienceAwardEntity entity) {
        return new ExperienceAward(
                entity.getId(),
                entity.getBattleId(),
                entity.getAccountId(),
                entity.getAmount(),
                entity.getPreviousTotal(),
                entity.getNewTotal(),
                entity.getStatus(),
                entity.getRuleVersion(),
                entity.getCreatedAt(),
                entity.getAppliedAt());
    }
}
