#!/usr/bin/env python3
"""Run all ACP-1 reproducible analysis modules into an output directory."""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Sequence

from baseline_matching import analyse_baselines
from common import ANALYSIS_SEED, build_synthetic_cohort, load_jsonl, write_json
from descriptives import analyse_descriptives
from dif_equivalence import analyse_dif
from fairness_proxy import analyse_fairness_proxy
from item_psychometrics import analyse_item_psychometrics
from predictive_validation import analyse_predictive
from response_styles import analyse_response_styles


def run_all(
    out_dir: Path,
    *,
    participants_path: Path | None = None,
    pairs_path: Path | None = None,
    synthetic: bool = True,
    seed: int = ANALYSIS_SEED,
) -> dict:
    if synthetic or not participants_path:
        cohort = build_synthetic_cohort(seed=seed)
        participants = cohort.participants
        pairs = cohort.pairs
        item_ids = cohort.meta["item_ids"]
        c_pairs = cohort.meta["consistency_pairs"]
    else:
        participants = load_jsonl(participants_path)
        pairs = load_jsonl(pairs_path) if pairs_path else []
        item_ids = sorted(
            {str(r["item_id"]) for p in participants for r in p.get("responses") or []}
        )
        c_pairs = []

    out_dir.mkdir(parents=True, exist_ok=True)
    fairness_participants = []
    for i, p in enumerate(participants):
        q = dict(p)
        q.setdefault("age_band", ["18-24", "25-34", "35-44", "prefer_not"][i % 4])
        q.setdefault("region_band", ["SA", "AE", "GB", "prefer_not"][i % 4])
        q.setdefault("matching_eligible", p.get("completion_status") == "completed")
        fairness_participants.append(q)

    reports = {
        "descriptives": analyse_descriptives(participants),
        "item_psychometrics": analyse_item_psychometrics(participants, item_ids),
        "response_styles": analyse_response_styles(participants, c_pairs),
        "dif_equivalence": analyse_dif(participants, item_ids),
        "fairness_proxy": analyse_fairness_proxy(fairness_participants, pairs, min_cell=10),
        "predictive_validation": analyse_predictive(pairs, held_out_only=True),
        "baseline_matching": analyse_baselines(pairs, participants=participants, seed=seed),
    }
    for name, report in reports.items():
        write_json(out_dir / f"{name}.json", report)
    manifest = {
        "seed": seed,
        "synthetic": synthetic or not participants_path,
        "outputs": sorted(reports.keys()),
        "non_diagnostic": True,
    }
    write_json(out_dir / "manifest.json", manifest)
    return manifest


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Run full ACP-1 analysis suite")
    parser.add_argument("--out-dir", type=Path, default=Path("out/acp1-analysis"))
    parser.add_argument("--participants", type=Path)
    parser.add_argument("--pairs", type=Path)
    parser.add_argument("--synthetic", action="store_true", default=True)
    parser.add_argument("--seed", type=int, default=ANALYSIS_SEED)
    args = parser.parse_args(list(argv) if argv is not None else None)
    manifest = run_all(
        args.out_dir,
        participants_path=args.participants,
        pairs_path=args.pairs,
        synthetic=args.synthetic or not args.participants,
        seed=args.seed,
    )
    print(json.dumps(manifest, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
