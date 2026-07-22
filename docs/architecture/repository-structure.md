# Repository Structure

Application code MUST live only in its assigned project directory. Root files are repository metadata, governance entry points and thin orchestration only; placing Android, backend, web or infrastructure implementation directly at the root or in another project's directory is prohibited.

| Root directory | Assigned contents |
|---|---|
| `android/` | Kotlin Android application, Android resources, mobile tests and Android build configuration |
| `backend/` | Java/Spring Boot modular-monolith code, backend tests, migrations and backend build configuration |
| `admin-web/` | Moderation/operations web application and its frontend tests/build configuration |
| `contracts/` | Versioned OpenAPI, WebSocket/event, schema and cross-project contract definitions |
| `infrastructure/` | Terraform, deployment, observability, LiveKit, network and local Compose configuration |
| `docs/` | Controlled architecture, engineering, security, privacy, safety, risk and release documentation |
| `tests/` | Repository-level, end-to-end and cross-project verification; not application business logic |
| `tools/` | Governance, policy, traceability, release and evidence utilities |
| `scripts/` | Thin cross-platform orchestration wrappers and their shared command plan |
| `config/` | Repository-wide controlled defaults and policy configuration, with no secrets |
| `build/evidence/` | Generated release evidence organised by release ID and category |
| `LICENSES/` | Generated third-party notices and reviewed licence material |

Root metadata such as README, security policy, contribution rules, ownership, Git/editor settings, tool pins and Makefile may remain at root. Generated build output stays in each project's ignored build directory; controlled evidence uses only `build/evidence/`.

Cross-project behavior is shared through explicit contracts or deliberately extracted libraries owned by an assigned project. Imports that reach into another project's internal implementation, duplicated business rules and application code in `docs`, `tools`, `scripts`, `tests` or `config` are prohibited.

A boundary change requires an ADR, CODEOWNERS review, dependency-direction analysis and Knowledge Base update when it changes a fixed construction decision.

