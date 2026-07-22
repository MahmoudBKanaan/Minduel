# Repository command wrappers

Bash and PowerShell wrappers delegate to `scripts/run.py`; this is the single command plan and guarantees command parity. Execution stops on the first missing tool, missing module or non-zero subcommand.

| Wrapper | Shared plan | Ordered subcommands |
|---|---|---|
| `bootstrap.sh/.ps1` | `bootstrap` | Java, Node, pnpm, Python and Terraform version checks; traceability and release-gate validation |
| `build-all.sh/.ps1` | `build-all` | Android assemble; backend assemble without tests; admin-web build; recursive Terraform format check |
| `test-all.sh/.ps1` | `test-all` | Governance pytest suites; Android tests; backend tests; admin-web tests; Terraform tests |
| `lint-all.sh/.ps1` | `lint-all` | Traceability and release validation; Android lint; backend checks without tests; admin-web lint; Terraform format check |
| `scan-all.sh/.ps1` | `scan-all` | Prohibited-component scan; Android/backend dependency scans; pnpm audit; Terraform validation |
| `start-local.sh/.ps1` | `start-local` | Validate `.env.local`, generate disposable TLS when absent, start dependencies, apply SQL migrations, seed deterministic synthetic data and health-check the stack |
| `stop-local.sh/.ps1` | `stop-local` | Stop the local topology and remove orphan containers without deleting volumes |
| `reset-local.sh/.ps1` | `reset-local` | Delete only the `minduel-local` Compose volumes after typing `RESET MINDUEL LOCAL` or passing `--confirm "RESET MINDUEL LOCAL"`, then recreate and reseed |
| `verify-release.sh/.ps1 <releaseId>` | `verify-release` | Lint, scan, build, test, reject EOL/expired dependency support, require READY release gates, then generate evidence SHA-256 manifests |

The Android, backend and admin-web directories are currently scaffolds, so build/test plans intentionally return non-zero until their pinned build files and wrappers exist. Do not treat scaffold creation as a successful build or test.

Local start/reset use `infrastructure/compose/compose.yaml` and an ignored repository-root `.env.local` copied from `infrastructure/compose/.env.example`. Reset is destructive only to the explicitly named `minduel-local` Compose project's volumes and refuses to act without exact confirmation.

Release verification accepts one safe release ID, stops on the first failure, requires every applicable gate to be READY with evidence and approvers, and writes integrity manifests only after prior verification succeeds.
