package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.api.SafetyApiExceptionHandler;
import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.CreateReportCommand;
import com.minduel.safety.application.CreateReportCommand.ContextType;
import com.minduel.safety.application.CreateReportUseCaseImpl;
import com.minduel.safety.application.FalseReportAbuseGuard;
import com.minduel.safety.application.ReportContextPort;
import com.minduel.safety.application.ReportRateLimitService;
import com.minduel.safety.application.ReportRateLimitService.Acquisition;
import com.minduel.safety.application.ReportRateLimitService.Path;
import com.minduel.safety.application.ReportRateLimitedException;
import com.minduel.safety.application.SensitiveNoteCipher;
import com.minduel.safety.config.ReportRateLimitProperties;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportReason;
import com.minduel.safety.domain.ReportRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * Ticket 1402: report rate limit 10/day ordinary path; separately protected critical-threat path;
 * never publish exact thresholds in user-facing text (KB anti-abuse / FR-054).
 */
@DisplayName("1402 ReportRateLimitConfig")
final class ReportRateLimitConfigTest {
    private static final Instant T0 = Instant.parse("2026-07-29T15:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private ReportRateLimitService rateLimits;
    private CreateReportUseCaseImpl useCase;
    private StubContext contexts;
    private UUID reporter;
    private UUID targetParticipant;

    @BeforeEach
    void setUp() {
        rateLimits = new ReportRateLimitService(ReportRateLimitProperties.productionDefaults(), CLOCK);
        contexts = new StubContext();
        useCase = new CreateReportUseCaseImpl(
                new InMemoryReports(),
                new InMemoryPairs(),
                new InMemoryCases(),
                contexts,
                SensitiveNoteCipher.memoryXorStub(new byte[] {4, 5, 6}),
                rateLimits,
                new FalseReportAbuseGuard(CLOCK),
                CLOCK);
        reporter = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UUID target = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        targetParticipant = UUID.fromString("22222222-2222-2222-2222-222222222222");
        contexts.map(targetParticipant, target);
        contexts.allowAll = true;
    }

    @Test
    void productionDefaultsAreTenPerDayOrdinaryAndSeparateCriticalPath() {
        ReportRateLimitProperties props = ReportRateLimitProperties.productionDefaults();
        assertEquals(10, props.ordinaryLimitPerWindow());
        assertEquals(Duration.ofDays(1), props.ordinaryWindow());
        assertEquals(10, props.criticalThreatLimitPerWindow());
        assertEquals(Duration.ofDays(1), props.criticalThreatWindow());
        assertNotEquals(Path.ORDINARY, rateLimits.pathFor(ReportReason.THREAT));
        assertEquals(Path.CRITICAL_THREAT, rateLimits.pathFor(ReportReason.THREAT));
        assertEquals(Path.CRITICAL_THREAT, rateLimits.pathFor(ReportReason.SELF_HARM_RISK));
        assertEquals(Path.CRITICAL_THREAT, rateLimits.pathFor(ReportReason.ILLEGAL_ACTIVITY));
        assertEquals(Path.ORDINARY, rateLimits.pathFor(ReportReason.SPAM));
        assertEquals(Path.ORDINARY, rateLimits.pathFor(ReportReason.HARASSMENT));
    }

    @Test
    void ordinaryPathAllowsTenThenRejectsEleventh() {
        for (int i = 0; i < 10; i++) {
            Acquisition a = rateLimits.tryAcquire(reporter, ReportReason.SPAM);
            assertTrue(a.allowed(), "attempt " + (i + 1));
            assertEquals(Path.ORDINARY, a.path());
        }
        Acquisition denied = rateLimits.tryAcquire(reporter, ReportReason.SPAM);
        assertFalse(denied.allowed());
        assertEquals(10, denied.usedInWindow());
        assertTrue(denied.coarseCooldownEndsAt().isPresent());
        assertThrows(
                ReportRateLimitedException.class,
                () -> rateLimits.requireAllowedAndRecord(reporter, ReportReason.OTHER));
    }

    @Test
    void criticalThreatPathIsIndependentOfOrdinaryQuota() {
        for (int i = 0; i < 10; i++) {
            assertTrue(rateLimits.tryAcquire(reporter, ReportReason.HARASSMENT).allowed());
        }
        assertFalse(rateLimits.tryAcquire(reporter, ReportReason.SPAM).allowed());

        // Critical path still available
        Acquisition critical = rateLimits.tryAcquire(reporter, ReportReason.THREAT);
        assertTrue(critical.allowed());
        assertEquals(Path.CRITICAL_THREAT, critical.path());
        assertEquals(1, rateLimits.usedInWindow(reporter, Path.CRITICAL_THREAT));
        assertEquals(10, rateLimits.usedInWindow(reporter, Path.ORDINARY));
    }

    @Test
    void criticalThreatPathHasItsOwnLimit() {
        for (int i = 0; i < 10; i++) {
            assertTrue(rateLimits
                    .tryAcquire(reporter, ReportReason.ILLEGAL_ACTIVITY)
                    .allowed());
        }
        assertFalse(rateLimits.tryAcquire(reporter, ReportReason.SELF_HARM_RISK).allowed());
        // Ordinary path still usable
        assertTrue(rateLimits.tryAcquire(reporter, ReportReason.OTHER).allowed());
    }

    @Test
    void createReportUseCaseEnforcesOrdinaryLimit() {
        for (int i = 0; i < 10; i++) {
            useCase.create(ordinaryCommand("create-report-rl-" + String.format("%02d", i)), actor());
        }
        assertThrows(
                ReportRateLimitedException.class,
                () -> useCase.create(ordinaryCommand("create-report-rl-10"), actor()));
    }

    @Test
    void userFacingMessageNeverPublishesExactThresholds() {
        String message = ReportRateLimitService.SAFE_USER_FACING_MESSAGE;
        assertTrue(ReportRateLimitService.isSafeUserFacingText(message));
        assertFalse(message.toLowerCase(Locale.ROOT).contains("10/day"));
        assertFalse(message.toLowerCase(Locale.ROOT).contains("10 per"));
        assertFalse(message.matches("(?i).*\\b10\\b.*day.*"));
        assertFalse(message.toLowerCase(Locale.ROOT).contains("remaining"));

        assertFalse(ReportRateLimitService.isSafeUserFacingText("Limit is 10/day"));
        assertFalse(ReportRateLimitService.isSafeUserFacingText("You have 10 reports left"));
        assertFalse(ReportRateLimitService.isSafeUserFacingText("Max 10 reports per day"));
    }

    @Test
    void apiProblemDetailOmitsThresholds() {
        SafetyApiExceptionHandler handler = new SafetyApiExceptionHandler();
        ResponseEntity<Map<String, Object>> response = handler.rateLimited();
        assertEquals(429, response.getStatusCode().value());
        Map<String, Object> body = response.getBody();
        assertEquals(ReportRateLimitService.SAFE_ERROR_CODE, body.get("code"));
        String detail = String.valueOf(body.get("detail"));
        assertTrue(ReportRateLimitService.isSafeUserFacingText(detail));
        assertFalse(detail.contains("10"));
        assertFalse(detail.toLowerCase(Locale.ROOT).contains("threshold"));
    }

    @Test
    void rateLimitedExceptionMessageIsSafe() {
        ReportRateLimitedException ex = new ReportRateLimitedException();
        assertEquals(ReportRateLimitService.SAFE_USER_FACING_MESSAGE, ex.getMessage());
        assertTrue(ReportRateLimitService.isSafeUserFacingText(ex.getMessage()));
    }

    private CreateReportCommand ordinaryCommand(String idem) {
        return new CreateReportCommand("SPAM", ContextType.PROFILE, null, targetParticipant, "", false, idem);
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(reporter), Optional.of(UUID.randomUUID()), "test");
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
