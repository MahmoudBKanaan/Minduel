# Minduel capacity plan

**Control:** KB §30.6 / NFR-039  
**Status:** `NOT_ESTABLISHED`  
**Last evidence review:** Not yet performed  
**Next quarterly review:** `2026-10-26`  

No approved capacity exercise currently establishes sustainable production capacity. Values must
not be inferred from Terraform limits, unit tests or configuration. Production deployment remains
blocked until an approved capacity report satisfies
`config/performance/capacity-gate.yaml`.

## Tested capacity and operational ceiling

| Resource/workload | Tested sustainable capacity | 70% operational ceiling | Evidence |
|---|---:|---:|---|
| WebSocket connections | Not established | Disabled | None |
| Queue users | Not established | Disabled | None |
| Hot-partition queue users | Not established | Disabled | None |
| Concurrent battles | Not established | Disabled | None |
| Reservation attempts/s | Not established | Disabled | None |
| Sustained battle events/s | Not established | Disabled | None |
| Burst battle events/s | Not established | Disabled | None |
| Simultaneous audio publications | Not established | Disabled | None |
| PostgreSQL critical saturation limit | Not established | Disabled | None |
| Redis critical saturation limit | Not established | Disabled | None |

## Scaling controls

| Component | Minimum | Maximum | Scale-rate limit | Current disposition |
|---|---:|---:|---|---|
| Application | Not established | Not established | Not established | Production autoscaling disabled |
| LiveKit | Not established | Not established | Not established | Production autoscaling disabled |
| TURN | Not established | Not established | Not established | Production autoscaling disabled |
| PostgreSQL connections | Not established | Not established | Manual capacity approval required | Deployment blocked |
| Redis memory/connections | Not established | Not established | Manual capacity approval required | Deployment blocked |

Minimums, maximums and scale rates must be derived from measured startup time, connection
establishment, dependency limits, cost bounds and controlled rejection behaviour. They must preserve
at least 30% headroom and must not be enabled by copying planning-envelope figures.

## Intended launch envelope

The authoritative machine-readable envelope is
`config/performance/capacity-gate.yaml`. Any intended launch increase requires a new approved report
at or above the new envelope before production approval.

## Review procedure

Review quarterly and before any material catalogue, region, topology or traffic change. Engineering
and Operations must:

1. Validate the latest immutable report and raw evidence.
2. Recalculate the 70% operational ceiling from the first sustainable bottleneck.
3. Set component minimums, maximums and scale-rate limits.
4. Confirm admission control rejects before PostgreSQL, Redis or media collapse.
5. Review cost and anomaly-alert limits.
6. Record approvers, decisions, changes and the next review date.

