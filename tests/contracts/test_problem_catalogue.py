from pathlib import Path

import yaml


ROOT = Path(__file__).parents[2]
CATALOGUE = ROOT / "contracts/openapi/components/problems.yaml"


def load_problems():
    return yaml.safe_load(CATALOGUE.read_text(encoding="utf-8"))["problems"]


def test_auth_required_is_stable_safe_and_not_retryable():
    problem = load_problems()["AUTH_REQUIRED"]
    assert problem == {
        "httpStatus": 401,
        "retryable": False,
        "localisationKey": "error.auth_required",
        "meaning": "Authentication is required.",
    }


def test_account_not_eligible_is_documented_without_private_reason_detail():
    problem = load_problems()["ACCOUNT_NOT_ELIGIBLE"]
    assert problem["httpStatus"] == 403
    assert problem["retryable"] is False
    assert problem["localisationKey"] == "error.account_not_eligible"
    assert problem["meaning"] == (
        "Account status, adult eligibility or required consent prevents the operation."
    )
    assert not ({"threshold", "birthDate", "consentVersion", "accountState"} & set(problem))


def test_object_forbidden_is_stable_and_does_not_disclose_object_state():
    problem = load_problems()["OBJECT_FORBIDDEN"]
    assert problem == {
        "httpStatus": 403,
        "retryable": False,
        "localisationKey": "error.object_forbidden",
        "meaning": "The actor is not authorised for the object.",
    }


def test_validation_failed_is_stable_and_field_oriented():
    problem = load_problems()["VALIDATION_FAILED"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.validation_failed",
        "meaning": "One or more fields failed validation.",
    }


def test_payload_too_large_is_stable_and_does_not_publish_the_limit():
    problem = load_problems()["PAYLOAD_TOO_LARGE"]
    assert problem == {
        "httpStatus": 413,
        "retryable": False,
        "localisationKey": "error.payload_too_large",
        "meaning": "Request exceeds the surface limit.",
    }
    assert "maximumBytes" not in problem


def test_unsupported_media_type_is_stable_and_non_retryable():
    problem = load_problems()["UNSUPPORTED_MEDIA_TYPE"]
    assert problem == {
        "httpStatus": 415,
        "retryable": False,
        "localisationKey": "error.unsupported_media_type",
        "meaning": "Content type is not allowed.",
    }


def test_rate_limited_is_stable_retryable_and_does_not_publish_thresholds():
    problem = load_problems()["RATE_LIMITED"]
    assert problem == {
        "httpStatus": 429,
        "retryable": True,
        "localisationKey": "error.rate_limited",
        "meaning": "A configured actor/action limit was exceeded.",
    }
    assert not ({"configuredLimit", "currentCount", "windowAlgorithm"} & set(problem))


def test_queue_conflict_is_stable_and_does_not_identify_active_objects():
    problem = load_problems()["QUEUE_CONFLICT"]
    assert problem == {
        "httpStatus": 409,
        "retryable": False,
        "localisationKey": "error.queue_conflict",
        "meaning": "An active queue, reservation or battle already exists.",
    }
    assert not ({"queueId", "reservationId", "battleId", "partition"} & set(problem))


def test_queue_not_eligible_is_stable_without_failed_requirement_details():
    problem = load_problems()["QUEUE_NOT_ELIGIBLE"]
    assert problem == {
        "httpStatus": 409,
        "retryable": False,
        "localisationKey": "error.queue_not_eligible",
        "meaning": "Hard queue requirements are not met.",
    }
    assert not ({"failedRequirement", "threshold", "currentValue"} & set(problem))


def test_match_reservation_expired_is_stable_without_lease_details():
    problem = load_problems()["MATCH_RESERVATION_EXPIRED"]
    assert problem == {
        "httpStatus": 409,
        "retryable": False,
        "localisationKey": "error.match_reservation_expired",
        "meaning": "The match lease is no longer active.",
    }
    assert not ({"matchId", "leaseVersion", "leaseExpiresAt", "opponentId"} & set(problem))


