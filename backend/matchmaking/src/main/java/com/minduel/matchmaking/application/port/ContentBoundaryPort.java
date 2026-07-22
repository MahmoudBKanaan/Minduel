package com.minduel.matchmaking.application.port;

import java.util.List;
import java.util.UUID;

/**
 * Content boundary compatibility for the joining account (KB §11.1). Does not inspect or reveal
 * other participants.
 */
public interface ContentBoundaryPort {
    boolean acceptsBoundaries(UUID accountId, List<String> contentBoundaries);
}
