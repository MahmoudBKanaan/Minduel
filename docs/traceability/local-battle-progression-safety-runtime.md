# Local battle, progression, and safety runtime traceability

This document records the server-side implementation evidence for local-readiness checklist items
148–157. It does not replace the two-device acceptance run and does not claim commercial release
readiness.

| Item | Authoritative implementation | Verification |
| --- | --- | --- |
| 148 | `BattleAggregate` persists separate control-ready and media-ready account sets and advances only when both sets contain both battle participants. | `BattleAggregateTest`, `ConnectBattleParticipantUseCaseTest` |
| 149 | `BattleAggregate`, command use cases, deadline services, score locking/reveal, fairness, discussion, and readiness services own the ten-round state machine. | focused battle protocol suite and `BattleScoringAndResultParameterizedTest` |
| 150 | `CompetitionOptionsPort` reads active approved language releases; `BattleQuestionPreparationPort` selects ten persisted versions. Exact-mode battles bypass option negotiation. | `StartCompetitionNegotiationUseCaseTest`, `PrepareBattleQuestionsUseCaseTest` |
| 151 | `FinaliseBattleUseCase`, `BattleResultCalculator`, immutable `battle_result`, and V156 cover penalties, automatic loss, double disqualification, ties, and one result per battle. | finalisation/scoring tests and `AllMigrationsTest` |
| 152 | `ProgressionAwardPort` delegates to transactional `AwardExperienceUseCase`; unique `(battle_id, account_id)` awards and title derivation enforce exactly-once progression. | progression module suite and database constraints |
| 153 | The owned snapshot adapter projects participant-safe state only; live strike totals and concealed peer scores are absent from its contract. | `GetBattleSnapshotUseCaseTest`, `NoLiveStrikeDisclosureTest`, `BattleProjectionPrivacyTest` |
| 154 | The owned history adapter uses opaque keyset cursors, localized competition titles, own scores, a minimized alias snapshot, and no media/audio fields. | `GetHistoryUseCaseTest` and API contract tests |
| 155 | Report creation resolves an authoritative battle/history/profile context, validates approved reasons, encrypts notes with AES-256-GCM, rate-limits, and persists safe metadata. | safety module suite, including report context/rate-limit/note tests |
| 156 | Block creation/removal is durable; reservation invalidation and pair exclusion prevent subsequent matching. | profile block suite and safety pair-exclusion suite |
| 157 | PostgreSQL repositories implement reports, cases, actions, appeals, and exclusions. Local moderator roles are server checked; sanctions update account/session state and emit notifications; SLA breaches emit outbox alerts. | safety moderation/appeal/SLA suites and V156 migration validation |

## Runtime boundaries

- PostgreSQL remains authoritative for battles, results, progression, reports, moderation, appeals,
  blocks, and durable aggregate snapshots.
- Redis invalidation is used after a sanction to remove ephemeral presence/live-context state.
- Safety notifications and operational alerts enter the transactional outbox and contain no report
  note plaintext.
- Local administrator identities are synthetic local accounts with persisted roles; UI fixtures do
  not grant moderator authority.

## Remaining acceptance evidence

These items require the complete backend to run with the participant WebSocket and LiveKit adapters,
followed by the documented two-device ten-round scenario. Passing server tests alone is not the
Phase 5 or full-local-operation exit condition.
