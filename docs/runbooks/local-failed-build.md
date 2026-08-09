# Failed local build

## Detect and diagnose

Run `python scripts/local_stack.py validate`. It validates Compose, pulls pinned external images,
and builds every local image. Preserve the first compiler or dependency error; later failures are
often secondary. Check tool versions with the root bootstrap command before changing source.

## Isolate

- Backend: `backend\\mvnw.cmd -f backend\\pom.xml clean verify`
- Android: `android\\gradlew.bat -p android clean test lint assembleLocalReviewDebug`
- Admin SPA: from `admin-web`, run `pnpm typecheck`, `pnpm lint`, `pnpm test`, and `pnpm build`
- Infrastructure: run `docker compose --env-file .env.local -f infrastructure/compose/compose.yaml config --quiet`

Do not copy `target`, `.gradle`, `node_modules`, APKs, or other generated output from another tree.
Fix the source, lockfile, wrapper, or pinned tool mismatch that produced the failure.

## Recover and verify

Re-run the isolated command, then `make verify-local-source` and
`python scripts/local_stack.py validate`. Start with `python scripts/local_stack.py start` and finish
with `python scripts/local_stack.py status --strict`.
