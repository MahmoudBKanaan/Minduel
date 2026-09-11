#!/usr/bin/env python3
"""
Generate synthetic Minduel catalogue for performance cardinality (ticket 2238).

KB §30.1 envelope:
  - 1,000 competitions
  - at least 100,000 approved question/localisation rows

Does NOT copy production content. All titles/prompts are synthetic placeholders.
Outputs SQL (minduel_perf schema) and/or JSON summary for evidence.

Usage:
  py -3 generate_catalogue.py --competitions 1000 --questions 50000 --out-dir ./out
  py -3 generate_catalogue.py --dry-run --summary-only
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sys
import uuid
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Iterable, Iterator, Literal, Sequence

# Fixed namespace — deterministic IDs, not production system ids.
CATALOGUE_NS = uuid.UUID("a1b2c3d4-e5f6-4789-a012-3456789abcde")

Language = Literal["en", "ar"]
LANGUAGES: tuple[Language, ...] = ("en", "ar")

DEFAULT_COMPETITIONS = 1000
# 50k questions × 2 languages = 100k localisation rows (minimum envelope)
DEFAULT_QUESTIONS = 50_000
DEFAULT_SEED = "minduel-perf-catalogue-v1"


def deterministic_uuid(seed: str) -> uuid.UUID:
    return uuid.uuid5(CATALOGUE_NS, seed)


def sql_quote(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def synthetic_title(kind: str, index: int, language: Language) -> str:
    """Placeholder titles — never production catalogue copy."""
    if language == "ar":
        return f"[أداء] {kind}-{index:05d}"
    return f"[PERF] {kind}-{index:05d}"


def synthetic_prompt(question_index: int, language: Language) -> str:
    if language == "ar":
        return (
            f"سؤال اصطناعي رقم {question_index} لاختبار الأداء فقط. "
            "لا محتوى إنتاجي."
        )
    return (
        f"Synthetic performance question #{question_index}. "
        "Not production content. Do not use for live catalogue."
    )


@dataclass(frozen=True)
class CompetitionRow:
    competition_id: str
    version_id: str
    slug: str
    language: Language
    title: str
    description: str
    lifecycle: str
    difficulty: str
    category: str
    vector_seed: str


@dataclass(frozen=True)
class QuestionRow:
    question_id: str
    version_id: str
    competition_version_id: str
    ordinal: int
    language: Language
    prompt: str
    guidance: str
    lifecycle: str


@dataclass(frozen=True)
class CatalogueStats:
    competitions: int
    competition_localisations: int
    questions: int
    question_localisations: int
    approved_question_localisations: int
    seed: str


def competition_difficulty(index: int) -> str:
    return ("BEGINNER", "INTERMEDIATE", "ADVANCED")[index % 3]


def competition_category(index: int) -> str:
    cats = (
        "GENERAL",
        "CULTURE",
        "SCIENCE",
        "SPORTS",
        "HISTORY",
        "LANGUAGE",
        "HOBBIES",
        "CURRENT",
    )
    return cats[index % len(cats)]


def generate_competitions(
    count: int,
    seed: str,
    languages: Sequence[Language] = LANGUAGES,
) -> Iterator[CompetitionRow]:
    if count < 1:
        raise ValueError("competitions must be >= 1")
    for i in range(1, count + 1):
        base = f"{seed}:competition:{i}"
        competition_id = str(deterministic_uuid(f"{base}:id"))
        version_id = str(deterministic_uuid(f"{base}:version"))
        slug = f"perf-comp-{i:05d}"
        # Primary language for version metadata alternates; localisations cover both.
        primary: Language = "en" if i % 10 < 7 else "ar"
        for lang in languages:
            yield CompetitionRow(
                competition_id=competition_id,
                version_id=version_id,
                slug=slug,
                language=lang,
                title=synthetic_title("competition", i, lang),
                description=(
                    f"Synthetic competition {i} for load tests ({lang})."
                    if lang == "en"
                    else f"مسابقة اصطناعية {i} لاختبار الحمل ({lang})."
                ),
                lifecycle="APPROVED",
                difficulty=competition_difficulty(i),
                category=competition_category(i),
                vector_seed=f"{seed}:cvec:{i}",
            )
        # ensure primary is used (already emitted both languages)
        _ = primary


def generate_questions(
    question_count: int,
    competition_count: int,
    seed: str,
    languages: Sequence[Language] = LANGUAGES,
) -> Iterator[QuestionRow]:
    if question_count < 1:
        raise ValueError("questions must be >= 1")
    if competition_count < 1:
        raise ValueError("competition_count must be >= 1")
    for q in range(1, question_count + 1):
        comp_index = ((q - 1) % competition_count) + 1
        ordinal = ((q - 1) // competition_count) + 1
        base = f"{seed}:question:{q}"
        question_id = str(deterministic_uuid(f"{base}:id"))
        version_id = str(deterministic_uuid(f"{base}:version"))
        competition_version_id = str(
            deterministic_uuid(f"{seed}:competition:{comp_index}:version")
        )
        for lang in languages:
            yield QuestionRow(
                question_id=question_id,
                version_id=version_id,
                competition_version_id=competition_version_id,
                ordinal=ordinal,
                language=lang,
                prompt=synthetic_prompt(q, lang),
                guidance=(
                    "Synthetic guidance — not production."
                    if lang == "en"
                    else "إرشاد اصطناعي — ليس للإنتاج."
                ),
                lifecycle="APPROVED",
            )


def count_localisation_rows(question_count: int, languages: Sequence[Language]) -> int:
    return question_count * len(languages)


def validate_envelope(
    competitions: int,
    question_localisations: int,
    min_competitions: int = 1000,
    min_question_localisations: int = 100_000,
) -> None:
    if competitions < min_competitions:
        raise ValueError(
            f"competitions {competitions} < launch envelope minimum {min_competitions} (KB §30.1)"
        )
    if question_localisations < min_question_localisations:
        raise ValueError(
            f"question/localisation rows {question_localisations} < "
            f"launch envelope minimum {min_question_localisations} (KB §30.1)"
        )


def emit_sql_header() -> str:
    return """-- Generated by generate_catalogue.py (ticket 2238)
