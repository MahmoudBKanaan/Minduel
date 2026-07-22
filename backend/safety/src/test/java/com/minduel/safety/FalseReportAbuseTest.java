package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.CreateReportCommand;
import com.minduel.safety.application.CreateReportCommand.ContextType;
import com.minduel.safety.application.CreateReportUseCaseImpl;
import com.minduel.safety.application.FalseReportAbuseGuard;
import com.minduel.safety.application.FalseReportAbuseGuard.AbuseSignal;
import com.minduel.safety.application.FalseReportAbuseGuard.SignalKind;
import com.minduel.safety.application.ReportContextPort;
import com.minduel.safety.application.ReportRateLimitService;
import com.minduel.safety.application.ReportRateLimitedException;
import com.minduel.safety.application.SensitiveNoteCipher;
import com.minduel.safety.config.ReportRateLimitProperties;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1401: false-report abuse — rate limit and human-review safeguards (KB report spam / abuse
 * simulations).
 */
@DisplayName("1401 FalseReportAbuse")
final class FalseReportAbuseTest {
    private static final Instant T0 = Instant.parse("2026-07-29T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private ReportRateLimitService rateLimits;
    private FalseReportAbuseGuard abuseGuard;
    private CreateReportUseCaseImpl useCase;
    private StubContext contexts;
    private UUID reporter;
    private UUID targetParticipant;

    @BeforeEach
    void setUp() {
        // Small ordinary limit so abuse path triggers quickly in unit tests
        ReportRateLimitProperties props = new ReportRateLimitProperties(
                2,
                Duration.ofDays(1),
                2,
                Duration.ofDays(1),
                Duration.ofHours(1));
        rateLimits = new ReportRateLimitService(props, CLOCK);
        abuseGuard = new FalseReportAbuseGuard(CLOCK, 2);
        contexts = new StubContext();
        useCase = new CreateReportUseCaseImpl(
                new InMemoryReports(),
                new InMemoryPairs(),
                new InMemoryCases(),
                contexts,
                SensitiveNoteCipher.memoryXorStub(new byte[] {1, 2, 3}),
                rateLimits,
                abuseGuard,
                CLOCK);
        reporter = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UUID target = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        targetParticipant = UUID.fromString("11111111-1111-1111-1111-111111111111");
        contexts.map(targetParticipant, target);
        contexts.allowAll = true;
    }

    @Test
    void neverAutoSanctionsOnFalseReportSuspicionAlone() {
        assertFalse(abuseGuard.mayApplyAutomatedSanctionForFalseReporting());
        assertTrue(abuseGuard.requiresHumanReviewBeforeSanction());
    }

    @Test
    void rateLimitExhaustionRecordsSignalAndEventuallyOpensHumanReview() {
        submitOrdinary("create-report-abuse-001");
        submitOrdinary("create-report-abuse-002");

        assertThrows(ReportRateLimitedException.class, () -> submitOrdinary("create-report-abuse-003"));
        assertEquals(1, abuseGuard.historySnapshot().size());
        assertEquals(SignalKind.ORDINARY_RATE_LIMIT_HIT, abuseGuard.historySnapshot().get(0).kind());
        assertFalse(abuseGuard.hasOpenHumanReviewFlag(reporter));

        assertThrows(ReportRateLimitedException.class, () -> submitOrdinary("create-report-abuse-004"));
        assertTrue(abuseGuard.hasOpenHumanReviewFlag(reporter));
        assertTrue(abuseGuard.findOpenFlag(reporter).isPresent());
        assertTrue(abuseGuard.findOpenFlag(reporter).flag().signals().stream()
                .anyMatch(AbuseSignal::requiresHumanReview));
    }

    @Test
    void coordinatedTargetPatternAlwaysRequiresHumanReview() {
        AbuseSignal signal = abuseGuard.onCoordinatedTargetPattern(reporter);
        assertEquals(SignalKind.COORDINATED_TARGET_PATTERN, signal.kind());
        assertTrue(signal.requiresHumanReview());
        assertTrue(abuseGuard.hasOpenHumanReviewFlag(reporter));
        assertFalse(abuseGuard.mayApplyAutomatedSanctionForFalseReporting());
    }

    @Test
    void criticalPathRateLimitHitEscalatesHumanReviewImmediately() {
        submitCritical("create-report-crit-001");
        submitCritical("create-report-crit-002");
        assertThrows(ReportRateLimitedException.class, () -> submitCritical("create-report-crit-003"));

        List<AbuseSignal> history = abuseGuard.historySnapshot();
        assertEquals(1, history.size());
        assertEquals(SignalKind.CRITICAL_PATH_RATE_LIMIT_HIT, history.get(0).kind());
        assertTrue(history.get(0).requiresHumanReview());
        assertTrue(abuseGuard.hasOpenHumanReviewFlag(reporter));
    }

    @Test
    void humanReviewFlagDoesNotImplyAutomaticSanction() {
        abuseGuard.onCoordinatedTargetPattern(reporter);
        assertTrue(abuseGuard.hasOpenHumanReviewFlag(reporter));
        // Product invariant under review flag
        assertFalse(abuseGuard.mayApplyAutomatedSanctionForFalseReporting());
        assertTrue(abuseGuard.requiresHumanReviewBeforeSanction());
    }

    private void submitOrdinary(String idem) {
        useCase.create(
                new CreateReportCommand(
                        "SPAM",
                        ContextType.PROFILE,
                        null,
                        targetParticipant,
                        "",
                        false,
                        idem),
                actor());
    }

    private void submitCritical(String idem) {
        useCase.create(
                new CreateReportCommand(
                        "THREAT",
                        ContextType.PROFILE,
                        null,
                        targetParticipant,
                        "",
                        false,
                        idem),
                actor());
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(reporter), "test");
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
            return false;
        }
    }

    private static final class InMemoryPairs implements PairExclusionRepository {
        @Override
        public PairExclusion record(PairExclusion exclusion) {
            return exclusion;
        }

        @Override
        public Optional<PairExclusion> findById(UUID id) {
            return Optional.empty();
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
    }

    private static final class InMemoryCases implements ModerationCaseRepository {
        @Override
        public ModerationCase open(ModerationCase moderationCase) {
            return moderationCase;
        }

        @Override
        public Optional<ModerationCase> findById(UUID id) {
            return Optional.empty();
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
    }
}
