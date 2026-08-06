# Minduel performance tests (KB §30)

**Control:** `MINDUEL-PERF-PACKAGE`  
**Tickets:** 2225 (this README), 2226–2229 (k6 foundation + catalogue-browse)  
**Knowledge Base:** Version 2.0, Section 30 — Performance, capacity and load engineering  
**Release gate:** Performance / Reliability / Operations remain **NOT_READY** until objective evidence exists under `build/evidence/performance/` with approvers recorded in `docs/release/release-gates.yaml`.

This package defines how Minduel validates capacity and SLOs. Manifest configuration and documentation alone are **not** load-test evidence.

---

## 1. Launch validation envelope (KB §30.1)

These figures are an **engineering planning envelope**, not a product forecast. Production must be tested against an explicit envelope; raising or lowering targets requires an approved capacity ADR.

| Dimension | Initial validation target |
|-----------|---------------------------|
| Registered accounts | 1,000,000 records with representative indexes and history |
| Monthly active accounts | 100,000 |
| Peak concurrently connected application clients | 20,000 WebSocket connections |
| Peak users waiting in queues | 10,000 across partitions; one hot partition of 5,000 |
| Peak concurrent battles | 2,000 two-person battles |
| Match reservations | 500 successful or rejected reservation attempts per second during spike |
| Battle control events | 2,000 events/s sustained; 5,000 events/s burst |
| Catalogue | 1,000 competitions and at least 100,000 approved question/localisation records |
| Media | 4,000 simultaneous participant audio publications plus TURN capacity from measured relay % |

**Production capacity headroom (KB §30.2):** normal peak ≤ **70%** of tested sustainable bottleneck capacity (suite also tracks ≥30% headroom via `MINDUEL_PERF_HEADROOM_MIN=0.30`).

---

## 2. Workload proportions (KB §30.4)

Virtual-user mix for integrated load:

| Journey | Share of VUs |
|---------|--------------|
| Authenticated home / catalogue browsing | **30%** |
| Random queue and matching | **20%** |
| Competition-specific queue | **10%** |
| Active battle control / WebSocket | **30%** |
| Profile / history / privacy operations | **5%** |
| Report / block / support operations | **3%** |
| Administration / content operations | **2%** |

k6 scenario `k6/scenarios/catalogue-browse.js` exercises the **30%** catalogue-browse class (home, search, filter, detail, pagination).

---

## 3. Latency and resource budgets (KB §30.2)

| Operation | Budget |
|-----------|--------|
| REST ordinary reads | p95 ≤ 300 ms; p99 ≤ 800 ms (in-region) |
| REST ordinary writes | p95 ≤ 500 ms; p99 ≤ 1,200 ms |
| WebSocket event propagation | p95 ≤ 300 ms; p99 ≤ 800 ms |
| Peer-score acknowledgement | p95 ≤ 500 ms; p99 ≤ 1,000 ms |
| Battle result finalisation | p95 ≤ 1,000 ms; p99 ≤ 2,500 ms |
| Matchmaking computation | p95 ≤ 500 ms after eligible set exists; p99 ≤ 1,500 ms |
| Audio join | p95 ≤ 3 s; p99 ≤ 6 s on supported networks |
| Conversational one-way audio | p95 < 250 ms in primary region |
| Android frame rendering | ≥95% of frames within platform smoothness budget on reference devices |

k6 thresholds in `k6/lib/config.js` encode the REST read budgets for catalogue scenarios; other scenarios MUST map to the matching row.

---

## 4. Workload models (KB §30.3)

| Scenario | Shape | Purpose |
|----------|-------|---------|
| Baseline | 60 min steady at forecast peak | Ordinary SLOs and resource levels |
| Ramp | 10% → 100% over 30 min | Autoscaling and connection establishment |
| Spike | 10% → 150% in 60 s, hold 10 min | Admission control, queue caps, recovery |
| Stress | Increase until one controlled limit | Bottleneck and safe rejection |
| Soak | 24 h at 70% tested capacity (72 h before major launch) | Leaks, queue drift, connection churn |
| Chaos | Dependency latency/failure, node/Redis/DB failover, TURN-only media | Degraded modes and recovery |

---

## 5. Component-specific testing (KB §30.5)

