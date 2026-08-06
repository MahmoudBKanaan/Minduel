import importlib.util
from pathlib import Path


HERE = Path(__file__).parent


def load(name: str):
    spec = importlib.util.spec_from_file_location(name.replace("-", "_"), HERE / name)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(module)
    return module


NO_AI = load("verify-no-ai-scoring.py")
NO_SCOPE = load("verify-no-scope-expansion.py")


def test_no_ai_scoring_accepts_peer_scoring_and_disabled_recording(tmp_path: Path):
    source = tmp_path / "backend"
    source.mkdir()
    (source / "Battle.java").write_text(
        'String scoring = "reciprocal-peer";\nrecording-enabled: false\n', encoding="utf-8"
    )
    assert NO_AI.scan(tmp_path) == []


def test_no_ai_scoring_rejects_each_architectural_surface(tmp_path: Path):
    source = tmp_path / "backend"
    source.mkdir()
    (source / "pom.xml").write_text("<artifactId>google-cloud-speech</artifactId>", encoding="utf-8")
    (source / "AiAnswerScoringModule.java").write_text("class AiAnswerScoringModule {}", encoding="utf-8")
    (source / "Routes.java").write_text('route("/asr/answer-score");', encoding="utf-8")
    (source / "Events.java").write_text("ANSWER_TRANSCRIBED", encoding="utf-8")
    (source / "Storage.java").write_text("answer_audio_bucket", encoding="utf-8")
    (source / "application.yaml").write_text("recording-enabled: true", encoding="utf-8")
    findings = NO_AI.scan(tmp_path)
    assert any("dependency" in finding for finding in findings)
    assert any("module" in finding for finding in findings)
    assert any("route" in finding for finding in findings)
    assert any("event" in finding for finding in findings)
    assert any("storage" in finding for finding in findings)
    assert any("recording-config" in finding for finding in findings)


def test_scope_verifier_rejects_every_prohibited_capability(tmp_path: Path):
    source = tmp_path / "backend"
    source.mkdir()
    (source / "Capabilities.java").write_text(
        "\n".join(
            [
                "video_call",
                "group_room",
                "direct_message",
                "public_feed",
                "minor_account",
                "cash_wager",
                "gender_matching",
            ]
        ),
        encoding="utf-8",
    )
    rules = {finding.split(":", 1)[0] for finding in NO_SCOPE.scan(tmp_path)}
    assert {"video", "group-room", "direct-message", "public-feed", "minor-account", "cash-wagering", "gender-matching"} <= rules


def test_scope_verifier_allows_audio_two_party_adult_peer_matching(tmp_path: Path):
    source = tmp_path / "backend"
    source.mkdir()
    (source / "Capabilities.java").write_text(
        "audio_only two_participants adult_only reciprocal_peer_scoring", encoding="utf-8"
    )
    assert NO_SCOPE.scan(tmp_path) == []
