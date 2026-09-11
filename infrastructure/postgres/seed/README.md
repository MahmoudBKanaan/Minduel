# Minduel local demonstration data

The numbered SQL files in this directory form one deterministic, synthetic,
local-only dataset. `scripts/local_stack.py start` applies every file in lexical
order after Flyway; `reset --confirm "RESET MINDUEL LOCAL"` recreates the same
dataset from an empty local volume.

`006_complete_demonstration_dataset.sql` extends the canonical fixtures in
`001`–`005` with enough breadth to exercise every logical table and the main UI
and operator lifecycle states. It is transactional and idempotent. Its final
guard fails the transaction if any non-partition-child table in the `minduel`
schema is empty.

`007_complete_consent_policies.sql` publishes complete bilingual text for every
consent card shown by the Android app. It keeps prior policy versions as
superseded evidence and is safe to reapply.

## Coverage matrix

| Area | Demonstration coverage added by `006` |
| --- | --- |
| Participants | 20 bilingual profiles: 10 English and 10 Arabic |
| Account states | Active, restricted, suspended, banned, and deletion-pending |
| Onboarding | Devices, aliases, avatars, settings, boundaries, eligibility, all consent types, sessions, push tokens, and notification preferences |
| Assessment | 12 completed, 2 in progress, 2 invalidated, and 4 not-started scenarios; 1,294 deterministic answers and 12 affinity vectors |
| Progression | Experience values distributed across title bands |
| Catalogue | 12 bilingual competition releases and 10 managed questions spanning draft, review, approved, active, suspended, and retired states |
| Battle history | 8 reservations/results, including both winner seats, draws, a three-strike penalty, double disqualification, and no contest |
| Live operations | Battles in connecting-media, negotiating-competition, active, and recovering phases, with snapshots, events, deadlines, and media bindings |
| Retention-sensitive data | Recent pairings and question exposures use relative timestamps so they remain visible inside the 30-day window |
| Administration | Historical expired/revoked sessions and running, draining, and terminated application instances |

The original acceptance participants remain the simplest identities for an
interactive two-device run. The additional provider subjects are
`demo-participant-01` through `demo-participant-20`; their aliases are
`Demo Explorer 01`–`10` and `مشارك تجريبي 11`–`20`. Authentication still uses
the signed local-provider flow—there are no stored passwords or permissive test
tokens. See `docs/engineering/local-device-and-operator-guide.md` for the local
login procedure.

All addresses use the reserved `.invalid` domain, all identifiers are derived
from stable synthetic labels, and no row contains production or personal data.
Do not apply these files outside the local environment.
