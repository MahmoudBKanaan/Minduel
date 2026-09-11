#!/usr/bin/env python3
"""ACP-1 validation narrative notebook (executable script form).

Mirrors a research notebook: setup → descriptives → psychometrics → response styles →
DIF → predictive → baselines. Prefer this file when Jupyter is unavailable; convert with
jupytext if desired.

KB §10.6. Non-diagnostic.
"""

from __future__ import annotations

# %% [markdown]
# # ACP-1 product validation notebook
# Instrument is not clinical/diagnostic. Language cohorts are isolated (en/ar).

# %%
from pathlib import Path
import json
import sys

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from common import ANALYSIS_SEED, build_synthetic_cohort, write_json  # noqa: E402
from descriptives import analyse_descriptives  # noqa: E402
from item_psychometrics import analyse_item_psychometrics  # noqa: E402
from response_styles import analyse_response_styles  # noqa: E402
from dif_equivalence import analyse_dif  # noqa: E402
from predictive_validation import analyse_predictive  # noqa: E402
from baseline_matching import analyse_baselines  # noqa: E402

# %%
OUT = HERE / "out" / "notebook-run"
OUT.mkdir(parents=True, exist_ok=True)
cohort = build_synthetic_cohort(seed=ANALYSIS_SEED)
print("synthetic n=", len(cohort.participants), "pairs=", len(cohort.pairs))

# %%
desc = analyse_descriptives(cohort.participants)
write_json(OUT / "descriptives.json", desc)

# %%
psych = analyse_item_psychometrics(cohort.participants, cohort.meta["item_ids"])
write_json(OUT / "item_psychometrics.json", psych)

# %%
styles = analyse_response_styles(cohort.participants, cohort.meta["consistency_pairs"])
write_json(OUT / "response_styles.json", styles)

# %%
dif = analyse_dif(cohort.participants, cohort.meta["item_ids"])
write_json(OUT / "dif_equivalence.json", dif)

# %%
pred = analyse_predictive(cohort.pairs, held_out_only=True)
write_json(OUT / "predictive_validation.json", pred)

# %%
base = analyse_baselines(cohort.pairs, participants=cohort.participants, seed=ANALYSIS_SEED)
write_json(OUT / "baseline_matching.json", base)

# %%
manifest = {
    "seed": ANALYSIS_SEED,
    "outputs": sorted(p.name for p in OUT.glob("*.json")),
    "non_diagnostic": True,
}
write_json(OUT / "manifest.json", manifest)
print(json.dumps(manifest, indent=2))
