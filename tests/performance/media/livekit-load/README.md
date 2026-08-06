# LiveKit load configuration (ticket 2245)

Launch envelope: **4,000 simultaneous audio publications**, with measured
**direct vs TURN relay** ratios (KB §30.1 / §30.5 / §24).

| File | Role |
|------|------|
| `livekit-load.yaml` | Normative load plan + safety constraints |
| `load-plan.json` | Machine-readable summary for CI/tools |

Secrets via env only: `MINDUEL_LIVEKIT_URL`, `MINDUEL_LIVEKIT_API_KEY`,
`MINDUEL_LIVEKIT_API_SECRET`, optional `MINDUEL_COTURN_URL`.

No recording; no answer-audio upload for scoring (D-019).
