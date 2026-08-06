"""Deterministic fixture builders for Minduel domain objects (ticket 2167).

Uses UUID v5 in a fixed namespace so the same logical seed always yields the same IDs.
Synthetic only — never production emails, tokens or real account identifiers.
"""

from __future__ import annotations

import hashlib
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from typing import Any, Literal

# Fixed namespace UUID for Minduel synthetic fixtures (not a real system id).
MINDUEL_FIXTURE_NS = uuid.UUID("6ba7b810-9dad-11d1-80b4-00c04fd430c8")
EPOCH = datetime(2026, 7, 1, 12, 0, 0, tzinfo=timezone.utc)


def deterministic_uuid(seed: str) -> uuid.UUID:
    return uuid.uuid5(MINDUEL_FIXTURE_NS, seed)


def synthetic_email(seed: str, lang: Literal["en", "ar"] = "en") -> str:
    digest = hashlib.sha256(seed.encode("utf-8")).hexdigest()[:10]
    # RFC 2606 reserved .test TLD — never a production mailbox
    local = f"user.{lang}.{digest}"
    return f"{local}@fixtures.minduel.test"


def synthetic_token(seed: str) -> str:
    # Clearly non-production opaque token
    digest = hashlib.sha256(f"token:{seed}".encode("utf-8")).hexdigest()
    return f"syn.test.token.{digest[:24]}"


@dataclass(frozen=True)
class AccountFixture:
    account_id: uuid.UUID
    language: Literal["en", "ar"]
    adult: bool = True
    email: str = ""
    status: str = "ACTIVE"


@dataclass(frozen=True)
class SessionFixture:
    session_id: uuid.UUID
    account_id: uuid.UUID
    issued_at: datetime
    expires_at: datetime
    access_token: str


@dataclass(frozen=True)
class ConsentFixture:
    account_id: uuid.UUID
    terms_version: str
    privacy_version: str
    community_version: str
    accepted_at: datetime


@dataclass(frozen=True)
class ProfileFixture:
    account_id: uuid.UUID
    alias: str
    avatar_id: str
    language: Literal["en", "ar"]


@dataclass(frozen=True)
class AssessmentFixture:
    account_id: uuid.UUID
    assessment_id: uuid.UUID
    item_count: int
    answers: tuple[int, ...]
    completed: bool


@dataclass(frozen=True)
class VectorFixture:
    account_id: uuid.UUID
    vector_id: uuid.UUID
    dimensions: tuple[float, ...]
    confidence: tuple[float, ...]
    version: str = "v1"


@dataclass(frozen=True)
class ContentFixture:
    competition_id: uuid.UUID
    question_ids: tuple[uuid.UUID, ...]
    language: Literal["en", "ar"]
    title: str


@dataclass(frozen=True)
class QueueFixture:
    membership_id: uuid.UUID
    account_id: uuid.UUID
    language: Literal["en", "ar"]
    mode: Literal["RANDOM", "COMPETITION"]
    joined_at: datetime


@dataclass(frozen=True)
class MatchFixture:
    match_id: uuid.UUID
    account_a: uuid.UUID
    account_b: uuid.UUID
    language: Literal["en", "ar"]
    reserved_at: datetime


@dataclass(frozen=True)
class BattleFixture:
    battle_id: uuid.UUID
    match_id: uuid.UUID
    account_a: uuid.UUID
    account_b: uuid.UUID
    state: str
    round_number: int


@dataclass(frozen=True)
class ReportFixture:
    report_id: uuid.UUID
    reporter_id: uuid.UUID
    target_id: uuid.UUID
    reason_code: str
    severity: str
    # notes never carry real narratives — synthetic placeholder only
    note_placeholder: str = "[SYNTHETIC_NOTE_REDACTED]"


@dataclass(frozen=True)
class PrivacyRequestFixture:
    request_id: uuid.UUID
    account_id: uuid.UUID
    type: Literal["EXPORT", "DELETION"]
    status: str
    requested_at: datetime
    due_at: datetime


@dataclass(frozen=True)
class AdministratorFixture:
    admin_id: uuid.UUID
    role: str
    staff_email: str