| Component | Required coverage |
|-----------|-------------------|
| PostgreSQL | Query plans, index selectivity, lock contention, pool saturation, migration duration, backup/failover under representative cardinality |
| Redis | Queue ops, reservation scripts, **expiration storms**, memory pressure, failover without durable-result loss |
| WebSocket | Connect/disconnect churn, ordering, backpressure, **slow consumers**, sequence replay, per-connection limits |
| Matchmaking | Exact and approximate retrieval at 100 / 1k / 10k / 100k synthetic candidates |
| LiveKit/TURN | Direct and relayed media, regional latency, loss/jitter, reconnection, node loss, bandwidth saturation |
| Android | Startup, canvas rendering, memory, battery, thermal, process recreation, audio-device switching |

Follow-on tickets under this tree implement specialised drivers (query-plan assert, Redis storms, WS slow consumer, macrobenchmark, baseline profiles).

---

## 6. Test-data policy

| Rule | Requirement |
|------|-------------|
| Data class | **Synthetic only** for automated load. No production personal data. |
| Accounts | Unique synthetic participants leased from the **test-data service** (`k6/lib/data.js`); released after VU teardown. |
| Credentials | Never embedded in source. Sessions via **test identity adapter** (`k6/lib/auth.js`) using environment-injected secrets. |
| Content | Catalogue fixtures versioned and language-scoped (`en` / `ar`); no mixed-language battles. |
| Audio | Load generators MUST NOT upload answer audio for scoring or enable call recording (D-019). |
| Production load | **Forbidden** unless `ALLOW_PRODUCTION_LOAD_TEST=true` is explicitly set **and** change control approves. Default target is staging / local synthetic. |
| Evidence | Results identify build, config, data set, environment, topology, timestamp, p50/p95/p99, saturation, pass/fail (KB §31.1). |

---

## 7. Environment prerequisites

| Prerequisite | Notes |
|--------------|-------|
| Target | Non-production by default (`MINDUEL_ENV=staging` or `local`). Production requires dual control (env name + `ALLOW_PRODUCTION_LOAD_TEST`). |
| Base URLs | `MINDUEL_API_BASE_URL`, `MINDUEL_WS_BASE_URL`, optional `MINDUEL_TEST_IDENTITY_URL`, `MINDUEL_TEST_DATA_URL` |
| Tooling | k6 compatible with pinned Node/tool versions in suite manifests; Java 25 for JMH; Python 3.13 for assert scripts; PostgreSQL 18.x + Redis 8.x for data plane |
| Network | Staging VPC / allow-listed load generators; no public internet blast against third parties |
| Auth | Test identity adapter + synthetic OAuth/session tokens; correlation header on every request |
| Protocol | Client protocol version header (`X-Minduel-Protocol-Version`) matching supported minimum |
| Observability | Correlation IDs; no tokens, vectors, or report narratives in generator logs |
| Media | LiveKit/TURN staging cluster scaled independently when media scenarios run |
| Docker | Disposable dependencies for local/CI micro-profiles; full envelope on staging topology matching production shape (KB §27.1) |

---

## 8. Pass / fail rules

A performance run **passes** only when **all** of the following hold:

1. **Envelope:** Workload matches an approved model (baseline/ramp/spike/stress/soak/chaos) and documented VU mix within tolerance.
2. **Latency:** Scenario thresholds from §30.2 are met (k6 `thresholds` or equivalent report).
3. **Errors:** HTTP/WS error rate within approved budget (default: <1% non-4xx-auth for synthetic happy-path catalogue; scenario-specific overrides documented in scenario file).
4. **Headroom:** Measured bottleneck utilisation at normal peak ≤ 70% of tested sustainable capacity (or documented ≥30% free headroom).
5. **Safety:** No peer-score, strike, or XP invariant violations under load; no production-data leakage.
6. **Admission:** Under spike/stress, system rejects/defers safely without cascading failure of Postgres/Redis/media.
7. **Evidence:** Artefact written under `build/evidence/performance/<scenario>/` with required metadata.
8. **Gate:** Commercial **Performance** release gate remains blocked until Product, Engineering, Security, Privacy/Legal, Trust & Safety, and Operations accept evidence (KB §40).

