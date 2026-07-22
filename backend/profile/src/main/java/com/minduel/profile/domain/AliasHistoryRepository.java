package com.minduel.profile.domain;

import java.util.List;
import java.util.UUID;

/** Domain boundary for approved encrypted-alias retention workflows. */
public interface AliasHistoryRepository {
    AliasHistory append(AliasHistory history);

    List<AliasHistory> findRecentByAccount(UUID accountId);
}
