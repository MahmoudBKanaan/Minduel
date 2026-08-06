package com.minduel.safety.infrastructure.persistence;

import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ModerationCaseRepositoryAdapter implements ModerationCaseRepository {
    private final SpringDataModerationCaseRepository cases;

    ModerationCaseRepositoryAdapter(SpringDataModerationCaseRepository cases) {
        this.cases = cases;
    }

    @Override
    @Transactional
    public ModerationCase open(ModerationCase moderationCase) {
        return toDomain(cases.saveAndFlush(new ModerationCaseEntity(
                moderationCase.id(),
                moderationCase.primaryReportId(),
                moderationCase.assignedTo(),
                moderationCase.state(),
                moderationCase.priority(),
                moderationCase.version(),
                moderationCase.openedAt(),
                moderationCase.dueAt(),
                moderationCase.closedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ModerationCase> findById(UUID id) {
        return cases.findById(id).map(ModerationCaseRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ModerationCase> findByPrimaryReportId(UUID primaryReportId) {
        return cases.findByPrimaryReportId(primaryReportId).map(ModerationCaseRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModerationCase> findQueue(String state, String priority) {
        return cases.findByStateAndPriorityOrderByDueAtAsc(state, priority).stream()
                .map(ModerationCaseRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModerationCase> findAssignedCases(UUID assignedTo, String state) {
        return cases.findByAssignedToAndStateOrderByDueAtAsc(assignedTo, state).stream()
                .map(ModerationCaseRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean transition(
            UUID caseId,
            long expectedVersion,
            String expectedState,
            String nextState,
            String priority,
            UUID assignedTo,
            Instant dueAt,
            Instant closedAt) {
        return cases.transitionIfCurrent(
                        caseId, expectedVersion, expectedState, nextState, priority, assignedTo, dueAt, closedAt)
                == 1;
    }

    private static ModerationCase toDomain(ModerationCaseEntity entity) {
        return new ModerationCase(
                entity.getId(),
                entity.getPrimaryReportId(),
                entity.getAssignedTo(),
                entity.getState(),
                entity.getPriority(),
                entity.getVersion(),
                entity.getOpenedAt(),
                entity.getDueAt(),
                entity.getClosedAt());
    }
}
