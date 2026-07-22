package com.minduel.profile.application.port;

import java.util.UUID;

/**
 * Invalidates any pending match reservation between a blocked pair so they cannot complete into a
 * battle (KB BR-005 / FR-014).
 */
public interface PairReservationInvalidationPort {
    int invalidatePendingBetween(UUID accountA, UUID accountB);
}
