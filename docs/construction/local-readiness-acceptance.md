# Minduel Local-Readiness Acceptance

| Field | Value |
|---|---|
| Control ID | `MINDUEL-LOCAL-READINESS-ACCEPTANCE` |
| Version | `1.0` |
| Status | `NOT_READY` |
| Scope | Full local operation only |
| Normative product baseline | [Minduel Knowledge Base Version 2.0](../knowledge-base/Minduel_KB_V2.0.md) |
| Commercial-release controls | [Release gates](../release/release-gates.yaml) and [operational readiness](../release/operational-readiness.yaml) |

## Purpose

This document defines the minimum acceptance boundary for considering the Minduel system fully operational in a local environment. It is an acceptance definition, not evidence that any criterion has passed. Local readiness is achieved only when every criterion below is demonstrated together against the canonical repository using synthetic or explicitly approved local data.

## Full local-operation completion definition

The system is considered fully operational locally only when:

- One documented command builds and starts PostgreSQL/pgvector, Redis, Spring Boot, the administration SPA, self-hosted LiveKit, TURN, reverse proxy, mail capture, and observability services.
- Two Android emulators or physical Android devices can authenticate, complete onboarding and assessment, discover or select a competition, enter a queue, match, connect through self-hosted LiveKit audio, complete a ten-round battle, score each other, submit Fair/Unfair responses, see the correct result/progression, reconnect after interruption, and use mute/leave/report/block.
- The administration SPA authenticates through an authoritative local admin backend, reads and mutates real local data, enforces server-side roles, writes audit records, and supports content, moderation, privacy, configuration, and operational workflows.
- All durable state is stored in PostgreSQL, all approved ephemeral coordination uses Redis, audio is carried only by LiveKit/WebRTC, and tests use synthetic/local data only.
- No participant or administrator workflow relies on hard-coded UI fixtures, dry-run launchers, pending release artifacts, manual database edits, or LiveKit Cloud.

All five criteria are mandatory and conjunctive. Partial vertical slices, isolated component tests, mocked transports, fixture-backed screens, successful compilation, or previously generated reports do not establish local readiness.

## Required acceptance evidence

A local-readiness claim SHALL identify an immutable repository commit and include reproducible evidence for all of the following:

1. The documented orchestration command and its clean-start result, including service health and dependency readiness.
2. A two-participant Android end-to-end run covering the complete workflow above, including real self-hosted audio, reconnect behavior, and safety controls.
3. An administration end-to-end run proving authoritative authentication, server-side authorization, real-data reads and mutations, and durable audit records.
4. PostgreSQL, Redis, and LiveKit/WebRTC boundary verification proving that each class of state or traffic uses only its approved system.
5. Automated and manual checks proving that fixtures, dry-run paths, manual database intervention, pending release artifacts, and LiveKit Cloud are not runtime dependencies.

Evidence SHALL record the command, commit, environment, timestamps, result, relevant logs or reports, and reviewer identity. A prior result may be reused only under the rules in [Task Execution and Evidence Freshness](../engineering/task-execution.md).

## Important scope boundary

This checklist ends at full **local** operation. It does not claim commercial-production readiness.

Public launch still requires the separate legal, privacy, security, moderation, high-availability, disaster-recovery, capacity, store, and organizational release gates in the Knowledge Base and controlled release manifests. Local-readiness evidence MUST NOT be represented as satisfying, waiving, replacing, or reducing those gates. The commercial release status remains independently controlled and is currently `NOT_READY`.

## Audit baseline used to construct this acceptance definition

The following supplied audit observations explain why the acceptance criteria are end-to-end and evidence based. They are a historical planning baseline, not automatically the current repository state and not proof of a remaining defect:

- The supplied repository was split across separate archives instead of one canonical monorepo.
- The Android participant app existed inside a nested `app.zip` and was not assembled correctly at repository root.
- The backend contained extensive domain, controller, persistence, contract, migration, and test code; bundled reports recorded thousands of passing tests, but the complete Spring application context was not proven to start with all production/local adapters.
- The Android app had many Compose screens and a large app ViewModel, but lacked a real WebSocket transport and a real LiveKit media implementation.
- The administration SPA was a substantial visual prototype but used deterministic fixture data and simulated authorization rather than authoritative admin APIs.
- The infrastructure archive contained a strong Compose concept, but image builds, port mappings, runtime properties, migrations, reverse proxying, device reachability, and service wiring required repair.
- Self-hosted LiveKit and TURN configuration existed, but backend room management, client media connection, E2EE integration, and end-to-end audio were incomplete.

Each observation SHALL be re-evaluated against the current canonical repository before it is used to plan or close implementation work.

## Acceptance decision

The local-readiness status remains `NOT_READY` until every mandatory criterion has current evidence tied to the same immutable commit and the evidence has been reviewed. No individual phase, test suite, report, or component owner may mark the system locally ready on its own.

Commercial-production readiness is always a separate decision governed by the Knowledge Base and release controls.
