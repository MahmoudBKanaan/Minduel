#!/usr/bin/env python3
"""Host-side local PostgreSQL backup and fresh-volume restore acceptance."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import time
import uuid

from local_stack import ROOT, compose_command, environment


POSTGRES_IMAGE = (
    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:"
    "2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938"
)
BACKUP_DIRECTORY = ROOT / "build" / "local-backups"
EVIDENCE_DIRECTORY = ROOT / "build" / "evidence" / "phase-4"

INVARIANT_QUERIES = {
    "battleResultFingerprint": """
        SELECT md5(coalesce(string_agg(concat_ws('|', id, battle_id, outcome,
          finalised_at, rule_version, account_a_raw, account_b_raw,
          account_a_strikes, account_b_strikes, account_a_penalty,
          account_b_penalty, account_a_adjusted, account_b_adjusted,
          coalesce(winner_account_id::text, 'NULL')), E'\\n' ORDER BY id), ''))
        FROM minduel.battle_result
    """,
    "deletionTombstoneFingerprint": """
        SELECT md5(coalesce(string_agg(concat_ws('|', id, encode(account_hash, 'hex'),
          source_request_id, created_at, coalesce(expires_at::text, 'NULL'), reason),
          E'\\n' ORDER BY id), '')) FROM minduel.deletion_tombstone
    """,
    "deletedAccountsBackedByTombstones": """
        SELECT count(*) FROM minduel.deletion_tombstone tombstone
        JOIN minduel.privacy_request request ON request.id=tombstone.source_request_id
        JOIN minduel.account account ON account.id=request.account_id
        WHERE request.type='DELETION' AND account.status='DELETED'
    """,
}


def latest_migration_version() -> str:
    versions = [
        int(match.group(1))
        for path in (ROOT / "backend").glob("*/src/main/resources/db/migration/V*.sql")
        if (match := re.match(r"V(\d+)__", path.name))
    ]
    if not versions:
        raise RuntimeError("no Flyway migrations found in source")
    return str(max(versions))


def run(command: list[str], *, input_file=None, capture: bool = False) -> subprocess.CompletedProcess:
    return subprocess.run(
        command,
        cwd=ROOT,
        stdin=input_file,
        check=True,
        capture_output=capture,
        text=capture,
    )


def safe_output_path(requested: Path | None) -> Path:
    timestamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    path = requested or (BACKUP_DIRECTORY / f"minduel-local-{timestamp}.dump")
    resolved = path.expanduser().resolve()
    forbidden = (ROOT / "infrastructure" / "compose" / "data").resolve()
    if resolved == forbidden or forbidden in resolved.parents:
        raise RuntimeError("backup destination must be outside Compose database storage")
    if resolved.suffix != ".dump":
        raise RuntimeError("local backups must use the .dump suffix")
    return resolved


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def backup(requested: Path | None = None) -> Path:
    values = environment()
    destination = safe_output_path(requested)
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_suffix(destination.suffix + ".partial")
    command = compose_command(
        values["MINDUEL_NETWORK_PROFILE"],
        "exec", "-T", "postgres", "pg_dump", "--format=custom", "--no-owner",
        "--no-privileges", "--username", values["POSTGRES_USER"],
        "--dbname", values["POSTGRES_DB"],
    )
    try:
        with temporary.open("wb") as output:
            subprocess.run(command, cwd=ROOT, stdout=output, check=True)
        if temporary.stat().st_size == 0:
            raise RuntimeError("pg_dump produced an empty backup")
        temporary.replace(destination)
        manifest = {
            "schemaVersion": "1.0",
            "backupSha256": sha256_file(destination),
            "sourceInvariants": source_invariants(values),
            "capturedAt": datetime.now(timezone.utc).isoformat(),
        }
        destination.with_suffix(destination.suffix + ".manifest.json").write_text(
            json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    finally:
        temporary.unlink(missing_ok=True)
    return destination


def source_invariants(values: dict[str, str]) -> dict[str, str]:
    observed: dict[str, str] = {}
    for name, sql in INVARIANT_QUERIES.items():
        command = compose_command(
            values["MINDUEL_NETWORK_PROFILE"], "exec", "-T", "postgres",
            "psql", "--no-psqlrc", "--tuples-only", "--no-align",
            "--set", "ON_ERROR_STOP=1", "--username", values["POSTGRES_USER"],
            "--dbname", values["POSTGRES_DB"], "--command", sql,
        )
        observed[name] = run(command, capture=True).stdout.strip()
    return observed


def container_scalar(container: str, database: str, sql: str) -> str:
    completed = run([
        "docker", "exec", container, "psql", "--no-psqlrc", "--tuples-only",
        "--no-align", "--set", "ON_ERROR_STOP=1", "--username", "postgres",
        "--dbname", database, "--command", sql,
    ], capture=True)
    return completed.stdout.strip()


def verify_restored(container: str, database: str) -> dict[str, object]:
    queries = {
        "schemaVersion": """
            SELECT version FROM public.flyway_schema_history
            WHERE success ORDER BY installed_rank DESC LIMIT 1
        """,
        "seedVersion": "SELECT min(seed_version) FROM minduel.local_seed_manifest",
        "seedHash": "SELECT min(seed_hash) FROM minduel.local_seed_manifest",
        "activeCompetitions": """
            SELECT count(*) FROM minduel.competition_version
            WHERE lifecycle='ACTIVE' AND id IN (
              md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
              md5('minduel-local-competition-version:local-conversation-ar:ar')::uuid)
        """,
        "activeQuestions": """
            SELECT count(*) FROM minduel.question_version
            WHERE lifecycle='ACTIVE' AND source_ref='synthetic-local-catalogue-v1'
        """,
        "ordinaryParticipants": """
            SELECT count(*) FROM minduel.participant_profile
            WHERE account_id IN (
              '00000000-0000-4000-8000-000000000101'::uuid,
              '00000000-0000-4000-8000-000000000102'::uuid)
        """,
        "administratorRoles": "SELECT count(DISTINCT role) FROM minduel.local_admin_role",
        "completedBattles": "SELECT count(*) FROM minduel.battle WHERE state='COMPLETED'",
        "completedRounds": "SELECT count(*) FROM minduel.battle_round WHERE state='COMPLETED'",
        "deletionTombstones": "SELECT count(*) FROM minduel.deletion_tombstone",
        **INVARIANT_QUERIES,
    }
    observed = {name: container_scalar(container, database, query) for name, query in queries.items()}
    expected = {
        "schemaVersion": latest_migration_version(),
        "seedVersion": "minduel-local-v2",
        "seedHash": "6a00c8d4e35b8774ca7257c81f6a92b10cd9ad01efa4fbe3dbc84d6be6aaae7f",
        "activeCompetitions": "2",
        "activeQuestions": "24",
        "ordinaryParticipants": "2",
        "administratorRoles": "8",
        "completedBattles": "1",
        "completedRounds": "10",
        "deletionTombstones": "1",
        "deletedAccountsBackedByTombstones": "1",
    }
    failures = [f"{name}: expected {expected[name]}, observed {value}"
                for name, value in observed.items() if name in expected and value != expected[name]]
    if failures:
        raise RuntimeError("restore verification failed: " + "; ".join(failures))
    return observed


def assert_battle_results_immutable(container: str, database: str) -> None:
    attempted = subprocess.run([
        "docker", "exec", container, "psql", "--no-psqlrc", "--tuples-only",
        "--no-align", "--set", "ON_ERROR_STOP=1", "--username", "postgres",
        "--dbname", database, "--command",
        "UPDATE minduel.battle_result SET outcome=outcome "
        "WHERE id=(SELECT id FROM minduel.battle_result ORDER BY id LIMIT 1)",
    ], cwd=ROOT, capture_output=True, text=True)
    diagnostic = attempted.stdout + attempted.stderr
    if attempted.returncode == 0 or "battle_result is immutable" not in diagnostic:
        raise RuntimeError("restored battle_result did not reject an UPDATE through its immutable trigger")


def restore_test(dump: Path) -> Path:
    source = dump.expanduser().resolve()
    if not source.is_file() or source.stat().st_size == 0:
        raise RuntimeError(f"backup is absent or empty: {source}")
    suffix = uuid.uuid4().hex[:12]
    container = f"minduel-restore-test-{suffix}"
    volume = f"minduel-restore-test-{suffix}"
    database = "minduel_restore_test"
    password = f"synthetic-local-restore-{suffix}"
    created_volume = False
    try:
        run(["docker", "volume", "create", volume])
        created_volume = True
        run([
            "docker", "run", "--detach", "--name", container,
            "--env", f"POSTGRES_DB={database}",
            "--env", "POSTGRES_USER=postgres",
            "--env", f"POSTGRES_PASSWORD={password}",
            "--volume", f"{volume}:/var/lib/postgresql",
            POSTGRES_IMAGE,
        ])
        deadline = time.monotonic() + 90
        consecutive_ready = 0
        while time.monotonic() < deadline:
            ready = subprocess.run(
                ["docker", "exec", container, "pg_isready", "-U", "postgres", "-d", database],
                cwd=ROOT, capture_output=True,
            )
            if ready.returncode == 0:
                consecutive_ready += 1
                if consecutive_ready >= 3:
                    break
            else:
                consecutive_ready = 0
            time.sleep(1)
        else:
            raise RuntimeError("fresh restore database did not become ready within 90 seconds")
        run(["docker", "cp", str(source), f"{container}:/tmp/minduel.dump"])
        run([
            "docker", "exec", container, "pg_restore", "--exit-on-error", "--no-owner",
            "--no-privileges", "--username", "postgres", "--dbname", database,
            "/tmp/minduel.dump",
        ])
        observed = verify_restored(container, database)
        manifest_path = source.with_suffix(source.suffix + ".manifest.json")
        if not manifest_path.is_file():
            raise RuntimeError(f"backup invariant manifest is absent: {manifest_path}")
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        if manifest.get("backupSha256") != sha256_file(source):
            raise RuntimeError("backup hash no longer matches its invariant manifest")
        expected_invariants = manifest.get("sourceInvariants", {})
        invariant_failures = [
            f"{name}: source {value}, restored {observed.get(name)}"
            for name, value in expected_invariants.items() if observed.get(name) != value
        ]
        if invariant_failures:
            raise RuntimeError("restore invariant mismatch: " + "; ".join(invariant_failures))
        assert_battle_results_immutable(container, database)
        payload = {
            "schemaVersion": "1.0",
            "outcome": "PASS",
            "freshDockerVolume": volume,
            "backup": str(source),
            "backupSha256": sha256_file(source),
            "observed": observed,
            "sourceInvariants": expected_invariants,
            "immutableBattleResultMutationRejected": True,
            "verifiedAt": datetime.now(timezone.utc).isoformat(),
        }
        EVIDENCE_DIRECTORY.mkdir(parents=True, exist_ok=True)
        report = EVIDENCE_DIRECTORY / "local-restore-test.json"
        report.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
        return report
    finally:
        subprocess.run(["docker", "rm", "--force", container], cwd=ROOT, capture_output=True)
        if created_volume:
            subprocess.run(["docker", "volume", "rm", volume], cwd=ROOT, capture_output=True)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    subparsers = parser.add_subparsers(dest="command", required=True)
    backup_parser = subparsers.add_parser("backup", help="write a host-side custom PostgreSQL dump")
    backup_parser.add_argument("--output", type=Path)
    restore_parser = subparsers.add_parser("restore-test", help="restore a dump into a fresh Docker volume")
    restore_parser.add_argument("--input", required=True, type=Path)
    smoke_parser = subparsers.add_parser(
        "restore-smoke", help="restore an explicit or newest local backup into a fresh temporary volume")
    smoke_parser.add_argument("--input", type=Path)
    acceptance_parser = subparsers.add_parser(
        "acceptance", help="back up the running local database and verify a fresh-volume restore")
    acceptance_parser.add_argument("--output", type=Path)
    args = parser.parse_args(argv)
    if args.command == "backup":
        print(backup(args.output))
    elif args.command == "restore-test":
        print(restore_test(args.input))
    elif args.command == "restore-smoke":
        source = args.input
        if source is None:
            candidates = sorted(BACKUP_DIRECTORY.glob("*.dump"), key=lambda path: path.stat().st_mtime, reverse=True)
            source = candidates[0] if candidates else backup()
        print(restore_test(source))
    else:
        dump = backup(args.output)
        print(f"backup={dump}")
        print(f"restoreEvidence={restore_test(dump)}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (RuntimeError, subprocess.CalledProcessError) as error:
        print(f"local database operation failed: {error}", file=sys.stderr)
        raise SystemExit(1)
