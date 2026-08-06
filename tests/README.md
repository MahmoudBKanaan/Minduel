# Minduel tests

## Test catalogue (ticket 2165)

Stable IDs for every discovered unit, property, mutation, integration, contract, UI, E2E, security,
performance, resilience and operational test:

- **Catalogue:** `test-catalogue.yaml` (generated)
- **Regenerate:** `python minduel/tools/tests/generate_test_catalogue.py`
- **Discover only:** `python minduel/tools/tests/discover_tests.py`
- **Validate coverage:** `python minduel/tools/tests/validate_test_catalogue.py`

## Fixtures (ticket 2167)

Deterministic builders: `fixtures/builders.py`  
Synthetic EN/AR datasets: `datasets/synthetic/{en,ar}/`

## Production-data scanner (ticket 2168)

```text
python minduel/tools/tests/scan_test_repo_for_production_data.py
```

Rejects production emails, JWT/bearer tokens and production report markers under test trees.

## Testcontainers (ticket 2169)

Java stack: `backend/test-support/.../MinduelTestcontainers.java`  
PostgreSQL 18 / pgvector + Redis 8.8 with test-only credentials.

## Fake external adapters (ticket 2170)

Deterministic failure modes for Google identity, passkey, email, FCM, KMS, Secret Manager and
processor adapters:

`backend/test-support/.../fakes/`

## LiveKit harness (ticket 2171)

Pinned LiveKit server + two Android/test participants:

`backend/test-support/.../livekit/LiveKitIntegrationHarness.java`

## Coverage and mutation gates (tickets 2172–2174 / KB §31.2)

| Config | Path |
|--------|------|
| Backend JaCoCo | `config/coverage/jacoco-backend.yaml` + parent/module POMs |
| Android | `config/coverage/android-coverage.yaml` + `android/gradle/minduel-coverage.gradle.kts` |
| PIT mutation (≥75%) | `config/coverage/pit-mutation.yaml` + assessment/matchmaking/battle/progression/identity |

Validate structure (does not execute coverage tools):

```text
python minduel/tools/tests/validate_coverage_and_mutation_config.py
```

## Flaky-test recorder (ticket 2175 / NFR-033)

Fails release evaluation when a **critical** test is quarantined or required-suite
flake rate is **≥ 0.5%**:

```text
python minduel/tools/tests/flaky_test_recorder.py record --input run.json
python minduel/tools/tests/flaky_test_recorder.py evaluate
```

- Quarantine register: `tests/suites/quarantine.yaml` (must stay empty of critical tests)
- History (optional): `tests/suites/flake-history.jsonl`

## Master test report (ticket 2176 / §31.7)

Aggregates build, config, dataset, environment, timestamp, outcomes, coverage, defects
and requirement mapping:

```text
python minduel/tools/tests/generate_master_test_report.py --out minduel/build/evidence/master-test-report.json
```

## Suite manifests (tickets 2177–2183)

| Suite | Manifest | Ticket |
|-------|----------|--------|
| Static | `tests/suites/static.yaml` | 2177 |
| Unit | `tests/suites/unit.yaml` | 2178 |
| Property | `tests/suites/property.yaml` | 2179 |
| Mutation | `tests/suites/mutation.yaml` | 2180 |
| Model/state-machine | `tests/suites/model-state-machine.yaml` | 2181 |
| Integration | `tests/suites/integration.yaml` | 2182 |
| Contract | `tests/suites/contract.yaml` | 2183 |
| Android UI | `tests/suites/android-ui.yaml` | 2184 |
| Two-client E2E | `tests/suites/two-client-e2e.yaml` | 2185 |
| Security | `tests/suites/security.yaml` | 2186 |
| Performance | `tests/suites/performance.yaml` | 2187 |
| Resilience | `tests/suites/resilience.yaml` | 2188 |
| Operational | `tests/suites/operational.yaml` | 2189 |

Each lists commands, environment, timeout, owners, artefacts and release-gate status
(`NOT_READY` until objective evidence is attached).

```text
python minduel/tools/tests/validate_suite_manifest.py --all
```

## E2E journeys (tickets 2191–2195)

| Scenario | Path | Tickets |
|----------|------|---------|
| First-run EN | `tests/e2e/first-run-en/` | 2191 create, 2192 staging run |
| First-run AR (RTL) | `tests/e2e/first-run-ar/` | 2193 create, 2194 staging run |
| Random match (2 clients) | `tests/e2e/random-match/` | 2195 create, **2196 staging run** |
| Competition match (exact queue) | `tests/e2e/competition-match/` | **2197** create, **2198 staging run** |
| Ten-round all FAIR | `tests/e2e/ten-round-all-fair/` | 2199 create, **2200 staging run** |
| Three-strike penalty (−10) | `tests/e2e/three-strike-penalty/` | **2201** create, **2202 staging run** |
| Five-strike automatic loss | `tests/e2e/five-strike-loss/` | 2203 create, **2204 staging run** |
| Double disqualification | `tests/e2e/double-disqualification/` | **2205** create, **2206 staging run** |
| Tie (zero XP) | `tests/e2e/tie/` | **2207** create, **2208 staging run** |
| Disconnect/reconnect | `tests/e2e/disconnect-reconnect/` | 2209 create, **2210 staging run** |
| Disconnect grace expiry | `tests/e2e/disconnect-expiry/` | **2211** create, **2212 staging run** |
| Report + block | `tests/e2e/report-block/` | 2213 create, 2214 staging run |
| Privacy export | `tests/e2e/privacy-export/` | **2215** create, **2216 staging run** |
| Account deletion | `tests/e2e/account-deletion/` | **2217** create, **2218 staging run** |
| Moderation + appeal | `tests/e2e/moderation-appeal/` | 2219 create, **2220 staging run** |
| Maintenance / min protocol | `tests/e2e/maintenance-update/` | **2221** create, **2222 staging run** |

Each scenario includes `scenario.yaml`, Playwright + Appium + Maestro entries, and a
backend-control fixture. Staging runs write both-client screenshots metadata, client
events, server traces and DB assertions under `build/evidence/e2e/<scenario>/` with
redaction (no tokens, raw vectors, or audio).

**Invariant monitor (2223):** fails on early score reveal, live strike fields, duplicate
round/result/experience, or divergent sequences:

```text
python minduel/tools/tests/e2e_invariant_monitor.py --self-check
python minduel/tools/tests/e2e_invariant_monitor.py --events-json path/to/events.json
```

**All journeys EN+AR (2224)** — plan matrix (no device execution by default):

```text
python minduel/tools/tests/run_all_e2e_journeys.py
```

```text
# Plan only (default) — does not launch devices or hit live staging
python minduel/tools/tests/run_e2e_scenario.py moderation-appeal
python minduel/tools/tests/run_e2e_scenario.py maintenance-update
# Staging execute when artefacts/devices provisioned:
# python minduel/tools/tests/run_e2e_scenario.py moderation-appeal --execute --staging-base-url https://staging...
```

## Non-performance catalogue run (ticket 2190)

Plans (default) or executes every suite except **performance**. Fails until:

- `docs/release/defects.yaml` has **0 critical**, and  
- **0 high** unless a complete multi-owner risk acceptance exists in  
  `docs/release/risk-acceptances.yaml` (Product, Engineering, Security, Privacy, Operations, Safety).

```text
python minduel/tools/tests/run_non_performance_catalogue.py --plan
# CI only when intentionally executing suites:
# python minduel/tools/tests/run_non_performance_catalogue.py --execute
```
