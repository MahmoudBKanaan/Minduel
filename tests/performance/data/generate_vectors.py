#!/usr/bin/env python3
"""
Deterministic 32-dimensional affinity vectors and confidence arrays (ticket 2239).

KB D-006 / §10: Affinity Vector Version 1 has exactly 32 dimensions in [-1, 1]
and confidence in [0, 1]. Reproducible from integer or string seeds.

Used for performance seed data and matchmaking scale simulations — not clinical
or diagnostic output (D-001, D-005).

Usage:
  py -3 generate_vectors.py --seed demo --count 5 --format json
  py -3 generate_vectors.py --seed-start 1 --count 1000 --format sql --out vec.sql
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
import sys
import uuid
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Iterable, Iterator, Sequence

VECTOR_DIMS = 32
VECTOR_NS = uuid.UUID("b2c3d4e5-f6a7-4890-b123-456789abcdef")
VALUE_MIN = -1.0
VALUE_MAX = 1.0
CONF_MIN = 0.0
CONF_MAX = 1.0


@dataclass(frozen=True)
class AffinityVector:
    """Bounded 32-dim vector + confidence with provenance."""

    seed: str
    vector_id: str
    values: tuple[float, ...]
    confidence: tuple[float, ...]
    vector_version: str = "AV-1"
    algorithm_version: str = "ALG-1"

    def __post_init__(self) -> None:
        if len(self.values) != VECTOR_DIMS:
            raise ValueError(f"values must have {VECTOR_DIMS} dims")
        if len(self.confidence) != VECTOR_DIMS:
            raise ValueError(f"confidence must have {VECTOR_DIMS} dims")
        for v in self.values:
            if not (VALUE_MIN <= v <= VALUE_MAX) or math.isnan(v) or math.isinf(v):
                raise ValueError(f"value out of bounds: {v}")
        for c in self.confidence:
            if not (CONF_MIN <= c <= CONF_MAX) or math.isnan(c) or math.isinf(c):
                raise ValueError(f"confidence out of bounds: {c}")


def seed_to_bytes(seed: str | int) -> bytes:
    text = str(seed)
    return hashlib.sha256(f"minduel:vector:{text}".encode("utf-8")).digest()


def deterministic_uuid_for_seed(seed: str | int) -> uuid.UUID:
    return uuid.uuid5(VECTOR_NS, f"vector:{seed}")


def _u32_stream(seed: str | int) -> Iterator[int]:
    """Expandable deterministic u32 stream from seed (SHA-256 counter mode)."""
    counter = 0
    base = seed_to_bytes(seed)
    while True:
        block = hashlib.sha256(base + counter.to_bytes(8, "big")).digest()
        counter += 1
        for i in range(0, 32, 4):
            yield struct.unpack_from(">I", block, i)[0]


def unit_float_from_u32(x: int) -> float:
    """Map u32 to [0, 1]."""
    return x / 4294967295.0


def clamp(v: float, lo: float, hi: float) -> float:
    return max(lo, min(hi, v))


def generate_values(seed: str | int, dims: int = VECTOR_DIMS) -> tuple[float, ...]:
    """Generate dims values in [-1, 1], deterministic for seed."""
    stream = _u32_stream(f"{seed}:values")
    out: list[float] = []
    for _ in range(dims):
        u = unit_float_from_u32(next(stream))
        # Map [0,1] -> [-1,1] and quantize to 6 decimal places for SQL stability
        v = round((u * 2.0) - 1.0, 6)
        out.append(clamp(v, VALUE_MIN, VALUE_MAX))
    return tuple(out)


def generate_confidence(seed: str | int, dims: int = VECTOR_DIMS) -> tuple[float, ...]:
    """Generate dims confidence values in [0, 1], typically mid-high for matching."""
    stream = _u32_stream(f"{seed}:confidence")
    out: list[float] = []
    for _ in range(dims):
        u = unit_float_from_u32(next(stream))
        # Bias toward [0.4, 1.0] for usable matching confidence
        c = round(0.4 + u * 0.6, 6)
        out.append(clamp(c, CONF_MIN, CONF_MAX))
    return tuple(out)


def generate_vector(
    seed: str | int,
    *,
    vector_version: str = "AV-1",
    algorithm_version: str = "ALG-1",
) -> AffinityVector:
    seed_s = str(seed)
    return AffinityVector(
        seed=seed_s,
        vector_id=str(deterministic_uuid_for_seed(seed_s)),
        values=generate_values(seed_s),
        confidence=generate_confidence(seed_s),
        vector_version=vector_version,
        algorithm_version=algorithm_version,
    )


def generate_vectors(
    seeds: Iterable[str | int],
    **kwargs: str,
) -> Iterator[AffinityVector]:
    for s in seeds:
        yield generate_vector(s, **kwargs)  # type: ignore[arg-type]


def generate_vector_range(
    start: int,
    count: int,
    prefix: str = "n",
    **kwargs: str,
) -> Iterator[AffinityVector]:
    if count < 0:
        raise ValueError("count must be >= 0")
    for i in range(start, start + count):
        yield generate_vector(f"{prefix}:{i}", **kwargs)  # type: ignore[arg-type]


def cosine_similarity(a: Sequence[float], b: Sequence[float]) -> float:
    if len(a) != len(b):
        raise ValueError("dimension mismatch")
    dot = sum(x * y for x, y in zip(a, b))
    na = math.sqrt(sum(x * x for x in a))
    nb = math.sqrt(sum(y * y for y in b))
    if na == 0.0 or nb == 0.0:
        return 0.0
    return dot / (na * nb)


def confidence_weighted_similarity(a: AffinityVector, b: AffinityVector) -> float:
    """Simple confidence-aware similarity for tests (not full production algorithm)."""
    weights = tuple(min(ca, cb) for ca, cb in zip(a.confidence, b.confidence))
    wsum = sum(weights)
    if wsum <= 0:
        return 0.0
    # Weighted mean of element-wise agreement in [-1,1] mapped contribution
    acc = 0.0
    for va, vb, w in zip(a.values, b.values, weights):
        # agreement: 1 - |va-vb|/2
        acc += w * (1.0 - abs(va - vb) / 2.0)
    return acc / wsum


def to_json_obj(vec: AffinityVector) -> dict:
    return asdict(vec)


def to_pgvector_literal(values: Sequence[float]) -> str:
    return "[" + ",".join(f"{v:.6f}" for v in values) + "]"


def to_sql_array(values: Sequence[float]) -> str:
    return "ARRAY[" + ",".join(f"{v:.6f}" for v in values) + "]::real[]"


def vectors_to_sql(vectors: Iterable[AffinityVector]) -> str:
    lines = [
        "-- Generated by generate_vectors.py (ticket 2239)",
        "-- Deterministic synthetic affinity vectors for minduel_perf",
        "CREATE SCHEMA IF NOT EXISTS minduel_perf;",
        """CREATE TABLE IF NOT EXISTS minduel_perf.generated_vector (
  vector_id uuid PRIMARY KEY,
  seed text NOT NULL UNIQUE,
  vector_version text NOT NULL,
  algorithm_version text NOT NULL,
  values real[] NOT NULL,
  confidence real[] NOT NULL,
  CONSTRAINT ck_gen_vec_dims CHECK (cardinality(values) = 32),
  CONSTRAINT ck_gen_conf_dims CHECK (cardinality(confidence) = 32)
);""",
        "TRUNCATE minduel_perf.generated_vector;",
    ]
    for v in vectors:
        lines.append(
            "INSERT INTO minduel_perf.generated_vector ("
            "vector_id, seed, vector_version, algorithm_version, values, confidence"
            ") VALUES ("
            f"'{v.vector_id}'::uuid, "
            f"'{v.seed.replace(chr(39), chr(39)+chr(39))}', "
            f"'{v.vector_version}', "
            f"'{v.algorithm_version}', "
            f"{to_sql_array(v.values)}, "
            f"{to_sql_array(v.confidence)}"
            ");"
        )
    return "\n".join(lines) + "\n"


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--seed", help="Single seed string/int")
    p.add_argument("--seed-start", type=int, default=1, help="Start index for range mode")
    p.add_argument("--count", type=int, default=1)
    p.add_argument("--prefix", default="n")
    p.add_argument("--format", choices=("json", "jsonl", "sql"), default="json")
    p.add_argument("--out", type=Path, default=None)
    p.add_argument("--vector-version", default="AV-1")
    p.add_argument("--algorithm-version", default="ALG-1")
    return p


def main(argv: Sequence[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    kwargs = {
        "vector_version": args.vector_version,
        "algorithm_version": args.algorithm_version,
    }
    if args.seed is not None:
        vectors = [generate_vector(args.seed, **kwargs)]
        if args.count > 1:
            vectors = [
                generate_vector(f"{args.seed}:{i}", **kwargs) for i in range(args.count)
            ]
    else:
        vectors = list(
            generate_vector_range(args.seed_start, args.count, args.prefix, **kwargs)
        )

    if args.format == "json":
        payload = json.dumps([to_json_obj(v) for v in vectors], indent=2) + "\n"
    elif args.format == "jsonl":
        payload = "".join(json.dumps(to_json_obj(v)) + "\n" for v in vectors)
    else:
        payload = vectors_to_sql(vectors)

    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(payload, encoding="utf-8")
        print(f"Wrote {args.out}", file=sys.stderr)
    else:
        sys.stdout.write(payload)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
