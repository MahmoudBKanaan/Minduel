# Minduel

Minduel is a pseudonymous, adult-only, real-time two-person audio competition and social-conversation product. It is a game, not a medical, psychological, diagnostic, employment, credit, insurance, legal or educational assessment.

## Architecture

The normative target architecture is:

- Android: Kotlin, Jetpack Compose, single-activity, unidirectional data flow.
- Backend: modular Spring Boot monolith on Java.
- Durable data: PostgreSQL with pgvector where justified.
- Ephemeral coordination: Redis for queues, presence, leases, rate limits and coordination only.
- Live control: WebSocket; durable resources: REST.
- Audio: encrypted WebRTC through LiveKit; REST and WebSocket never carry live audio.
- Scoring: reciprocal opponent-only peer scoring. AI scoring, ASR scoring, generated answer keys and answer-audio scoring are prohibited.
- Governance: controlled Knowledge Base, ADRs, traceability, release gates and immutable historical rule versions.

The repository currently contains the controlled Knowledge Base, governance specifications, validators and their tests. Production Android, backend, database and infrastructure build modules have not yet been added.

## Prerequisites

For the current governance toolchain:

- Python 3.11 or later
- PyYAML
- pytest, when tests are authorised to run
- Git with LF normalisation support

Future production modules must use the pinned versions and upgrade policies defined by the controlled Knowledge Base and dependency-management files.

## Quick start

From this directory:

```bash
python tools/traceability/validate_traceability.py
python tools/release/validate_release_gates.py
python tools/policy/scan_prohibited_components.py .
```

These commands validate documentation and policy controls. They do not build or certify a production application. The release-gate manifest intentionally remains `NOT_READY` until objective evidence and approvals exist.

## Build

There is no production application build command yet because Android and backend modules are not present. Do not invent or document a passing production build. When modules are introduced, their pinned Gradle commands, required JDK, configuration and evidence paths must be added here and traced to the Knowledge Base.

Evidence integrity manifests can be generated for a release directory with:

```bash
python tools/evidence/write_evidence_manifest.py build/evidence/<releaseId>
```

## Test

When execution is authorised, run the governance suites from this directory:

```bash
python -m pytest tools/traceability
python -m pytest tools/release
python -m pytest tools/policy
python -m pytest tools/evidence
```

A task-specific verification command takes precedence. Never claim tests passed when they were not executed; preserve reports under `build/evidence/<releaseId>/<category>/`.

## Production warning

**This repository is not evidence of production readiness and is not approved for commercial release.** Documentation, validators and unexecuted tests do not prove implementation, security, privacy, legal compliance, safety, reliability, accessibility or assessment validity.

No public launch may occur until every applicable release gate has objective evidence and named approval, including legal review, DPIA, contracts, moderation staffing, bilingual human review, participant research, independent penetration testing and final release approval.

