# Phase 4 local database acceptance

Status: **PASSED LOCALLY** on 2026-08-06 for the database-only Phase 4 boundary. This does not change the full local-readiness status or any commercial release gate.

## One acceptance command

With the authoritative local stack running and seeded:

```sh
make phase-4-accept
```

On Windows without `make`, use the equivalent supported Python command:

```powershell
python scripts/local_database.py acceptance
```

The command streams `pg_dump --format=custom --no-owner --no-privileges` from the Compose PostgreSQL service into ignored host storage at `build/local-backups`. It then creates a uniquely named Docker volume and PostgreSQL container, restores the dump, verifies the required state, and removes only that temporary container and volume. The backup remains on the host. A standalone backup can be created with `python scripts/local_database.py backup`; a specific dump can be tested with `python scripts/local_database.py restore-test --input <path>`.

## Deterministic seed contract

The ordered files in `infrastructure/postgres/seed` are applied after Flyway and can be rerun safely. `manifest.json` identifies the contract as `minduel-local-v2` with SHA-256 `6a00c8d4e35b8774ca7257c81f6a92b10cd9ad01efa4fbe3dbc84d6be6aaae7f`.

The seed contains:

- one active English and one active Arabic competition release;
- twelve active, approved, safety-classified questions per release, each with scoring guidance and an affinity target;
- a 32-dimensional competition vector per release;
- two ordinary participant identities with provider, device, adult eligibility, mandatory consent, profile, 100 assessment responses, completed progress, and a matching-enabled affinity vector;
- eight synthetic OIDC administrator identities, one for each normative portal role, with no password, token, or UI authorization bypass;
- one completed ten-round battle with ten distinct questions, two answer turns and peer scores/fairness responses per round, plus its final result;
- one completed synthetic deletion request and irreversible deletion tombstone.

The participant rows deliberately reproduce ordinary registration/onboarding/assessment relations. There is no fixture-only eligibility flag and no manually edited database state.

## Acceptance verification

The fresh-volume restore rejects success unless all of these exact values are present:

| Check | Expected |
|---|---:|
| Flyway version | 152 |
| Seed version | `minduel-local-v2` |
| Seed hash | `6a00c8d4e35b8774ca7257c81f6a92b10cd9ad01efa4fbe3dbc84d6be6aaae7f` |
| Active local competitions | 2 |
| Active local questions | 24 |
| Ordinary participants | 2 |
| Distinct administrator roles | 8 |
| Completed battles / rounds | 1 / 10 |
| Deletion tombstones | 1 |

The implementation also runs the entire seed twice in a migrated disposable PostgreSQL/pgvector container. This proves rerun safety and relational invariants before checking the exact inventory.

## Checklist closure

Items 087–093 are implemented and verified. Item 094 passes for the Phase 4 database scope: an empty database is migrated and predictably seeded by automation, and the resulting backup restores into a fresh volume without manual SQL. Full local operation remains `NOT_READY` until the later Android, admin, media, and end-to-end phases pass.
