package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.ApplyModerationActionUseCase;
import com.minduel.safety.application.ApplyModerationActionUseCase.ApplyCommand;
import com.minduel.safety.application.AuthenticationFailureException;
import com.minduel.safety.application.DecideAppealUseCase;
import com.minduel.safety.application.DecideAppealUseCase.DecideCommand;
import com.minduel.safety.application.ModerationAuthorisationPolicy;
import com.minduel.safety.application.ModerationPermission;
import com.minduel.safety.application.ModerationStaffRole;
import com.minduel.safety.application.ModeratorAuthorityPort;
import com.minduel.safety.application.ObjectForbiddenException;
import com.minduel.safety.domain.Appeal;
import com.minduel.safety.domain.Appeal.Decision;
import com.minduel.safety.domain.AppealRepository;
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
 * Ticket 1396: moderation authorisation matrix — moderator, lead, support, privacy, auditor and
 * ordinary participant (KB §25.1 / FR-046).
 */
@DisplayName("1396 ModerationAuthorisationMatrix")
final class ModerationAuthorisationMatrixTest {
    private static final Instant T0 = Instant.parse("2026-07-28T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private ModerationAuthorisationPolicy policy;
    private RoleBackedAuthority authority;
    private ApplyModerationActionUseCase applyUseCase;
    private DecideAppealUseCase decideUseCase;
    private InMemoryCases cases;
    private InMemoryActions actions;
    private InMemoryAppeals appeals;
    private UUID caseId;
    private UUID target;
    private UUID appealId;
    private UUID originalActor;

    @BeforeEach
    void setUp() {
        policy = new ModerationAuthorisationPolicy();
        authority = new RoleBackedAuthority(policy);
        cases = new InMemoryCases();
        actions = new InMemoryActions();
        appeals = new InMemoryAppeals();
        applyUseCase = new ApplyModerationActionUseCase(cases, actions, authority, CLOCK);
        decideUseCase = new DecideAppealUseCase(appeals, actions, cases, authority, CLOCK);

        target = UUID.randomUUID();
        originalActor = UUID.randomUUID();
        authority.assign(originalActor, ModerationStaffRole.MODERATOR);

        ModerationCase opened = cases.open(ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.HIGH, T0, T0.plusSeconds(7200)));
        cases.forceState(opened.id(), State.IN_REVIEW, 2);
        caseId = opened.id();

        ModerationAction suspension = actions.record(ModerationAction.issue(
                UUID.randomUUID(),
                caseId,
                target,
                Type.SUSPENSION,
                "HARASSMENT",
                T0.minusSeconds(1000),
                T0.plusSeconds(86400),
                originalActor,
                T0.minusSeconds(1000)));
        Appeal appeal = appeals.submit(Appeal.submit(
                UUID.randomUUID(),
                suspension.id(),
                target,
                new byte[] {9, 8, 7},
                T0.minusSeconds(100)));
        appealId = appeal.id();
    }

    @Test
    void moderatorMayReviewApplyAndDecideButNotConfigurePolicy() {
        ModerationStaffRole role = ModerationStaffRole.MODERATOR;
        assertTrue(policy.allows(role, ModerationPermission.REVIEW_REPORTS));
        assertTrue(policy.allows(role, ModerationPermission.APPLY_ACTIONS));
        assertTrue(policy.allows(role, ModerationPermission.DECIDE_APPEALS));
        assertTrue(policy.allows(role, ModerationPermission.RESTRICTED_SAFETY_DATA));
        assertFalse(policy.allows(role, ModerationPermission.CONFIGURE_POLICY));
        assertFalse(policy.allows(role, ModerationPermission.ACCESS_VECTORS));
        assertFalse(policy.allows(role, ModerationPermission.PROCESS_PRIVACY_RIGHTS));
        assertTrue(policy.isModeratorRole(role));
    }

    @Test
    void trustAndSafetyLeadIncludesModeratorCapabilitiesPlusPolicy() {
        ModerationStaffRole role = ModerationStaffRole.TRUST_AND_SAFETY_LEAD;
        assertTrue(policy.allows(role, ModerationPermission.CONFIGURE_POLICY));
        assertTrue(policy.allows(role, ModerationPermission.APPLY_ACTIONS));
        assertTrue(policy.allows(role, ModerationPermission.DECIDE_APPEALS));
        assertTrue(policy.allows(role, ModerationPermission.READ_AUDIT_EVIDENCE));
        assertTrue(policy.isModeratorRole(role));
    }

    @Test
    void supportAgentHasNoRestrictedSafetyOrVectorAccess() {
        ModerationStaffRole role = ModerationStaffRole.SUPPORT_AGENT;
        for (ModerationPermission permission : ModerationPermission.values()) {
            assertFalse(policy.allows(role, permission), permission.name());
        }
        assertFalse(policy.isModeratorRole(role));
    }

