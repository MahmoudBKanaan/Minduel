# Minduel

Minduel is a pseudonymous, adult-only, real-time two-person audio competition and social-conversation product. It is a game, not a medical, psychological, diagnostic, employment, credit, insurance, legal, or educational assessment.

This repository is a canonical monorepo containing the participant Android application, Spring Boot backend, administration SPA, API/event contracts, local and cloud infrastructure, tests, governance tooling, controlled content/research, and release documentation.

## Readiness status

| Scope | Status | Meaning |
|---|---|---|
| Repository reconstruction | In progress | Projects are consolidated under one Git root and generated delivery artifacts have been removed. |
| Full local operation | `NOT_READY` | The acceptance definition exists, but the complete two-device audio/admin workflow has not passed. See [local-readiness acceptance](docs/construction/local-readiness-acceptance.md). |
| Commercial production release | `NOT_READY` | Public launch remains blocked by the independent Knowledge Base release gates and required approvals. |

Documentation, successful component tests, or a running subset of containers must not be represented as full local or commercial readiness.

## Architecture and modules

| Path | Technology | Responsibility |
|---|---|---|
| `android/` | Kotlin, Gradle 9.5.1, Jetpack Compose | Participant onboarding, assessment, discovery, matching, battle, safety, privacy, and session UI |
| `backend/` | Java 25, Maven 3.9.16, Spring Boot 4.1 | Modular-monolith REST/control-plane/domain/persistence implementation and Flyway migrations |
| `admin-web/` | React 19, TypeScript 6, Vite 8, pnpm 11.4 | Administration and operations user interface |
| `contracts/` | OpenAPI and JSON Schema | Versioned REST and WebSocket contracts shared by clients and server |
| `infrastructure/` | Docker Compose and Terraform 1.15.5 | PostgreSQL/pgvector, Redis, LiveKit, TURN, observability, and deployment topology |
| `tests/` | pytest, JUnit/Gradle, Vitest/Playwright, Terraform tests | Repository-level and cross-component verification |
| `scripts/`, `tools/` | Python, PowerShell, Bash | Orchestration, policy, traceability, security, evidence, and release utilities |
| `docs/` | Markdown and YAML | Controlled architecture, engineering, risk, security, privacy, operations, construction, and release records |

The complete directory map and deliberate deviations from Knowledge Base Appendix F are documented in [Canonical Repository Structure](docs/architecture/repository-structure.md). Machine-readable component metadata is in [`config/repository-manifest.yaml`](config/repository-manifest.yaml).

## Authoritative controls

- [`docs/knowledge-base/Minduel_KB_V2.0.md`](docs/knowledge-base/Minduel_KB_V2.0.md) is the sole normative Knowledge Base copy.
- [`CONSTRUCTION_MANUAL_ACCEPTANCE.md`](CONSTRUCTION_MANUAL_ACCEPTANCE.md) makes fixed decisions D-001 through D-040 binding.
- [`docs/release/release-gates.yaml`](docs/release/release-gates.yaml) controls commercial-release gate status.
- [`docs/release/git-policy.md`](docs/release/git-policy.md) defines the protected-`main` and signed-release-tag workflow.

## Prerequisites

The exact supported host, Android SDK, wrapper, container, TLS, and device-tool versions are documented in [`docs/engineering/local-toolchain.md`](docs/engineering/local-toolchain.md) and machine-readable in [`config/local-toolchain.yaml`](config/local-toolchain.yaml). The common language pins are also recorded in `.tool-versions`:

- Eclipse Temurin JDK 25 (`25.0.3+9-LTS` baseline)
- Node.js 24.18.0
- pnpm 11.4.0 through Corepack
- Python 3.13.14; `requirements.txt` pins the repository test/tool dependencies
- Terraform 1.15.5
- Docker Engine 29.6.2 with Docker Compose 5.1.4
- Android Studio Quail 2 (2026.1.2), Android SDK Platform 37.0, Build Tools 36.0.0, and adb 36.0.0
- OpenSSL 3.5.7 LTS or mkcert 1.4.4 for local TLS
- Android SDK configured outside version control; `local.properties` must never be committed

The backend and Android projects provide pinned Maven and Gradle wrappers. Local CI additionally requires the scanners listed in `scripts/README.md`.

Run the dependency-free toolchain preflight from the repository root before installing project dependencies. It reports every mismatch in one run and gives a concrete remediation for each failure:

```powershell
./scripts/bootstrap.ps1
```

## Component commands

Run commands from the repository root. On Windows, use `py -3` when `python` is not on `PATH`.

### Backend

```powershell
./backend/mvnw.cmd -f backend/pom.xml --batch-mode --no-transfer-progress verify
```

The runnable entry point is `backend/application/src/main/java/com/minduel/MinduelApplication.java`.

### Android

```powershell
./android/gradlew.bat -p android --no-daemon assemble
./android/gradlew.bat -p android --no-daemon test
```

Create `android/local.properties` locally only when required by the Android tooling. It is ignored and must contain no versioned SDK path.

### Administration SPA

```powershell
corepack enable
pnpm --dir admin-web install --frozen-lockfile
pnpm --dir admin-web verify
```

### Governance and infrastructure

```powershell
py -3.13 scripts/bootstrap_python.py
./.venv/Scripts/python.exe -m pytest tests tools -q
py -3 tools/traceability/validate_traceability.py
py -3 tools/release/validate_release_gates.py
py -3 tools/policy/scan_prohibited_components.py .
terraform -chdir=infrastructure/terraform fmt -check -recursive
```

`scripts/local-ci.ps1 --profile quick|full` is the intended aggregate verification entry point. It regenerates dependencies and build output under ignored paths.

