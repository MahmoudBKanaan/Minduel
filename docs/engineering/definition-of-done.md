# Definition of Done

A task MUST NOT close until every applicable condition below is complete, reviewed and linked from the task. A waiver requires the approval and controlled exception process required by the Knowledge Base; silence is not a waiver.

## Completion conditions

- **Compiled code:** Every affected production and test target compiles using the pinned build configuration. Generated sources and contract clients are reproducible.
- **Passing tests:** Required unit, integration, contract, security, privacy, accessibility, resilience and regression tests pass. No skipped, quarantined or flaky result is treated as passing without an approved exception.
- **Formatted sources:** Source, configuration, schema and documentation formatting checks pass, and no unrelated formatting churn is included.
- **Scans:** Applicable dependency, secret, static-analysis, mobile, container and infrastructure scans complete. Findings are remediated or covered by approved, time-bounded risk acceptance.
- **Migration verification:** Database, cache, content, protocol and configuration migrations are forward-tested; rollback or roll-forward is rehearsed; compatibility and historical-version preservation are verified. Record “Not applicable” with justification when no migration exists.
- **Documentation:** User, operator, API, architecture, security, privacy, safety and support documentation affected by the change is current.
- **Traceability:** Requirement IDs link to the final implementation paths, configuration, test IDs, evidence and release status. The traceability validator passes.
- **Evidence:** Objective evidence is stored at stable repository or controlled-system paths, identifies the tested build and environment, and is reviewable by release approvers.

## Closure decision

The engineering owner confirms compilation, formatting, tests, scans and migration results. The Product Owner confirms acceptance criteria. Security, Privacy, Safety, Data and Operations owners approve their applicable impacts. The task closes only after the evidence links and approver identities are recorded.

A local demonstration, code review, merged change or written claim does not independently establish Done. Failed or unexecuted checks keep the task open. Completion of a task does not by itself satisfy the commercial release gates.

