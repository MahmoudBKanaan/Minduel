# Phase 12 — local observability and recovery acceptance

This phase covers local operation only. It does not establish commercial-production incident
response, high availability, disaster recovery, staffing, or external paging readiness.

## One-command assessment

Run `python scripts/local_stack.py status --strict`. For automation, use
`python scripts/local_stack.py status --json --strict`. The report includes container health,
backend readiness, Flyway schema version, deterministic seed version, active WebSockets, active
battles, LiveKit rooms, and an aggregate of error lines from the last ten minutes. A failed
dependency is reported as `unavailable`; it does not suppress the remaining checks.

## Recovery matrix

| Failure | Alert/dashboard | Runbook |
|---|---|---|
| API or reverse proxy | BackendDown / Application Overview | [Local API outage](../runbooks/local-api-outage.md) |
| Redis | RedisFailure / Matchmaking | [Local Redis loss](../runbooks/local-redis-loss.md) |
| PostgreSQL/data recovery | DatabaseFailure / Local Resources | [Local PostgreSQL restore](../runbooks/local-postgresql-restore.md) |
| LiveKit or TURN | LiveKitJoinFailure, TurnFailure, RoomLeak / Media | [Local LiveKit/TURN failure](../runbooks/local-livekit-turn-failure.md) |
| Flyway migration | MigrationFailure / backend logs and traces | [Bad local migration](../runbooks/local-bad-migration.md) |
| Queue progress | QueueDeadlock / Matchmaking | [Stuck local queue](../runbooks/local-stuck-queue.md) |
| TLS certificate | readiness/WSS/TURN failures | [Expired local certificate](../runbooks/local-expired-certificate.md) |
| Source or image build | lifecycle validation failure | [Failed local build](../runbooks/local-failed-build.md) |

## Exit verification

1. Run the observability tests and validate Prometheus/collector configuration.
2. Start the canonical stack and require `status --strict` to pass.
3. For each matrix row, perform the detection and non-destructive diagnostic steps, confirm its
   dashboard/log/trace/alert path, and execute recovery in an isolated local drill.
4. After every drill, require `status --strict`, two-client WebSocket/audio reconnection, and no
   divergence between active battles and LiveKit rooms.
5. Run `python scripts/local_database.py acceptance` after the PostgreSQL drill.

Do not claim Phase 12 runtime evidence solely from static configuration tests. Preserve drill logs
under ignored `build/evidence/phase-12/` when a formal local acceptance run is performed.
