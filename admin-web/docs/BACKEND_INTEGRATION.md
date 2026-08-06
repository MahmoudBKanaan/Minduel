# Backend integration notes

## Current boundary

The frontend is aligned to the supplied codebase but does not invent administrator REST endpoints that are absent from the supplied OpenAPI contract. The current contract is retained in `contracts/openapi/minduel-v1.yaml`, and the generated participant client remains in `src/api/generated`.

Administration pages currently read deterministic staging records from `src/features/studio/data.ts`. Mutating controls update local component state or show an auditable confirmation toast. This makes the entire review flow interactive while keeping the transport boundary honest.

## Recommended controlled integration

Add a separate versioned administrator contract, such as `contracts/openapi/minduel-admin-v1.yaml`, then generate a dedicated client under `src/api/admin-generated`.

Introduce repositories per bounded area:

- `contentRepository`: competitions, questions, assessment pack, review decisions, version diffs.
- `moderationRepository`: reports, cases, sanctions, evidence references, appeals.
- `privacyRepository`: requests, exports, deletion orchestration, processors, legal holds.
- `supportRepository`: exact account lookup, sessions, technical state, safe support actions.
- `configurationRepository`: feature flags, runtime configuration, kill switches, optimistic versions.
- `auditRepository`: immutable event search, detail, integrity proof, authorised exports.
- `releaseRepository`: release candidates, gates, evidence, sign-offs, rollback readiness.

## Transport and state rules

- Use TanStack Query for server state and query invalidation.
- Send idempotency keys for high-risk commands.
- Carry optimistic version/ETag values on mutable configuration and content drafts.
- Treat `409` as a stale-version conflict and render the existing stale-state banner.
- Treat `403` as role denial without exposing hidden capability details.
- Require a step-up token for activation, sanction, export issue, deletion approval, production configuration, kill-switch, and release-sign-off operations.
- Preserve correlation IDs in safe technical support rows.
- Never place live audio, participant secrets, raw authentication claims, or hidden anti-abuse thresholds in admin responses.

## Existing backend-aligned models represented

The runtime configuration screen models the current codebase shape: stable UUID/key identity, typed JSON envelope, schema version, environment scope, optimistic version, updater, and timestamp. The feature-flag screen similarly represents environment, enabled state, typed value, version, owner, rollout, and auditable updates.