@dataclass
class FixtureFactory:
    """Seeded factory for deterministic multi-entity graphs."""

    seed: str = "default"
    language: Literal["en", "ar"] = "en"
    _seq: int = field(default=0, init=False, repr=False)

    def _next(self, label: str) -> str:
        self._seq += 1
        return f"{self.seed}:{label}:{self._seq}"

    def account(self, *, adult: bool = True) -> AccountFixture:
        s = self._next("account")
        aid = deterministic_uuid(s)
        return AccountFixture(
            account_id=aid,
            language=self.language,
            adult=adult,
            email=synthetic_email(s, self.language),
        )

    def session(self, account: AccountFixture | None = None) -> SessionFixture:
        account = account or self.account()
        s = self._next("session")
        issued = EPOCH + timedelta(minutes=self._seq)
        return SessionFixture(
            session_id=deterministic_uuid(s),
            account_id=account.account_id,
            issued_at=issued,
            expires_at=issued + timedelta(hours=1),
            access_token=synthetic_token(s),
        )

    def consent(self, account: AccountFixture | None = None) -> ConsentFixture:
        account = account or self.account()
        return ConsentFixture(
            account_id=account.account_id,
            terms_version="terms-v1-synthetic",
            privacy_version="privacy-v1-synthetic",
            community_version="community-v1-synthetic",
            accepted_at=EPOCH,
        )

    def profile(self, account: AccountFixture | None = None) -> ProfileFixture:
        account = account or self.account()
        alias = "PlayerEN" if self.language == "en" else "لاعبتجريبي"
        return ProfileFixture(
            account_id=account.account_id,
            alias=f"{alias}{self._seq:03d}",
            avatar_id="avatar-synthetic-01",
            language=self.language,
        )

    def assessment(
        self, account: AccountFixture | None = None, *, completed: bool = True
    ) -> AssessmentFixture:
        account = account or self.account()
        s = self._next("assessment")
        # 100 binary answers deterministic from seed
        answers = tuple((deterministic_uuid(f"{s}:a:{i}").int % 2) for i in range(100))
        return AssessmentFixture(
            account_id=account.account_id,
            assessment_id=deterministic_uuid(s),
            item_count=100,
            answers=answers,
            completed=completed,
        )

    def vector(self, account: AccountFixture | None = None) -> VectorFixture:
        account = account or self.account()
        s = self._next("vector")
        dims = tuple(
            ((deterministic_uuid(f"{s}:d:{i}").int % 2001) / 1000.0) - 1.0 for i in range(32)
        )
        conf = tuple(((deterministic_uuid(f"{s}:c:{i}").int % 1001) / 1000.0) for i in range(32))
        return VectorFixture(
            account_id=account.account_id,
            vector_id=deterministic_uuid(s),
            dimensions=dims,
            confidence=conf,
        )

    def content(self) -> ContentFixture:
        s = self._next("content")
        title = "Synthetic Competition" if self.language == "en" else "مسابقة تجريبية"
        qids = tuple(deterministic_uuid(f"{s}:q:{i}") for i in range(10))
        return ContentFixture(
            competition_id=deterministic_uuid(s),
            question_ids=qids,
            language=self.language,
            title=title,
        )

    def queue(
        self,
        account: AccountFixture | None = None,
        *,
        mode: Literal["RANDOM", "COMPETITION"] = "RANDOM",
    ) -> QueueFixture:
        account = account or self.account()
        s = self._next("queue")
        return QueueFixture(
            membership_id=deterministic_uuid(s),
            account_id=account.account_id,
            language=self.language,
            mode=mode,
            joined_at=EPOCH + timedelta(seconds=self._seq),
        )

    def match(
        self,
        account_a: AccountFixture | None = None,
        account_b: AccountFixture | None = None,
    ) -> MatchFixture:
        account_a = account_a or self.account()
        account_b = account_b or self.account()
        s = self._next("match")
        return MatchFixture(
            match_id=deterministic_uuid(s),
            account_a=account_a.account_id,
            account_b=account_b.account_id,
            language=self.language,
            reserved_at=EPOCH + timedelta(seconds=self._seq),
        )

    def battle(self, match: MatchFixture | None = None) -> BattleFixture:
        if match is None:
            match = self.match()
        s = self._next("battle")
        return BattleFixture(
            battle_id=deterministic_uuid(s),
            match_id=match.match_id,
            account_a=match.account_a,
            account_b=match.account_b,
            state="ACTIVE",
            round_number=1,
        )

    def report(
        self,
        reporter: AccountFixture | None = None,
        target: AccountFixture | None = None,
    ) -> ReportFixture:
        reporter = reporter or self.account()
        target = target or self.account()
        s = self._next("report")
        return ReportFixture(
            report_id=deterministic_uuid(s),
            reporter_id=reporter.account_id,
            target_id=target.account_id,
            reason_code="HARASSMENT",
            severity="MEDIUM",
        )

    def privacy_request(
        self,
        account: AccountFixture | None = None,
        *,
        type: Literal["EXPORT", "DELETION"] = "EXPORT",
    ) -> PrivacyRequestFixture:
        account = account or self.account()
        s = self._next("privacy")
        requested = EPOCH + timedelta(hours=self._seq)
        return PrivacyRequestFixture(
            request_id=deterministic_uuid(s),
            account_id=account.account_id,
            type=type,
            status="REQUESTED",
            requested_at=requested,
            due_at=requested + timedelta(days=30),
        )

    def administrator(self, *, role: str = "MODERATOR") -> AdministratorFixture:
        s = self._next("admin")
        return AdministratorFixture(
            admin_id=deterministic_uuid(s),
            role=role,
            staff_email=synthetic_email(s, "en").replace("user.", "staff."),
        )

    def graph(self) -> dict[str, Any]:
        """Build a linked synthetic graph for E2E-style tests."""
        a = self.account()
        b = self.account()
        return {
            "account_a": a,
            "account_b": b,
            "session_a": self.session(a),
            "consent_a": self.consent(a),
            "profile_a": self.profile(a),
            "assessment_a": self.assessment(a),
            "vector_a": self.vector(a),
            "content": self.content(),
            "queue_a": self.queue(a),
            "match": self.match(a, b),
            "battle": self.battle(self.match(a, b)),
            "report": self.report(a, b),
            "privacy": self.privacy_request(a, type="DELETION"),
            "admin": self.administrator(),
        }
