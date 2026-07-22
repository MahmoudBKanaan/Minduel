# Contributing to Minduel

All contributions are governed by the normative Knowledge Base, fixed construction decisions, Definition of Ready and Definition of Done.

## Branches

- Branch from an up-to-date protected `main`.
- Use a short-lived branch named `type/requirement-id-description`, for example `fix/SEC-004-token-replay`.
- Do not commit directly to `main`, rewrite shared history or merge with unresolved release-scope conflicts.
- Rebase or merge `main` according to repository policy before final review.

## Commits

- Keep commits reviewable, cohesive and free of secrets, generated noise and unrelated formatting.
- Use an imperative subject and reference at least one requirement or governance ID in the commit body.
- Record breaking contracts, migrations, security/privacy impact and generated artifacts.
- Release commits and tags follow the signed-tag policy.

## Review

- Open a pull request linking the backlog item, requirement IDs, exact files, ADRs/exceptions and acceptance criteria.
- Obtain CODEOWNERS approval for every affected sensitive area. Authors cannot provide an independent approval where the KB requires separation.
- Resolve code, design, test, policy and KB conflicts through an approved ADR and controlled KB update.
- Security, privacy, safety, data migration, localisation and operations reviewers participate when applicable.

## Tests

- Execute the exact task verification command and all applicable unit, integration, contract, security, privacy, migration, accessibility and regression checks.
- Record command, revision, environment, exit code and report path.
- Do not claim tests passed when they were not run. Skips or failures require an approved exception and remain visible.
- Keep tests traceable to requirement and test IDs.

## Evidence

Store objective release evidence under `build/evidence/<releaseId>/<category>/<artifact>` with build commit, configuration hash, environment, UTC timestamp and outcome. Generate directory SHA-256 manifests and link stable paths from traceability and release gates.

A pull request may merge only when its Definition of Done is satisfied. Merge does not itself approve production release.