def test_battle_state_conflict_is_stable_without_authoritative_state_details():
    problem = load_problems()["BATTLE_STATE_CONFLICT"]
    assert problem == {
        "httpStatus": 409,
        "retryable": False,
        "localisationKey": "error.battle_state_conflict",
        "meaning": "Command is invalid for authoritative state.",
    }
    assert not ({"battleId", "currentState", "expectedSequence", "actualSequence"} & set(problem))


def test_stale_sequence_is_stable_retryable_and_does_not_publish_sequences():
    problem = load_problems()["STALE_SEQUENCE"]
    assert problem == {
        "httpStatus": 409,
        "retryable": True,
        "localisationKey": "error.stale_sequence",
        "meaning": "Expected sequence is stale.",
    }
    assert not ({"expectedSequence", "actualSequence", "eventHistory"} & set(problem))


def test_duplicate_command_returns_original_idempotent_success_without_request_data():
    outcome = load_problems()["DUPLICATE_COMMAND"]
    assert outcome == {
        "httpStatus": 200,
        "retryable": False,
        "localisationKey": "error.duplicate_command",
        "meaning": "Return the original idempotent result.",
    }
    assert not ({"idempotencyKey", "originalRequest", "requestHash"} & set(outcome))


def test_score_out_of_range_is_stable_and_enforces_peer_score_domain():
    problem = load_problems()["SCORE_OUT_OF_RANGE"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.score_out_of_range",
        "meaning": "Peer score must be integer 0 through 10.",
    }
    assert not ({"submittedScore", "opponentId", "answerTurnId"} & set(problem))


def test_score_already_submitted_is_stable_without_score_or_scorer_details():
    problem = load_problems()["SCORE_ALREADY_SUBMITTED"]
    assert problem == {
        "httpStatus": 409,
        "retryable": False,
        "localisationKey": "error.score_already_submitted",
        "meaning": "The scorer already submitted a score.",
    }
    assert not ({"score", "scorerId", "opponentId", "roundNumber"} & set(problem))


def test_fairness_already_submitted_is_stable_without_response_or_strike_data():
    problem = load_problems()["FAIRNESS_ALREADY_SUBMITTED"]
    assert problem == {
        "httpStatus": 409,
        "retryable": False,
        "localisationKey": "error.fairness_already_submitted",
        "meaning": "The fairness response is final.",
    }
    assert not ({"response", "receivedScoreId", "strikeTotal", "roundNumber"} & set(problem))


def test_content_not_active_is_stable_without_version_or_lifecycle_details():
    problem = load_problems()["CONTENT_NOT_ACTIVE"]
    assert problem == {
        "httpStatus": 409,
        "retryable": False,
        "localisationKey": "error.content_not_active",
        "meaning": "The requested content version is not active.",
    }
    assert not ({"contentVersionId", "lifecycleState", "activationTime"} & set(problem))


def test_dependency_unavailable_is_stable_retryable_and_topology_safe():
    problem = load_problems()["DEPENDENCY_UNAVAILABLE"]
    assert problem == {
        "httpStatus": 503,
        "retryable": True,
        "localisationKey": "error.dependency_unavailable",
        "meaning": "A required dependency is unavailable.",
    }
    assert not ({"dependencyName", "host", "port", "endpoint", "exception"} & set(problem))


def test_maintenance_mode_is_stable_retryable_and_schedule_safe():
    problem = load_problems()["MAINTENANCE_MODE"]
    assert problem == {
        "httpStatus": 503,
        "retryable": True,
        "localisationKey": "error.maintenance_mode",
        "meaning": "The requested feature is disabled for maintenance.",
    }
    assert not ({"featureFlag", "internalReason", "maintenanceEndsAt", "deploymentId"} & set(problem))


def test_language_unsupported_is_stable_without_submitted_locale_details():
    problem = load_problems()["LANGUAGE_UNSUPPORTED"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.language_unsupported",
        "meaning": "Language must be en or ar.",
    }
    assert not ({"submittedLanguage", "acceptLanguage", "localeFallback"} & set(problem))


def test_alias_invalid_is_stable_without_alias_or_moderation_details():
    problem = load_problems()["ALIAS_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.alias_invalid",
        "meaning": "Alias violates length or content rules.",
    }
    assert not ({"submittedAlias", "matchedTerm", "moderationRule", "accountId"} & set(problem))


