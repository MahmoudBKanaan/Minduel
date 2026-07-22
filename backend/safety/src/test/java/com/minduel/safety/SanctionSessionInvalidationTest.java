package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.ApplyModerationActionUseCase;
import com.minduel.safety.application.ApplyModerationActionUseCase.ApplyCommand;
import com.minduel.safety.application.ModeratorAuthorityPort;
import com.minduel.safety.application.SanctionSessionInvalidation;
import com.minduel.safety.application.SanctionSessionInvalidation.AppliedEffects;
import com.minduel.safety.application.SanctionSessionInvalidation.Effects;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1397: sanction session invalidation — restriction, suspension and ban effects on sessions,
 * queues, WebSocket and media (KB BR-052).
 */
@DisplayName("1397 SanctionSessionInvalidation")
final class SanctionSessionInvalidationTest {
    private static final Instant T0 = Instant.parse("2026-07-28T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private RecordingAuthority authority;
    private ApplyModerationActionUseCase useCase;
    private InMemoryCases cases;
    private UUID moderator;
    private UUID target;
    private UUID caseId;

    @BeforeEach
    void setUp() {
        cases = new InMemoryCases();
        InMemoryActions actions = new InMemoryActions();
        authority = new RecordingAuthority();
        useCase = new ApplyModerationActionUseCase(cases, actions, authority, CLOCK);
        moderator = UUID.randomUUID();
        target = UUID.randomUUID();
        authority.moderators.add(moderator);

        ModerationCase opened = cases.open(ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.CRITICAL, T0, T0.plusSeconds(3600)));
        cases.forceState(opened.id(), State.IN_REVIEW, 2);
        caseId = opened.id();
    }

    @Test
    void informationAndWarningDoNotInvalidateSessionsOrMedia() {
        Effects info = SanctionSessionInvalidation.plan(Type.INFORMATION);
        Effects warning = SanctionSessionInvalidation.plan(Type.WARNING);
        assertFalse(info.any());
        assertFalse(warning.any());
        assertFalse(info.invalidateSessions());
        assertFalse(warning.revokeMediaGrants());
    }

    @Test
    void restrictionRemovesQueuesButDoesNotFullBanSessions() {
        Effects effects = SanctionSessionInvalidation.plan(Type.RESTRICTION);
        assertTrue(effects.removeFromQueues());
        assertFalse(effects.invalidateSessions());
        assertFalse(effects.disconnectWebSocket());
        assertFalse(effects.revokeMediaGrants());
        assertFalse(effects.persistentBanFlag());
    }

    @Test
    void suspensionInvalidatesSessionsQueuesWebSocketAndMedia() {
        Effects effects = SanctionSessionInvalidation.plan(Type.SUSPENSION);
        assertTrue(effects.invalidateSessions());
        assertTrue(effects.removeFromQueues());
        assertTrue(effects.disconnectWebSocket());
        assertTrue(effects.revokeMediaGrants());
        assertTrue(effects.persistentBanFlag());
    }

    @Test
    void permanentBanInvalidatesAllAccessSurfaces() {
        Effects effects = SanctionSessionInvalidation.plan(Type.PERMANENT_BAN);
        assertTrue(effects.invalidateSessions());
        assertTrue(effects.removeFromQueues());
        assertTrue(effects.disconnectWebSocket());
        assertTrue(effects.revokeMediaGrants());
        assertTrue(effects.persistentBanFlag());
    }

    @Test
    void applyRestrictionRecordsQueueRemovalOnly() {
        openFreshCase();
        useCase.apply(
                new ApplyCommand(
                        caseId,
                        target,
                        Type.RESTRICTION,
                        "SPAM",
                        T0,
                        T0.plusSeconds(86_400)),
                actor(moderator));

        AppliedEffects applied = authority.lastApplied;
        assertEquals(target, applied.targetAccountId());
        assertEquals(Type.RESTRICTION, applied.actionType());
        assertTrue(applied.effects().removeFromQueues());
        assertFalse(applied.effects().invalidateSessions());
        assertTrue(authority.queueRemovals.contains(target));
        assertFalse(authority.sessionInvalidations.contains(target));
        assertFalse(authority.websocketDisconnects.contains(target));
        assertFalse(authority.mediaRevocations.contains(target));
    }

