# Local matchmaking runtime traceability

This document records the implementation evidence for local-readiness items 129–138. It does not
claim public/commercial production readiness.

| Item | Local implementation evidence |
| --- | --- |
| 129 | `ContentBoundaryPort` reads excluded boundaries from PostgreSQL. `RecordQuestionExposureUseCase` and `QuestionExposureRepositoryAdapter` persist append-only exposure rows; `QuestionEligibilityFilter` applies the 30-day recent-exposure window. |
| 130 | `CompetitionRecommendationPort` reads active competition vectors, governed question membership, safety class, neutral-target approval, and pair exposure history. `TenQuestionSetGenerator` consumes persisted candidates, filters safety/boundaries/exposure, and persists only the SHA-256 protected-seed fingerprint through `BattleQuestionSetPort`. |
| 131 | `RedisQueueCommands` is backed by `StringRedisTemplate`; queue sorted sets, hashes, idempotency values, and cleanup sets are real Redis state. |
| 132 | Queue enqueue, cancellation, heartbeat renewal, live-context coordination, rate limits, and match reservation execute through Lua. Reservation execution uses `SCRIPT LOAD`/`EVALSHA` with `NOSCRIPT` fallback and verifies both memberships, eligibility proof, live contexts, lease, and TTLs atomically. |
| 133 | `PresencePort` first verifies the PostgreSQL session is active, then renews the Redis presence hash for 45 seconds. `QueueHeartbeatService` also validates the authenticated request session before renewal. |
| 134 | Join/cancel/decline-timeout counters are bounded Redis windows keyed by an opaque account digest. Cancellation and decline/timeout restrictions remain internal; callers receive only admission state or an absolute cooldown time. |
| 135 | PostgreSQL/Redis adapters are bound for account/adult-policy/session/protocol/consent/region/competition/content-boundary/pair-exclusion/live-context checks. Hard-filter failures remain non-identifying. |
| 136 | `ExactPartitionCandidatePort` enumerates the exact Redis partition up to the measured 10,000-member threshold and enriches candidates from PostgreSQL before exact scoring. |
| 137 | Above the threshold, `ApproximateVectorCandidatePort` restricts candidates to current Redis partition members, uses the pgvector cosine HNSW index for top-K shortlisting, and returns the shortlist to the existing hard-filter and exact-rerank path. |
| 138 | `CandidateHardFilter`, `PairScoreCalculator`, `WaitingFairnessBonus`, and `CandidateTieBreaker` implement immutable hard filters, the versioned weighted score, age-based threshold relaxation, and wait/rematch/confidence/secure-random final tie policy. |

Verification commands:

```powershell
cd backend
$env:JAVA_HOME='C:\Users\mbk73\.jdks\temurin-25'
.\mvnw -pl matchmaking '-Dtest=CandidateHardFilterTest,CandidateTieBreakerTest,PairScoreCalculatorTest,TenQuestionSetGeneratorTest,WaitingFairnessBonusTest,CandidateRetrievalIntegrationTest,HardFilterAfterAnnTest,MatchmakingSimulationTest,PairScorePropertyTest' test
.\mvnw -pl application -Pdatabase-integration '-Dtest=MinduelApplicationTest' test
```

The application acceptance test boots the complete Spring context against PostgreSQL/pgvector,
password-protected Redis, local mail capture, and local LiveKit; it executes the atomic queue
lifecycle and the persisted matchmaking queries and asserts that these ports are not mocks.
