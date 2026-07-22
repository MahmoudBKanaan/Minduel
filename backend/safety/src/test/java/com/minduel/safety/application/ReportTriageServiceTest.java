package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ReportTriageService.Severity;
import com.minduel.safety.application.ReportTriageService.TriageResult;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportReason;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("1377 ReportTriageService")
final class ReportTriageServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-27T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryReports reports;
    private InMemoryCases cases;
    private ReportTriageService triage;

    @BeforeEach
    void setUp() {
        reports = new InMemoryReports();
        cases = new InMemoryCases();
        triage = new ReportTriageService(reports, cases, CLOCK);
    }

    @ParameterizedTest
    @CsvSource({
        "THREAT,CRITICAL,15",
        "SELF_HARM_RISK,CRITICAL,15",
        "ILLEGAL_ACTIVITY,CRITICAL,15",
        "HATE,HIGH,120",
        "HARASSMENT,MEDIUM,1440",
        "SPAM,LOW,4320"
    })
    void assignsSeverityAndDueTimeFromApprovedRules(String reason, String severity, long minutes) {
        assertEquals(Severity.valueOf(severity), ReportTriageService.severityFor(ReportReason.valueOf(reason)));
        assertEquals(
                Duration.ofMinutes(minutes),
                ReportTriageService.dueDuration(Severity.valueOf(severity)));
    }

    @Test
    void escalatesCriticalThreatsWithoutAudioAndOpensCase() {
        Report report = reports.submit(new Report(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                "THREAT",
                null,
                "LOW",
                "SUBMITTED",
                T0));

        TriageResult result = triage.triage(report.id());
        assertEquals(Severity.CRITICAL, result.severity());
        assertTrue(result.criticalEscalation());
        assertEquals(T0.plus(Duration.ofMinutes(15)), result.dueAt());
        assertNotNull(result.moderationCaseId());
        assertEquals("TRIAGED", reports.findById(report.id()).orElseThrow().status());
        assertEquals("CRITICAL", reports.findById(report.id()).orElseThrow().severity());
        assertFalse(triage.reliesOnUnrecordedAudio());
    }

    @Test
    void lowSeverityDoesNotOpenCase() {
        Report report = reports.submit(new Report(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                "SPAM",
                null,
                "LOW",
                "SUBMITTED",
                T0));
        TriageResult result = triage.triage(report.id());
        assertEquals(Severity.LOW, result.severity());
        assertFalse(result.criticalEscalation());
        assertEquals(null, result.moderationCaseId());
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
    }
}
