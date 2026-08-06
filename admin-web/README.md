# Minduel Control Studio

A desktop React administration **prototype** for Minduel. It models the intended workflows for authorised internal staff who manage content, moderation, privacy operations, support, runtime controls, audit evidence, and release gates.

> This package is not a production administration portal. Authentication, administrator APIs, authoritative RBAC, step-up tokens and immutable audit writes are not implemented by the current backend contract. Do not deploy it to a production environment.

## What is included

- 26 connected administration screens matching the supplied React UI prompt catalogue.
- React 19, TypeScript, React Router, TanStack Query, Material 3-inspired design tokens, and strict TypeScript settings.
- Clearly simulated SSO-to-MFA flow, protected routes and client-side role previews for UI review only.
- Role-aware navigation for Content Editor, Content Reviewer, Moderator, Trust & Safety Lead, Privacy Operator, Support Agent, System Administrator, and Security Auditor.
- English and Arabic direction switching, including RTL shell behaviour.
- Reusable loading, empty, error, forbidden, and stale-version states.
- Working local interactions: route navigation, filtering, selection, dialogs, side sheets, step-up confirmations, role/state/environment preview controls, toasts, and simulated high-risk actions.
- Responsive desktop/tablet layouts and keyboard-visible focus states.
- Existing generated participant API client retained without manual edits.

## Run locally

Requirements:

- Node.js `24.18.0`
- pnpm `11.4.0`

```bash
pnpm install --frozen-lockfile
pnpm dev
```

Open the local Vite URL, select **Continue with organisation SSO**, and complete the simulated passkey step.

## Quality commands

```bash
pnpm typecheck
pnpm lint
pnpm test
pnpm build
```

The local generated-client check validates every generated TypeScript client file against the canonical root contract at `../contracts/openapi/minduel-v1.yaml`.

## Backend integration status

The supplied OpenAPI contract and generated React client currently expose participant-facing endpoints, not the privileged administrator endpoints required by these 26 screens. Therefore, the administration UI uses deterministic, privacy-safe staging fixtures in `src/features/studio/data.ts` and local interaction state. It does not pretend that privileged actions have reached the backend.

Client-side route checks only prevent accidental cross-role rendering in this prototype. They are not an authorisation boundary; every future administrator endpoint must enforce authenticated role, purpose, object, state and step-up requirements server-side.

The existing generated client is checked in under `src/api/generated`. When controlled administrator contracts are added, replace the fixture reads and simulated mutations with repository functions backed by the generated admin client, while retaining the current page and state components.

See:

- `docs/SCREEN_MAP.md`
- `docs/BACKEND_INTEGRATION.md`
- `docs/VALIDATION_REPORT.md`

## Security and product boundaries represented in the UI

- Minduel is adult-only and pseudonymous.
- Calls are not recorded and answer audio is not uploaded for scoring.
- Scoring is reciprocal peer scoring, not AI answer scoring.
- High-risk actions visibly require step-up authentication, independent approval, reasons, version checks, and immutable audit expectations.
- Queue and table data are minimised and synthetic.
- Production launch status is represented as gated, not assumed complete.
