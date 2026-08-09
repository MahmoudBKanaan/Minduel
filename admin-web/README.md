# Minduel Control Studio

The administration SPA for the local Minduel stack. It authenticates through the separate `/admin/v1` backend boundary and uses server-provided permissions, PostgreSQL-backed resources, optimistic concurrency, step-up authentication, and immutable audit records. Runtime code does not import deterministic studio fixtures.

## Local operation

Use the authoritative root lifecycle command to build and start the backend, SPA, PostgreSQL and the rest of the local topology:

```bash
python scripts/local_stack.py start
```

Then open `https://admin.minduel.local`. The nginx container serves the static bundle and proxies only `/admin/v1/` (plus the documented `/admin-api/` alias) to the backend. Participant API and WebSocket routes are not exposed on the administrator origin.

For standalone frontend work, the pinned tools are Node.js `24.18.0` and pnpm `11.4.0`:

```bash
pnpm install --frozen-lockfile
pnpm dev
```

The development server uses port 9001. Ports 8080 and 8081 remain unused.

## Security boundary

- The browser restores only an opaque administrator session token and obtains roles and permissions from `/admin/v1/auth/me`.
- The backend enforces role, purpose, object, state, version, and step-up requirements.
- Content approval is separated from authorship.
- All privileged reads and writes carry a declared purpose and correlation context for audit.
- The CSP permits only same-origin scripts, styles, fonts, images, API requests, and WebSocket connections. Inline attributes, frames, forms, object content, `data:` resources, arbitrary remote origins, and wildcard sources are denied.
- Administrator and participant routes, authorization policies, and nginx locations remain distinct.

## Verification

```bash
pnpm typecheck
pnpm lint
pnpm test
pnpm build
pnpm test:e2e
```

Vitest includes MSW-backed repository and component contract tests. Playwright's ordinary shell test is non-mutating. The Phase 10 suite is deliberately opt-in because it writes synthetic records to the isolated local PostgreSQL database:

```powershell
$env:PLAYWRIGHT_LIVE_ADMIN = "1"
$env:PLAYWRIGHT_BASE_URL = "https://admin.minduel.local"
$env:MINDUEL_E2E_MODERATION_CASE_ID = "<seeded-actionable-case-uuid>"
$env:MINDUEL_E2E_APPEAL_ID = "<seeded-open-appeal-uuid>"
$env:MINDUEL_E2E_PRIVACY_REQUEST_ID = "<seeded-submitted-request-uuid>"
pnpm playwright test src/test/e2e/phase10-live.spec.ts
```

The live suite creates and independently approves content through the SPA, performs moderation and appeal operations, processes a privacy request, changes a typed feature flag through the SPA, verifies immutable audit evidence, and proves a Content Editor is denied audit access. It reads the ignored root `.env.local` admin-provider key unless `ADMIN_LOCAL_PROVIDER_KEY` is supplied explicitly. No credential is logged or embedded in the bundle.

Phase 10 is exited only when this live suite passes against a healthy full local stack. A skipped live suite is not acceptance evidence.
