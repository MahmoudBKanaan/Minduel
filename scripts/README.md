# Repository command wrappers

## Complete local CI

`local-ci.sh` and `local-ci.ps1` implement the local equivalent of KB section 28.1 stages 1-6.
The full profile runs source governance, compilation/static analysis, unit/property tests,
disposable integration tests, every Terraform module/environment runner, security/SCA scans and
package/container builds. It deliberately excludes deployment, staging DAST and production promotion:
those require approved remote environments, credentials and human gates and must not be simulated as
successful local checks.

Run from the repository root:

```text
sh ./scripts/local-ci.sh --profile full
.\scripts\local-ci.ps1 --profile full
```

Use `--profile quick` for source and unit gates, `--stage <name>` to select one or more stages,
`--list` for a non-mutating prerequisite/plan report, and `--continue-on-error` to collect every
failure. The default is fail-fast. Each executed command has its own log and the pipeline writes a
machine-readable `build/local-ci/<UTC-run-id>/summary.json`; this directory is ignored by Git.

The full host profile requires the pinned Java, Node/pnpm, Python, Terraform and build wrappers plus
Docker, TFLint, Checkov, OPA, Semgrep, Trivy, Gitleaks and MobSFScan. Playwright browsers must be
installed for admin E2E tests. The preflight fails before executing any stage when a selected tool is
missing. It never silently skips a required check.

Security scans fail on their configured high/critical thresholds. Container signing, immutable digest
verification, SBOM attestations, DAST, ephemeral cloud deployment and release-gate approval remain in
their dedicated credentialed workflows and release commands.

Bash and PowerShell build, test, lint, scan, and release wrappers delegate to `scripts/run.py`. Local lifecycle wrappers delegate exclusively to `scripts/local_stack.py`, whose `start`, `stop`, and `reset` subcommands are the authoritative Compose lifecycle. Execution stops on the first missing tool, missing module, invalid local environment, or non-zero subcommand.

| Wrapper | Shared plan | Ordered subcommands |
|---|---|---|
| `bootstrap.sh/.ps1` | `bootstrap.py` | Fail-closed exact-version checks for JDK, wrappers, Node/pnpm, Python, Terraform, Docker/Compose, TLS tooling, Android Studio, SDK packages and adb, with installation guidance for every failure |
| `build-all.sh/.ps1` | `build-all` | Android assemble; backend assemble without tests; admin-web build; recursive Terraform format check |
| `test-all.sh/.ps1` | `test-all` | Governance pytest suites; Android tests; backend tests; admin-web tests; Terraform tests |
| `lint-all.sh/.ps1` | `lint-all` | Traceability and release validation; Android lint; backend checks without tests; admin-web lint; Terraform format check |
| `scan-all.sh/.ps1` | `scan-all` | Prohibited-component scan; Android dependency analysis; backend Maven verification; pnpm audit; Terraform validation |
| `start-local.sh/.ps1` | `local_stack.py start` | Validate `.env.local`, generate disposable TLS when absent, start dependencies, apply SQL migrations, seed deterministic synthetic data and health-check the stack |
| `stop-local.sh/.ps1` | `local_stack.py stop` | Stop the local topology and remove orphan containers without deleting volumes |
| `reset-local.sh/.ps1` | `local_stack.py reset` | Delete only the `minduel-local` Compose volumes after typing `RESET MINDUEL LOCAL` or passing `--confirm "RESET MINDUEL LOCAL"`, then recreate and reseed |
| `python scripts/local_database.py backup` | `local_database.py backup` | Stream a custom-format PostgreSQL dump to ignored host storage outside the database volume |
| `python scripts/local_database.py restore-test --input <dump>` | `local_database.py restore-test` | Restore into a newly created isolated Docker volume, verify schema/seed/accounts/battle/tombstone state, then remove only the temporary container and volume |
| `make phase-4-accept` | `local_database.py acceptance` | Back up the running local database and immediately execute the fresh-volume restore acceptance |
| `verify-release.sh/.ps1 <releaseId>` | `verify-release` | Lint, scan, build, test, reject EOL/expired dependency support, require READY release gates, then generate evidence SHA-256 manifests |

The Android, backend and admin-web directories are currently scaffolds, so build/test plans intentionally return non-zero until their pinned build files and wrappers exist. Do not treat scaffold creation as a successful build or test.

Local start/reset use the authoritative `infrastructure/compose/compose.yaml`. Start generates an ignored repository-root `.env.local` from `infrastructure/compose/.env.local.example` when it is absent, then explicitly builds the backend and admin images before bringing services up. It applies every numbered SQL file in `infrastructure/postgres/seed` in lexical order after Flyway. Run `python scripts/create_local_env.py --force` only when intentionally rotating local credentials. Reset is destructive only to the explicitly named `minduel-local` Compose project's volumes and refuses to act without exact confirmation.

Media-path acceptance is device-bound and must be recorded once for each supported topology. With the matching Compose profile running and exactly one authorized Android target visible to `adb`, run:

```powershell
python scripts/verify_media_paths.py --profile emulator
python scripts/verify_media_paths.py --profile lan --lan-ip 192.168.1.50
```

The verifier checks the advertised LiveKit UDP and RTC/TCP listeners, performs authenticated TURN allocations over UDP, TCP and TLS, probes every path from the Android target, and writes ignored JSON evidence under `build/local-media`. Passing socket/allocation checks do not replace the two-device battle/audio acceptance run.

The self-contained Phase 8 backend/media integration acceptance uses two synthetic clients, real
LiveKit and Coturn containers, encrypted mono Opus, authoritative revocation/reconnect, room
cleanup, and a strict relay-only ICE run:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\verify-phase8-media.ps1
```

It does not bind ports 8080 or 8081 and does not contact LiveKit Cloud. See
`tests/media/README.md` for the assertions and first-run build expectations.

Python repository tests and governance tools use the exact direct pins in root `requirements.txt`. With the supported Python 3.13.14 active, run `python scripts/bootstrap_python.py` (or `py -3.13 scripts/bootstrap_python.py` on Windows) to create the ignored `.venv` and install those pins in isolation.

## Docker Desktop readiness (Windows)

Backend Testcontainers ITs talk to the engine through named pipes
(`dockerDesktopLinuxEngine` / `docker_engine`). Those pipes exist only while Docker
Desktop’s engine is running. If you see
`NoSuchFileException: \\.\pipe\docker_engine` or
`Could not find a valid Docker environment`, the engine stopped — the pipe did not
“randomly corrupt.”

Before long Maven/Testcontainers runs:

```powershell
.\scripts\ensure-docker.ps1
docker ps
```

Do **not** `Stop-Process` Docker Desktop mid-suite; that tears down the pipes on purpose.
Also keep user `PATH` free of concatenated drive roots (e.g. `...\1.15.8C:\Users\...`),
which breaks Testcontainers’ path probes even when Docker is healthy.

Release verification accepts one safe release ID, stops on the first failure, requires every applicable gate to be READY with evidence and approvers, and writes integrity manifests only after prior verification succeeds.
