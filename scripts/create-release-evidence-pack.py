#!/usr/bin/env python3
"""Atomically assemble a content-addressed release evidence pack."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
import tempfile
from datetime import datetime, timezone
from pathlib import Path

import yaml


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return "sha256:" + digest.hexdigest()


def required_paths(gates: dict) -> set[str]:
    paths = {"release-manifest.json", "gates.yaml"}
    for gate in gates.get("gates", []):
        paths.update(gate.get("evidence_paths", []))
    return paths


def safe_source(root: Path, relative: str) -> Path:
    if not relative or Path(relative).is_absolute() or ".." in Path(relative).parts:
        raise ValueError(f"unsafe evidence path: {relative}")
    candidate = root / relative
    if not candidate.exists():
        matches = [path for path in root.glob(f"**/{relative}") if path.is_file()]
        if len(matches) != 1:
            raise ValueError(f"mandatory evidence must have exactly one source: {relative}")
        candidate = matches[0]
    if candidate.is_symlink():
        raise ValueError(f"symbolic links are prohibited in evidence: {relative}")
    resolved = candidate.resolve()
    if root.resolve() not in resolved.parents:
        raise ValueError(f"evidence escapes source root: {relative}")
    if not resolved.is_file():
        raise ValueError(f"mandatory evidence is missing: {relative}")
    return resolved


def assemble(source_root: Path, output: Path, release_id: str, commit: str, tag: str) -> Path:
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]{2,79}", release_id):
        raise ValueError("invalid release ID")
    if not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError("commit must be a full lowercase SHA")
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.-]+)?", tag):
        raise ValueError("tag must be a semantic release tag")
    if output.exists():
        raise ValueError(f"immutable evidence pack already exists: {output}")

    manifest_source = safe_source(source_root, "release-manifest.json")
    gates_source = safe_source(source_root, "gates.yaml")
    release = json.loads(manifest_source.read_text(encoding="utf-8"))
    gates = yaml.safe_load(gates_source.read_text(encoding="utf-8"))
    manifest_release_id = release.get("releaseId", release_id)
    manifest_tag = release.get("gitTag", release.get("tag"))
    if manifest_release_id != release_id or release.get("commit") != commit or manifest_tag != tag:
        raise ValueError("release manifest identity does not match requested release")
    containers = release.get("containerDigests", release.get("imageDigests"))
    android = release.get("androidAabDigest")
    if android is None and release.get("aabSha256"):
        android = "sha256:" + release["aabSha256"].removeprefix("sha256:")
    if not isinstance(containers, dict) or not containers or not android:
        raise ValueError("release manifest lacks mandatory artifact digests")
    normalised_containers = {}
    for name, value in containers.items():
        digest_match = re.search(r"(sha256:[0-9a-f]{64})$", str(value))
        if not digest_match:
            raise ValueError(f"container digest is not immutable: {name}")
        normalised_containers[name] = digest_match.group(1)

    mandatory = sorted(required_paths(gates))
    sources = {relative: safe_source(source_root, relative) for relative in mandatory}
    output.parent.mkdir(parents=True, exist_ok=True)
    temporary = Path(tempfile.mkdtemp(prefix=f".{output.name}-", dir=output.parent))
    try:
        records = []
        for relative, source in sources.items():
            destination = temporary / relative
            destination.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source, destination)
            os.chmod(destination, 0o444)
            records.append(
                {"path": relative, "bytes": destination.stat().st_size, "sha256": sha256(destination)}
            )
        pack_manifest = {
            "schemaVersion": "1.0",
            "releaseId": release_id,
            "gitTag": tag,
            "commit": commit,
            "createdAt": datetime.now(timezone.utc).isoformat().replace("+00:00", "Z"),
            "artifactDigests": {
                "androidAab": android,
                **normalised_containers,
            },
            "files": records,
        }
        target = temporary / "manifest.json"
        target.write_text(json.dumps(pack_manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        os.chmod(target, 0o444)
        temporary.rename(output)
    except Exception:
        shutil.rmtree(temporary, ignore_errors=True)
        raise
    return output / "manifest.json"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-root", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--release-id", required=True)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--tag", required=True)
    args = parser.parse_args()
    try:
        print(assemble(args.source_root, args.output, args.release_id, args.commit, args.tag))
        return 0
    except (KeyError, OSError, ValueError, json.JSONDecodeError, yaml.YAMLError) as error:
        print(f"release evidence pack rejected: {error}")
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
