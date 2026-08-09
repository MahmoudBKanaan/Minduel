# Minduel observability dashboards

Grafana dashboard foundations for the KB §29.2 operational domains (plus release engineering).
These JSON files are **not** evidence of commercial release readiness; production still requires
metric descriptors, SLO policies, on-call ownership and measured alert thresholds (see terraform
`modules/observability`). Overall commercial gates remain `NOT_READY` until Section 40 evidence exists.

## Dashboards

| File | Domain | Ticket |
|------|--------|--------|
| `dashboards/application-overview.json` | Availability, rates, p50/p95/p99, errors, JVM, CPU, memory, dependencies | 2098 |
| `dashboards/matchmaking.json` | Queue age, candidates, exact/ANN, reservation, acceptance, expiry, starvation | 2099 |
| `dashboards/battle-integrity.json` | State duration, invalid transitions, sequence gaps, reconnect, timeout, finalisation | 2100 |
| `dashboards/peer-scoring.json` | Submission latency, timeouts, score distribution, fairness aggregate, duplicate rejection | 2101 |
| `dashboards/progression.json` | Awards, caps, holds, pending reconciliation, duplicate prevention | 2102 |
| `dashboards/media.json` | Join time, packet loss, jitter, RTT, TURN share, disconnect, room saturation | 2103 |
| `dashboards/safety.json` | Reports, blocks, severe age, backlog, enforcement, appeals, repeat risk | 2104 |
| `dashboards/privacy.json` | Export/deletion age, processor completion, retention failures, access anomalies | 2105 |
| `dashboards/cost.json` | Compute, database, Redis, media, TURN, notifications, logs, support, moderation estimates | 2106 |
| `dashboards/release.json` | Build/version, canary, gate status proxies, error budget, rollback indicators | 2107 |
| `dashboards/local-resources.json` | Local container CPU, memory, network, scrape and filesystem health | local readiness |

Grafana provisions the Prometheus/Loki data sources and every dashboard automatically from
`infrastructure/compose/config`. Prometheus loads `../prometheus/rules/local-alerts.yml` on startup;
no Grafana or Prometheus UI setup is required.

## Common requirements

- **Environment** and **release** template variables on every dashboard.
- **Data classification notice** panel: INTERNAL; no account IDs, vectors, aliases, report notes or tokens.
- Prometheus queries use allow-listed metric labels only (NFR-016 / NFR-037).

## Alerts (SEV-1 foundations)

| File | Ticket |
|------|--------|
| `alerts/sev1-battle-duplicate-finalisation.yaml` | 2108 |
| `alerts/sev1-security-breach.yaml` | 2110 |
| `alerts/sev1-moderation-critical-backlog.yaml` | 2112 |
| `alerts/sev2-api-availability.yaml` | 2114 |
| `alerts/sev2-media-join.yaml` | 2116 |
| `alerts/sev2-database-saturation.yaml` | 2118 |
| `alerts/sev2-redis-failure.yaml` | 2120 |
| `alerts/sev2-deletion-failure.yaml` | 2122 |
| `alerts/sev3-error-rate.yaml` | 2124 |
| `alerts/sev3-queue-starvation.yaml` | 2126 |
| `alerts/sev3-cost-anomaly.yaml` | 2128 |
| `alerts/sev4-content-quality.yaml` | 2130 |

### Telemetry policy

| File | Ticket |
|------|--------|
| `config/trace-sampling.yaml` + `../otel/otel-collector.yaml` | 2132 |
| `config/telemetry-retention.yaml` (+ Loki/Prometheus retention wiring) | 2133 |
| `tools/telemetry_redaction_scanner.py` | 2134 |

See `alerts/README.md` for response/runbook details.

## Tests

```text
pytest minduel/infrastructure/observability/tests/test_grafana_dashboards.py
pytest minduel/infrastructure/observability/tests/test_sev1_alert_rules.py
pytest minduel/infrastructure/observability/tests/test_sev2_alert_rules.py
pytest minduel/infrastructure/observability/tests/test_sev3_alert_rules.py
pytest minduel/infrastructure/observability/tests/test_sev4_alert_rules.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev1_alerts.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev1_moderation_critical_backlog.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev2_alerts.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev3_alerts.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev3_cost_anomaly.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev4_content_quality.py
pytest minduel/infrastructure/observability/tests/test_trace_sampling_and_retention.py
pytest minduel/infrastructure/observability/tests/test_telemetry_redaction_scanner.py
```

Tests validate structure, synthetic paging and offline redaction only; they do not run Grafana, Prometheus or real pagers.
