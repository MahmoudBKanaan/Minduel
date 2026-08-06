"""Smoke check EN/AR a11y string parity (no Gradle)."""
from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "android/core-designsystem/src/main/res"


def names(path: Path) -> set[str]:
    return set(re.findall(r'name="([^"]+)"', path.read_text(encoding="utf-8")))


def main() -> int:
    en = names(RES / "values/strings.xml")
    ar = names(RES / "values-ar/strings.xml")
    assert en == ar, f"parity fail missing_ar={en-ar} missing_en={ar-en}"
    for key in (
        "a11y_match_found",
        "a11y_score_reveal",
        "a11y_reconnect_countdown",
        "a11y_round_transition",
        "a11y_battle_result",
    ):
        assert key in en, key
    cat = (
        ROOT
        / "android/core-designsystem/src/main/kotlin/com/minduel/core/designsystem/a11y/ScreenCatalogue.kt"
    ).read_text(encoding="utf-8")
    assert "S-01" in cat and "S-27" in cat
    print(f"OK parity={len(en)} keys; live event strings present; S-01..S-27 catalogue present")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
