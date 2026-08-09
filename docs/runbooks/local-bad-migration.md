# Bad local migration

## Detect and diagnose

The `MinduelMigrationFailure` startup alert fires before normal backend-down timing. Run
`docker logs --since 15m minduel-local-backend-1` and locate the Flyway error without exposing SQL
parameter values. Run `python scripts/local_stack.py status --json` to record the last successful
schema version. Never edit an already-applied migration or change its checksum.

## Recover

1. Correct the new, unapplied migration in source, or add a reviewed forward repair migration.
2. Run `backend\\mvnw.cmd -pl application -am verify` on Windows.
3. For disposable local data, recreate it with
   `python scripts/local_stack.py reset --confirm "RESET MINDUEL LOCAL"`.
4. If local data matters, create and validate a backup using the PostgreSQL restore runbook before
   any reset.

## Verify

Run `python scripts/local_stack.py status --strict`; confirm the reported Flyway version is the
expected highest migration and backend readiness is `UP`.