    @Test
    void applySuspensionInvalidatesSessionsQueuesWebSocketAndMedia() {
        openFreshCase();
        useCase.apply(
                new ApplyCommand(
                        caseId,
                        target,
                        Type.SUSPENSION,
                        "THREAT",
                        T0,
                        T0.plusSeconds(86_400)),
                actor(moderator));

        AppliedEffects applied = authority.lastApplied;
        assertEquals(Type.SUSPENSION, applied.actionType());
        assertTrue(applied.effects().any());
        assertTrue(authority.sessionInvalidations.contains(target));
        assertTrue(authority.queueRemovals.contains(target));
        assertTrue(authority.websocketDisconnects.contains(target));
        assertTrue(authority.mediaRevocations.contains(target));
        assertTrue(authority.persistentBans.contains(target));
    }

    @Test
    void applyPermanentBanInvalidatesAllSurfaces() {
        openFreshCase();
        useCase.apply(
                new ApplyCommand(caseId, target, Type.PERMANENT_BAN, "ILLEGAL_ACTIVITY", T0, null),
                actor(moderator));

        AppliedEffects applied = authority.lastApplied;
        assertEquals(Type.PERMANENT_BAN, applied.actionType());
        Set<Surface> surfaces = authority.surfacesHit(target);
        assertEquals(
                EnumSet.of(
                        Surface.SESSIONS,
                        Surface.QUEUES,
                        Surface.WEBSOCKET,
                        Surface.MEDIA,
                        Surface.BAN_FLAG),
                surfaces);
    }

    @Test
    void applyWarningDoesNotTouchAccessSurfaces() {
        openFreshCase();
        useCase.apply(
                new ApplyCommand(caseId, target, Type.WARNING, "HARASSMENT", T0, null),
                actor(moderator));
        assertTrue(authority.sessionInvalidations.isEmpty());
        assertTrue(authority.queueRemovals.isEmpty());
        assertTrue(authority.websocketDisconnects.isEmpty());
        assertTrue(authority.mediaRevocations.isEmpty());
        assertEquals(Effects.none(), authority.lastApplied.effects());
    }

    private void openFreshCase() {
        ModerationCase opened = cases.open(ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.HIGH, T0, T0.plusSeconds(7200)));
        cases.forceState(opened.id(), State.IN_REVIEW, 2);
        caseId = opened.id();
        authority.resetSurfaces();
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private enum Surface {
        SESSIONS,
        QUEUES,
        WEBSOCKET,
        MEDIA,
        BAN_FLAG
    }

    private static final class RecordingAuthority implements ModeratorAuthorityPort {
        final List<UUID> moderators = new CopyOnWriteArrayList<>();
        final List<UUID> sessionInvalidations = new CopyOnWriteArrayList<>();
        final List<UUID> queueRemovals = new CopyOnWriteArrayList<>();
        final List<UUID> websocketDisconnects = new CopyOnWriteArrayList<>();
        final List<UUID> mediaRevocations = new CopyOnWriteArrayList<>();
        final List<UUID> persistentBans = new CopyOnWriteArrayList<>();
        AppliedEffects lastApplied;

        @Override
        public boolean isModerator(UUID accountId) {
            return moderators.contains(accountId);
        }

        @Override
        public void revokeAccessWhereNecessary(UUID targetAccountId, Type actionType) {
            AppliedEffects applied = SanctionSessionInvalidation.applyPlan(targetAccountId, actionType);
            lastApplied = applied;
            Effects effects = applied.effects();
            if (effects.invalidateSessions()) {
                sessionInvalidations.add(targetAccountId);
            }
            if (effects.removeFromQueues()) {
                queueRemovals.add(targetAccountId);
            }
            if (effects.disconnectWebSocket()) {
                websocketDisconnects.add(targetAccountId);
            }
            if (effects.revokeMediaGrants()) {
                mediaRevocations.add(targetAccountId);
            }
            if (effects.persistentBanFlag()) {
                persistentBans.add(targetAccountId);
            }
        }

        @Override
        public void notifyUserOfAction(
                UUID targetAccountId, UUID actionId, String actionType, String reasonCode) {}

        void resetSurfaces() {
            sessionInvalidations.clear();
            queueRemovals.clear();
            websocketDisconnects.clear();
            mediaRevocations.clear();
            persistentBans.clear();
            lastApplied = null;
        }

        Set<Surface> surfacesHit(UUID accountId) {
            EnumSet<Surface> hit = EnumSet.noneOf(Surface.class);
            if (sessionInvalidations.contains(accountId)) {
                hit.add(Surface.SESSIONS);
            }
            if (queueRemovals.contains(accountId)) {
                hit.add(Surface.QUEUES);
            }
            if (websocketDisconnects.contains(accountId)) {
                hit.add(Surface.WEBSOCKET);
            }
            if (mediaRevocations.contains(accountId)) {
                hit.add(Surface.MEDIA);
            }
            if (persistentBans.contains(accountId)) {
                hit.add(Surface.BAN_FLAG);
            }
            return hit;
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
                            null));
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
