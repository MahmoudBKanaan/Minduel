# Queue abuse response

Owner: Matchmaking On-call and Trust & Safety  
Tickets: 2163  
KB: §11.5–11.7, §16, §18

## Trigger and safety

Trigger on join/cancel churn, partition/global cap pressure, candidate-query saturation, repeated
reservation expiry or suspected automation/collusion. Never relax hard filters or reveal thresholds.

## Containment

1. Declare incident and retain partition, join/cancel, reservation and worker saturation metrics.
2. Enforce one active entry per account, cooldowns, global/partition caps and bounded candidate top-k.
3. Restrict abusive accounts/devices using approved safety policy.
4. Activate `RANDOM_MATCHING`, then `COMPETITION_QUEUES`, then `NEW_BATTLES` if necessary.
5. Allow active battles to continue; release affected reservations atomically and preserve audit.

## Validation and recovery

Verify one-entry-per-account, no double pairing, expired membership cleanup, reservation consistency
and unchanged active battles. Restore queues one mode/partition at a time after the quiet period.

## Evidence

Record incident ID, affected partitions, switch audit records, rejected/admitted counts, integrity
queries, cleanup outcome, recovery time and follow-up controls.
