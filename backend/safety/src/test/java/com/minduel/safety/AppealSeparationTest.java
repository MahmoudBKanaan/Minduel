package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.DecideAppealUseCase;
import com.minduel.safety.application.DecideAppealUseCase.DecideCommand;
import com.minduel.safety.application.DecideAppealUseCase.DecideResult;
import com.minduel.safety.application.ModeratorAuthorityPort;
import com.minduel.safety.application.ObjectForbiddenException;
import com.minduel.safety.domain.Appeal;
import com.minduel.safety.domain.Appeal.Decision;
import com.minduel.safety.domain.Appeal.State;
import com.minduel.safety.domain.AppealRepository;
import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationAction.Type;
import com.minduel.safety.domain.ModerationActionRepository;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.Priority;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Ticket 1398: appeal separation of duties — original actor cannot decide a significant appeal (KB
 * §15 independent review).
 */
@DisplayName("1398 AppealSeparation")
final class AppealSeparationTest {
    private static final Instant T0 = Instant.parse("2026-07-28T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAppeals appeals;
    private InMemoryActions actions;
    private InMemoryCases cases;
    private RecordingAuthority authority;
    private DecideAppealUseCase useCase;
    private UUID originalActor;
    private UUID independentReviewer;
    private UUID appellant;
    private UUID caseId;

    @BeforeEach
    void setUp() {
        appeals = new InMemoryAppeals();
        actions = new InMemoryActions();
        cases = new InMemoryCases();
        authority = new RecordingAuthority();
        useCase = new DecideAppealUseCase(appeals, actions, cases, authority, CLOCK);

        originalActor = UUID.randomUUID();
        independentReviewer = UUID.randomUUID();
        appellant = UUID.randomUUID();
        authority.moderators.add(originalActor);
        authority.moderators.add(independentReviewer);

        ModerationCase moderationCase = cases.open(ModerationCase.open(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Priority.HIGH,
                T0.minusSeconds(3600),
                T0.plusSeconds(3600)));
        caseId = moderationCase.id();
        cases.force(caseId, ModerationCase.State.APPEALED, 3);
    }

    @ParameterizedTest
    @EnumSource(
            value = Type.class,
            names = {"RESTRICTION", "SUSPENSION", "PERMANENT_BAN"})
    void originalActorCannotDecideSignificantSanctionAppeal(Type significantType) {
        UUID appealId = submitAppealFor(significantType);

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.decide(
                        new DecideCommand(appealId, Decision.UPHOLD, "I stand by my action", null, null),
                        actor(originalActor)));
    }

    @ParameterizedTest
    @EnumSource(
            value = Type.class,
            names = {"RESTRICTION", "SUSPENSION", "PERMANENT_BAN"})
    void independentReviewerCanDecideSignificantSanctionAppeal(Type significantType) {
        UUID appealId = submitAppealFor(significantType);

        DecideResult result = useCase.decide(
                new DecideCommand(appealId, Decision.UPHOLD, "HARASSMENT evidence sufficient", null, null),
                actor(independentReviewer));

        assertEquals(State.UPHELD, result.appeal().stateEnum());
        assertEquals(independentReviewer, result.appeal().reviewerId());
        assertTrue(result.reviewerSeparatedFromOriginalActor());
        assertTrue(significantType.isSignificantSanction());
    }

    @Test
    void originalActorMayDecideNonSignificantWarningAppeal() {
        // Warning is not a significant sanction — separation rule does not apply
        UUID appealId = submitAppealFor(Type.WARNING);

        DecideResult result = useCase.decide(
                new DecideCommand(appealId, Decision.UPHOLD, "Warning remains appropriate", null, null),
                actor(originalActor));

        assertEquals(State.UPHELD, result.appeal().stateEnum());
        assertEquals(originalActor, result.appeal().reviewerId());
        assertFalseReviewerNotMarkedSignificant(result);
    }

