# Android Module Convention-Plugin Map

Each Android module MUST apply only the convention plugin assigned here. Raw Android, Kotlin, Compose, KSP and Hilt plugins are owned by build logic and MUST NOT be applied directly in module build files.

| Module | Assigned convention plugin |
|---|---|
| `:build-logic` (included build) | `kotlin-dsl` (sole bootstrap plugin; defines Minduel conventions) |
| `:core-common` | `minduel.kotlin.library` |
| `:core-testing` | `minduel.android.library` |
| `:app` | `minduel.android.application` |
| `:core:model` | `minduel.kotlin.library` |
| `:core:network` | `minduel.android.library` |
| `:core:realtime` | `minduel.android.library` |
| `:core:media` | `minduel.android.library` |
| `:core:database` | `minduel.android.library.persistence` |
| `:core:datastore` | `minduel.android.library` |
| `:core:security` | `minduel.android.library` |
| `:core:designsystem` | `minduel.android.library.compose` |
| `:feature:auth` | `minduel.android.feature` |
| `:feature:assessment` | `minduel.android.feature` |
| `:feature:discovery` | `minduel.android.feature` |
| `:feature:matching` | `minduel.android.feature` |
| `:feature:battle` | `minduel.android.feature` |
| `:feature:history` | `minduel.android.feature` |
| `:feature:safety` | `minduel.android.feature` |
| `:feature:privacy` | `minduel.android.feature` |
| `:feature:session` | `minduel.android.feature` |
| `:feature:settings` | `minduel.android.feature` |
| `:feature:profile` | `minduel.android.feature` |
| `:feature-startup` | `minduel.android.feature` |
| `:feature-language` | `minduel.android.feature` |
| `:feature-onboarding` | `minduel.android.feature` |
| `:feature-consent` | `minduel.android.feature` |

Physical layout mapping: logical module `:feature:matching` is stored in `feature-matchmaking/`.
Physical layout mapping: logical module `:feature:battle` is stored in `feature-battle/`.
Physical layout mapping: logical module `:feature:history` is stored in `feature-history/`.
Physical layout mapping: logical module `:feature:safety` is stored in `feature-safety/`.
Physical layout mapping: logical module `:feature:privacy` is stored in `feature-privacy/`.
Physical layout mapping: logical module `:feature:session` is stored in `feature-session/`.
Physical layout mapping: logical module `:feature:settings` is stored in `feature-settings/`.

Additional physical mappings: `:core:security` -> `core-security/`; `:core-testing` -> `core-testing/`; `:feature-startup`, `:feature-language`, and `:feature-onboarding` use matching flattened directories.

Physical layout mapping: logical module `:core:model` is stored in `core-model/`.

Physical layout mappings: `:core:designsystem` -> `core-designsystem/`, `:core:network` -> `core-network/`, `:core:realtime` -> `core-realtime/`, `:core:media` -> `core-media/`, `:core:database` -> `core-database/`, and `:core:datastore` -> `core-datastore/`.

The application convention owns application ID, namespace policy, SDK levels, Java/Kotlin 25 toolchains, Compose, Hilt/KSP, test defaults, lint and packaging. Feature conventions own Compose and feature defaults; library conventions expose only explicitly required capabilities.

## Dependency boundaries

- `:app` MAY depend on feature and core modules to assemble the application.
- A `:feature:*` module MAY depend only on `:core-common` and `:core:*` modules.
- A `:feature:*` module MUST NOT depend on another `:feature:*` module.
- Core modules MUST NOT depend on feature modules or `:app`.
- Feature collaboration MUST occur through core-owned models/contracts or app-level orchestration, not feature-to-feature Gradle edges.
- `ModuleDependencyTest` is the executable repository gate for these rules.
