# Git and Signed-Tag Release Policy

## Protected main branch

`main` is the sole release integration branch. Direct pushes, force pushes and deletion MUST be disabled on the repository host. Changes arrive through reviewed pull requests with required CODEOWNERS approvals, status checks, traceability validation and resolved conversations.

The required host settings are machine-readable in [`config/repository/branch-protection.yaml`](../../config/repository/branch-protection.yaml). Source policy is not proof of host enforcement: the `hostEnforcement` and evidence fields MUST remain pending until an authenticated repository-rules response and a pull-request enforcement exercise are retained. A local branch or commit never satisfies that evidence requirement.

Normal development uses a short-lived branch named `codex/<purpose>` or another approved team prefix. The branch is pushed, CI runs, CODEOWNERS and other required reviewers approve, conversations are resolved, and the pull request is merged without bypassing checks. Emergency changes follow the dedicated emergency workflow and do not disable protection.

## Release tags

Every release is identified by an annotated, cryptographically signed tag named `v<major>.<minor>.<patch>`. Lightweight or unsigned release tags are prohibited.

The Release Authority creates the tag from the approved commit only after all applicable release gates are READY:

```bash
git tag -s vX.Y.Z -m "Minduel vX.Y.Z"
git tag -v vX.Y.Z
```

The signing key must belong to a named authorised release signer, be hardware-backed or equivalently protected, have verified identity and expiry/revocation procedures, and be registered in the controlled release-key inventory. CI MUST verify the tag signature, approved signer fingerprint and exact commit before publishing.

Tags are immutable. A released tag MUST NOT be moved, replaced or deleted. A correction receives a new version/tag. Compromise triggers key revocation, incident response, artifact suspension and a newly signed replacement release.

## Evidence

Preserve the verified tag, commit hash, signer fingerprint, signature-verification output, build provenance, SBOM and artifact digests under the canonical release evidence path. Git history or a valid signature alone does not establish production readiness.
