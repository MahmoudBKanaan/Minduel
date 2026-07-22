# Naming Conventions

Names are stable contracts where persisted, emitted or referenced by clients. Renaming a public API, event, enum, database object or version identifier requires compatibility and migration review.

## Directories and files

- Directories use lowercase kebab-case: `question-selection/`, `release-gates/`.
- Language/tool-required exceptions such as `src/main`, Python `__init__.py` and Android resource qualifiers are permitted.
- Documentation filenames use lowercase kebab-case unless the file is a recognised repository convention such as `README.md`, `SECURITY.md` or `CODEOWNERS`.

## Kotlin and Java

- Classes, interfaces, objects, records, sealed types and enums use UpperCamelCase: `BattleResult`.
- Fields, properties, parameters, functions and methods use lowerCamelCase: `adjustedScore`.
- Constants use `UPPER_SNAKE_CASE`.
- Package names are lowercase and reflect the owned module boundary.

## SQL and persistence

Schemas, tables, columns, indexes, constraints and migration-defined database identifiers use snake_case: `battle_result`, `scorer_account_id`. Names are explicit, deterministic and stable across environments.

## APIs, events and enums

JSON fields use lowerCamelCase unless an approved external standard requires another form. API enum wire values use stable `UPPER_SNAKE_CASE` names such as `DOUBLE_DISQUALIFICATION`; display text is localised separately. Published enum values MUST NOT be renamed, reordered for ordinal persistence or reused with new meaning. Additive values require tolerant-client and compatibility review.

Identifiers and acronyms remain consistent across contracts, implementation, tests and documentation. Avoid ambiguous abbreviations and names implying diagnosis, anonymity or automated scoring.

