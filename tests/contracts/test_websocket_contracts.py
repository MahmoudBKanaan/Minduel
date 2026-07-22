import json
from pathlib import Path

ROOT = Path(__file__).parents[2]
WS = ROOT / "contracts/websocket"


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def test_server_envelope_is_json_schema_2020_12_and_closed():
    schema = load(WS / "envelope.schema.json")
    assert schema["$schema"] == "https://json-schema.org/draft/2020-12/schema"
    assert schema["additionalProperties"] is False
    assert set(schema["required"]) == {
        "schemaVersion", "eventId", "type", "battleId", "sequence", "serverTime", "correlationId", "payload"
    }


def test_client_envelope_is_text_only_and_at_most_16_kib():
    schema = load(WS / "client-command-envelope.schema.json")
    assert schema["additionalProperties"] is False
    assert schema["x-websocket-frame-type"] == "text"
    assert schema["x-reject-binary-frames"] is True
    assert schema["x-max-frame-bytes"] == 16 * 1024
    assert set(schema["required"]) == {
        "schemaVersion", "clientCommandId", "type", "battleId", "expectedSequence", "sentAt", "payload"
    }


def test_match_accept_command_has_strict_payload_and_version_guards():
    schema = load(WS / "commands/match-accept.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "MATCH_ACCEPT"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert payload["properties"]["decision"]["enum"] == ["ACCEPT", "DECLINE"]
    assert payload["properties"]["matchId"]["format"] == "uuid"
    assert payload["properties"]["expectedLeaseVersion"]["minimum"] == 0


def test_competition_vote_has_strict_versioned_payload():
    schema = load(WS / "commands/competition-vote.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "COMPETITION_VOTE"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert payload["properties"]["competitionVersionId"]["format"] == "uuid"
    assert payload["properties"]["optionSetVersion"]["minimum"] == 0


def test_answer_started_has_strict_round_and_turn_payload():
    schema = load(WS / "commands/answer-started.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ANSWER_STARTED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["answerTurnId"]["format"] == "uuid"


def test_answer_completed_has_strict_round_and_turn_payload():
    schema = load(WS / "commands/answer-completed.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ANSWER_COMPLETED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["answerTurnId"]["format"] == "uuid"


def test_submit_peer_score_has_strict_round_turn_and_score_payload():
    schema = load(WS / "commands/submit-peer-score.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "SUBMIT_PEER_SCORE"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "answerTurnId", "score"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["answerTurnId"]["format"] == "uuid"
    assert payload["properties"]["score"]["type"] == "integer"
    assert payload["properties"]["score"]["minimum"] == 0
    assert payload["properties"]["score"]["maximum"] == 10


def test_submit_fairness_response_has_strict_score_reference_and_response():
    schema = load(WS / "commands/submit-fairness-response.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "SUBMIT_FAIRNESS_RESPONSE"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "receivedScoreId", "response"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["receivedScoreId"]["format"] == "uuid"
    assert payload["properties"]["response"]["enum"] == ["FAIR", "UNFAIR"]


def test_discussion_ready_has_strict_readiness_payload():
    schema = load(WS / "commands/discussion-ready.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "DISCUSSION_READY"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "ready", "requestExtension"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["ready"]["type"] == "boolean"
    assert payload["properties"]["requestExtension"]["type"] == "boolean"


def test_next_round_ready_has_strict_readiness_payload():
    schema = load(WS / "commands/next-round-ready.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "NEXT_ROUND_READY"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "ready"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["ready"]["type"] == "boolean"


def test_leave_battle_has_strict_reason_and_report_intent_payload():
    schema = load(WS / "commands/leave-battle.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "LEAVE_BATTLE"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"reason", "reportIntent"}
    assert payload["properties"]["reason"]["enum"] == ["USER_EXIT", "SAFETY", "TECHNICAL"]
    assert payload["properties"]["reportIntent"]["type"] == "boolean"


def test_heartbeat_has_strict_sequence_and_client_state_payload():
    schema = load(WS / "commands/heartbeat.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "HEARTBEAT"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"lastReceivedSequence", "clientState"}
    assert payload["properties"]["lastReceivedSequence"]["minimum"] == 0
    assert payload["properties"]["clientState"]["enum"] == ["ACTIVE", "BACKGROUND", "RECONNECTING"]


def test_ack_has_strict_acknowledged_sequence_payload():
    schema = load(WS / "commands/ack.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ACK"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert payload["required"] == ["acknowledgedSequence"]
    assert payload["properties"]["acknowledgedSequence"]["type"] == "integer"
    assert payload["properties"]["acknowledgedSequence"]["minimum"] == 0


def test_queue_joined_has_minimised_closed_payload_without_raw_queue_size():
    schema = load(WS / "events/queue-joined.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "QUEUE_JOINED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"queueMembershipId", "mode", "partition", "joinedAt", "status"}
    assert payload["properties"]["queueMembershipId"]["format"] == "uuid"
    assert payload["properties"]["mode"]["enum"] == ["RANDOM", "COMPETITION"]
    assert payload["properties"]["joinedAt"]["format"] == "date-time"
    assert payload["properties"]["status"]["const"] == "WAITING"
    assert not ({"queueSize", "rawQueueSize", "position"} & set(payload["properties"]))


def test_match_found_has_closed_safe_opponent_and_optional_competition():
    schema = load(WS / "events/match-found.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "MATCH_FOUND"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"matchId", "safeOpponent", "leaseExpiresAt", "mode"}
    assert "competitionVersionId" not in payload["required"]
    assert payload["properties"]["competitionVersionId"]["format"] == "uuid"
    opponent = payload["properties"]["safeOpponent"]
    assert opponent["additionalProperties"] is False
    assert set(opponent["required"]) == {"participantId", "alias", "avatarId"}
    assert not ({"email", "accountId", "vector", "strikeTotal", "reportNotes"} & set(opponent["properties"]))


def test_match_released_has_closed_reason_and_optional_cooldown():
    schema = load(WS / "events/match-released.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "MATCH_RELEASED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"matchId", "reason"}
    assert "cooldownUntil" not in payload["required"]
    assert payload["properties"]["reason"]["enum"] == ["DECLINED", "EXPIRED", "INVALIDATED"]
    assert payload["properties"]["cooldownUntil"]["format"] == "date-time"


def test_media_grant_ready_signals_availability_without_token_material():
    schema = load(WS / "events/media-grant-ready.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "MEDIA_GRANT_READY"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"battleId", "grantAvailable", "expiresAt"}
    assert payload["properties"]["battleId"]["format"] == "uuid"
    assert payload["properties"]["grantAvailable"]["type"] == "boolean"
    assert payload["properties"]["expiresAt"]["format"] == "date-time"
    assert not ({"token", "participantToken", "serverUrl", "roomName", "e2eeEnvelope"} & set(payload["properties"]))


def test_competition_options_has_up_to_four_closed_safe_options():
    schema = load(WS / "events/competition-options.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "COMPETITION_OPTIONS"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert payload["properties"]["optionSetVersion"]["minimum"] == 0
    options = payload["properties"]["options"]
    assert options["minItems"] == 1
    assert options["maxItems"] == 4
    option = options["items"]
    assert option["additionalProperties"] is False
    assert set(option["required"]) == {"id", "title", "warnings", "difficulty", "activityBucket"}
    assert option["properties"]["difficulty"]["enum"] == ["BEGINNER", "INTERMEDIATE", "ADVANCED"]
    assert option["properties"]["activityBucket"]["enum"] == ["QUIET", "MODERATE", "ACTIVE"]


def test_competition_selected_has_closed_versioned_selection_payload():
    schema = load(WS / "events/competition-selected.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "COMPETITION_SELECTED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"competitionVersionId", "title", "selectionReason"}
    assert payload["properties"]["competitionVersionId"]["format"] == "uuid"
    assert payload["properties"]["selectionReason"]["enum"] == ["COMMON", "FALLBACK"]


def test_round_started_has_closed_versioned_participant_facing_question():
    schema = load(WS / "events/round-started.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ROUND_STARTED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {
        "roundNumber", "questionVersionId", "wording", "scoringGuidance", "firstSpeakerSeat", "deadline"
    }
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["questionVersionId"]["format"] == "uuid"
    assert payload["properties"]["firstSpeakerSeat"]["enum"] == ["A", "B"]
    assert payload["properties"]["deadline"]["format"] == "date-time"
    assert not ({"answerKey", "hiddenRubric", "aiScore"} & set(payload["properties"]))


def test_answer_turn_started_has_closed_authoritative_timing_payload():
    schema = load(WS / "events/answer-turn-started.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ANSWER_TURN_STARTED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "answerTurnId", "speakerSeat", "deadline", "warningAt"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["answerTurnId"]["format"] == "uuid"
    assert payload["properties"]["speakerSeat"]["enum"] == ["A", "B"]
    assert payload["properties"]["deadline"]["format"] == "date-time"
    assert payload["properties"]["warningAt"]["format"] == "date-time"


def test_answer_completed_has_minimal_closed_payload_without_audio_or_score():
    schema = load(WS / "events/answer-completed.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ANSWER_COMPLETED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "answerTurnId", "speakerSeat"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["answerTurnId"]["format"] == "uuid"
    assert payload["properties"]["speakerSeat"]["enum"] == ["A", "B"]
    assert not ({"audio", "audioUrl", "recording", "transcript", "score", "answerKey"} & set(payload["properties"]))


def test_peer_score_accepted_has_scorer_only_optional_score_echo():
    schema = load(WS / "events/peer-score-accepted.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "PEER_SCORE_ACCEPTED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "submittedScoreId", "acceptedAt"}
    assert "ownSubmittedScore" not in payload["required"]
    score = payload["properties"]["ownSubmittedScore"]
    assert score["minimum"] == 0
    assert score["maximum"] == 10
    assert score["x-recipient-visibility"] == "SCORER_ONLY"


def test_both_scores_locked_has_no_score_values():
    schema = load(WS / "events/both-scores-locked.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "BOTH_SCORES_LOCKED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "lockedAt"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["lockedAt"]["format"] == "date-time"
    assert not ({"score", "scores", "seatAScore", "seatBScore", "receivedScore"} & set(payload["properties"]))


def test_scores_revealed_is_participant_specific_and_has_no_strikes():
    schema = load(WS / "events/scores-revealed.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "SCORES_REVEALED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {
        "roundNumber", "receivedScoreId", "receivedScore", "opponentReceivedState"
    }
    assert payload["properties"]["receivedScore"]["minimum"] == 0
    assert payload["properties"]["receivedScore"]["maximum"] == 10
    assert payload["properties"]["opponentReceivedState"]["const"] == "REVEALED"
    assert not ({"strike", "strikes", "strikeTotal", "opponentScore", "scorerIdentity"} & set(payload["properties"]))


def test_fairness_response_accepted_has_no_strike_count():
    schema = load(WS / "events/fairness-response-accepted.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "FAIRNESS_RESPONSE_ACCEPTED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "response", "acceptedAt"}
    assert payload["properties"]["response"]["enum"] == ["FAIR", "UNFAIR"]
    assert payload["properties"]["acceptedAt"]["format"] == "date-time"
    assert not ({"strike", "strikes", "strikeCount", "strikeTotal"} & set(payload["properties"]))


def test_round_discussion_started_has_closed_authoritative_timing_payload():
    schema = load(WS / "events/round-discussion-started.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ROUND_DISCUSSION_STARTED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "startedAt", "softDeadline", "maximumDeadline"}
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    for field in ("startedAt", "softDeadline", "maximumDeadline"):
        assert payload["properties"][field]["format"] == "date-time"


def test_round_completed_has_optional_bounded_next_round():
    schema = load(WS / "events/round-completed.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "ROUND_COMPLETED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {"roundNumber", "completedAt"}
    assert "nextRoundNumber" not in payload["required"]
    assert payload["properties"]["roundNumber"]["minimum"] == 1
    assert payload["properties"]["roundNumber"]["maximum"] == 10
    assert payload["properties"]["nextRoundNumber"]["minimum"] == 2
    assert payload["properties"]["nextRoundNumber"]["maximum"] == 10


def test_state_snapshot_is_closed_participant_specific_and_has_no_active_strikes():
    schema = load(WS / "events/state-snapshot.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "STATE_SNAPSHOT"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {
        "battle", "currentSequence", "state", "round", "deadlines", "participantScores"
    }
    assert payload["properties"]["currentSequence"]["minimum"] == 0
    assert payload["properties"]["state"]["enum"] == [
        "LOBBY", "ACTIVE", "SCORING", "COMPLETED", "CANCELLED"
    ]

    battle = payload["properties"]["battle"]
    scores = payload["properties"]["participantScores"]
    assert battle["additionalProperties"] is False
    assert battle["properties"]["participant"]["additionalProperties"] is False
    assert battle["properties"]["opponent"]["additionalProperties"] is False
    assert scores["additionalProperties"] is False

    forbidden = {
        "vector", "strike", "strikes", "strikeCount", "strikeTotal",
        "privateIdentity", "reportNote", "reportNotes", "opponentSubmittedScore"
    }
    serialized = json.dumps(payload)
    assert all(f'"{field}"' not in serialized for field in forbidden)


def test_battle_result_ready_is_closed_and_reveals_final_result_fields():
    schema = load(WS / "events/battle-result-ready.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "BATTLE_RESULT_READY"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {
        "outcome", "aliases", "rawScores", "strikeTotals", "penalties",
        "adjustedScores", "experienceAward", "title"
    }
    assert payload["properties"]["outcome"]["enum"] == ["WIN", "LOSS", "DRAW", "CANCELLED"]
    assert payload["properties"]["experienceAward"]["minimum"] == 0
    assert payload["properties"]["aliases"]["additionalProperties"] is False
    for definition in schema["$defs"].values():
        assert definition["additionalProperties"] is False
        assert set(definition["required"]) == {"participant", "opponent"}


def test_experience_updated_is_closed_and_versioned():
    schema = load(WS / "events/experience-updated.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "EXPERIENCE_UPDATED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {
        "previousTotal", "gain", "newTotal", "titleKey", "progressionVersion"
    }
    for field in ("previousTotal", "gain", "newTotal"):
        assert payload["properties"][field]["minimum"] == 0
    assert "pattern" in payload["properties"]["titleKey"]
    assert "pattern" in payload["properties"]["progressionVersion"]


def test_battle_terminated_forbids_experience_for_abnormal_termination():
    schema = load(WS / "events/battle-terminated.schema.json")
    specialization = schema["allOf"][1]["properties"]
    assert specialization["type"]["const"] == "BATTLE_TERMINATED"
    payload = specialization["payload"]
    assert payload["additionalProperties"] is False
    assert set(payload["required"]) == {
        "reason", "terminatedAt", "resultStatus", "reportAllowed", "experienceAwarded"
    }
    assert payload["properties"]["terminatedAt"]["format"] == "date-time"
    assert payload["if"]["properties"]["reason"]["const"] == "COMPLETED"
    assert payload["if"]["properties"]["resultStatus"]["const"] == "READY"
    assert payload["else"]["properties"]["experienceAwarded"]["const"] is False
