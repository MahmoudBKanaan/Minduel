#!/usr/bin/env python3
"""
Pseudo-localisation build helper (ticket 2323 / KB §34).

Expands English strings, inserts combining diacritics / accented Latin lookalikes,
and wraps with markers so clipping and concatenation defects are visible in UI.

Surfaces:
  - Android values-en-rXA (pseudo) optional output
  - admin-web locales/en-XA
  - backend messages_en_XA.properties

Usage:
  py -3 tools/i18n/pseudo_localise.py --write
  py -3 tools/i18n/pseudo_localise.py --dry-run
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

# Accent map for ASCII letters (visual expansion / font stress)
_ACCENT = str.maketrans(
    {
        "a": "á",
        "e": "é",
        "i": "í",
        "o": "ó",
        "u": "ú",
        "A": "Á",
        "E": "É",
        "I": "Í",
        "O": "Ó",
        "U": "Ú",
        "c": "ç",
        "C": "Ç",
        "n": "ñ",
        "N": "Ñ",
    }
)

# Combining marks to stress RTL/LTR layout and height
_DIACRITICS = "\u0301\u0302\u0308"  # acute, circumflex, diaeresis


def expand_length(text: str, factor: float = 1.4) -> str:
    """Pad middle of string to approximate longer locales (~40% growth)."""
    if not text:
        return text
    # Preserve Android/Java format placeholders
    parts = re.split(r"(%\d+\$[sd]|%[sd]|\{[^}]+\})", text)
    out: list[str] = []
    for part in parts:
        if re.fullmatch(r"%\d+\$[sd]|%[sd]|\{[^}]+\}", part or ""):
            out.append(part)
            continue
        target = max(len(part), int(len(part) * factor))
        pad = "·" * max(0, target - len(part))
        # insert pad before trailing punctuation
        m = re.match(r"^(.*?)([.!?…]*)$", part, re.DOTALL)
        if m:
            out.append(m.group(1) + pad + m.group(2))
        else:
            out.append(part + pad)
    return "".join(out)


def add_diacritics(text: str) -> str:
    """Apply accent transliteration and light combining marks on vowels."""
    translated = text.translate(_ACCENT)
    chars: list[str] = []
    for i, ch in enumerate(translated):
        chars.append(ch)
        if ch.isalpha() and ch.lower() in "aeiouáéíóú" and i % 3 == 0:
            chars.append(_DIACRITICS[i % len(_DIACRITICS)])
    return "".join(chars)


def pseudo_localise(text: str, factor: float = 1.4) -> str:
    """
    Full pseudo transform: [!! expanded accented text !!]
    Brackets expose truncation; accents expose font/shaping issues.
    """
    if text is None:
        return ""
    body = expand_length(add_diacritics(text), factor=factor)
    return f"[!! {body} !!]"


def transform_properties(src: Path, dest: Path, write: bool) -> int:
    lines_out: list[str] = [
        f"# Pseudo-localised from {src.name} (ticket 2323). Do not ship to production.",
    ]
    count = 0
    for line in src.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.strip().startswith("#") or "=" not in line:
            lines_out.append(line)
            continue
        key, val = line.split("=", 1)
        lines_out.append(f"{key}={pseudo_localise(val)}")
        count += 1
    if write:
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text("\n".join(lines_out) + "\n", encoding="utf-8")
    return count


def transform_json_locale(src_dir: Path, dest_dir: Path, write: bool) -> int:
    count = 0
    if not src_dir.is_dir():
        return 0
    for path in sorted(src_dir.glob("*.json")):
        if path.name == "production-keys.json":
            continue
        data = json.loads(path.read_text(encoding="utf-8"))
        if not isinstance(data, dict):
            continue
        out = {k: pseudo_localise(str(v)) for k, v in data.items()}
        count += len(out)
        if write:
            dest_dir.mkdir(parents=True, exist_ok=True)
            (dest_dir / path.name).write_text(
                json.dumps(out, ensure_ascii=False, indent=2) + "\n",
                encoding="utf-8",
            )
    return count


def transform_android_strings(src: Path, dest: Path, write: bool) -> int:
    if not src.is_file():
        return 0
    text = src.read_text(encoding="utf-8")

    def repl(match: re.Match[str]) -> str:
        name = match.group(1)
        body = match.group(2)
        # Skip non-translatable if marked (none currently)
        return f'<string name="{name}">{pseudo_localise(body)}</string>'

    new_text, n = re.subn(
        r'<string\s+name="([^"]+)">([^<]*)</string>',
        repl,
        text,
    )
    header = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Pseudo-locale en-XA (ticket 2323). Not for production. -->\n"
    )
    # If original had xml header, keep transformed body resources only
    if "<resources>" in new_text:
        body = new_text[new_text.index("<resources>") :]
    else:
        body = f"<resources>\n{new_text}\n</resources>\n"
    if write:
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(header + body, encoding="utf-8")
    return n


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=None)
    parser.add_argument("--write", action="store_true", help="Write pseudo locale files")
    parser.add_argument("--dry-run", action="store_true", help="Transform counts only")
    parser.add_argument("--sample", type=str, default="", help="Print transform of one string")
    args = parser.parse_args(argv)

    if args.sample:
        print(pseudo_localise(args.sample))
        return 0

    root = args.root or Path(__file__).resolve().parents[2]
    write = args.write and not args.dry_run

    stats = {}
    stats["backend"] = transform_properties(
        root / "backend/common/src/main/resources/i18n/messages_en.properties",
        root / "backend/common/src/main/resources/i18n/messages_en_XA.properties",
        write,
    )
    stats["admin"] = transform_json_locale(
        root / "admin-web/src/locales/en",
        root / "admin-web/src/locales/en-XA",
        write,
    )
    stats["android"] = transform_android_strings(
        root / "android/core-designsystem/src/main/res/values/strings.xml",
        root / "android/core-designsystem/src/main/res/values-en-rXA/strings.xml",
        write,
    )

    print(
        json.dumps(
            {
                "ticket": "2323",
                "write": write,
                "transformed_entries": stats,
                "note": "Pseudo locales expose clipping/concatenation; do not ship en-XA.",
            },
            indent=2,
        )
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