    @Test
    void nonModeratorCannotDecideEvenIfNotOriginalActor() {
        UUID appealId = submitAppealFor(Type.SUSPENSION);
        UUID stranger = UUID.randomUUID();

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.decide(
                        new DecideCommand(appealId, Decision.OVERTURN, "No standing", null, null),
                        actor(stranger)));
    }

    @Test
    void independentReviewerCanOverturnSignificantSanction() {
        UUID appealId = submitAppealFor(Type.PERMANENT_BAN);

        DecideResult result = useCase.decide(
                new DecideCommand(
                        appealId, Decision.OVERTURN, "Insufficient evidence after independent review", null, null),
                actor(independentReviewer));

        assertEquals(State.OVERTURNED, result.appeal().stateEnum());
        assertTrue(result.reviewerSeparatedFromOriginalActor());
    }

    private void assertFalseReviewerNotMarkedSignificant(DecideResult result) {
        // DecideResult.reviewerSeparatedFromOriginalActor is true only when the original action
        // was a significant sanction (separation was enforced). For WARNING it is false.
        org.junit.jupiter.api.Assertions.assertFalse(result.reviewerSeparatedFromOriginalActor());
    }

    private UUID submitAppealFor(Type type) {
        Instant ends = type.requiresEndAt() ? T0.plusSeconds(86_400) : null;
        if (type == Type.WARNING || type == Type.INFORMATION) {
            ends = null;
        }
        ModerationAction action = actions.record(ModerationAction.issue(
                UUID.randomUUID(),
                caseId,
                appellant,
                type,
                "HARASSMENT",
                T0.minusSeconds(2000),
                ends,
                originalActor,
                T0.minusSeconds(2000)));
        Appeal appeal = appeals.submit(Appeal.submit(
                UUID.randomUUID(),
                action.id(),
                appellant,
                new byte[] {4, 5, 6},
                T0.minusSeconds(50)));
        return appeal.id();
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static final class RecordingAuthority implements ModeratorAuthorityPort {
        final List<UUID> moderators = new CopyOnWriteArrayList<>();

        @Override
        public boolean isModerator(UUID accountId) {
            return moderators.contains(accountId);
        }

        @Override
        public void revokeAccessWhereNecessary(UUID targetAccountId, Type actionType) {}

        @Override
        public void notifyUserOfAction(
                UUID targetAccountId, UUID actionId, String actionType, String reasonCode) {}
    }

    private static final class InMemoryAppeals implements AppealRepository {
        private final Map<UUID, Appeal> byId = new ConcurrentHashMap<>();

        @Override
        public Appeal submit(Appeal appeal) {
            byId.put(appeal.id(), appeal);
            return appeal;
        }

        @Override
        public Optional<Appeal> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<Appeal> findActionAppeals(UUID moderationActionId) {
            return List.of();
        }

        @Override
        public List<Appeal> findAppellantAppeals(UUID appellantAccountId) {
            return List.of();
        }

        @Override
        public List<Appeal> findReviewQueue(String state) {
            return List.of();
        }

        @Override
        public boolean decide(
                UUID appealId,
                String expectedState,
                String nextState,
                UUID reviewerId,
                Instant decidedAt,
                String decision) {
            Appeal current = byId.get(appealId);
            if (current == null || !current.state().equals(expectedState)) {
                return false;
            }
            byId.put(
                    appealId,
                    new Appeal(
                            current.id(),
                            current.moderationActionId(),
                            current.appellantAccountId(),
                            current.statementCiphertext(),
                            nextState,
                            reviewerId,
                            current.submittedAt(),
                            decidedAt,
                            decision));
            return true;
        }
    }

    private static final class InMemoryActions implements ModerationActionRepository {
        private final Map<UUID, ModerationAction> byId = new ConcurrentHashMap<>();
        private final List<ModerationAction> all = new ArrayList<>();

        @Override
        public ModerationAction record(ModerationAction action) {
            byId.put(action.id(), action);
            all.add(action);
            return action;
        }

        @Override
        public Optional<ModerationAction> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<ModerationAction> findCaseActions(UUID caseId) {
            return all.stream().filter(a -> a.caseId().equals(caseId)).toList();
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

        void force(UUID id, ModerationCase.State state, long version) {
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
                            null));
        }
    }
}
