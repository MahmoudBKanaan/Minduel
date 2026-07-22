package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Coarse approved media/region group for partition keys (KB network suitability). Never nationality
 * or exact location.
 */
public interface RegionGroupPort {
    String resolveRegionGroup(UUID accountId, String networkClass);
}
