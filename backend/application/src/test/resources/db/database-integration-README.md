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

- `AllMigrationsTest` — empty migrate, upgrade from version 141, Flyway checksum validation, table snapshot compare
- `DatabasePrivilegeTest` — role allow/deny matrix after migrations + `roles.sql`

## Evidence outputs

Written under `application/target/database-integration-evidence/`:

| File | Contents |
|------|----------|
| `all-migrations-tables.txt` | Live base table list after full migrate |
| `all-migrations-flyway.txt` | Migration counts and validation flag |
| `upgrade-from-141.txt` | Upgrade path metrics |
| `privilege-matrix.csv` | Allowed/denied operations by role |

Committed snapshot used for comparison:

- `src/test/resources/db/schema/expected-tables.txt`

Do not claim commercial readiness from these tests alone; release gates remain `NOT_READY` until full evidence packs exist.
