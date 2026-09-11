# Local acceptance 342–348

Date: 2026-08-09
Result: **NOT READY**

This record covers the requested final local checks. It is intentionally fail-closed: a healthy
container is not treated as proof that a participant or administrator workflow works.

## 342 — Manual administrator acceptance

The administration SPA was rebuilt and opened in a browser through a loopback acceptance proxy.
Local administrator authentication succeeded against the real backend. An expired administrator
session returned the browser to the login page without exposing backend detail.

Authoritative read results were:

| Area | Authentication | Operation |
|---|---:|---:|
| Content | 200 | 400 |
| Moderation | 200 | 400 |
| Privacy | 200 | 400 |
| Configuration | 200 | 400 |
| Operations | 200 | 500 |
| Audit | 200 | 400 |

A moderator attempting the content operation received 403, so the tested server-side role denial
worked. The authorized workflows did not pass, therefore item 342 is incomplete. The SPA client
also required a fix to bind the native browser `fetch` function before authentication could work.

## 343 — Failure and recovery drill

| Drill | Safe behavior | Recovery | Result |
|---|---|---|---|
| Stop Redis | Backend readiness incorrectly remained `UP` | Redis returned healthy | FAIL |
| Stop LiveKit | Backend readiness incorrectly remained `UP` | LiveKit returned healthy | FAIL |
| Restart backend | Service drained/restarted and returned healthy | Readiness returned `UP` | PASS |
| PostgreSQL backup/restore | Fresh temporary volume restored and invariants matched | Temporary resources removed | PASS |
| Expire admin session | SPA returned to login | A new local session can authenticate | PASS |

The PostgreSQL restore evidence is in `build/evidence/phase-4/local-restore-test.json`. Readiness not
reflecting Redis or LiveKit loss is a local-readiness blocker.

## 344 — Restricted artifact scan

`scripts/verify_local_artifact_redaction.py` scanned 390 text/archive payloads under the local
evidence roots. The final report is
`build/evidence/local-final-acceptance/artifact-scan.json` and passed with zero findings and no
audio artifacts. Generated Playwright failure artifacts that had captured a now-revoked session
header were deleted, and the affected local credentials were rotated before the final scan.

## 345 — LiveKit Cloud independence

No `livekit.cloud` or `cloud.livekit.io` references were found in runtime source/configuration.
The running backend uses the Docker-network control endpoint `http://livekit:7880` and the client
signaling hostname `wss://livekit.minduel.local`. This establishes configuration independence; the
two-device media acceptance required to prove complete runtime independence is still not available.

## 346 — Synthetic and resettable local data

The running database reported the controlled local seed, 24 questions with source
`synthetic-local-catalogue-v1`, two participant profiles, and eight local administrator roles.
`make local-reset` delegates to the guarded local stack reset, which removes Compose-project volumes
only after explicit confirmation. The destructive reset was not executed during this acceptance
run because evidence inspection was sufficient and preserving the current local state was safer.

## 347 — Traceability status

`docs/traceability/local-readiness-status.json` contains all 220 registered requirements and all
766 catalogued executable tests. The overlay does not infer production-only status and does not
equate a present test file with executed evidence. At this checkpoint all requirements remain
`BLOCKED_UNVERIFIED`; all catalogued tests are `IMPLEMENTED_NOT_EVIDENCED` until direct report-to-test
linkage is available. Consequently item 347 is not complete.

## 348 — Readiness record

A `LOCAL-READY` declaration cannot be signed truthfully. The fail-closed writer instead emits an
integrity-sealed `LOCAL-READINESS-BLOCKED` record until administrator acceptance, dependency readiness,
two-device participant/media acceptance, and direct traceability evidence all pass.
