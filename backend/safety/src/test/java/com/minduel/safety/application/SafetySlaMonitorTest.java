package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

@DisplayName("1382 SafetySlaMonitor")
final class SafetySlaMonitorTest {
    private static final Instant T0 = Instant.parse("2026-07-28T12:00:00Z");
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
    void measuresCriticalAgeAndFiresBreachAlert() {
        // Opened 20 minutes ago — past 15m critical SLA
        cases.add(caseAt(
                Priority.CRITICAL,
                State.OPEN,
                T0.minus(Duration.ofMinutes(20)),
                T0.minus(Duration.ofMinutes(5))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertEquals(1, snapshot.criticalOpen());
        assertEquals(1, snapshot.criticalBreaches());
        assertEquals(1, alerts.criticalBreaches.size());
        assertTrue(snapshot.breachedCases().get(0).age().toMinutes() >= 20);
    }

    @Test
    void measuresOrdinaryBacklogAndBreaches() {
        cases.add(caseAt(
                Priority.LOW,
                State.TRIAGED,
                T0.minus(Duration.ofHours(80)),
                T0.minus(Duration.ofHours(1))));
        cases.add(caseAt(
                Priority.MEDIUM,
                State.IN_REVIEW,
                T0.minus(Duration.ofHours(1)),
                T0.plus(Duration.ofHours(20))));
        cases.add(caseAt(
                Priority.HIGH,
                State.OPEN,
                T0.minus(Duration.ofHours(3)),
                T0.minus(Duration.ofMinutes(1))));

        SlaSnapshot snapshot = monitor.evaluateAndAlert();
        assertEquals(0, snapshot.criticalOpen());
        assertEquals(3, snapshot.ordinaryOpen());
        assertTrue(snapshot.ordinaryBreaches() >= 2);
        assertTrue(snapshot.ordinaryBacklogAlert()); // threshold 2
        assertFalse(alerts.backlogAlerts.isEmpty());
        assertFalse(alerts.queueBreaches.isEmpty());
    }

    @Test
    void slaDurationsMatchKbTargets() {
        assertEquals(Duration.ofMinutes(15), SafetySlaMonitor.slaFor(Priority.CRITICAL));
        assertEquals(Duration.ofHours(2), SafetySlaMonitor.slaFor(Priority.HIGH));
        assertEquals(Duration.ofHours(24), SafetySlaMonitor.slaFor(Priority.MEDIUM));
        assertEquals(Duration.ofHours(72), SafetySlaMonitor.slaFor(Priority.LOW));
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
                null);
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
