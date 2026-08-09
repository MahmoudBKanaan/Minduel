# Local PostgreSQL restore

## Detect and preserve evidence

Run `python scripts/local_stack.py status --json`. If PostgreSQL is readable, immediately create a
host-side backup with `python scripts/local_database.py backup`. Do not delete the Compose volume
until the backup and its path have been recorded.

## Diagnose

Inspect `docker logs --since 15m minduel-local-postgres-1`, the DatabaseFailure alert, and the Local
Resources dashboard. Distinguish an unavailable container from schema/data corruption before
choosing restart, reset, or restore validation.

## Validate a backup

Run `python scripts/local_database.py restore-test --input <absolute-backup.dump>`. This restores
into an isolated temporary volume, verifies Flyway version, seed hash, catalogue, identities,
battles, rounds, and deletion tombstones, then removes only the temporary resources.

## Recover local operation

For corrupt disposable local state, run
`python scripts/local_stack.py reset --confirm "RESET MINDUEL LOCAL"`. This deliberately removes
only the `minduel-local` volumes, recreates PostgreSQL, runs Flyway, and applies the deterministic
seed. To preserve non-seed local work, stop here and restore only from a dump that passed the
isolated restore test; never apply ad-hoc SQL or copy PostgreSQL data directories.

## Verify

Run `python scripts/local_stack.py status --strict` and
`python scripts/local_database.py acceptance`. Confirm schema and seed versions match the status
report and deletion tombstones remain present.
