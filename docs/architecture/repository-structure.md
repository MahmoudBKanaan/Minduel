# Canonical Repository Structure

`D:/Documents/Minduel` is one Git repository and one canonical source root. Application code MUST live only in its assigned project directory. Root files are repository metadata, governance entry points, manifests, and thin orchestration only.

This map implements Appendix F of the [Minduel Knowledge Base Version 2.0](../knowledge-base/Minduel_KB_V2.0.md). The Knowledge Base structure is recommended rather than byte-for-byte prescriptive; deliberate deviations are recorded below.

## Root directory map

| Root directory | Assigned contents |
|---|---|
| `.github/` | CI, security, release, review, and repository-policy workflows |
| `android/` | Kotlin/Gradle Android participant application, Compose features, mobile platform adapters, resources, and Android build logic |
| `backend/` | Java/Maven Spring Boot modular monolith, Flyway migrations, backend tests, and the runnable application module |
| `admin-web/` | React/TypeScript/pnpm administration SPA, frontend tests, and its container definition |
| `contracts/` | Versioned OpenAPI, WebSocket command/event, JSON Schema, and cross-component examples |
| `infrastructure/` | Local Compose, self-hosted media/network configuration, observability, and production-shaped Terraform |
| `docs/` | Controlled Knowledge Base plus architecture, ADR, engineering, security, privacy, risk, operations, quality, construction, and release documentation |
| `tests/` | Repository-level contract, end-to-end, performance, security, infrastructure, governance, and resilience verification |
| `tools/` | Governance, policy, traceability, dependency, release, evidence, container, and security utilities |
| `scripts/` | Thin Bash, PowerShell, and Python orchestration entry points |
| `config/` | Repository-wide controlled defaults, schemas, policies, and the machine-readable component manifest; no secrets |
| `content/` | Reviewed/versioned product-content packages intended for runtime import or publication |
| `research/` | Assessment/content research protocols, analysis code, schemas, and synthetic research fixtures |
| `release/` | Machine-readable release-gate and evidence schemas that are not generated evidence |
| `LICENSES/` | Reviewed third-party notices and generated notice output where explicitly controlled |
| `The Intro Questions/` | Preserved source provenance for the supplied ACP-1 candidate content and design assets; not a runtime loading path |
| `build/evidence/` | Generated evidence organised by immutable release ID; ignored until produced by an authorised verification run |

Root metadata includes `README.md`, `CODEOWNERS`, contribution/security policies, tool-version pins, Git/editor settings, the Makefile, and the repository manifest pointer. Nested project ZIP files, generated outputs, dependency installations, secrets, machine-local configuration, and duplicate Knowledge Base exports are prohibited.

## Component layout

```text
minduel/
|-- android/
|   |-- app/
|   |-- core-*/
|   |-- feature-*/
|   `-- build-logic/
|-- backend/
|   |-- application/
|   |-- identity/ consent/ profile/ assessment/
|   |-- catalogue/ matchmaking/ battle/ progression/
|   |-- safety/ privacy/ notification/ administration/
|   `-- common/ audit/ analytics/ test-support/
|-- admin-web/
|-- contracts/
|   |-- openapi/
|   `-- websocket/
|-- infrastructure/
|   |-- compose/
|   |-- livekit/ coturn/ postgres/ redis/
|   |-- observability configuration
|   `-- terraform/
|       |-- modules/
|       `-- environments/
|-- docs/
|-- tests/
|-- tools/
|-- scripts/
|-- config/
|-- content/
|-- research/
|-- release/
`-- LICENSES/
```

## Deliberate deviations from Knowledge Base Appendix F

| Deviation | Rationale and control |
|---|---|
| Android `core-*` and `feature-*` directories are flat rather than nested below `core/` and `feature/`. | Gradle project IDs retain the logical `:core:*` and `:feature:*` namespaces while flat physical directories avoid a disruptive move of the extracted project. `android/settings.gradle.kts` is authoritative for the mapping. |
| Android contains additional consent, discovery, history, privacy, session, settings, startup, language, onboarding, database, datastore, media, realtime, security, testing, and design-system modules. | These implement requirements already present in the Knowledge Base; they do not expand the product scope. |
| Backend includes `common`, `test-support`, `privacy`, `audit`, and `analytics` modules in addition to the Appendix F examples. | These isolate shared primitives and existing privacy/audit/analytics requirements within the modular monolith. They are not independent deployable services. |
| Terraform lives under `infrastructure/terraform/{modules,environments}` rather than placing `modules/` and `environments/` directly below `infrastructure/`. | The extra namespace separates declarative cloud infrastructure from local Compose and self-hosted media configuration. |
| `scripts/`, `tools/`, `config/`, `content/`, `research/`, `release/`, and `LICENSES/` are additional controlled roots. | They hold repository-wide orchestration, governance, controlled content/research, release schemas, and licence material without mixing application business logic into those directories. |
| `The Intro Questions/` retains the original supplied ACP-1 source layout. | It is preserved for provenance only. Runtime code MUST consume reviewed, versioned material from `content/`; migration or removal of this provenance directory requires content-owner review. |
| `OutDatedFiles/`, `Screens/`, and `ToDoList.docx` may remain locally but are ignored and are not part of the canonical tracked repository. | They are delivery/reference material, not build inputs. No build, test, container, or runtime path may depend on them. |

## Boundary rules

- Cross-component behavior is shared through explicit contracts or deliberately extracted libraries owned by one component.
- Imports into another component's internal implementation, duplicated business rules, and application business logic under `docs/`, `tools/`, `scripts/`, `tests/`, or `config/` are prohibited.
- Generated build output stays in ignored component build directories. Controlled release evidence is generated only under `build/evidence/<release-id>/`.
- A boundary change requires an ADR, CODEOWNERS review, dependency-direction analysis, and a Knowledge Base update when it changes a fixed construction decision.
