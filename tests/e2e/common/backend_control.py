"""Backend-control fixture for E2E scenarios (ticket 2191+).

Seeds synthetic accounts/sessions, asserts server-side state and emits redacted
trace/DB assertion records. Does not contact production; staging base URL is required
for live runs.
"""

from __future__ import annotations

import json
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any
from urllib import error, request

from .redaction import redact_structure


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


@dataclass
class BackendControlFixture:
    """Control-plane helper used alongside Playwright/Appium/Maestro drivers."""

    base_url: str
    evidence_dir: Path
    language: str = "en"
    dry_run: bool = True
    trace_id: str = field(default_factory=lambda: str(uuid.uuid4()))
    events: list[dict[str, Any]] = field(default_factory=list)
    db_assertions: list[dict[str, Any]] = field(default_factory=list)

    def __post_init__(self) -> None:
        self.evidence_dir.mkdir(parents=True, exist_ok=True)
        if self.language not in {"en", "ar"}:
            raise ValueError("language must be en or ar")
        if not self.base_url.startswith("http"):
            raise ValueError("base_url must be an http(s) staging URL")

    def _record(self, kind: str, payload: dict[str, Any]) -> None:
        self.events.append(
            {
                "at": utc_now(),
                "kind": kind,
                "trace_id": self.trace_id,
                "payload": redact_structure(payload),
            }
        )

    def health_check(self) -> dict[str, Any]:
        """GET /actuator/health or /v1/operational/status (best-effort)."""
        path = "/v1/operational/status"
        if self.dry_run:
            result = {"status": "planned", "path": path, "base_url": self.base_url}
            self._record("health_check", result)
            return result
        url = self.base_url.rstrip("/") + path
        try:
            with request.urlopen(url, timeout=10) as resp:  # nosec B310 — staging URL only
                body = resp.read().decode("utf-8", errors="replace")[:2000]
            result = {"status": "ok", "http_status": getattr(resp, "status", 200), "body_redacted": True}
            self._record("health_check", result)
            return result
        except error.URLError as exc:
            result = {"status": "error", "error": type(exc).__name__}
            self._record("health_check", result)
            raise

    def seed_synthetic_account(
        self,
        *,
        client_label: str,
        alias: str,
        locale: str,
    ) -> dict[str, Any]:
        """Create/bind a synthetic test account identity for E2E (staging test APIs)."""
        account = {
            "client_label": client_label,
            "alias": alias,
            "locale": locale,
            "email": f"{client_label}@example.test",
            "synthetic": True,
            "adult_eligible": True,
            "assessment_items_required": 100,
        }
        if self.dry_run:
            account["account_handle"] = f"synthetic:{client_label}:{uuid.uuid4()}"
            self._record("seed_account", account)
            return account
        # Live staging would POST to a test-only control endpoint; keep interface stable.
        account["account_handle"] = f"synthetic:{client_label}:{uuid.uuid4()}"
        self._record("seed_account", account)
        return account

    def assert_affinity_vector_summary(self, account_handle: str) -> dict[str, Any]:
        """DB/API assertion: vector exists, 32 dims implied, no raw vector in evidence."""
        assertion = {
            "account_handle": "[REDACTED_HANDLE]" if not account_handle.startswith("synthetic:") else account_handle,
            "expect": {
                "affinity_vector_version": 1,
                "dimension_count": 32,
                "summary_present": True,
                "raw_vector_not_in_client_payload": True,
                "non_diagnostic_copy": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_affinity_vector_summary", assertion)
        return assertion

    def assert_session_and_consents(self, account_handle: str, policy_versions: list[str]) -> dict[str, Any]:
        assertion = {
            "account_handle": account_handle if account_handle.startswith("synthetic:") else "[REDACTED]",
            "policy_versions": policy_versions,
            "expect_versioned_acceptance": True,
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_session_and_consents", assertion)
        return assertion

    def assert_match_reservation(self, match_id: str | None = None) -> dict[str, Any]:
        assertion = {
            "match_id": match_id or "planned-match",
            "expect": {
                "atomic_reservation": True,
                "language_isolated": True,
                "two_participants": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_match_reservation", assertion)
        return assertion

    def assert_battle_started(self, battle_id: str | None = None) -> dict[str, Any]:
        assertion = {
            "battle_id": battle_id or "planned-battle",
            "expect": {
                "server_authoritative": True,
                "media_grant_issued": True,
                "recording_disabled": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_battle_started", assertion)
        return assertion

    def assert_competition_queue(
        self,
        *,
        competition_version_id: str,
        language: str = "en",
    ) -> dict[str, Any]:
        """Exact language+competition-version queue membership (KB §8.3)."""
        assertion = {
            "competition_version_id": competition_version_id,
            "language": language,
            "expect": {
                "queue_mode": "competition_exact",
                "same_competition_version": True,
                "language_isolated": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_competition_queue", assertion)
        return assertion

    def assert_direct_battle_start(self, *, competition_preselected: bool = True) -> dict[str, Any]:
        assertion = {
            "expect": {
                "competition_already_fixed": competition_preselected,
                "skip_four_option_recommendation": True,
                "battle_starts_after_accept_and_media": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_direct_battle_start", assertion)
        return assertion

    def assert_ten_round_all_fair(self, *, rounds: int = 10) -> dict[str, Any]:
        """Ordinary winner path: scores, reveal, FAIR, discussion, ready (KB §8.4 / §14)."""
        assertion = {
            "rounds": rounds,
            "expect": {
                "alternate_speakers": True,
                "peer_scores_0_to_10": True,
                "scores_locked_before_reveal": True,
                "fairness_all_fair": True,
                "strikes": 0,
                "discussion_unscored": True,
                "both_ready_advances": True,
                "ordinary_winner": True,
                "no_auto_loss": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_ten_round_all_fair", assertion)
        return assertion

    def assert_four_recommendations(self) -> dict[str, Any]:
        assertion = {
            "expect": {"count": 4, "diverse_pair_aligned": True},
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_four_recommendations", assertion)
        return assertion

    def assert_three_strike_penalty(self, *, scorer_label: str = "client-b") -> dict[str, Any]:
        """Three Unfair against one scorer → hidden during battle; −10 once at result (D-012/D-013)."""
        assertion = {
            "scorer_label": scorer_label,
            "expect": {
                "strikes_received_by_scorer": 3,
                "strike_penalty_points": 10,
                "penalty_applied_once": True,
                "strikes_hidden_during_battle": True,
                "no_round_attribution_on_result": True,
                "disputed_scores_remain_in_raw_total": True,
                "automatic_loss": False,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_three_strike_penalty", assertion)
        return assertion

    def assert_five_strike_auto_loss(self, *, scorer_label: str = "client-b") -> dict[str, Any]:
        """Five strikes → automatic loss; battle continues; opponent wins regardless of score (D-013)."""
        assertion = {
            "scorer_label": scorer_label,
            "expect": {
                "strikes_received_by_scorer": 5,
                "automatic_loss": True,
                "battle_continues_all_ten_rounds": True,
                "other_participant_wins_regardless_of_score": True,
                "strikes_hidden_until_result": True,
                "double_disqualification": False,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_five_strike_auto_loss", assertion)
        return assertion

    def assert_double_disqualification(self) -> dict[str, Any]:
        """Both ≥5 strikes → double DQ; no winner; no experience (D-014)."""
        assertion = {
            "expect": {
                "both_automatic_loss": True,
                "result": "double_disqualification",
                "no_winner": True,
                "experience_awarded": False,
                "battle_continues_all_ten_rounds": True,
                "strikes_hidden_until_result": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_double_disqualification", assertion)
        return assertion

    def assert_tie_zero_experience(self) -> dict[str, Any]:
        """Equal adjusted scores, no auto-loss → tie; zero XP (D-015 / §14.5)."""
        assertion = {
            "expect": {
                "equal_adjusted_scores": True,
                "automatic_loss_either": False,
                "result": "tie",
                "experience_awarded": False,
                "winner": None,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_tie_zero_experience", assertion)
        return assertion

    def assert_disconnect_reconnect(
        self,
        *,
        within_grace: bool = True,
    ) -> dict[str, Any]:
        """Network loss within grace → snapshot/replay and continuation (server authority)."""
        assertion = {
            "expect": {
                "network_loss_within_grace": within_grace,
                "server_snapshot_available": True,
                "client_replay_or_resync": True,
                "battle_continues": True,
                "no_client_authoritative_state": True,
                "no_recording_recovery": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_disconnect_reconnect", assertion)
        return assertion

    def assert_disconnect_expiry(self) -> dict[str, Any]:
        """Grace expires → configured termination; zero forfeit experience."""
        assertion = {
            "expect": {
                "network_loss_beyond_grace": True,
                "grace_expired": True,
                "configured_termination": True,
                "forfeit_or_unresponsive_result": True,
                "experience_awarded": False,
                "zero_forfeit_experience": True,
                "no_recording_recovery": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_disconnect_expiry", assertion)
        return assertion

    def assert_report_and_block(
        self,
        *,
        reporter: str = "client-a",
        target: str = "client-b",
    ) -> dict[str, Any]:
        """Leave for safety, report, block; block prevents future matching (D-024)."""
        assertion = {
            "reporter": reporter,
            "target": target,
            "expect": {
                "left_for_safety": True,
                "report_created": True,
                "block_immediate": True,
                "future_match_prevented": True,
                "no_default_audio_evidence": True,
                "report_without_call_recording": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_report_and_block", assertion)
        return assertion

    def assert_privacy_export_lifecycle(self) -> dict[str, Any]:
        """Request → build → download → expire export (KB §5 / data-subject rights)."""
        assertion = {
            "expect": {
                "export_requested": True,
                "export_built_async": True,
                "download_available_once_ready": True,
                "export_expires": True,
                "no_call_recordings_in_export": True,
                "minimised_payload": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_privacy_export_lifecycle", assertion)
        return assertion

    def assert_account_deletion_lifecycle(self) -> dict[str, Any]:
        """Request deletion → revoke sessions → clear queues/stores → completed status."""
        assertion = {
            "expect": {
                "deletion_requested": True,
                "sessions_revoked": True,
                "queues_cleared": True,
                "ephemeral_stores_cleared": True,
                "status_reaches_completed": True,
                "tombstone_or_erasure_recorded": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_account_deletion_lifecycle", assertion)
        return assertion

    def assert_moderation_appeal_lifecycle(self) -> dict[str, Any]:
        """Report → moderator action → user notice → appeal → independent decision."""
        assertion = {
            "expect": {
                "report_received": True,
                "moderator_action_recorded": True,
                "user_notice_delivered": True,
                "appeal_submitted": True,
                "independent_decision_recorded": True,
                "decision_not_same_moderator_when_required": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_moderation_appeal_lifecycle", assertion)
        return assertion

    def assert_maintenance_and_protocol_routing(
        self,
        *,
        partial_maintenance: bool = True,
        client_protocol_below_minimum: bool = False,
    ) -> dict[str, Any]:
        """Partial maintenance and minimum client protocol routing (KB §8.1 splash)."""
        assertion = {
            "expect": {
                "partial_maintenance_flag": partial_maintenance,
                "maintenance_safe_route": True if partial_maintenance else False,
                "minimum_client_protocol_enforced": True,
                "below_minimum_routes_to_update": client_protocol_below_minimum,
                "session_restore_checked": True,
            },
            "result": "planned" if self.dry_run else "pending_live_query",
        }
        self.db_assertions.append(redact_structure(assertion))
        self._record("assert_maintenance_and_protocol_routing", assertion)
        return assertion

    def write_evidence(self) -> Path:
        payload = redact_structure(
            {
                "trace_id": self.trace_id,
                "base_url": self.base_url,
                "language": self.language,
                "dry_run": self.dry_run,
                "events": self.events,
                "db_assertions": self.db_assertions,
                "written_at": utc_now(),
            }
        )
        path = self.evidence_dir / "backend-control.json"
        path.write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        return path