-- Synthetic catalogue only — minduel_perf schema. Not production content.
-- Requires: SET minduel.perf_allow_bulk_seed = 'true';

DO $$
BEGIN
  IF current_setting('minduel.perf_allow_bulk_seed', true) IS DISTINCT FROM 'true' THEN
    RAISE EXCEPTION 'Refusing catalogue seed without minduel.perf_allow_bulk_seed=true';
  END IF;
END $$;

CREATE SCHEMA IF NOT EXISTS minduel_perf;

CREATE TABLE IF NOT EXISTS minduel_perf.competition (
  competition_id uuid NOT NULL,
  version_id uuid NOT NULL,
  slug text NOT NULL,
  language char(2) NOT NULL CHECK (language IN ('en','ar')),
  title text NOT NULL,
  description text NOT NULL,
  lifecycle text NOT NULL,
  difficulty text NOT NULL,
  category text NOT NULL,
  vector_seed text NOT NULL,
  synthetic boolean NOT NULL DEFAULT true,
  PRIMARY KEY (version_id, language),
  CONSTRAINT ck_comp_lifecycle CHECK (lifecycle IN ('DRAFT','APPROVED','RETIRED')),
  CONSTRAINT ck_comp_title_synthetic CHECK (
    title LIKE '[PERF]%' OR title LIKE '[أداء]%'
  )
);

CREATE TABLE IF NOT EXISTS minduel_perf.question (
  question_id uuid NOT NULL,
  version_id uuid NOT NULL,
  competition_version_id uuid NOT NULL,
  ordinal int NOT NULL CHECK (ordinal >= 1),
  language char(2) NOT NULL CHECK (language IN ('en','ar')),
  prompt text NOT NULL,
  guidance text NOT NULL,
  lifecycle text NOT NULL,
  synthetic boolean NOT NULL DEFAULT true,
  PRIMARY KEY (version_id, language),
  CONSTRAINT ck_q_lifecycle CHECK (lifecycle IN ('DRAFT','APPROVED','RETIRED')),
  CONSTRAINT ck_q_prompt_synthetic CHECK (
    prompt LIKE 'Synthetic performance%' OR prompt LIKE 'سؤال اصطناعي%'
  )
);

CREATE INDEX IF NOT EXISTS idx_perf_comp_slug ON minduel_perf.competition (slug);
CREATE INDEX IF NOT EXISTS idx_perf_q_comp ON minduel_perf.question (competition_version_id);

TRUNCATE minduel_perf.question, minduel_perf.competition;

