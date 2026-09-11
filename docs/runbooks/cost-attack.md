# Cost attack response

Owner: Incident Commander, FinOps and Security  
Tickets: 2163  
KB: §18.3, §29, §30.6

## Trigger and safety

Trigger on budget/anomaly alerts or unexpected compute, database, Redis, egress, TURN, notification
or observability growth. Do not delete evidence or disable security/audit telemetry to reduce cost.

## Containment

1. Declare incident, identify the cost dimension and freeze unrelated scaling/configuration changes.
2. Correlate spend with request, queue, room, allocation, notification and telemetry rates.
3. Apply service-specific quotas and degradation order; disable optional analytics first.
4. Pause new matching/media work before active battles or safety controls are endangered.
5. Contact the cloud/provider commercial escalation path for billing protection when applicable.

## Validation and recovery

Verify cost slope, resource bounds, security/audit signal continuity, durable-state integrity and
normal service behavior. Restore features incrementally only after spend and traffic stabilize.

## Evidence

Record incident and provider case IDs, anomaly/budget alerts, cost by service, quota/switch changes,
integrity results, avoided/actual cost, recovery time and corrective actions.
