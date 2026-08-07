# Local match-to-battle runtime traceability

This document records the local-runtime implementation evidence for readiness items 139–147. PostgreSQL is the durable authority, Redis is used only for atomic queue/live-context coordination and participant event fan-out, and disabling admissions does not interrupt an accepted battle.

| Item | Runtime implementation | Durable evidence | Verification |
|---|---|---|---|
| 139 | `AtomicMatchReservationPort` uses the reviewed Redis Lua reservation command; `MatchReservationStore` persists the result and enforces an exact 20-second lease. | `minduel.match_reservation` plus its ordered-pair, state, expiry, and active-pair constraints. | Matchmaking compilation and complete-context real-bean assertion. |
| 140 | `RespondToMatchUseCase` and the scheduled expiry job release reservations, clear both Redis live contexts, and restore each still-eligible participant to the recorded partition. | Reservation decisions/state/version are PostgreSQL rows; the original partition key is retained in governed score components. | Complete Spring context with PostgreSQL and Redis. |
| 141 | `MatchEventPublisher` writes recipient-specific outbox rows and publishes to `participant-events:{accountId}`. The raw `/ws/battles` endpoint accepts only bearer-authenticated handshakes and binds delivery to that account ID. | Outbox rows survive client disconnects; Redis carries only ephemeral delivery fan-out. | `ParticipantWebSocketConfigTest` proves cross-account events are not delivered. |
| 142 | `BattleCreationPort` runs transactionally and resolves duplicate races through the unique match-reservation constraint. | `minduel.battle`, participants, and the initial aggregate snapshot are written together; `uq_battle_match_reservation` guarantees exactly one battle. | The complete context instantiates the real adapter and validates Flyway migration V155. |
| 143 | Persisted `CompetitionRecommendationPort`, `QuestionCandidatePort`, and `BattleQuestionSetPort` feed the protected-seed ten-question generator. | Exact ordered question versions, formula version, and non-reversible seed fingerprint are stored in PostgreSQL. | Existing matchmaking generator/adapter tests plus complete-context real-bean assertions. |
| 144 | Typed random and competition admission switches are evaluated by `QueueAdmissionControl` only for new joins. | Existing reservations and battles are not gated by admission flags. | `QueueAdmissionControlTest` covers mode isolation and continued battle/safety access. |
| 145 | `BattleAggregatePort` serializes a complete rehydratable aggregate snapshot; writes accept only a higher optimistic version or the identical idempotent state. | `minduel.battle_aggregate_snapshot` is keyed to the authoritative battle and stores JSON plus optimistic version. | Battle command tests and complete-context database startup. |
| 146 | `BattleCommandPersistencePort` updates the battle row using state, sequence, and version compare-and-set, then writes snapshot, state events, and outbox in one transaction. `BattleCommandIdempotencyPort` stores the accepted result in PostgreSQL. | Unique `(principal_account_id, client_command_id)` rows return the original accepted sequence, version, and outbox count on retry. | `BattleCommandServiceTest` covers applied, duplicate, and optimistic-conflict outcomes. |
| 147 | `BattleDeadlineStore`, the scheduled deadline scanner, and `TimeoutCommandQueue` cover acceptance, media connection, answer, score, fairness, discussion, readiness, and disconnect deadlines. | Deadline and timeout-command tables have unique idempotency keys, due indexes, cancellation/enqueue state, round bounds, and timeout-kind constraints. | Timer service tests, targeted build, and complete-context migration validation. |

## Verification commands

From `backend` with JDK 25:

```powershell
.\mvnw -pl battle,application -am '-Dtest=BattleCommandServiceTest,CorrelationHandshakeInterceptorTest,ParticipantWebSocketConfigTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
.\mvnw -pl application -am -Pdatabase-integration '-Dtest=MinduelApplicationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
.\mvnw -pl application -am -DskipTests spotless:check
```
