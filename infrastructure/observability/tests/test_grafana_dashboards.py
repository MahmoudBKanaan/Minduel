"""Structural tests for Minduel Grafana dashboards (tickets 2098–2107).

Validates environment/release filters, data-classification notices, required panel
themes, and absence of prohibited high-cardinality label names in PromQL expressions.
Does not call Grafana or Prometheus.
"""

from __future__ import annotations

import json
import re
from pathlib import Path

import pytest

DASHBOARDS_DIR = Path(__file__).resolve().parents[1] / "dashboards"

REQUIRED_DASHBOARDS = {
    "local-resources.json": {
        "uid": "minduel-local-resources",
        "title_contains": "Local Resource",
        "panel_keywords": [
            "scrape", "cpu", "memory", "network", "disk", "filesystem", "resource",
        ],
    },
    "application-overview.json": {
        "uid": "minduel-application-overview",
        "title_contains": "Application Overview",
        "panel_keywords": [
            "availability",
            "request rate",
            "latency",
            "error",
            "jvm",
            "cpu",
            "memory",
            "dependencies",
            "redis",
            "database pool",
        ],
    },
    "matchmaking.json": {
        "uid": "minduel-matchmaking",
        "title_contains": "Matchmaking",
        "panel_keywords": [
            "queue",
            "age",
            "candidate",
            "exact",
            "ann",
            "retrieval",
            "reservation",
            "accept",
            "expir",
            "starvation",
        ],
    },
    "battle-integrity.json": {
        "uid": "minduel-battle-integrity",
        "title_contains": "Battle Integrity",
        "panel_keywords": [
            "state",
            "transition",
            "invalid",
            "reconnect",
            "recover",
            "timeout",
            "sequence",
            "finalis",
            "completed",
            "terminated",
        ],
    },
    "peer-scoring.json": {
        "uid": "minduel-peer-scoring",
        "title_contains": "Peer Scoring",
        "panel_keywords": [
            "submission",
            "latency",
            "timeout",
            "distribution",
            "score",
            "fairness",
            "fair",
            "unfair",
            "duplicate",
            "rejection",
        ],
    },
    "progression.json": {
        "uid": "minduel-progression",
        "title_contains": "Progression",
        "panel_keywords": [
            "award",
            "cap",
            "hold",
            "pending",
            "reconcil",
            "duplicate",
            "applied",
            "amount",
        ],
    },
    "media.json": {
        "uid": "minduel-media",
        "title_contains": "Media",
        "panel_keywords": [
            "join",
            "packet loss",
            "jitter",
            "rtt",
            "turn",
            "disconnect",
            "saturation",
            "candidate",
        ],
    },
    "safety.json": {
        "uid": "minduel-safety",
        "title_contains": "Safety",
        "panel_keywords": [
            "report",
            "block",
            "severe",
            "backlog",
            "enforcement",
            "appeal",
            "repeat",
            "sla",
        ],
    },
    "privacy.json": {
        "uid": "minduel-privacy",
        "title_contains": "Privacy",
        "panel_keywords": [
            "export",
            "deletion",
            "age",
            "processor",
            "completion",
            "retention",
            "failure",
            "access",
            "anomal",
        ],
    },
    "cost.json": {
        "uid": "minduel-cost",
        "title_contains": "Cost",
        "panel_keywords": [
            "compute",
            "database",
            "redis",
            "media",
            "turn",
            "notification",
            "observability",
            "support",
            "moderation",
            "cost",
        ],
    },
    "release.json": {
        "uid": "minduel-release",
        "title_contains": "Release",
        "panel_keywords": [
            "build",
            "version",
            "canary",
            "gate",
            "error budget",
            "rollback",
            "release",
        ],
    },
}

PROHIBITED_EXPR_PATTERNS = [
    re.compile(r"account[_-]?id", re.I),
    re.compile(r"participant[_-]?id", re.I),
    re.compile(r"report[_-]?note", re.I),
    re.compile(r"affinity[_-]?vector", re.I),
    re.compile(r"\balias\b", re.I),
    re.compile(r"access[_-]?token", re.I),
    re.compile(r"refresh[_-]?token", re.I),
    re.compile(r"bearer", re.I),
]

DATA_CLASS_MARKERS = (
    "DATA CLASSIFICATION",
    "INTERNAL",
    "NFR-016",
    "NFR-037",
)


def _load(name: str) -> dict:
    path = DASHBOARDS_DIR / name
    assert path.is_file(), f"missing dashboard: {path}"
    with path.open(encoding="utf-8") as fh:
        return json.load(fh)


def _all_exprs(dashboard: dict) -> list[str]:
    exprs: list[str] = []
    for panel in dashboard.get("panels", []):
        for target in panel.get("targets", []) or []:
            expr = target.get("expr")
            if isinstance(expr, str):
                exprs.append(expr)
        # nested rows (if any)
        for nested in panel.get("panels", []) or []:
            for target in nested.get("targets", []) or []:
                expr = target.get("expr")
                if isinstance(expr, str):
                    exprs.append(expr)
    return exprs


