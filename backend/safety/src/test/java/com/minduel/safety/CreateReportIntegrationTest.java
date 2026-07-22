package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.CreateReportCommand;
import com.minduel.safety.application.CreateReportCommand.ContextType;
import com.minduel.safety.application.CreateReportResult;
import com.minduel.safety.application.CreateReportUseCaseImpl;
import com.minduel.safety.application.ObjectForbiddenException;
import com.minduel.safety.application.ReportContextPort;
import com.minduel.safety.application.SensitiveNoteCipher;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1394: create-report integration — during battle, after leave, after completion, invalid
 * context, optional block and duplicate idempotency.
 */
@DisplayName("1394 CreateReportIntegration")
final class CreateReportIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-28T16:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryReports reports;
    private InMemoryPairs pairs;
    private InMemoryCases cases;
    private BattleAwareContext contexts;
    private CreateReportUseCaseImpl useCase;

    private UUID reporterAccount;
    private UUID targetAccount;
    private UUID reporterParticipant;
    private UUID targetParticipant;
    private UUID battleId;

    @BeforeEach
    void setUp() {
        reports = new InMemoryReports();
        pairs = new InMemoryPairs();
        cases = new InMemoryCases();
        contexts = new BattleAwareContext();
        useCase = new CreateReportUseCaseImpl(
                reports,
                pairs,
                cases,
                contexts,
                SensitiveNoteCipher.memoryXorStub(new byte[] {3, 5, 7}),
                CLOCK);

        reporterAccount = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        targetAccount = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        reporterParticipant = UUID.fromString("11111111-1111-1111-1111-111111111111");
        targetParticipant = UUID.fromString("22222222-2222-2222-2222-222222222222");
        battleId = UUID.fromString("33333333-3333-3333-3333-333333333333");

        contexts.mapParticipant(targetParticipant, targetAccount);
        contexts.mapParticipant(reporterParticipant, reporterAccount);
        contexts.registerBattle(battleId, reporterAccount, targetAccount, BattlePhase.ACTIVE);
    }

    @Test
    void duringBattleReportIsAccepted() {
        contexts.setPhase(battleId, BattlePhase.ACTIVE);
        CreateReportResult result = useCase.create(
                battleCommand("HARASSMENT", "create-report-int-battle01"), actor());
        assertEquals(CreateReportResult.Status.SUBMITTED, result.status());
        assertEquals(battleId, reports.findById(result.reportId()).orElseThrow().battleId());
        assertEquals("HARASSMENT", reports.findById(result.reportId()).orElseThrow().reasonCode());
    }

    @Test
    void afterLeaveReportIsAcceptedViaHistoryContext() {
        contexts.setPhase(battleId, BattlePhase.LEFT);
        CreateReportResult result = useCase.create(
                new CreateReportCommand(
                        "SPAM",
                        ContextType.HISTORY,
                        battleId,
                        targetParticipant,
                        "left battle",
                        false,
                        "create-report-int-leave001"),
                actor());
        assertEquals(CreateReportResult.Status.SUBMITTED, result.status());
        assertTrue(contexts.historyChecks > 0);
    }

    @Test
    void afterCompletionReportIsAcceptedViaHistoryContext() {
        contexts.setPhase(battleId, BattlePhase.COMPLETED);
        CreateReportResult result = useCase.create(
                new CreateReportCommand(
                        "OTHER",
                        ContextType.HISTORY,
                        battleId,
                        targetParticipant,
                        "after result",
                        false,
                        "create-report-int-done0001"),
                actor());
        assertEquals(CreateReportResult.Status.SUBMITTED, result.status());
        assertEquals(battleId, reports.findById(result.reportId()).orElseThrow().battleId());
    }

    @Test
    void invalidContextIsForbidden() {
        // Battle context without membership
        contexts.clearBattle(battleId);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.create(battleCommand("HATE", "create-report-int-invalid1"), actor()));

        // PROFILE always allowed in stub except when target unknown
        contexts.unmap(targetParticipant);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.create(
                        new CreateReportCommand(
                                "THREAT",
                                ContextType.PROFILE,
                                null,
                                targetParticipant,
                                "",
                                false,
                                "create-report-int-invalid2"),
                        actor()));
    }

    @Test
    void optionalBlockCreatesCaseAndPairExclusion() {
        contexts.mapParticipant(targetParticipant, targetAccount);
        contexts.registerBattle(battleId, reporterAccount, targetAccount, BattlePhase.ACTIVE);
        CreateReportResult result = useCase.create(
                new CreateReportCommand(
                        "IMPERSONATION",
                        ContextType.BATTLE,
                        battleId,
                        targetParticipant,
                        "block them",
                        true,
                        "create-report-int-block001"),
                actor());
        assertNotNull(result.blockId());
        assertEquals(1, pairs.all().size());
        assertEquals(1, cases.all().size());
        assertTrue(pairs.all().get(0).active());
    }

    @Test
    void withoutBlockDoesNotCreatePairExclusion() {
        CreateReportResult result = useCase.create(
                battleCommand("ILLEGAL_ACTIVITY", "create-report-int-noblock1"), actor());
        assertNull(result.blockId());
        assertTrue(pairs.all().isEmpty());
    }

    @Test
    void duplicateIdempotencyKeyReturnsSameReport() {
        CreateReportResult first =
                useCase.create(battleCommand("SELF_HARM_RISK", "create-report-int-dup00001"), actor());
        CreateReportResult second =
                useCase.create(battleCommand("SELF_HARM_RISK", "create-report-int-dup00001"), actor());
        assertEquals(first.reportId(), second.reportId());
        assertEquals(1, reports.size());
    }

    private CreateReportCommand battleCommand(String reason, String idem) {
        return new CreateReportCommand(
                reason, ContextType.BATTLE, battleId, targetParticipant, "", false, idem);
    }

    private ActorContext actor() {
        return new ActorContext(
                UUID.randomUUID(),
                Optional.of(reporterAccount),
                Optional.of(reporterParticipant),
                "test");
    }

    private enum BattlePhase {
        ACTIVE,
        LEFT,
        COMPLETED
    }

    private static final class BattleAwareContext implements ReportContextPort {
        private final Map<UUID, UUID> participants = new ConcurrentHashMap<>();
        private final Map<UUID, Set<UUID>> battleAccounts = new ConcurrentHashMap<>();
        private final Map<UUID, BattlePhase> phases = new ConcurrentHashMap<>();
        int historyChecks;

        void mapParticipant(UUID participantId, UUID accountId) {
            participants.put(participantId, accountId);
        }

        void unmap(UUID participantId) {
            participants.remove(participantId);
        }

        void registerBattle(UUID battleId, UUID a, UUID b, BattlePhase phase) {
            battleAccounts.put(battleId, new HashSet<>(List.of(a, b)));
            phases.put(battleId, phase);
        }

        void setPhase(UUID battleId, BattlePhase phase) {
            phases.put(battleId, phase);
        }

        void clearBattle(UUID battleId) {
            battleAccounts.remove(battleId);
            phases.remove(battleId);
        }

        @Override
        public Optional<UUID> resolveTargetAccountId(UUID targetParticipantId) {
            return Optional.ofNullable(participants.get(targetParticipantId));
        }

        @Override
        public boolean canReportInBattle(UUID reporterAccountId, UUID battleId, UUID targetAccountId) {
            Set<UUID> accounts = battleAccounts.get(battleId);
            if (accounts == null) {
                return false;
            }
            BattlePhase phase = phases.getOrDefault(battleId, BattlePhase.ACTIVE);
            // Live battle only
            return phase == BattlePhase.ACTIVE
                    && accounts.contains(reporterAccountId)
                    && accounts.contains(targetAccountId);
        }

        @Override
        public boolean canReportInHistory(UUID reporterAccountId, UUID battleId, UUID targetAccountId) {
            historyChecks++;
            Set<UUID> accounts = battleAccounts.get(battleId);
            if (accounts == null) {
                return false;
            }
            BattlePhase phase = phases.getOrDefault(battleId, BattlePhase.ACTIVE);
            return (phase == BattlePhase.LEFT || phase == BattlePhase.COMPLETED)
                    && accounts.contains(reporterAccountId)
                    && accounts.contains(targetAccountId);
        }

        @Override
        public boolean canReportProfile(UUID reporterAccountId, UUID targetAccountId) {
            return !reporterAccountId.equals(targetAccountId);
        }
    }

    private static final class InMemoryReports implements ReportRepository {
        private final Map<UUID, Report> byId = new ConcurrentHashMap<>();

        @Override
        public Report submit(Report report) {
            byId.put(report.id(), report);
            return report;
        }

        @Override
        public Optional<Report> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<Report> findTargetReports(UUID targetAccountId) {
            return List.of();
        }

        @Override
        public List<Report> findModerationQueue(String status, String severity) {
            return List.of();
        }

        @Override
        public boolean transition(UUID reportId, String expectedStatus, String nextStatus, String severity) {
            return false;
        }

        int size() {
            return byId.size();
        }
    }

    private static final class InMemoryPairs implements PairExclusionRepository {
        private final List<PairExclusion> all = new ArrayList<>();

        @Override
        public PairExclusion record(PairExclusion exclusion) {
            all.add(exclusion);
            return exclusion;
        }

        @Override
        public Optional<PairExclusion> findById(UUID id) {
            return all.stream().filter(p -> p.id().equals(id)).findFirst();
        }

        @Override
        public Optional<PairExclusion> findActivePair(UUID accountLow, UUID accountHigh) {
            return Optional.empty();
        }

        @Override
        public List<PairExclusion> findActiveForAccount(UUID accountId, Instant at) {
            return List.of();
        }

        @Override
        public List<PairExclusion> findSourceCaseExclusions(UUID sourceCaseId) {
            return List.of();
        }

        @Override
        public boolean deactivate(UUID id, Instant expectedCreatedAt) {
            return false;
        }

        List<PairExclusion> all() {
            return List.copyOf(all);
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
            return false;
        }

        List<ModerationCase> all() {
            return List.copyOf(byId.values());
        }
    }
}