"""


def competition_sql(row: CompetitionRow) -> str:
    return (
        "INSERT INTO minduel_perf.competition ("
        "competition_id, version_id, slug, language, title, description, "
        "lifecycle, difficulty, category, vector_seed, synthetic"
        ") VALUES ("
        f"{sql_quote(row.competition_id)}::uuid, "
        f"{sql_quote(row.version_id)}::uuid, "
        f"{sql_quote(row.slug)}, "
        f"{sql_quote(row.language)}, "
        f"{sql_quote(row.title)}, "
        f"{sql_quote(row.description)}, "
        f"{sql_quote(row.lifecycle)}, "
        f"{sql_quote(row.difficulty)}, "
        f"{sql_quote(row.category)}, "
        f"{sql_quote(row.vector_seed)}, "
        "true);\n"
    )


def question_sql(row: QuestionRow) -> str:
    return (
        "INSERT INTO minduel_perf.question ("
        "question_id, version_id, competition_version_id, ordinal, language, "
        "prompt, guidance, lifecycle, synthetic"
        ") VALUES ("
        f"{sql_quote(row.question_id)}::uuid, "
        f"{sql_quote(row.version_id)}::uuid, "
        f"{sql_quote(row.competition_version_id)}::uuid, "
        f"{row.ordinal}, "
        f"{sql_quote(row.language)}, "
        f"{sql_quote(row.prompt)}, "
        f"{sql_quote(row.guidance)}, "
        f"{sql_quote(row.lifecycle)}, "
        "true);\n"
    )


def write_sql(
    path: Path,
    competitions: Iterable[CompetitionRow],
    questions: Iterable[QuestionRow],
    batch_comment_every: int = 5000,
) -> CatalogueStats:
    comp_n = 0
    comp_loc = 0
    q_n = 0
    q_loc = 0
    seen_comp: set[str] = set()
    seen_q: set[str] = set()

    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="\n") as fh:
        fh.write(emit_sql_header())
        fh.write("\\echo Seeding synthetic competitions...\n")
        for row in competitions:
            fh.write(competition_sql(row))
            comp_loc += 1
            if row.version_id not in seen_comp:
                seen_comp.add(row.version_id)
                comp_n += 1
            if comp_loc % batch_comment_every == 0:
                fh.write(f"-- competition localisations written: {comp_loc}\n")

        fh.write("\\echo Seeding synthetic questions/localisations...\n")
        for row in questions:
            fh.write(question_sql(row))
            q_loc += 1
            if row.version_id not in seen_q:
                seen_q.add(row.version_id)
                q_n += 1
            if q_loc % batch_comment_every == 0:
                fh.write(f"-- question localisations written: {q_loc}\n")

        fh.write(
            """
INSERT INTO minduel_perf.seed_control (seed_name, target_accounts, notes)
VALUES ('catalogue_v1', 0, 'catalogue competitions+questions synthetic')
ON CONFLICT (seed_name) DO UPDATE
  SET completed_at = now(),
      notes = EXCLUDED.notes;

SELECT
  (SELECT count(DISTINCT version_id) FROM minduel_perf.competition) AS competitions,
  (SELECT count(*) FROM minduel_perf.competition) AS competition_localisations,
  (SELECT count(DISTINCT version_id) FROM minduel_perf.question) AS questions,
  (SELECT count(*) FROM minduel_perf.question) AS question_localisations,
  (SELECT count(*) FROM minduel_perf.question WHERE lifecycle = 'APPROVED') AS approved_question_localisations;
"""
        )

    return CatalogueStats(
        competitions=comp_n,
        competition_localisations=comp_loc,
        questions=q_n,
        question_localisations=q_loc,
        approved_question_localisations=q_loc,
        seed="",
    )


def content_fingerprint(rows: Sequence[str]) -> str:
    h = hashlib.sha256()
    for r in rows:
        h.update(r.encode("utf-8"))
    return h.hexdigest()


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--competitions", type=int, default=DEFAULT_COMPETITIONS)
    p.add_argument(
        "--questions",
        type=int,
        default=DEFAULT_QUESTIONS,
        help="Base question versions (localisations = questions × languages)",
    )
    p.add_argument("--seed", default=DEFAULT_SEED)
    p.add_argument("--out-dir", type=Path, default=Path("build/evidence/performance/data/catalogue"))
    p.add_argument("--sql-name", default="generate_catalogue.generated.sql")
    p.add_argument("--summary-only", action="store_true")
    p.add_argument("--dry-run", action="store_true", help="Do not write SQL file")
    p.add_argument(
        "--allow-below-envelope",
        action="store_true",
        help="Permit counts below KB §30.1 for unit/dev samples only",
    )
    return p


def main(argv: Sequence[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    langs = LANGUAGES
    q_loc = count_localisation_rows(args.questions, langs)
    if not args.allow_below_envelope:
        validate_envelope(args.competitions, q_loc)

    comps = list(generate_competitions(args.competitions, args.seed, langs))
    questions = list(generate_questions(args.questions, args.competitions, args.seed, langs))

    stats = CatalogueStats(
        competitions=args.competitions,
        competition_localisations=len(comps),
        questions=args.questions,
        question_localisations=len(questions),
        approved_question_localisations=sum(1 for q in questions if q.lifecycle == "APPROVED"),
        seed=args.seed,
    )

    if not args.dry_run and not args.summary_only:
        out_sql = args.out_dir / args.sql_name
        written = write_sql(out_sql, comps, questions)
        stats = CatalogueStats(
            competitions=written.competitions,
            competition_localisations=written.competition_localisations,
            questions=written.questions,
            question_localisations=written.question_localisations,
            approved_question_localisations=written.approved_question_localisations,
            seed=args.seed,
        )
        summary_path = args.out_dir / "catalogue_summary.json"
        summary_path.parent.mkdir(parents=True, exist_ok=True)
        summary_path.write_text(
            json.dumps(asdict(stats), indent=2) + "\n",
            encoding="utf-8",
        )
        print(f"Wrote {out_sql}", file=sys.stderr)
        print(f"Wrote {summary_path}", file=sys.stderr)

    print(json.dumps(asdict(stats), indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
