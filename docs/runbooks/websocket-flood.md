# WebSocket flood response

Owner: Realtime On-call  
Tickets: 2163  
KB: §18.1–18.3, §22.3–22.5, §29

## Trigger and safety

Trigger on upgrade floods, connection-cap rejection, command-rate violations, oversized frames,
backpressure disconnects or abnormal reconnect churn. Never disconnect healthy active battles
indiscriminately when targeted admission controls remain available.

## Containment

1. Declare incident and capture upgrade, connection, frame, command and disconnect metrics.
2. Verify bearer-authenticated upgrade, account/instance caps, 16 KiB text frames and binary denial.
3. Enforce burst/sustained command quotas, idle timeout and slow-consumer backpressure disconnect.
4. Pause new random matching, competition queues or battles before active battle integrity degrades.
5. Preserve authoritative durable battle state for snapshot/reconnect recovery.

## Validation and recovery

Verify bounded connections and quota state, no duplicate commands, event ordering, battle snapshots
and reconnect recovery. Restore admissions incrementally after the quiet period and confirm no
orphaned sessions.

## Evidence

Store incident timeline, connection and command graphs, disconnect reasons, battle-integrity checks,
switch changes, recovery measurements and retrospective actions.
