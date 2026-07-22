package com.minduel.progression.application;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Applies compensating progression total changes without rewriting historical award rows (KB §16.3).
 *
 * <p>Positive deltas grant; negative deltas claw back. Callers must keep totals within
 * {@code 0.00..1000.00}.
 */
public interface ProgressionTotalAdjustmentPort {
    /**
     * @param signedDelta scale-2 delta; may be negative for clawback
     * @return {@code true} when the optimistic version matched and the total was updated
     */
    boolean applyCompensatingAdjustment(
            UUID accountId, long expectedVersion, BigDecimal signedDelta, short nextTitleIndex);
}
