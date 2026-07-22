package com.minduel.safety.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModerationActionRepository {
    ModerationAction record(ModerationAction action);

    Optional<ModerationAction> findById(UUID id);

    List<ModerationAction> findCaseActions(UUID caseId);

    List<ModerationAction> findTargetActions(UUID targetAccountId);

    List<ModerationAction> findEffectiveActions(UUID targetAccountId, Instant at);
}