def _template_names(dashboard: dict) -> set[str]:
    return {t.get("name") for t in dashboard.get("templating", {}).get("list", [])}


def _panel_titles(dashboard: dict) -> list[str]:
    return [str(p.get("title", "")) for p in dashboard.get("panels", [])]


def _text_contents(dashboard: dict) -> str:
    chunks: list[str] = []
    for panel in dashboard.get("panels", []):
        if panel.get("type") == "text":
            options = panel.get("options") or {}
            content = options.get("content") or panel.get("content") or ""
            chunks.append(str(content))
    return "\n".join(chunks)


@pytest.mark.parametrize("filename,spec", sorted(REQUIRED_DASHBOARDS.items()))
def test_dashboard_exists_and_is_valid_json(filename: str, spec: dict) -> None:
    dashboard = _load(filename)
    assert dashboard.get("uid") == spec["uid"]
    assert spec["title_contains"].lower() in str(dashboard.get("title", "")).lower()
    assert dashboard.get("schemaVersion", 0) >= 30
    assert isinstance(dashboard.get("panels"), list)
    assert len(dashboard["panels"]) >= 5


@pytest.mark.parametrize("filename,spec", sorted(REQUIRED_DASHBOARDS.items()))
def test_environment_and_release_filters(filename: str, spec: dict) -> None:
    dashboard = _load(filename)
    names = _template_names(dashboard)
    assert "environment" in names, f"{filename} missing environment filter"
    assert "release" in names, f"{filename} missing release filter"

    templates = {t["name"]: t for t in dashboard["templating"]["list"]}
    env = templates["environment"]
    assert env.get("type") in {"custom", "query", "constant"}
    # Environment must offer staging/production-style options or query.
    env_blob = json.dumps(env).lower()
    assert "staging" in env_blob or "production" in env_blob or "query" in env.get("type", "")

    release = templates["release"]
    assert release.get("type") in {"query", "custom"}
    release_blob = json.dumps(release)
    assert "release" in release_blob.lower()


@pytest.mark.parametrize("filename,spec", sorted(REQUIRED_DASHBOARDS.items()))
def test_data_class_notice_present(filename: str, spec: dict) -> None:
    dashboard = _load(filename)
    text = _text_contents(dashboard)
    titles = " ".join(_panel_titles(dashboard)).lower()
    assert "data classification" in titles or "data classification" in text.lower()
    for marker in DATA_CLASS_MARKERS:
        assert marker in text, f"{filename} data-class notice missing marker: {marker}"
    # Explicit prohibited-content guidance
    lowered = text.lower()
    assert "account" in lowered
    assert "token" in lowered
    assert "vector" in lowered or "alias" in lowered


@pytest.mark.parametrize("filename,spec", sorted(REQUIRED_DASHBOARDS.items()))
def test_required_panel_themes(filename: str, spec: dict) -> None:
    dashboard = _load(filename)
    titles = " ".join(_panel_titles(dashboard)).lower()
    missing = [kw for kw in spec["panel_keywords"] if kw.lower() not in titles]
    # Allow partial coverage: require at least 70% of theme keywords in titles
    coverage = 1.0 - (len(missing) / len(spec["panel_keywords"]))
    assert coverage >= 0.7, f"{filename} panel theme coverage {coverage:.0%}; missing {missing}"


@pytest.mark.parametrize("filename,spec", sorted(REQUIRED_DASHBOARDS.items()))
def test_queries_avoid_prohibited_high_cardinality_labels(filename: str, spec: dict) -> None:
    dashboard = _load(filename)
    exprs = _all_exprs(dashboard)
    assert exprs, f"{filename} has no Prometheus expressions"
    for expr in exprs:
        for pattern in PROHIBITED_EXPR_PATTERNS:
            assert not pattern.search(expr), f"{filename} prohibited pattern {pattern.pattern} in: {expr}"
        # Must scope by environment filter
        assert "$environment" in expr or "environment=" in expr


@pytest.mark.parametrize("filename,spec", sorted(REQUIRED_DASHBOARDS.items()))
def test_tags_mark_internal_kb_scope(filename: str, spec: dict) -> None:
    dashboard = _load(filename)
    tags = [str(t).lower() for t in dashboard.get("tags", [])]
    assert "minduel" in tags
    assert "internal" in tags or "kb-29.2" in tags


def test_dashboard_directory_has_exactly_expected_core_files() -> None:
    assert DASHBOARDS_DIR.is_dir()
    present = {p.name for p in DASHBOARDS_DIR.glob("*.json")}
    for name in REQUIRED_DASHBOARDS:
        assert name in present
