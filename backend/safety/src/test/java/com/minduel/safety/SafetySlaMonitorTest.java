package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.SafetyOperationalAlertPort;
import com.minduel.safety.application.SafetySlaMonitor;
import com.minduel.safety.application.SafetySlaMonitor.CaseAge;
import com.minduel.safety.application.SafetySlaMonitor.SlaSnapshot;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.Priority;
import com.minduel.safety.domain.ModerationCase.State;
import com.minduel.safety.domain.ModerationCaseRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1400: Safety SLA monitor — due times and operational alerts (KB §15.6–§15.7 / NFR-031).
 */
@DisplayName("1400 SafetySlaMonitor")
final class SafetySlaMonitorTest {
    private static final Instant T0 = Instant.parse("2026-07-29T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryCases cases;
    private RecordingAlerts alerts;
    private SafetySlaMonitor monitor;

    @BeforeEach
    void setUp() {
        cases = new InMemoryCases();
        alerts = new RecordingAlerts();
        monitor = new SafetySlaMonitor(cases, alerts, CLOCK, 2);
    }

    @Test
    void dueTimeBreachFiresCriticalAlertEvenWhenAgeWithinSla() {
        // Opened 5 minutes ago (within 15m age SLA) but dueAt already passed
        cases.add(caseAt(
                Priority.CRITICAL,
                State.OPEN,
                T0.minus(Duration.ofMinutes(5)),
                T0.minus(Duration.ofMinutes(1))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertEquals(1, snapshot.criticalOpen());
        assertEquals(1, snapshot.criticalBreaches());
        assertEquals(1, alerts.criticalBreaches.size());
        CaseAge age = snapshot.breachedCases().get(0);
        assertEquals(Priority.CRITICAL, age.priority());
        assertTrue(age.breached());
        assertEquals(SafetySlaMonitor.CRITICAL_SLA, age.sla());
    }

    @Test
    void ageBreachFiresWhenDueAtStillInFuture() {
        cases.add(caseAt(
                Priority.CRITICAL,
                State.IN_REVIEW,
                T0.minus(Duration.ofMinutes(20)),
                T0.plus(Duration.ofMinutes(10))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertEquals(1, snapshot.criticalBreaches());
        assertTrue(snapshot.breachedCases().get(0).age().toMinutes() >= 20);
        assertEquals(1, alerts.criticalBreaches.size());
    }

    @Test
    void ordinaryDueAndAgeBreachesRaiseQueueAlerts() {
        cases.add(caseAt(
                Priority.HIGH,
                State.TRIAGED,
                T0.minus(Duration.ofHours(3)),
                T0.minus(Duration.ofMinutes(5))));
        cases.add(caseAt(
                Priority.MEDIUM,
                State.OPEN,
                T0.minus(Duration.ofHours(30)),
                T0.plus(Duration.ofHours(1))));
        cases.add(caseAt(
                Priority.LOW,
                State.IN_REVIEW,
                T0.minus(Duration.ofHours(1)),
                T0.plus(Duration.ofHours(48))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertEquals(0, snapshot.criticalOpen());
        assertEquals(3, snapshot.ordinaryOpen());
        assertEquals(2, snapshot.ordinaryBreaches());
        assertTrue(alerts.queueBreaches.size() >= 2);
        assertTrue(alerts.queueBreaches.stream().anyMatch(s -> s.startsWith("HIGH:")));
        assertTrue(alerts.queueBreaches.stream().anyMatch(s -> s.startsWith("MEDIUM:")));
    }

    @Test
    void ordinaryBacklogThresholdTriggersStaffingAlert() {
        cases.add(caseAt(Priority.LOW, State.OPEN, T0.minus(Duration.ofHours(1)), T0.plus(Duration.ofDays(2))));
        cases.add(caseAt(
                Priority.MEDIUM, State.TRIAGED, T0.minus(Duration.ofHours(2)), T0.plus(Duration.ofHours(10))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertTrue(snapshot.ordinaryBacklogAlert());
        assertEquals(2, snapshot.ordinaryOpen());
        assertFalse(alerts.backlogAlerts.isEmpty());
        assertTrue(alerts.backlogAlerts.get(0).contains("2/2"));
    }

    @Test
    void closedCasesAreExcludedFromDueAndAlertEvaluation() {
        cases.add(caseAt(
                Priority.CRITICAL,
                State.CLOSED,
                T0.minus(Duration.ofHours(1)),
                T0.minus(Duration.ofMinutes(30))));
        cases.add(caseAt(
                Priority.HIGH,
                State.CLOSED,
                T0.minus(Duration.ofHours(10)),
                T0.minus(Duration.ofHours(5))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertEquals(0, snapshot.totalOpen());
        assertEquals(0, snapshot.criticalBreaches());
        assertEquals(0, snapshot.ordinaryBreaches());
        assertTrue(alerts.criticalBreaches.isEmpty());
        assertTrue(alerts.queueBreaches.isEmpty());
        assertTrue(alerts.backlogAlerts.isEmpty());
    }

    @Test
    void healthyOpenCasesProduceNoBreachAlerts() {
        cases.add(caseAt(
                Priority.CRITICAL,
                State.OPEN,
                T0.minus(Duration.ofMinutes(5)),
                T0.plus(Duration.ofMinutes(10))));
        cases.add(caseAt(
                Priority.HIGH,
                State.IN_REVIEW,
                T0.minus(Duration.ofMinutes(30)),
                T0.plus(Duration.ofHours(1))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertEquals(1, snapshot.criticalOpen());
        assertEquals(1, snapshot.ordinaryOpen());
        assertEquals(0, snapshot.criticalBreaches());
        assertEquals(0, snapshot.ordinaryBreaches());
        assertTrue(snapshot.breachedCases().isEmpty());
        assertTrue(alerts.criticalBreaches.isEmpty());
        assertTrue(alerts.queueBreaches.isEmpty());
        // ordinary open = 1 < threshold 2
        assertFalse(snapshot.ordinaryBacklogAlert());
    }

    @Test
    void slaDueDurationsMatchKbTargets() {
        assertEquals(Duration.ofMinutes(15), SafetySlaMonitor.slaFor(Priority.CRITICAL));
        assertEquals(Duration.ofHours(2), SafetySlaMonitor.slaFor(Priority.HIGH));
        assertEquals(Duration.ofHours(24), SafetySlaMonitor.slaFor(Priority.MEDIUM));
        assertEquals(Duration.ofHours(72), SafetySlaMonitor.slaFor(Priority.LOW));
        assertEquals(SafetySlaMonitor.CRITICAL_SLA, SafetySlaMonitor.slaFor(Priority.CRITICAL));
    }

    private static ModerationCase caseAt(
            Priority priority, State state, Instant openedAt, Instant dueAt) {
        return new ModerationCase(
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                state.name(),
                priority.name(),
                0L,
                openedAt,
                dueAt,
                state == State.CLOSED ? T0 : null);
    }

    private static final class RecordingAlerts implements SafetyOperationalAlertPort {
        final List<UUID> criticalBreaches = new CopyOnWriteArrayList<>();
        final List<String> backlogAlerts = new CopyOnWriteArrayList<>();
        final List<String> queueBreaches = new CopyOnWriteArrayList<>();

        @Override
        public void alertCriticalCaseBreach(UUID caseId, Duration age, Duration sla) {
            criticalBreaches.add(caseId);
        }

        @Override
        public void alertOrdinaryBacklogBreach(int openCount, int threshold) {
            backlogAlerts.add(openCount + "/" + threshold);
        }

        @Override
        public void alertQueueSlaBreach(String priority, int breachedCount) {
            queueBreaches.add(priority + ":" + breachedCount);
        }
    }

    private static final class InMemoryCases implements ModerationCaseRepository {
        private final List<ModerationCase> all = new ArrayList<>();

        void add(ModerationCase moderationCase) {
            all.add(moderationCase);
        }

        @Override
        public ModerationCase open(ModerationCase moderationCase) {
            all.add(moderationCase);
            return moderationCase;
        }

        @Override
        public Optional<ModerationCase> findById(UUID id) {
            return all.stream().filter(c -> c.id().equals(id)).findFirst();
        }

        @Override
        public Optional<ModerationCase> findByPrimaryReportId(UUID primaryReportId) {
            return Optional.empty();
        }

        @Override
        public List<ModerationCase> findQueue(String state, String priority) {
            return all.stream()
                    .filter(c -> c.state().equals(state) && c.priority().equals(priority))
                    .toList();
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
