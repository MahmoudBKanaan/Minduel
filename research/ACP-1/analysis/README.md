# ACP-1 analysis suite

Reproducible, dependency-light Python analyses for the Affinity Assessment Content Pack validation programme (**KB §10.6**).

**Non-diagnostic.** Outputs support product decisions only (conversational compatibility), not clinical, employment, credit or other high-impact uses.

## Modules

| Script | Ticket focus |
|--------|----------------|
| `descriptives.py` | Response frequency, completion, omission, timing |
| `item_psychometrics.py` | Discrimination, dimensionality proxy, local dependence, reliability, test–retest |
| `response_styles.py` | Position bias, acquiescence / one-sided patterns, contradiction rates |
| `dif_equivalence.py` | EN/AR Mantel–Haenszel DIF proxy, measurement-equivalence proxy |
| `predictive_validation.py` | Held-out similarity vs completion, satisfaction, safety |
| `baseline_matching.py` | Affinity vs random vs interests-only baselines |
| `fairness_proxy.py` | Minimised-strata fairness/proxy; documents unavailable protected attributes |
| `run_all.py` | Orchestrates all modules |
| `ACP1_validation_notebook.py` | Linear “notebook” narrative runnable as a script |

Shared utilities: `common.py` (seed `20260726`, synthetic cohort builder, correlations).

Golden vector formula (authoritative decimals): `../tools/golden_vector_generator.py`.

## Run (when a TEST ticket allows)

```text
python minduel/research/ACP-1/analysis/run_all.py --synthetic --out-dir minduel/build/acp1-analysis
python minduel/research/ACP-1/tools/golden_vector_generator.py --fixture minduel/contracts/golden/affinity-vector-golden.json --strict
```

## Inputs

- Participant JSONL aligned with `schema/participant-data.schema.json`
- Pair outcome JSONL for predictive / baseline modules

Without inputs, modules accept `--synthetic` for dry-run structure checks (not production evidence).
