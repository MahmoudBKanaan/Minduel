package com.minduel.safety.application;

import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.Priority;
import com.minduel.safety.domain.ModerationCase.State;
import com.minduel.safety.domain.ModerationCaseRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Measures Trust & Safety SLA health (KB §15.6–§15.7).
 *
 * <p>Tracks critical case age, ordinary backlog size and due-time breaches; triggers operational
 * alerts via {@link SafetyOperationalAlertPort}.
 */
@Service
public final class SafetySlaMonitor {
    /** Critical review target from KB §15.6. */
    public static final Duration CRITICAL_SLA = Duration.ofMinutes(15);
    /** High severity containment-style target. */
    public static final Duration HIGH_SLA = Duration.ofHours(2);
    /** Medium harassment target. */
    public static final Duration MEDIUM_SLA = Duration.ofHours(24);
    /** Low ordinary conduct target. */
    public static final Duration LOW_SLA = Duration.ofHours(72);

    public static final int DEFAULT_ORDINARY_BACKLOG_ALERT_THRESHOLD = 50;

    private static final Set<State> OPEN_STATES =
            EnumSet.of(State.OPEN, State.TRIAGED, State.IN_REVIEW, State.ACTIONED, State.APPEALED);

    public record CaseAge(UUID caseId, Priority priority, Duration age, Duration sla, boolean breached) {}

    public record SlaSnapshot(
            int criticalOpen,
            int ordinaryOpen,
            int criticalBreaches,
            int ordinaryBreaches,
            int totalOpen,
            List<CaseAge> breachedCases,
            boolean ordinaryBacklogAlert) {
        public SlaSnapshot {
            breachedCases = List.copyOf(breachedCases);
        }
    }

    private final ModerationCaseRepository cases;
    private final SafetyOperationalAlertPort alerts;
    private final Clock clock;
    private final int ordinaryBacklogThreshold;

    @org.springframework.beans.factory.annotation.Autowired
    public SafetySlaMonitor(ModerationCaseRepository cases, SafetyOperationalAlertPort alerts, Clock clock) {
        this(cases, alerts, clock, DEFAULT_ORDINARY_BACKLOG_ALERT_THRESHOLD);
    }

    public SafetySlaMonitor(
            ModerationCaseRepository cases,
            SafetyOperationalAlertPort alerts,
            Clock clock,
            int ordinaryBacklogThreshold) {
        this.cases = Objects.requireNonNull(cases, "cases");
        this.alerts = Objects.requireNonNull(alerts, "alerts");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (ordinaryBacklogThreshold < 1) {
            throw new IllegalArgumentException("ordinaryBacklogThreshold must be >= 1");
        }
        this.ordinaryBacklogThreshold = ordinaryBacklogThreshold;
    }

    /** Evaluates open queues, records breaches and fires operational alerts. */
    public SlaSnapshot evaluateAndAlert() {
        Instant now = clock.instant();
        List<ModerationCase> open = loadOpenCases();

        int criticalOpen = 0;
        int ordinaryOpen = 0;
        int criticalBreaches = 0;
        int ordinaryBreaches = 0;
        List<CaseAge> breached = new ArrayList<>();

        for (ModerationCase moderationCase : open) {
            Priority priority = moderationCase.priorityEnum();
            Duration age = Duration.between(moderationCase.openedAt(), now);
            if (age.isNegative()) {
                age = Duration.ZERO;
            }
            Duration sla = slaFor(priority);
            boolean dueBreached = moderationCase.dueAt() != null && now.isAfter(moderationCase.dueAt());
            boolean ageBreached = age.compareTo(sla) > 0;
            boolean isBreach = dueBreached || ageBreached;

            if (priority == Priority.CRITICAL) {
                criticalOpen++;
                if (isBreach) {
                    criticalBreaches++;
                    breached.add(new CaseAge(moderationCase.id(), priority, age, sla, true));
                    alerts.alertCriticalCaseBreach(moderationCase.id(), age, sla);
                }
            } else {
                ordinaryOpen++;
                if (isBreach) {
                    ordinaryBreaches++;
                    breached.add(new CaseAge(moderationCase.id(), priority, age, sla, true));
                    alerts.alertQueueSlaBreach(priority.name(), 1);
                }
            }
        }

        boolean backlogAlert = ordinaryOpen >= ordinaryBacklogThreshold;
        if (backlogAlert) {
            alerts.alertOrdinaryBacklogBreach(ordinaryOpen, ordinaryBacklogThreshold);
        }

        return new SlaSnapshot(
                criticalOpen,
                ordinaryOpen,
                criticalBreaches,
                ordinaryBreaches,
                open.size(),
                List.copyOf(breached),
                backlogAlert);
    }

    public static Duration slaFor(Priority priority) {
        Objects.requireNonNull(priority, "priority");
        return switch (priority) {
            case CRITICAL -> CRITICAL_SLA;
            case HIGH -> HIGH_SLA;
            case MEDIUM -> MEDIUM_SLA;
            case LOW -> LOW_SLA;
        };
    }

    private List<ModerationCase> loadOpenCases() {
        List<ModerationCase> open = new ArrayList<>();
        for (Priority priority : Priority.values()) {
            for (State state : OPEN_STATES) {
                open.addAll(cases.findQueue(state.name(), priority.name()));
            }
        }
        return open;
    }
}