For the Phase 2 fresh-source gate, run `make verify-local-source` on POSIX hosts or `./scripts/verify-local-source.ps1` on Windows. This performs the clean backend JAR build, clean Android local-review APK build, locked admin bundle build, contract checks, Compose static rendering, Terraform formatting, and repository/infrastructure policy tests in one fail-fast sequence.

## Local topology

The authoritative local stack is `infrastructure/compose/compose.yaml`. Its lifecycle generates the ignored root `.env.local` from the documented non-secret defaults in `infrastructure/compose/.env.local.example`, builds the backend and administration images, then starts the pinned services.

| Service | Local interface | Purpose |
|---|---|---|
| PostgreSQL/pgvector | Private `data` network only | Durable system of record and vector retrieval |
| Redis | Private `data` network only | Approved ephemeral queues, leases, presence, and coordination |
| Spring Boot backend | Private `application` network only | REST and WebSocket control plane through the TLS edge |
| TLS edge | `https://*.minduel.local` on profile-selected host port `443` | Participant API/WSS, admin SPA/API, and LiveKit signaling |
| Administration SPA | `https://admin.minduel.local` through the edge | Local administration UI |
| LiveKit | `wss://livekit.minduel.local`, `7881`, `7882/udp` | Self-hosted WebRTC signalling and media |
| TURN | `3478`, `5349`, `49160-49200/udp` | WebRTC relay/fallback |
| Mailpit | Private `application` network only | Synthetic outbound-mail capture |
| OpenTelemetry Collector | Private `observability` network only | Telemetry ingestion |
| Prometheus, Grafana, Loki | Private `observability` network only | Metrics, dashboards, and local logs |

The intended Windows entry point is:

```powershell
py -3 scripts/create_local_env.py --profile emulator
py -3 scripts/create-local-tls.py
# Run the next command once from an elevated PowerShell window:
./scripts/configure-local-hosts.ps1
./scripts/trust-local-ca.ps1
./scripts/start-local.ps1
```

Physical devices use `py -3 scripts/create_local_env.py --profile lan --lan-ip <private-host-ip>` before the same start command. The emulator overlay binds public media/edge ports to loopback and advertises `10.0.2.2`; the LAN overlay binds only the requested private interface and advertises that address. Exact mappings and firewall guidance are documented in [`infrastructure/compose/README.md`](infrastructure/compose/README.md).

`scripts/start-local.ps1` performs the required Compose configuration validation, external-image retrieval, all local image builds, health-conditioned startup, migrations, synthetic seeding, and final exact-service health check. `py -3 scripts/local_stack.py validate` runs only the fail-closed configuration/image preflight. `scripts/reset-local.ps1 --confirm "RESET MINDUEL LOCAL"` is the only lifecycle command that deletes named local volumes.

Use `py -3 scripts/local_stack.py status` (or `scripts/status-local.ps1`) for the local operational
summary. Add `--json` for automation and `--strict` to return non-zero unless all twelve services
are healthy and backend readiness is `UP`. Recovery procedures are indexed in
[`docs/operations/local-phase-12.md`](docs/operations/local-phase-12.md).

The deterministic local database seed is versioned as `minduel-local-v2`. It contains two active bilingual competition releases with twelve non-repeating questions each, two lifecycle-complete ordinary participants, one synthetic OIDC administrator identity for each of the eight portal roles, one completed ten-round battle, and one deletion tombstone. Run `make phase-4-accept` on a running seeded stack to write a host-side backup under ignored `build/local-backups`, restore it into a fresh temporary Docker volume, and verify migration version, seed hash, catalogue, identities, battle, and tombstone state. See [`docs/construction/phase-4-database-acceptance.md`](docs/construction/phase-4-database-acceptance.md).

This command is **not yet an accepted one-command local launch**. Do not rely on it for readiness evidence until the limitations below are repaired and the complete acceptance flow passes.

## Current known limitations

- The backend now runs ordered Flyway migrations through V152 and has an authoritative operational-status service, but the complete application context is still blocked by the missing authoritative `ProviderAssertionPort` adapter. Google/passkey verifier primitives exist, but no runtime adapter assembles them with local credential stores and approved provider configuration; no permissive synthetic authentication stub is used to hide that gap.
- Android currently lacks a production-complete WebSocket transport and self-hosted LiveKit media connection; battle commands can remain pending rather than transmitted.
- The administration SPA still contains fixture-backed prototype workflows and simulated authorization instead of authoritative admin APIs and server-enforced roles.
- The local TLS edge, stable hostnames, CA tooling, and strict local-review Android transport are present; local DNS/CA installation still has to be completed on both acceptance devices, and the complete two-device Android topology remains unproven.
- Backend LiveKit room/grant management, Android E2EE/media wiring, reconnection, and end-to-end audio evidence are incomplete.
- Aggregate commands and a running subset of services are not readiness evidence until the complete acceptance workflow passes.
- No public launch is permitted while controlled commercial release gates remain `NOT_READY`.

## Git workflow

`main` is the release-integration branch. Future work uses short-lived branches, reviewed pull requests, required CI checks, CODEOWNERS review where applicable, and resolved conversations. Direct pushes, force pushes, and deletion of `main` must be disabled on the GitHub repository host.

## Security and local data

Only synthetic/local data may be used in development and tests. Never commit `.env` files, `local.properties`, tokens, recovery codes, certificates, keystores, Terraform state, local databases, dependency installations, or generated reports. If a credential reaches an uploaded or committed file, remove it and revoke or rotate it immediately; deletion alone does not invalidate an exposed credential.
