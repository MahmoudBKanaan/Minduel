# Battle fanout driver (ticket 2244)

Sustains **2,000** simultaneous two-person battles with control-plane event rates:

| Mode | Events/s |
|------|----------|
| Sustained | 2,000 |
| Burst | 5,000 |

```bash
go run . -dry-run
go run . -battles 2000 -sustained-eps 2000 -burst-eps 5000 -duration 2m
go run . -ingest https://api.staging.example/v1/test/control-events
```

Evidence: `build/evidence/performance/battle-fanout/`.
