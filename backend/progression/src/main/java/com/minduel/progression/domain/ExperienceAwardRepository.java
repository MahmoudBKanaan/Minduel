package com.minduel.progression.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExperienceAwardRepository {
    ExperienceAward create(ExperienceAward award);

    Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId);

    List<ExperienceAward> findAccountAwards(UUID accountId);

    List<ExperienceAward> findPendingAwards();

    boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt);
}
