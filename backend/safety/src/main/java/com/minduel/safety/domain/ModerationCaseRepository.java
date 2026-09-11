package com.minduel.safety.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModerationCaseRepository {
    ModerationCase open(ModerationCase moderationCase);

    Optional<ModerationCase> findById(UUID id);

    Optional<ModerationCase> findByPrimaryReportId(UUID primaryReportId);

    List<ModerationCase> findQueue(String state, String priority);

    List<ModerationCase> findAssignedCases(UUID assignedTo, String state);

    boolean transition(
            UUID caseId,
            long expectedVersion,
            String expectedState,
            String nextState,
            String priority,
            UUID assignedTo,
            Instant dueAt,
            Instant closedAt);
}
