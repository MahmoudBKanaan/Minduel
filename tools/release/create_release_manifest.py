#!/usr/bin/env python3
"""Create a commit-, contract-, configuration- and artifact-bound release manifest once."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path

import yaml

REQUIRED_PRODUCT_VERSIONS = {
    "assessment",
    "affinity_vector",
    "matching",
    "recommendation",
    "question",
    "scoring",
    "progression",
}


def digest(path: Path) -> str:
    return "sha256:" + hashlib.sha256(path.read_bytes()).hexdigest()


def image_digest(reference: str) -> str:
    match = re.search(r"@(sha256:[0-9a-f]{64})$", reference)
    if not match:
        raise ValueError("image references must be digest pinned")
    return match.group(1)


def openapi_version(path: Path) -> str:
    match = re.search(r"^  version:\s*([^\s]+)", path.read_text(encoding="utf-8"), re.MULTILINE)
    if not match:
        raise ValueError(f"OpenAPI version is missing: {path}")
    return match.group(1)


def load_product_versions(path: Path) -> dict[str, str]:
    document = yaml.safe_load(path.read_text(encoding="utf-8"))
    versions = document.get("versions", {}) if isinstance(document, dict) else {}
    if document.get("status") != "locked" or set(versions) != REQUIRED_PRODUCT_VERSIONS:
        raise ValueError("product versions must be locked and contain exactly the governed version set")
    if not all(isinstance(value, str) and value.strip() for value in versions.values()):
        raise ValueError("product versions must be non-empty strings")
    return versions


def load_feature_flags(path: Path, kill_switches_path: Path = Path("config/kill-switches.yaml")) -> dict[str, bool]:
    document = yaml.safe_load(path.read_text(encoding="utf-8"))
    features = document.get("features", {}) if isinstance(document, dict) else {}
    flags = {
        name: item.get("enabled")
        for name, item in features.items()
        if isinstance(item, dict) and isinstance(item.get("enabled"), bool)
    }
    flags.update({"publicRegistration": False, "liveMatching": False})
    switches = yaml.safe_load(kill_switches_path.read_text(encoding="utf-8"))
    for name, item in switches.get("switches", {}).items():
        if not isinstance(item, dict) or not isinstance(item.get("default"), bool):
            raise ValueError(f"kill switch lacks a boolean default: {name}")
        flags[f"killSwitch.{name}"] = item["default"]
    return dict(sorted(flags.items()))


def write_manifest(output: Path, payload: dict) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(payload, stream, indent=2, sort_keys=True)
        stream.write("\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--release-id")
    parser.add_argument("--commit", required=True)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--algorithm-versions", required=True)
    parser.add_argument("--product-versions", type=Path, default=Path("config/release/product-versions.yaml"))
    parser.add_argument("--feature-flags", type=Path, default=Path("config/release/production-features.yaml"))
    parser.add_argument("--kill-switches", type=Path, default=Path("config/kill-switches.yaml"))
    parser.add_argument("--backend-image", required=True)
    parser.add_argument("--admin-image", required=True)
    parser.add_argument("--aab", type=Path, required=True)
    parser.add_argument("--sbom", type=Path, required=True)
    parser.add_argument("--config", type=Path, required=True)
    parser.add_argument("--evidence-manifest", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"[0-9a-f]{40}", args.commit):
        raise SystemExit("immutable commit required")
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.-]+)?", args.tag):
        raise SystemExit("semantic release tag required")
    try:
        algorithms = json.loads(args.algorithm_versions)
        if not isinstance(algorithms, dict) or not algorithms:
            raise ValueError("algorithm versions must be a non-empty JSON object")
        release_id = args.release_id or args.tag
        payload = {
            "schemaVersion": "1.0",
            "releaseId": release_id,
            "gitTag": args.tag,
            "commit": args.commit,
            "contractVersions": {
                "openapi": openapi_version(Path("contracts/openapi/minduel-v1.yaml")),
                "releaseEvidenceSchema": "1.0",
                "applicationConfigSchema": "1.0",
            },
            "productVersions": load_product_versions(args.product_versions),
            "algorithmVersions": algorithms,
            "featureFlags": load_feature_flags(args.feature_flags, args.kill_switches),
            "containerDigests": {
                "backend": image_digest(args.backend_image),
                "admin-web": image_digest(args.admin_image),
            },
            "androidAabDigest": digest(args.aab),
            "sbomDigest": digest(args.sbom),
            "configDigest": digest(args.config),
            "evidenceManifestDigest": digest(args.evidence_manifest),
        }
        write_manifest(args.output, payload)
        return 0
    except (FileExistsError, OSError, ValueError, json.JSONDecodeError, yaml.YAMLError) as error:
        raise SystemExit(f"release manifest rejected: {error}") from error


if __name__ == "__main__":
    raise SystemExit(main())
