package com.minduel.safety.application;

import java.time.Duration;
import java.util.UUID;

/** Operational alerts for Trust & Safety SLA breaches (KB §15.7 dashboards / staffing). */
public interface SafetyOperationalAlertPort {
    void alertCriticalCaseBreach(UUID caseId, Duration age, Duration sla);

    void alertOrdinaryBacklogBreach(int openCount, int threshold);

    void alertQueueSlaBreach(String priority, int breachedCount);
}
