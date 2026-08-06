# Minduel E2E scenarios

KB journeys implemented as scenario YAML + Playwright / Appium / Maestro + backend-control.

| Scenario | Language | Clients | KB |
|----------|----------|---------|-----|
| `first-run-en` | en LTR | 1 | §8.1 |
| `first-run-ar` | ar RTL | 1 | §8.1, §34 |
| `random-match` | en | 2 | §8.2 (staging run 2196) |
| `competition-match` | en | 2 | §8.3 (create 2197, staging 2198) |
| `ten-round-all-fair` | en | 2 | §8.4 / §14 (2199 create, 2200 staging) |
| `three-strike-penalty` | en | 2 | §14.4–14.5 (2201 create, 2202 staging) |
| `five-strike-loss` | en | 2 | §14.5 auto-loss (2203 create, 2204 staging) |
| `double-disqualification` | en | 2 | D-014 (2205 create, 2206 staging) |
| `tie` | en | 2 | equal adjusted scores, 0 XP (2207 create, 2208 staging) |
| `disconnect-reconnect` | en | 2 | grace loss, snapshot/replay (2209 create, 2210 staging) |
| `disconnect-expiry` | en | 2 | grace expires, 0 forfeit XP (2211 create, 2212 staging) |
| `report-block` | en | 2 | leave, report, block, no rematch (2213 create, 2214 staging) |
| `privacy-export` | en | 1 | request/build/download/expire (2215 create, 2216 staging) |
| `account-deletion` | en | 1 | delete, revoke, clear, complete (2217 create, 2218 staging) |
| `moderation-appeal` | en | 2+admin | report → action → notice → appeal → decision (2219 create, 2220 staging) |
| `maintenance-update` | en | 1 | partial maintenance + min protocol (2221 create, 2222 staging) |

## Invariant monitor (2223)

`common/invariant_monitor.py` — fails on early score reveal, live strike fields,
duplicate round, divergent sequence, duplicate result, or duplicate experience.

## All journeys EN/AR (2224)

`tools/tests/run_all_e2e_journeys.py` — plans every user-facing journey in EN and AR
(where content exists). Default plan mode does not execute devices.

## Evidence policy

Screenshots, client events, server traces and database assertions are captured under
`build/evidence/e2e/<scenario>/` with redaction (`common/redaction.py`). Forbidden:

- Bearer/JWT tokens, passwords
- Production emails
- Raw affinity vectors
- Call audio / recording

## Runner

```text
python minduel/tools/tests/run_e2e_scenario.py <first-run-en|first-run-ar|random-match>
```

Default **plan** mode. Staging **execute** requires release APK/image, `MINDUEL_STAGING_BASE_URL`,
and devices; commercial gates stay NOT_READY until evidence is approved.
