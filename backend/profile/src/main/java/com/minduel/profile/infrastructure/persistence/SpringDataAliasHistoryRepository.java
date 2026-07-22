package com.minduel.profile.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal persistence mechanism; domain callers use AliasHistoryRepository. */
interface SpringDataAliasHistoryRepository extends Repository<AliasHistoryEntity, UUID> {
    AliasHistoryEntity saveAndFlush(AliasHistoryEntity history);

    List<AliasHistoryEntity> findByAccountIdOrderByChangedAtDesc(UUID accountId);
}
