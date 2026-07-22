# GitHub Actions CI

`.github/workflows/ci.yml` is the required pull-request and protected-branch pipeline. It implements
KB section 28.1 stages 1 through 6 with isolated jobs for source governance, Python/contracts, backend,
admin web, Android, Terraform/policy, security and containers. `CI / required` fails unless every job
succeeds and is the single check intended for branch protection.

Repository Actions variables must provide digest-pinned `JAVA_25_BUILD_IMAGE`,
`JAVA_25_RUNTIME_IMAGE`, `NODE_24_18_BUILD_IMAGE`, `UNPRIVILEGED_WEB_IMAGE` and an approved
`ADMIN_API_BASE_URL`. Missing or tag-only build images fail closed. No long-lived cloud credential is
used by CI.

Third-party actions are pinned to full commit hashes. Tool and application versions remain pinned to
the governed baselines. Pull requests receive read-only repository permissions; only the security job
receives `security-events: write`. Logs, test reports, security reports and SBOMs have bounded retention.

Container registry publication, digest signing and provenance remain in `container-images.yml` and
require workload-identity federation. Ephemeral deployment remains in `ephemeral-development.yml`.
Staging DAST and production promotion require approved environments and human gates; a green CI run
does not change `docs/release/release-gates.yaml` from `NOT_READY`.

Configure branch protection to require `CI / required`, require the KB-defined reviewer count and
CODEOWNERS review, dismiss stale approvals, prohibit force pushes and prevent administrator bypass.

The numbered workflows expose narrower required checks and evidence for branch protection:

- `00-repository-policy.yml`: layout, traceability, prohibited components, version/EOL policy and licences.
- `01-contracts.yml`: JSON Schema/OpenAPI lint, deterministic generation/drift and breaking-change checks.
- `02-backend-static.yml`: Java 25 compilation, Spotless, Checkstyle, SpotBugs, forbidden APIs and ArchUnit.
- `03-android-static.yml`: Gradle resolution, Kotlin compilation, Android lint, Detekt, dependency analysis and manifest policy.
- `04-admin-static.yml`: frozen pnpm installation, TypeScript, ESLint, Prettier and high-severity dependency audit.

Each uses read-only repository permission, immutable action commits, run concurrency cancellation,
explicit job timeouts, 30-day evidence retention and an `if: always()` required job that propagates
upstream failure. Contract tool images must be configured as repository variables pinned by digest.
