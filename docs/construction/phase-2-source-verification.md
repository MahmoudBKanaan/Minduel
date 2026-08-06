# Phase 2 source verification

Verified on 2026-08-06 from the canonical repository root. This gate proves that checked-in source and lock files can produce the local-review artifacts; it does not claim commercial-production readiness.

## Authoritative command

Run the dependency preflight first, then the complete source gate:

```bash
./scripts/bootstrap.sh
make verify-local-source
```

On Windows, the equivalent entry points are:

```powershell
./scripts/bootstrap.ps1
./scripts/verify-local-source.ps1
```

`verify-local-source` fails immediately when any stage fails. In order, it performs the clean backend build, clean Android build, locked administration dependency install and quality/build commands, the complete root Python suite, REST/WebSocket implementation checks, generated-client digest checks, Compose rendering, and recursive Terraform formatting.

## Recorded clean-source rehearsal

The build stages were run after their component-generated directories were absent or through the build tool's `clean` task:

| Surface | Command | Result |
|---|---|---|
| Backend | `backend/mvnw clean verify --batch-mode --no-transfer-progress` | Passed all 18 reactor modules in 31m30s and produced the executable application JAR |
| Android | `android/gradlew clean test lint assembleLocalReviewDebug --no-daemon --console=plain` | Passed 2,217 tasks in 9m45s and produced the local-review APK |
| Administration SPA | `pnpm install --frozen-lockfile`, then `pnpm typecheck`, `pnpm lint`, `pnpm test`, and `pnpm build` | Passed 159 unit tests and produced the Vite static bundle |
| Root Python | `python -m pytest tests tools scripts -q` | 654 passed, 4 skipped; no local-runtime-blocking failures |
| Contracts | implementation verifier and generated-client digest verifier | Passed against the canonical root OpenAPI and WebSocket contracts |
| Infrastructure | Compose config render and recursive Terraform format check | Passed |

The skipped Python cases are explicitly environment-gated or optional-tool tests; none is a failure and none blocks local runtime construction.

## Artifact evidence

These hashes identify the outputs produced during the rehearsal. The outputs and logs are ignored build products and are removed from the source tree after verification.

| Artifact | Bytes | SHA-256 |
|---|---:|---|
| `backend/application/target/minduel-application-0.1.0.jar` | 95,828,144 | `1874bc522409fa60e92f791da0b6f66b72cc309ba50a221367a4a3723f15cc8d` |
| `android/app/build/outputs/apk/productionStandardLayout/localReview/app-production-standardLayout-localReview.apk` | 62,239,930 | `2dfdd125fad3cab190aad179903ebed8ffffee54a88aaabe1221468e38c0d0a2` |
| `admin-web/dist/index.html` | 832 | `06b9885b3003fb57418c2229e1919e13e26faf2ef2d5276fe29ec09cd9b3cddc` |

## Failure classification

Two Python failures encountered while establishing the gate were stale-test defects: one still expected bootstrap to be delegated through the obsolete shared runner, and one expected a removed Java method-name heuristic instead of operation-specific backend contract tests. Both tests were corrected. No production-only policy gate was weakened; commercial backend coverage remains available through the explicit `commercial-coverage` Maven profile and is documented separately from this local-source gate.

Phase 2 exit is satisfied when this command passes in a fresh clone with the pinned prerequisites: the backend JAR, Android APK, and administration static bundle are derived entirely from normal checked-in source, wrappers, manifests, and lock files.