    @Test
    void privacyOperatorOnlyProcessesPrivacyRights() {
        ModerationStaffRole role = ModerationStaffRole.PRIVACY_OPERATOR;
        assertTrue(policy.allows(role, ModerationPermission.PROCESS_PRIVACY_RIGHTS));
        assertFalse(policy.allows(role, ModerationPermission.REVIEW_REPORTS));
        assertFalse(policy.allows(role, ModerationPermission.APPLY_ACTIONS));
        assertFalse(policy.allows(role, ModerationPermission.RESTRICTED_SAFETY_DATA));
        assertFalse(policy.isModeratorRole(role));
    }

    @Test
    void securityAuditorIsReadOnlyOnAuditEvidence() {
        ModerationStaffRole role = ModerationStaffRole.SECURITY_AUDITOR;
        assertTrue(policy.allows(role, ModerationPermission.READ_AUDIT_EVIDENCE));
        assertFalse(policy.allows(role, ModerationPermission.APPLY_ACTIONS));
        assertFalse(policy.allows(role, ModerationPermission.DECIDE_APPEALS));
        assertFalse(policy.allows(role, ModerationPermission.CONFIGURE_POLICY));
        assertFalse(policy.isModeratorRole(role));
    }

    @Test
    void ordinaryParticipantHasNoPortalPermissions() {
        ModerationStaffRole role = ModerationStaffRole.ORDINARY_PARTICIPANT;
        for (ModerationPermission permission : ModerationPermission.values()) {
            assertFalse(policy.allows(role, permission), permission.name());
        }
        assertFalse(policy.isModeratorRole(role));
    }

    @ParameterizedTest
    @EnumSource(
            value = ModerationStaffRole.class,
            names = {"SUPPORT_AGENT", "PRIVACY_OPERATOR", "SECURITY_AUDITOR", "ORDINARY_PARTICIPANT"})
    void nonModeratorRolesCannotApplyActions(ModerationStaffRole role) {
        UUID actorId = UUID.randomUUID();
        authority.assign(actorId, role);
        assertThrows(
                ObjectForbiddenException.class,
                () -> applyUseCase.apply(
                        new ApplyCommand(caseId, target, Type.WARNING, "SPAM", T0, null),
                        actor(actorId)));
    }

    @ParameterizedTest
    @EnumSource(
            value = ModerationStaffRole.class,
            names = {"MODERATOR", "TRUST_AND_SAFETY_LEAD"})
    void moderatorRolesCanApplyWarning(ModerationStaffRole role) {
        UUID actorId = UUID.randomUUID();
        authority.assign(actorId, role);
        // Fresh open case per role
        ModerationCase opened = cases.open(ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.MEDIUM, T0, T0.plusSeconds(3600)));
        cases.forceState(opened.id(), State.IN_REVIEW, 1);

        var result = applyUseCase.apply(
                new ApplyCommand(opened.id(), target, Type.WARNING, "SPAM", T0, null),
                actor(actorId));
        assertEquals(Type.WARNING, result.action().typeEnum());
    }

    @Test
    void supportAndOrdinaryCannotDecideAppeals() {
        UUID support = UUID.randomUUID();
        UUID participant = UUID.randomUUID();
        authority.assign(support, ModerationStaffRole.SUPPORT_AGENT);
        authority.assign(participant, ModerationStaffRole.ORDINARY_PARTICIPANT);

        assertThrows(
                ObjectForbiddenException.class,
                () -> decideUseCase.decide(
                        new DecideCommand(appealId, Decision.UPHOLD, "Not allowed", null, null),
                        actor(support)));
        assertThrows(
                ObjectForbiddenException.class,
                () -> decideUseCase.decide(
                        new DecideCommand(appealId, Decision.UPHOLD, "Not allowed", null, null),
                        actor(participant)));
    }

    @Test
    void unauthenticatedActorIsRejected() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> applyUseCase.apply(
                        new ApplyCommand(caseId, target, Type.WARNING, "SPAM", T0, null),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static final class RoleBackedAuthority implements ModeratorAuthorityPort {
        private final ModerationAuthorisationPolicy policy;
        private final Map<UUID, ModerationStaffRole> roles = new ConcurrentHashMap<>();
        private final List<String> notifications = new CopyOnWriteArrayList<>();

        RoleBackedAuthority(ModerationAuthorisationPolicy policy) {
            this.policy = policy;
        }

        void assign(UUID accountId, ModerationStaffRole role) {
            roles.put(accountId, role);
        }

        @Override
        public boolean isModerator(UUID accountId) {
            ModerationStaffRole role = roles.getOrDefault(accountId, ModerationStaffRole.ORDINARY_PARTICIPANT);
            return policy.isModeratorRole(role);
        }

        @Override
        public void revokeAccessWhereNecessary(UUID targetAccountId, Type actionType) {}

        @Override
        public void notifyUserOfAction(
                UUID targetAccountId, UUID actionId, String actionType, String reasonCode) {
            notifications.add(actionType);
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
    }

    private static final class InMemoryActions implements ModerationActionRepository {
        private final Map<UUID, ModerationAction> byId = new ConcurrentHashMap<>();
        private final List<ModerationAction> all = new CopyOnWriteArrayList<>();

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
}
