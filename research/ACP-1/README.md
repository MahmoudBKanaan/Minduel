# ACP-1 research package

Controlled artefacts for the Affinity Assessment Content Pack **ACP-1** validation programme
(Minduel Knowledge Base v2.0 §10.6).

| Artefact | Description |
|----------|-------------|
| `PROTOCOL.md` | Product-purpose hypothesis, cohorts, inclusion, consent, sample size, analysis, stop rules, privacy |
| `DATA_DICTIONARY.md` | Research fields, coding, sensitivity, retention, access roles |
| `schema/participant-data.schema.json` | Minimised participant extract schema |
| `tools/content_pack_validator.py` | Validates 100 items, EN/AR localisations, 32 weights, reverse keys, pairs, coefficients, lifecycle, hashes |
| `tools/golden_vector_generator.py` | Authoritative §10.4/§10.5 vector + confidence (DECIMAL64, scale-6 HALF_EVEN) |
| `tools/item_quality_coefficients.py` | Versioned quality coefficients; manual production edits forbidden |
| `tools/signed_manifest.py` | Signed ACP-1 publication manifest (hashes, calibration, commit, approvers) |
| `analysis/` | Pilot analyses including fairness/proxy on minimised audit fields |
| `FAIRNESS_LIMITATIONS.md` | Unavailable protected-attribute limitations |

**Status:** Candidate programme scaffolding. ACP-1 is **not** production-approved until validation evidence is complete.

Tests (do not run unless a TEST ticket requests it):

```text
pytest minduel/research/ACP-1/tools minduel/research/ACP-1/analysis/test_analysis_suite.py minduel/tests/repository/test_acp1_research_package_2359_2362.py
```
