package com.minduel.progression.application;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Emits {@code EXPERIENCE_UPDATED} after the progression transaction has committed (KB event
 * catalogue). Implementations must schedule delivery after-commit so clients never observe totals
 * that later roll back.
 */
public interface ExperienceUpdatedPublisher {
    record ExperienceUpdatedNotification(
            UUID battleId,
            UUID accountId,
            UUID awardId,
            BigDecimal previousTotal,
            BigDecimal gain,
            BigDecimal newTotal,
            String titleKey,
            String progressionVersion) {}

    /** Schedules notification for after the current transaction commits (or immediately if none). */
    void publishAfterCommit(ExperienceUpdatedNotification notification);
}
