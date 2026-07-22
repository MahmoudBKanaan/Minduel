package com.minduel.progression.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProgressionIntegrityActionRepository {
    ProgressionIntegrityAction record(ProgressionIntegrityAction action);

    Optional<ProgressionIntegrityAction> findById(UUID id);

    List<ProgressionIntegrityAction> findAwardActions(UUID experienceAwardId);

    List<ProgressionIntegrityAction> findRequestedActions(UUID requestedBy);
}