A run **fails** if any threshold is breached, production protection is bypassed without allow-flag, credentials appear in source/logs, synthetic fixtures are not released, or battle/result corruption is observed.

---

## 9. Layout

```text
tests/performance/
  README.md                 # this file (ticket 2225)
  k6/
    lib/
      config.js             # env, thresholds, production guard (2226)
      auth.js               # synthetic sessions / refresh (2227)
      data.js               # fixture lease / release (2228)
      ws.js                 # battle WS command envelopes (2232)
    scenarios/
      catalogue-browse.js   # home/search/filter/detail/pagination (2229) — 30%
      random-queue.js       # join/heartbeat/accept/cancel/timeout/release (2230) — 20%
      competition-queue.js  # language+competition partitions, exact match (2231) — 10%
      battle-control.js     # authenticated WS legal commands + reconnect (2232) — 30%
      profile-privacy.js    # profile/consent/history/export/deletion-status (2233) — 5%
      safety-operations.js  # block/report + cleanup + rate safeguards (2234) — 3%
      admin-content.js      # privileged synthetic catalogue/draft/audit (2235) — 2%
    workloads/
      mixed-launch.js       # integrated VU mix §30.4 (2236)
    data/
      generate_accounts.sql   # 1e6 synthetic accounts + sessions/vectors/history (2237)
      generate_catalogue.py   # 1k competitions + ≥100k Q/loc rows (2238)
      generate_vectors.py     # deterministic 32-dim vectors (2239)
      generate_history.sql    # battles/scores/results/blocks/reports (2240)
    ws/
      connection_driver.go   # 20k WS load client, ACK/slow/reconnect (2241)
      connection_driver_test.go
      go.mod
    matchmaking/benchmark/   # JMH exact + pgvector-style at 100…100k (2242)
    redis/queue_benchmark.js # 10k queue / 5k hot / heartbeat / Lua (2243)
    battle/battle_fanout_driver/  # 2k battles, 2k/5k eps (2244)
    media/livekit-load/      # 4k audio pubs + direct/TURN ratios (2245)
    postgres/query_plan_capture.sql  # EXPLAIN ANALYZE BUFFERS WAL JSON (2246)
    assert_query_plans.py            # fail on seq-scan / rows / locks / budgets (2247)
    redis/expiration_storm.js        # launch-scale TTL storm + latency/memory (2248)
    websocket/slow_consumer.js       # bounded buffer, safe disconnect, no corruption (2249)
    android/macrobenchmark/          # cold/warm start, canvas, assessment, battle (2250)
    android/baselineprofile/         # startup/home/assessment/discovery/battle profiles (2251)
  test_performance_package.py
  test_performance_scenarios_2230_2234.py
  test_performance_2235_2237.py
  test_performance_2238_2241.py
  test_performance_2242_2246.py
  test_performance_2247_2251.py
```

---

## 10. How to run (operators)

```bash
# Staging catalogue browse (example — requires k6 and injected env secrets)
export MINDUEL_ENV=staging
export MINDUEL_API_BASE_URL=https://api.staging.example/
export MINDUEL_TEST_IDENTITY_URL=https://api.staging.example/v1/test/identity
export MINDUEL_TEST_DATA_URL=https://api.staging.example/v1/test/data
export MINDUEL_TEST_CLIENT_ID=...          # from secrets manager, not Git
export MINDUEL_TEST_CLIENT_SECRET=...      # from secrets manager, not Git
k6 run minduel/tests/performance/k6/scenarios/catalogue-browse.js
```

**Do not** set `ALLOW_PRODUCTION_LOAD_TEST` unless change control explicitly authorises a production load window.

Structural unit tests (source contracts only):

```bash
# From minduel/ — optional; not required for this ticket batch execution
py -3 -m pytest tests/performance/test_performance_package.py -q
```

---

## 11. Normative references

- KB §9 NFRs / service objectives  
- KB §30.1–30.6 performance engineering  
- KB §31.1–31.3 / 31.7 test evidence  
- KB §40 Performance release gate  
- D-017 server authority, D-019 media privacy, D-021 data ownership, D-032 availability  

Peer scoring remains the only answer-scoring model under load; generators must not introduce AI/ASR scoring paths.
