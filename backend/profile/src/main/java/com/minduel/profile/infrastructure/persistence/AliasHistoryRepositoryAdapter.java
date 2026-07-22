package com.minduel.profile.infrastructure.persistence;

import com.minduel.profile.domain.AliasHistory;
import com.minduel.profile.domain.AliasHistoryRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AliasHistoryRepositoryAdapter implements AliasHistoryRepository {
    private final SpringDataAliasHistoryRepository history;

    AliasHistoryRepositoryAdapter(SpringDataAliasHistoryRepository history) {
        this.history = history;
    }

    @Override
    @Transactional
    public AliasHistory append(AliasHistory entry) {
        return toDomain(history.saveAndFlush(new AliasHistoryEntity(
                entry.id(),
                entry.accountId(),
                entry.aliasCiphertext(),
                entry.aliasLookupHash(),
                entry.changedAt(),
                entry.reason())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AliasHistory> findRecentByAccount(UUID accountId) {
        return history.findByAccountIdOrderByChangedAtDesc(accountId).stream()
                .map(AliasHistoryRepositoryAdapter::toDomain)
                .toList();
    }

    private static AliasHistory toDomain(AliasHistoryEntity entity) {
        return new AliasHistory(
                entity.getId(),
                entity.getAccountId(),
                entity.getAliasCiphertext(),
                entity.getAliasLookupHash(),
                entity.getChangedAt(),
                entity.getReason());
    }
}
