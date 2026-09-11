# Capacity report

Use this template for release-candidate performance evidence. Replace every placeholder, attach
the raw immutable reports, and export the completed metadata block as `capacity-report.yaml`.
Documentation or an unapproved draft is not release evidence.

```yaml
schema_version: "1.0"
status: "DRAFT" # DRAFT or APPROVED
report_id: "<immutable-report-id>"
measured_at: "<UTC timestamp, for example 2026-07-26T12:00:00Z>"
build_digest: "sha256:<release-build-digest>"
source_commit: "<40-character-commit>"
environment: "<non-production production-shaped environment>"
dataset: "<synthetic dataset identifier and cardinality>"
topology: "<deployment topology identifier>"
workload: "<baseline/ramp/spike/stress/soak and journey mix>"
tested_capacity:
  registered_accounts: null
  monthly_active_accounts: null
  peak_websocket_connections: null
  peak_queue_users: null
  hot_partition_queue_users: null
  peak_concurrent_battles: null
  reservation_attempts_per_second: null
  battle_control_events_sustained_per_second: null
  battle_control_events_burst_per_second: null
  competitions: null
  question_localisations: null
  simultaneous_audio_publications: null
latency_ms:
  ordinary_rest_reads: {p50: null, p95: null, p99: null}
  ordinary_rest_writes: {p50: null, p95: null, p99: null}
  websocket_propagation: {p50: null, p95: null, p99: null}
  peer_score_acknowledgement: {p50: null, p95: null, p99: null}
  battle_result_finalisation: {p50: null, p95: null, p99: null}
  matchmaking_computation: {p50: null, p95: null, p99: null}
saturation:
  bottleneck: "<first controlled bottleneck>"
  sustainable_limit: null
  cpu_peak_percent: null
  memory_peak_percent: null
  database_connections_peak_percent: null
  redis_memory_peak_percent: null
errors:
  total: null
  rate: null
  safe_rejections: null
  unexpected_failures: null
cost:
  currency: "SAR"
  total: null
  load_generator: null
  application: null
  database: null
  redis: null
  network_and_media: null
outcome: "NOT_RUN" # PASS or FAIL for an executed report
approvals:
  - role: "Engineering"
    approver: "<verified identity>"
    decision: "PENDING"
  - role: "Operations"
    approver: "<verified identity>"
    decision: "PENDING"
raw_evidence:
  - "<immutable evidence path and SHA-256>"
```

## Environment

Record region, zones, project/account, software versions, configuration digest, feature and kill
switch state, autoscaling state, and differences from production.

## Build digest

Record the exact signed container and Android artefact digests. Promotion must use these same
digests without rebuilding.

## Dataset

Use synthetic data only. Record row/key counts, distributions, catalogue size, queue partitions,
battle history and fixture version. Never include personal data or credentials.

## Topology

Describe load generators, edge, application nodes, PostgreSQL, Redis, LiveKit and TURN, including
machine sizes, zones, connection pools and network paths.

## Workload

Record the model, duration, ramp shape, concurrency, request/event rates and journey distribution.
State abort thresholds and whether admission control activated.

## Latency: p50/p95/p99

Report end-to-end percentiles for every applicable SLO. Identify the measurement clock, population,
sample count and excluded samples.

## Saturation

Report CPU, memory, connections, queues, locks, cache, storage, network and media saturation.
Correlate each measurement with workload time and identify the first controlled bottleneck.

## Errors and integrity

Separate safe rejection from unexpected failure. Record duplicate results/experience, sequence
violations, lost durable state and recovery checks; each must be zero unless explicitly accepted.

## Bottleneck and sustainable capacity

Record the first bottleneck, safe rejection point, recovery behaviour and tested sustainable
capacity. The operational ceiling is 70% of the sustainable limit.

## Cost

Record total and component cost, elapsed duration and extrapolated monthly peak cost. Identify
anomaly alerts or cost-related aborts.

## Pass/fail and approval

State `PASS` only when all SLO, integrity, admission, recovery, headroom and launch-envelope checks
pass. Engineering and Operations must approve the immutable report. The production gate rejects a
missing, stale, unapproved or undersized report.
