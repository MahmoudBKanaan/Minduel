package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Block graph and approved severe-pair exclusions (KB §11.1). Denials surface only as vague pairing
 * unavailability to clients — never which peer or edge applied.
 */
public interface PairExclusionPort {
    /** True when either account blocks the other. */
    boolean isBlocked(UUID accountA, UUID accountB);

    /** True when an approved severe-pair exclusion applies. */
    boolean isSeverePairExcluded(UUID accountA, UUID accountB);
}
