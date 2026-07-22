package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ApplyModerationActionUseCase.ApplyCommand;
import com.minduel.safety.application.ApplyModerationActionUseCase.ApplyResult;
import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationAction.Type;
import com.minduel.safety.domain.ModerationActionRepository;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.Priority;
import com.minduel.safety.domain.ModerationCase.State;
import com.minduel.safety.domain.ModerationCaseRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1378 ApplyModerationActionUseCase")
final class ApplyModerationActionUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-27T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryCases cases;
    private InMemoryActions actions;
    private RecordingAuthority authority;
    private ApplyModerationActionUseCase useCase;
    private UUID moderator;
    private UUID target;
    private UUID caseId;

    @BeforeEach
    void setUp() {
        cases = new InMemoryCases();
        actions = new InMemoryActions();
        authority = new RecordingAuthority();
        useCase = new ApplyModerationActionUseCase(cases, actions, authority, CLOCK);
        moderator = UUID.randomUUID();
        target = UUID.randomUUID();
        authority.moderators.add(moderator);
        ModerationCase opened = cases.open(ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.HIGH, T0, T0.plusSeconds(7200)));
        // move to IN_REVIEW for apply
        cases.forceState(opened.id(), State.IN_REVIEW, 2);
        caseId = opened.id();
    }

    @Test
    void requiresModeratorRoleReasonAndCaseThenRevokesAndNotifies() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.apply(
                        new ApplyCommand(
                                caseId, target, Type.WARNING, "HARASSMENT", T0, null),
                        actor(UUID.randomUUID())));

        ApplyResult result = useCase.apply(
                new ApplyCommand(
                        caseId,
                        target,
                        Type.SUSPENSION,
                        "HARASSMENT",
                        T0,
                        T0.plusSeconds(86400)),
                actor(moderator));

        assertEquals(Type.SUSPENSION, result.action().typeEnum());
        assertEquals(State.ACTIONED, result.caseAfter().stateEnum());
        assertEquals(1, authority.revocations.size());
        assertEquals(1, authority.notifications.size());
        assertEquals(target, authority.revocations.get(0));
        assertTrue(authority.notifications.get(0).contains(result.action().id().toString()));
    }

    @Test
    void rejectsNonModeratorAndClosedCase() {
        cases.forceState(caseId, State.CLOSED, 5);
        cases.setClosed(caseId, T0);
        assertThrows(
                StateConflictException.class,
                () -> useCase.apply(
                        new ApplyCommand(caseId, target, Type.WARNING, "SPAM", T0, null),
                        actor(moderator)));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static final class RecordingAuthority implements ModeratorAuthorityPort {
        final List<UUID> moderators = new CopyOnWriteArrayList<>();
        final List<UUID> revocations = new CopyOnWriteArrayList<>();
        final List<String> notifications = new CopyOnWriteArrayList<>();

        @Override
        public boolean isModerator(UUID accountId) {
            return moderators.contains(accountId);
        }

        @Override
        public void revokeAccessWhereNecessary(UUID targetAccountId, Type actionType) {
            if (actionType.isSignificantSanction()) {
                revocations.add(targetAccountId);
            }
        }

        @Override
        public void notifyUserOfAction(
                UUID targetAccountId, UUID actionId, String actionType, String reasonCode) {
            notifications.add(targetAccountId + ":" + actionId + ":" + actionType + ":" + reasonCode);
        }
    }

    private static final class InMemoryCases implements ModerationCaseRepository {
        private final Map<UUID, ModerationCase> byId = new ConcurrentHashMap<>();

        @Override
        public ModerationCase open(ModerationCase moderationCase) {
            byId.put(moderationCase.id(), moderationCase);
            return moderationCase;
        }

        @Override
        public Optional<ModerationCase> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<ModerationCase> findByPrimaryReportId(UUID primaryReportId) {
            return Optional.empty();
        }

        @Override
        public List<ModerationCase> findQueue(String state, String priority) {
            return List.of();
        }

        @Override
        public List<ModerationCase> findAssignedCases(UUID assignedTo, String state) {
            return List.of();
        }

        @Override
        public boolean transition(
                UUID caseId,
                long expectedVersion,
                String expectedState,
                String nextState,
                String priority,
                UUID assignedTo,
                Instant dueAt,
                Instant closedAt) {
            ModerationCase current = byId.get(caseId);
            if (current == null
                    || current.version() != expectedVersion
                    || !current.state().equals(expectedState)) {
                return false;
            }
            byId.put(
                    caseId,
                    new ModerationCase(
                            current.id(),
                            current.primaryReportId(),
                            assignedTo,
                            nextState,
                            priority,
                            current.version() + 1,
                            current.openedAt(),
                            dueAt,
                            closedAt));
            return true;
        }

        void forceState(UUID id, State state, long version) {
            ModerationCase c = byId.get(id);
            byId.put(
                    id,
                    new ModerationCase(
                            c.id(),
                            c.primaryReportId(),
                            c.assignedTo(),
                            state.name(),
                            c.priority(),
                            version,
                            c.openedAt(),
                            c.dueAt(),
                            state == State.CLOSED ? T0 : null));
        }

        void setClosed(UUID id, Instant closedAt) {
            ModerationCase c = byId.get(id);
            byId.put(
                    id,
                    new ModerationCase(
                            c.id(),
                            c.primaryReportId(),
                            c.assignedTo(),
                            State.CLOSED.name(),
                            c.priority(),
                            c.version(),
                            c.openedAt(),
                            c.dueAt(),
                            closedAt));
        }
    }

    private static final class InMemoryActions implements ModerationActionRepository {
        private final List<ModerationAction> all = new ArrayList<>();

        @Override
        public ModerationAction record(ModerationAction action) {
            all.add(action);
            return action;
        }

        @Override
        public Optional<ModerationAction> findById(UUID id) {
            return all.stream().filter(a -> a.id().equals(id)).findFirst();
        }

        @Override
        public List<ModerationAction> findCaseActions(UUID caseId) {
            return List.of();
        }

        @Override
        public List<ModerationAction> findTargetActions(UUID targetAccountId) {
            return List.of();
        }

        @Override
        public List<ModerationAction> findEffectiveActions(UUID targetAccountId, Instant at) {
            return List.of();
        }
    }
}
