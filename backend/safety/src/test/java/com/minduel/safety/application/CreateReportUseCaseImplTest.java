package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1376 CreateReportUseCase")
final class CreateReportUseCaseImplTest {
    private static final Instant T0 = Instant.parse("2026-07-27T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryReports reports;
    private InMemoryPairs pairs;
    private InMemoryCases cases;
    private StubContext contexts;
    private CreateReportUseCaseImpl useCase;
    private UUID reporter;
    private UUID target;
    private UUID targetParticipant;

    @BeforeEach
    void setUp() {
        reports = new InMemoryReports();
        pairs = new InMemoryPairs();
        cases = new InMemoryCases();
        contexts = new StubContext();
        useCase = new CreateReportUseCaseImpl(
                reports,
                pairs,
                cases,
                contexts,
                SensitiveNoteCipher.memoryXorStub(new byte[] {7, 3, 1}),
                CLOCK);
        reporter = UUID.randomUUID();
        target = UUID.randomUUID();
        targetParticipant = UUID.randomUUID();
        contexts.map(targetParticipant, target);
        contexts.allowAll = true;
    }

    @Test
    void createsReportWithEncryptedNote() {
        CreateReportResult result = useCase.create(
                new CreateReportCommand(
                        "HARASSMENT",
                        CreateReportCommand.ContextType.PROFILE,
                        null,
                        targetParticipant,
                        "please review",
                        false,
                        "create-report-key-01"),
                actor(reporter));

        assertEquals(CreateReportResult.Status.SUBMITTED, result.status());
        assertNull(result.blockId());
        Report stored = reports.findById(result.reportId()).orElseThrow();
        assertEquals(reporter, stored.reporterAccountId());
        assertEquals(target, stored.targetAccountId());
        assertNotNull(stored.noteCiphertext());
        assertTrue(stored.noteCiphertext().length > 0);
        // Ciphertext is not raw UTF-8 of the note
        assertTrue(new String(stored.noteCiphertext()).indexOf("please") < 0
                || stored.noteCiphertext()[0] != (byte) 'p');
    }

    @Test
    void createsReportAndBlockAtomically() {
        CreateReportResult result = useCase.create(
                new CreateReportCommand(
                        "SPAM",
                        CreateReportCommand.ContextType.PROFILE,
                        null,
                        targetParticipant,
                        "",
                        true,
                        "create-report-key-02"),
                actor(reporter));

        assertNotNull(result.blockId());
        assertEquals(1, pairs.all().size());
        assertEquals(1, cases.opened().size());
        assertEquals(result.blockId(), pairs.all().get(0).id());
    }

    @Test
    void rejectsUnauthorisedBattleContextAndUnknownReason() {
        contexts.allowAll = false;
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.create(
                        new CreateReportCommand(
                                "HARASSMENT",
                                CreateReportCommand.ContextType.BATTLE,
                                UUID.randomUUID(),
                                targetParticipant,
                                "",
                                false,
                                "create-report-key-03"),
                        actor(reporter)));
        contexts.allowAll = true;
        assertThrows(
                IllegalArgumentException.class,
                () -> useCase.create(
                        new CreateReportCommand(
                                "ABUSE",
                                CreateReportCommand.ContextType.PROFILE,
                                null,
                                targetParticipant,
                                "",
                                false,
                                "create-report-key-04"),
                        actor(reporter)));
    }

    @Test
    void requiresAuthenticatedReporter() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.create(
                        new CreateReportCommand(
                                "HARASSMENT",
                                CreateReportCommand.ContextType.PROFILE,
                                null,
                                targetParticipant,
                                "",
                                false,
                                "create-report-key-05"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(
                UUID.randomUUID(), Optional.of(accountId), Optional.of(UUID.randomUUID()), "test");
    }

    private static final class StubContext implements ReportContextPort {
        private final Map<UUID, UUID> targets = new ConcurrentHashMap<>();
        boolean allowAll;

        void map(UUID participantId, UUID accountId) {
            targets.put(participantId, accountId);
        }

        @Override
        public Optional<UUID> resolveTargetAccountId(UUID targetParticipantId) {
            return Optional.ofNullable(targets.get(targetParticipantId));
        }

        @Override
        public boolean canReportInBattle(UUID reporterAccountId, UUID battleId, UUID targetAccountId) {
            return allowAll;
        }

        @Override
        public boolean canReportInHistory(UUID reporterAccountId, UUID battleId, UUID targetAccountId) {
            return allowAll;
        }

        @Override
        public boolean canReportProfile(UUID reporterAccountId, UUID targetAccountId) {
            return allowAll;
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
            Report current = byId.get(reportId);
            if (current == null || !current.status().equals(expectedStatus)) {
                return false;
            }
            byId.put(
                    reportId,
                    new Report(
                            current.id(),
                            current.reporterAccountId(),
                            current.targetAccountId(),
                            current.battleId(),
                            current.reasonCode(),
                            current.noteCiphertext(),
                            severity,
                            nextStatus,
                            current.createdAt()));
            return true;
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
            return byId.values().stream()
                    .filter(c -> c.primaryReportId().equals(primaryReportId))
                    .findFirst();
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

        List<ModerationCase> opened() {
            return List.copyOf(byId.values());
        }
    }
}