def test_profile_text_invalid_is_stable_without_profile_or_rule_details():
    problem = load_problems()["PROFILE_TEXT_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.profile_text_invalid",
        "meaning": "Profile text violates Version 1 rules.",
    }
    assert not ({"submittedText", "matchedTerm", "ruleId", "profileId"} & set(problem))


def test_email_invalid_is_stable_without_address_or_domain_details():
    problem = load_problems()["EMAIL_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.email_invalid",
        "meaning": "Email syntax is invalid.",
    }
    assert not ({"submittedEmail", "domain", "parserReason", "accountId"} & set(problem))


def test_assessment_item_invalid_is_stable_without_item_or_version_identifiers():
    problem = load_problems()["ASSESSMENT_ITEM_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.assessment_item_invalid",
        "meaning": "Item does not belong to active version.",
    }
    assert not ({"itemId", "assessmentVersionId", "activeVersionId", "answer"} & set(problem))


def test_assessment_answer_invalid_is_stable_without_answer_or_option_details():
    problem = load_problems()["ASSESSMENT_ANSWER_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.assessment_answer_invalid",
        "meaning": "Answer is not an approved binary option.",
    }
    assert not ({"submittedAnswer", "approvedOptions", "itemId", "accountId"} & set(problem))


def test_competition_invalid_is_stable_without_identifier_or_version_details():
    problem = load_problems()["COMPETITION_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.competition_invalid",
        "meaning": "Competition ID or version is invalid.",
    }
    assert not ({"competitionId", "competitionVersionId", "conceptualId", "lifecycleState"} & set(problem))


def test_search_invalid_is_stable_without_query_or_limit_details():
    problem = load_problems()["SEARCH_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.search_invalid",
        "meaning": "Search query violates limits.",
    }
    assert not ({"query", "maximumGraphemes", "matchedTerms", "normalisedQuery"} & set(problem))


def test_fairness_invalid_is_stable_without_response_score_or_strike_details():
    problem = load_problems()["FAIRNESS_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.fairness_invalid",
        "meaning": "Fairness value is invalid.",
    }
    assert not ({"submittedValue", "receivedScore", "strikeTotal", "roundNumber"} & set(problem))


def test_report_reason_invalid_is_stable_without_reason_or_taxonomy_details():
    problem = load_problems()["REPORT_REASON_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.report_reason_invalid",
        "meaning": "Report reason is not approved.",
    }
    assert not ({"submittedReason", "approvedReasons", "taxonomyVersion", "reportNote"} & set(problem))


def test_report_note_invalid_is_stable_without_note_or_limit_details():
    problem = load_problems()["REPORT_NOTE_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.report_note_invalid",
        "meaning": "Report note violates limits.",
    }
    assert not ({"submittedNote", "noteLength", "maximumGraphemes", "matchedTerm"} & set(problem))


def test_command_id_invalid_is_stable_without_identifier_or_parser_details():
    problem = load_problems()["COMMAND_ID_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.command_id_invalid",
        "meaning": "Command ID is not canonical UUID v7.",
    }
    assert not ({"submittedCommandId", "parsedVersion", "parserReason", "requestBody"} & set(problem))


def test_sequence_invalid_is_stable_without_value_or_window_details():
    problem = load_problems()["SEQUENCE_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.sequence_invalid",
        "meaning": "Sequence is outside permitted window.",
    }
    assert not ({"submittedSequence", "minimumSequence", "maximumSequence", "currentSequence"} & set(problem))


def test_push_token_invalid_is_stable_without_token_device_or_provider_details():
    problem = load_problems()["PUSH_TOKEN_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.push_token_invalid",
        "meaning": "Push token is invalid.",
    }
    assert not ({"token", "tokenLength", "deviceId", "providerResponse"} & set(problem))


def test_import_invalid_is_stable_without_payload_or_row_details():
    problem = load_problems()["IMPORT_INVALID"]
    assert problem == {
        "httpStatus": 400,
        "retryable": False,
        "localisationKey": "error.import_invalid",
        "meaning": "Administrative import failed validation.",
    }
    assert not ({"fileName", "payload", "invalidRows", "parserErrors"} & set(problem))
