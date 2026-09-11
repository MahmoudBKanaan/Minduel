"""Executable driver adapters: Playwright, Appium, Maestro (ticket 2191+).

Drivers produce command plans and optional subprocess invocation. Default dry_run
never launches browsers or devices.
"""

from __future__ import annotations

import json
import shutil
import subprocess
from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any


@dataclass
class DriverResult:
    driver: str
    status: str  # planned | passed | failed | skipped
    command: list[str] = field(default_factory=list)
    detail: str = ""
    artefact_paths: list[str] = field(default_factory=list)


class E2EDriver(ABC):
    name: str

    def __init__(self, scenario_dir: Path, evidence_dir: Path, dry_run: bool = True) -> None:
        self.scenario_dir = scenario_dir
        self.evidence_dir = evidence_dir
        self.dry_run = dry_run
        self.evidence_dir.mkdir(parents=True, exist_ok=True)

    @abstractmethod
    def plan(self) -> DriverResult:
        ...

    def execute(self) -> DriverResult:
        planned = self.plan()
        if self.dry_run:
            planned.status = "planned"
            return planned
        if not planned.command:
            planned.status = "skipped"
            planned.detail = "no command"
            return planned
        try:
            completed = subprocess.run(
                planned.command,
                cwd=str(self.scenario_dir),
                check=False,
                capture_output=True,
                text=True,
            )
            planned.status = "passed" if completed.returncode == 0 else "failed"
            planned.detail = (completed.stderr or completed.stdout or "")[-1500:]
        except OSError as exc:
            planned.status = "failed"
            planned.detail = str(exc)
        return planned


class PlaywrightDriver(E2EDriver):
    name = "playwright"

    def plan(self) -> DriverResult:
        spec = self.scenario_dir / "playwright"
        specs = list(spec.glob("*.spec.ts")) if spec.is_dir() else []
        cmd = ["npx", "playwright", "test", str(specs[0])] if specs else []
        return DriverResult(
            driver=self.name,
            status="planned",
            command=cmd,
            detail=f"specs={len(specs)}",
            artefact_paths=[str(self.evidence_dir / "playwright")],
        )


class AppiumDriver(E2EDriver):
    name = "appium"

    def plan(self) -> DriverResult:
        appium_dir = self.scenario_dir / "appium"
        scripts = list(appium_dir.glob("*.py")) if appium_dir.is_dir() else []
        cmd = ["python", str(scripts[0])] if scripts else []
        return DriverResult(
            driver=self.name,
            status="planned",
            command=cmd,
            detail=f"scripts={len(scripts)}",
            artefact_paths=[str(self.evidence_dir / "appium")],
        )


class MaestroDriver(E2EDriver):
    name = "maestro"

    def plan(self) -> DriverResult:
        maestro_dir = self.scenario_dir / "maestro"
        flows = list(maestro_dir.glob("*.yaml")) if maestro_dir.is_dir() else []
        binary = shutil.which("maestro")
        cmd = [binary or "maestro", "test", str(flows[0])] if flows else []
        return DriverResult(
            driver=self.name,
            status="planned",
            command=cmd,
            detail=f"flows={len(flows)}; maestro_on_path={bool(binary)}",
            artefact_paths=[str(self.evidence_dir / "maestro")],
        )


def build_drivers(scenario_dir: Path, evidence_dir: Path, dry_run: bool = True) -> list[E2EDriver]:
    return [
        PlaywrightDriver(scenario_dir, evidence_dir / "playwright", dry_run=dry_run),
        AppiumDriver(scenario_dir, evidence_dir / "appium", dry_run=dry_run),
        MaestroDriver(scenario_dir, evidence_dir / "maestro", dry_run=dry_run),
    ]


def write_driver_manifest(results: list[DriverResult], path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    payload = [
        {
            "driver": r.driver,
            "status": r.status,
            "command": r.command,
            "detail": r.detail,
            "artefact_paths": r.artefact_paths,
        }
        for r in results
    ]
    path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
