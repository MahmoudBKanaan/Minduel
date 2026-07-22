# Dependency Upgrade Policy

## Scope

This policy applies to every direct, transitive, plugin, build-tool, runtime, container, database, media, mobile, web and infrastructure dependency used by Minduel. The locked baseline is `config/versions.yaml`; dynamic versions are prohibited.

## Security patch rule

A security patch update MAY be proposed on an expedited schedule, but MUST NOT be merged into a release candidate or deployed until all four controls below have objective evidence:

1. **Compatibility verification:** supported Android, Java, Spring Boot, PostgreSQL, Redis, LiveKit, Node, browser, provider and infrastructure combinations remain compatible; public contracts and historical rule versions remain readable.
2. **Regression verification:** applicable unit, integration, contract, migration, security, privacy, safety, resilience, accessibility/localisation and performance regression suites pass against the exact patch.
3. **SBOM verification:** a new deterministic SBOM is generated, compared with the approved baseline, scanned for known vulnerabilities and licence/provenance changes, and linked to the exact build.
4. **Staging verification:** the production-shaped staging deployment passes smoke, migration, rollback or roll-forward, observability, media/network and operational checks using the release configuration.

Urgency, a vendor severity label, a green dependency bot or successful compilation does not waive these controls. If immediate exposure cannot be tolerated while verification proceeds, Operations uses an approved containment such as disabling the affected feature, blocking a vulnerable version, rotating credentials or restricting traffic.

## Approval and version control

The proposal records the component, current and candidate versions, advisory/CVE, affected paths, compatibility matrix, change notes, risk, rollback plan, test IDs and evidence paths. Security owns vulnerability treatment; the component owner owns technical compatibility; Release approves promotion. Privacy, Safety, Data and Legal review participate when affected.

After all evidence is accepted:

- add the exact version to `config/versions.yaml` or its documented `approved_patches` register;
- regenerate lockfiles, dependency verification metadata, SBOM, third-party notices and provenance;
- update traceability, risk and release-gate records;
- preserve the previous reproducible build and rollback artifacts.

An approved patch entry requires component, exact version, ADR or controlled approval reference, approver identity and reason. It is not a version range and does not authorise later patches.

## Minor, major and end-of-support upgrades

Minor and major upgrades require planned compatibility work, an ADR when architecture or fixed decisions change, data/protocol migration analysis and the complete release-gate evidence applicable to the change. End-of-life dependencies are prohibited in production; replacement work must begin early enough to preserve supported-version coverage.

## Failure and rollback

Any failed compatibility, regression, SBOM or staging check rejects the update. Unexpected production behavior triggers the documented rollback or safe roll-forward plan and incident process. A rollback does not erase the evidence, advisory or upgrade decision.

