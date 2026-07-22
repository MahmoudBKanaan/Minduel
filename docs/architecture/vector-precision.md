# Affinity Vector precision rules

**Status:** normative for backend, Android, and golden fixtures  
**KB:** §10.4 Vector calculation, §10.5 Confidence calculation, D-006  
**Control:** `config/product/vector-dimensions.json`

## Rules

| Stage | Rule | Java API |
|-------|------|----------|
| Intermediate arithmetic | IEEE 754 **decimal64** (precision 16, banker's rounding) | `MathContext.DECIMAL64` |
| Persisted vector values | Scale **6**, range `[-1, +1]` | `setScale(6, RoundingMode.HALF_EVEN)` |
| Persisted confidence | Scale **6**, range `[0, 1]` | `setScale(6, RoundingMode.HALF_EVEN)` |
| Zero denominator (dimension k) | `vector_k = 0`, `confidence_k = 0` | See calculators |

These rules are centralised in `com.minduel.assessment.domain.VectorPrecision`:

- `VectorPrecision.INTERMEDIATE` → `MathContext.DECIMAL64`
- `VectorPrecision.PERSISTED_SCALE` → `6`
- `VectorPrecision.PERSISTED_ROUNDING` → `RoundingMode.HALF_EVEN`
- `VectorPrecision.toPersisted(BigDecimal)` applies scale + HALF_EVEN

## Where applied

- `AffinityVectorCalculator` — numerator/denominator/raw/clamp intermediates use DECIMAL64; dimension results call `toPersisted`.
- `AffinityConfidenceCalculator` — coverage, consistency, answered ratio, item quality blend use DECIMAL64; outputs call `toPersisted`.
- `AffinityVector32` / `AffinityConfidence32` — constructors normalise with `toPersisted`.
- `PgVectorMapper` — pgvector float/literal conversion uses six-decimal HALF_EVEN.
- Golden fixtures: `contracts/golden/affinity-vector-golden.json` encode expected results under these rules.

## Cross-platform determinism

Android and backend **must** share this document and the golden set. Implementations that use binary `float`/`double` intermediates without DECIMAL64 are non-compliant for production release gates. Prefer decimal types for intermediate sums and divides; only convert to `float[32]` at the persistence boundary after HALF_EVEN scale-6 rounding.

## HALF_EVEN note

Banker's rounding (round half to even) is required so midpoints such as `…x500000` do not systematically bias upward. Example at scale 6:

- `0.1234565` → `0.123456` (6 is even)
- `0.1234575` → `0.123458` (7 is odd → round away to even 8)

## Non-goals

- This document does not define clinical validity or diagnostic interpretation.
- Sparse candidate ACP-1 weights remain valid inputs; precision rules still apply to the dense 32-wide result.
