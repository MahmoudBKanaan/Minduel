# Definition of Ready

A coding task MUST NOT start until every item below is explicit, reviewed and recorded in the backlog item. “To be determined,” an empty field or an implied answer does not satisfy readiness.

## Required readiness record

- **Requirement IDs:** Reference one or more valid D, FR, BR, NFR, SEC, PRIV, VAL, OPS or RG identifiers from the normative Knowledge Base and traceability register.
- **Exact files:** List every file expected to be created, modified or deleted. Identify generated artifacts and ownership boundaries.
- **Contracts:** Identify affected REST, WebSocket, event, media, persistence and external-provider contracts, including compatibility obligations.
- **Schema impact:** State the database, cache, message, configuration and content-schema impact. If none, record “No schema impact” with the reason.
- **Security and privacy impact:** Record threat, authorization, validation, abuse, data-purpose, minimisation, retention, residency and access-control impacts. Link the required security/privacy review or explicitly justified no-impact assessment.
- **Acceptance criteria:** Define objective, observable outcomes, including failure behavior, accessibility, English/Arabic behavior and release-gate consequences where applicable.
- **Test plan:** Identify test IDs and the required unit, integration, contract, security, privacy, resilience and manual evidence. State fixtures, environments and acceptance thresholds.

## Readiness decision

The Product Owner confirms scope and acceptance criteria. The responsible engineering owner confirms files, contracts, schemas and test feasibility. Security and Privacy approvers participate whenever their impact fields are not “No impact.”

A task is **Ready** only when all required fields are complete, requirement IDs are valid, dependencies and approvers are known, and its traceability row can link the planned implementation, tests and evidence. The readiness decision, reviewer and date MUST be recorded.

If scope changes after work begins, coding pauses for the affected portion until this record and its approvals are updated. Readiness does not waive any ADR, risk acceptance, policy exception, Knowledge Base update or release gate.

