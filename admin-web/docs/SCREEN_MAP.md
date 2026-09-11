# Screen and route map

| Prompt | Screen                 | Route                          | Primary role area     |
| -----: | ---------------------- | ------------------------------ | --------------------- |
|     01 | Administrator login    | `/login`                       | Authentication        |
|     02 | MFA required           | `/mfa`                         | Authentication        |
|     03 | Operations dashboard   | `/overview`                    | Operations            |
|     04 | Competition list       | `/content/competitions`        | Content               |
|     05 | Competition editor     | `/content/competitions/:id`    | Content               |
|     06 | Question editor        | `/content/questions/:id`       | Content               |
|     07 | Assessment pack        | `/content/assessment-pack`     | Content               |
|     08 | Content review queue   | `/content/review`              | Content review        |
|     09 | Report queue           | `/moderation/reports`          | Moderation            |
|     10 | Moderation case        | `/moderation/reports/:id`      | Moderation            |
|     11 | Appeal queue           | `/moderation/appeals`          | Trust and Safety      |
|     12 | Privacy request queue  | `/privacy/requests`            | Privacy               |
|     13 | Export request         | `/privacy/exports/:id`         | Privacy               |
|     14 | Deletion request       | `/privacy/deletions/:id`       | Privacy               |
|     15 | Processor operation    | `/privacy/processors/:id`      | Privacy               |
|     16 | Legal hold             | `/privacy/legal-holds`         | Privacy / Safety      |
|     17 | Support account lookup | `/support/accounts`            | Support               |
|     18 | Session support        | `/support/sessions/:id`        | Support               |
|     19 | Technical state        | `/support/technical/:id`       | Support               |
|     20 | Feature flags          | `/configuration/feature-flags` | System administration |
|     21 | Kill switches          | `/configuration/kill-switches` | System administration |
|     22 | Runtime configuration  | `/configuration/runtime`       | System administration |
|     23 | Audit search           | `/audit`                       | Audit                 |
|     24 | Audit detail           | `/audit/:id`                   | Audit                 |
|     25 | Release gates          | `/release/gates`               | Release assurance     |
|     26 | Release evidence       | `/release/evidence/:id`        | Release assurance     |

The application shell filters navigation by the selected role. The top bar includes a deliberate **Preview role** control so every route can be reviewed without changing code.
