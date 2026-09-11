# Network DDoS response

Owner: Incident Commander and Cloud/Edge On-call  
Tickets: 2163  
KB: §18.1–18.3, §29.4–29.5

## Trigger and safety

Trigger on provider volumetric alerts, DNS failure, edge saturation or unexplained regional packet
loss. Never generate counter-traffic or run an unapproved load test. Obtain provider approval before
any controlled traffic exercise.

## Containment

1. Declare an incident, record UTC start time and assign incident commander, operations lead and
   evidence recorder.
2. Verify managed DNS, TLS termination, Cloud Armor and origin restrictions; contact the approved
   provider escalation channel from the controlled contact register.
3. Enable provider mitigation and the narrowest approved geo/ASN/IP controls. Do not expose origins.
4. If application capacity is threatened, activate switches in the configured degradation order.
5. Preserve authentication, account security, block/report, audit and active-battle integrity.

## Validation and recovery

Confirm DNS/TLS health, origin isolation, bounded backend saturation, active-battle consistency and
cost trajectory. Remove emergency rules gradually after traffic returns to baseline. Verify queue
cleanup, no unexpected awards, no data-integrity violations and normal error/latency rates.

## Evidence

Preserve provider case ID, approvals, rule changes, dashboards, traffic volume, cost, integrity
queries, recovery timestamps and retrospective actions under the incident evidence directory.
