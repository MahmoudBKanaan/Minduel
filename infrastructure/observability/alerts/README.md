# Minduel alert rules (SEV-1 foundations)

YAML alert definitions for KB §29.3. These are **foundations** — production activation still needs
on-call schedules, measured thresholds, paging credentials and game-day evidence.

| File | Alert | Response |
|------|--------|----------|
| `sev1-battle-duplicate-finalisation.yaml` | Duplicate result / experience unique-constraint | Page immediately; progression + new-battle kill switches |
| `sev1-security-breach.yaml` | Confirmed credential/data compromise | Page incident commander + security/privacy |
| `sev1-moderation-critical-backlog.yaml` | Critical threat exceeds staffed SLA | Page Trust and Safety lead |
| `sev2-api-availability.yaml` | 5m availability below SLO burn threshold | Page application on-call within 15m |
| `sev2-media-join.yaml` | p95 join > 3s or high join failure | Page media on-call within 15m |
| `sev2-database-saturation.yaml` | Pool / CPU / locks above threshold | Page database + application on-call within 15m |
| `sev2-redis-failure.yaml` | Queue/reservation Redis errors or failover | Page matchmaking on-call within 15m |
| `sev2-deletion-failure.yaml` | Privacy deletion/export failed past retry | Page privacy on-call within 15m |
| `sev3-error-rate.yaml` | Route error-rate regression | Ticket + notify application on-call (4h) |
| `sev3-queue-starvation.yaml` | Wait-age distribution exceeds threshold | Ticket + notify product/SRE (4h) |
| `sev3-cost-anomaly.yaml` | Spend/egress/TURN anomaly | Ticket + notify SRE/finance (4h) |
| `sev4-content-quality.yaml` | Question abandonment / content report anomaly | Content operations queue (planned) |

Each rule includes:

- Prometheus `expr` and synthetic inject signals (metric/log)
- **environment** / **release** labels (on firing series)
- **runbook_url**
- Routing / deduplication keys
- Data-class INTERNAL constraints (no account IDs, notes, tokens in pages)

## Tests

```text
pytest minduel/infrastructure/observability/tests/test_sev1_alert_rules.py
pytest minduel/infrastructure/observability/tests/test_sev2_alert_rules.py
pytest minduel/infrastructure/observability/tests/test_sev3_alert_rules.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev1_alerts.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev1_moderation_critical_backlog.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev2_alerts.py
pytest minduel/infrastructure/observability/tests/test_synthetic_sev3_alerts.py
```

Tests are structural / synthetic only; they do not call real pagers.

The full local stack also loads `../../prometheus/rules/local-alerts.yml`. These local-only rules
cover backend, PostgreSQL, Redis, migration startup, WebSocket, matchmaking, LiveKit/TURN, room
cleanup, privacy deletion, and filesystem exhaustion. They are visible in Prometheus and Grafana
without external paging credentials.
