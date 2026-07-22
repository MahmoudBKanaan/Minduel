# Versioned Rules

Historical battles MUST remain reproducible. Every battle snapshot stores immutable identifiers for every rule family below. Published identifiers and their content are append-only: they MUST NOT be reassigned, overwritten or deleted.

| Rule family | Required identifier | Governs |
|---|---|---|
| Assessment | `assessmentVersionId` | Assessment items, answer encoding, weights, language and validity metadata |
| Vector | `vectorVersionId` | Exactly 32 dimensions, normalisation and confidence calculation |
| Matching | `matchingVersionId` | Eligibility filters, compatibility, fairness, expansion and queue viability |
| Recommendation | `recommendationVersionId` | Four-option diversity, pair alignment and canvas-selection behavior |
| Question selection | `questionSelectionVersionId` | Competition/question eligibility, alignment, ordering and ten-question selection |
| Battle | `battleVersionId` | State machine, timers, commands, round count and server-authority invariants |
| Scoring | `scoringVersionId` | Opponent-only score range, locking, immutability and reveal |
| Strike | `strikeVersionId` | Unfair-response attribution, concealment, thresholds and penalties |
| Result | `resultVersionId` | Winner, automatic loss, double disqualification and adjusted result |
| Progression | `progressionVersionId` | Experience formula, cap, title bands and award eligibility |

## Identifier and publication rules

Identifiers use `<family>-v<major>.<minor>.<patch>` and are globally unique within their family. The identifier resolves to canonical content plus SHA-256, publication timestamp, approver identity, KB/ADR references and predecessor identifier.

Published rule content is immutable. A change creates a new identifier even when data storage or API shape is unchanged. Patch versions may correct non-semantic metadata only; any behavior change increments minor or major according to compatibility impact.

A battle stores all ten identifiers at reservation/finalisation boundaries and copies them into its durable historical record. Events, results, evidence and replays carry the same snapshot. Missing or unresolved identifiers block battle start; fallback to “current” is prohibited.

Services load versions by explicit identifier, verify their hashes and retain old readers/data for the retention life of governed battles. Migration may add derived fields but MUST NOT rewrite the governing snapshot. Retirement requires proof that no retained battle references the version, or archival of a complete reproducible interpreter and artifacts.

