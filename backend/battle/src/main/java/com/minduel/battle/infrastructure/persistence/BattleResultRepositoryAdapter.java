package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.BattleResultRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BattleResultRepositoryAdapter implements BattleResultRepository {
    private final SpringDataBattleResultRepository results;

    BattleResultRepositoryAdapter(SpringDataBattleResultRepository results) {
        this.results = results;
    }

    @Override
    @Transactional
    public BattleResult finalizeResult(BattleResult result) {
        return toDomain(results.saveAndFlush(toEntity(result)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BattleResult> findByBattleId(UUID battleId) {
        return results.findByBattleId(battleId).map(BattleResultRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BattleResult> findWonByAccount(UUID winnerAccountId) {
        return results.findByWinnerAccountIdOrderByFinalisedAtDesc(winnerAccountId).stream()
                .map(BattleResultRepositoryAdapter::toDomain)
                .toList();
    }

    private static BattleResultEntity toEntity(BattleResult result) {
        return new BattleResultEntity(
                result.id(),
                result.battleId(),
                result.outcome(),
                result.finalisedAt(),
                result.ruleVersion(),
                result.accountARaw(),
                result.accountBRaw(),
                result.accountAStrikes(),
                result.accountBStrikes(),
                result.accountAPenalty(),
                result.accountBPenalty(),
                result.accountAAdjusted(),
                result.accountBAdjusted(),
                result.winnerAccountId());
    }

    private static BattleResult toDomain(BattleResultEntity entity) {
        return new BattleResult(
                entity.getId(),
                entity.getBattleId(),
                entity.getOutcome(),
                entity.getFinalisedAt(),
                entity.getRuleVersion(),
                entity.getAccountARaw(),
                entity.getAccountBRaw(),
                entity.getAccountAStrikes(),
                entity.getAccountBStrikes(),
                entity.getAccountAPenalty(),
                entity.getAccountBPenalty(),
                entity.getAccountAAdjusted(),
                entity.getAccountBAdjusted(),
                entity.getWinnerAccountId());
    }
}
