"""Deterministic Cloud Armor policy model for controlled local abuse exercises.

This never sends network traffic. It mirrors the reviewed edge thresholds so CI can prove safe
rejection, bounded accounting and recovery without attacking a shared environment.
"""

from __future__ import annotations

from dataclasses import dataclass


@dataclass
class _Window:
    started_at: int
    count: int = 0
    banned_until: int = 0


class EdgeAbuseModel:
    def __init__(
        self,
        *,
        rate_limit: int,
        ban_threshold: int,
        interval_seconds: int,
        ban_duration_seconds: int,
        maximum_keys: int = 10_000,
    ) -> None:
        if not 0 < rate_limit < ban_threshold:
            raise ValueError("rate_limit must be positive and below ban_threshold")
        if interval_seconds <= 0 or ban_duration_seconds <= 0 or maximum_keys <= 0:
            raise ValueError("durations and maximum_keys must be positive")
        self.rate_limit = rate_limit
        self.ban_threshold = ban_threshold
        self.interval_seconds = interval_seconds
        self.ban_duration_seconds = ban_duration_seconds
        self.maximum_keys = maximum_keys
        self._windows: dict[str, _Window] = {}

    @property
    def retained_keys(self) -> int:
        return len(self._windows)

    def admit(self, source: str, now_seconds: int) -> bool:
        window = self._windows.get(source)
        if window is None:
            self._prune(now_seconds)
            if len(self._windows) >= self.maximum_keys:
                return False
            window = _Window(started_at=now_seconds)
            self._windows[source] = window
        if now_seconds < window.banned_until:
            return False
        if now_seconds - window.started_at >= self.interval_seconds:
            window.started_at = now_seconds
            window.count = 0
        window.count += 1
        if window.count > self.ban_threshold:
            window.banned_until = now_seconds + self.ban_duration_seconds
            return False
        return window.count <= self.rate_limit

    def _prune(self, now_seconds: int) -> None:
        expired = [
            source
            for source, window in self._windows.items()
            if now_seconds >= window.banned_until
            and now_seconds - window.started_at >= self.interval_seconds
        ]
        for source in expired:
            self._windows.pop(source, None)

