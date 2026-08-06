# Database integration verification

## Command

From `minduel/backend`:

```bash
./mvnw -pl application -am verify -Pdatabase-integration
```

On Windows:

```bash
.\mvnw.cmd -pl application -am verify -Pdatabase-integration
```

This activates Testcontainers-backed suites tagged `database-integration`:

- `AllMigrationsTest` — infrastructure prerequisites, empty migrate, upgrade from the latest supported prior schema (V151), Flyway checksum validation, table snapshot compare
- `DatabasePrivilegeTest` — dedicated migrator/runtime credentials, specialised role matrix, and denied runtime DDL/truncate/role-assumption operations
- `LocalSeedTest` — two-pass idempotent seed with exact policy, avatar, alias-reference, bilingual item, weight, and consistency-pair counts

## Evidence outputs

Written under `application/target/database-integration-evidence/`:

| File | Contents |
|------|----------|
| `all-migrations-tables.txt` | Live base table list after full migrate |
| `all-migrations-flyway.txt` | Migration counts and validation flag |
| `upgrade-from-151.txt` | Upgrade path metrics |
| `privilege-matrix.csv` | Allowed/denied operations by role |

Committed snapshot used for comparison:

- `src/test/resources/db/schema/expected-tables.txt`

The backend is the single migration authority. Runtime Flyway scans the shared
`classpath:db/migration` location contributed by all module JARs, orders the
globally unique versions, validates stored Flyway checksums, rejects out-of-order
migrations, and keeps `clean` disabled. Hibernate runs only with
`ddl-auto=validate`; it never creates or updates the schema.

Before Flyway, PostgreSQL initialization executes `001_extensions.sql` and
`002_roles.sql`. The Testcontainers suite executes those same prerequisite files
before both migration paths.

Run `python scripts/verify-database-migrations.py` from the repository root for
the fast duplicate-version and reviewed SHA-256 check. When intentionally adding
a new migration, review it first and then regenerate the manifest with
`python scripts/verify-database-migrations.py --write-manifest`. Never regenerate
the manifest to conceal an edit to an already applied migration.

Do not claim commercial readiness from these tests alone; release gates remain `NOT_READY` until full evidence packs exist.
