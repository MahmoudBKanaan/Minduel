package com.minduel.progression.infrastructure.persistence;

import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ExperienceAwardRepositoryAdapter implements ExperienceAwardRepository {
    private final SpringDataExperienceAwardRepository awards;

    ExperienceAwardRepositoryAdapter(SpringDataExperienceAwardRepository awards) {
        this.awards = awards;
    }

    @Override
    @Transactional
    public ExperienceAward create(ExperienceAward award) {
        return toDomain(awards.saveAndFlush(new ExperienceAwardEntity(
                award.id(), award.battleId(), award.accountId(), award.amount(),
                award.previousTotal(), award.newTotal(), award.status(), award.ruleVersion(),
                award.createdAt(), award.appliedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
        return awards.findByBattleIdAndAccountId(battleId, accountId)
                .map(ExperienceAwardRepositoryAdapter::toDomain);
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
                entity.getId(), entity.getBattleId(), entity.getAccountId(), entity.getAmount(),
                entity.getPreviousTotal(), entity.getNewTotal(), entity.getStatus(),
                entity.getRuleVersion(), entity.getCreatedAt(), entity.getAppliedAt());
    }
}
