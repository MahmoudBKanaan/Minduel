# Local privacy and notification runtime traceability

This document records the implementation evidence for local-readiness checklist items 158–163. It
does not claim the Phase 6 exit while participant operations remain blocked in the normative REST
traceability table.

| Item | Authoritative implementation | Verification | State |
| --- | --- | --- | --- |
| 158 | `PrivacyNotificationRuntimeService` verifies recent authentication, assembles an owned JSON ZIP from PostgreSQL, advances audited request states, exposes an expiring HTTPS URL, and serves the file through an authenticated ownership-checked controller. | privacy module tests; `MinduelApplicationTest` request/status/download smoke | complete |
| 159 | The deletion transaction restricts and deletes the account, revokes sessions/devices/push tokens, clears Redis queue/presence/media keys, publishes identity/media revocation, erases the deterministic analytics pseudonym, and records a one-way tombstone plus audit. | privacy persistence tests; `MinduelApplicationTest` deletion and tombstone assertions | complete for the current local adapters |
| 160 | Preferences and encrypted push credentials use PostgreSQL, mutations are idempotent, mandatory security delivery cannot be disabled, and `LocalNotificationPort` records provider-free local delivery receipts. | 66 notification tests; `MinduelApplicationTest` preference/push replay smoke | complete |
| 161 | `/v1/status` is public, uses the shared UTC clock and configured minimum protocol/maintenance values, and the Android startup ViewModel consumes it before navigation. | status API tests; `MinduelApplicationTest`; Android startup implementation | complete |
| 162 | The running dependency-backed smoke now covers status, preferences, push registration, export/status/download, and deletion. The remaining blocked operations in `participant-rest-traceability.md` have not all passed a running controller smoke. | `MinduelApplicationTest` | incomplete |
| 163 | Positive, negative, authorization, validation, and idempotency unit/API coverage exists by module, but every OpenAPI operation does not yet have a concrete runtime path. | participant REST traceability table | incomplete |

Local exports are written outside the repository by default under the operating-system temporary
directory. Set `minduel.privacy.export-directory` to an ignored local path when a stable artifact
location is needed. `minduel.privacy.public-api-base` controls the HTTPS URL returned to clients.
