# Minduel Control Studio

The administration SPA for the local Minduel stack. It authenticates through the separate `/admin/v1` backend boundary and uses server-provided permissions, PostgreSQL-backed resources, optimistic concurrency, step-up authentication, and immutable audit records. Runtime code does not import deterministic studio fixtures.

## Local operation

Use the authoritative root lifecycle command to build and start the backend, SPA, PostgreSQL and the rest of the local topology:

```bash
python scripts/local_stack.py start
```

Then open `https://admin.minduel.local`. The nginx container serves the static bundle and proxies only `/admin/v1/` (plus the documented `/admin-api/` alias) to the backend. Participant API and WebSocket routes are not exposed on the administrator origin.

## UI development with hot reload

On an already running local stack, enable development mode once from the repository root:

```bash
python scripts/local_stack.py admin-dev
```

Reload `https://admin.minduel.local` once to connect to Vite. Subsequent saved React, TypeScript and CSS edits under `admin-web` appear automatically. React Fast Refresh preserves component state when possible. The source directory is mounted read-only inside Docker; Linux dependencies live in an isolated container volume. File polling supports edits made on Windows.

The ignored `build/local-admin-web-dev.enabled` marker remembers this choice for subsequent `local_stack.py start` calls. After changing dependencies, rerun `admin-dev` to rebuild the development image and renew its dependency volume. UI edits need neither an image build nor a container restart.

Return to the existing static bundle with:

```bash
python scripts/local_stack.py admin-dev --disable
```

To verify the full HTTPS hot-reload path (including React state retention, CSS updates and API connectivity), run `node scripts/check-hmr.mjs` from `admin-web`. It removes its own temporary probe files afterward.

Production builds retain the strict CSP. Only Vite's development HTML permits the inline scripts and styles required by React Refresh and CSS injection. The admin API remains on the same origin; no participant API is proxied through Vite.

For standalone frontend work, the pinned tools are Node.js `24.18.0` and pnpm `11.4.0`:

```bash
pnpm install --frozen-lockfile
pnpm dev
```

Standalone Vite uses host port 9001 and proxies administrator API requests through the local HTTPS admin origin. The container development mode uses internal port 8080 behind the existing HTTPS proxy; it publishes no additional host ports.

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
