package com.minduel.common.error;

public enum ErrorCode {
    AUTH_REQUIRED(401, false, "error.auth_required"),
    ACCOUNT_NOT_ELIGIBLE(403, false, "error.account_not_eligible"),
    OBJECT_FORBIDDEN(403, false, "error.object_forbidden"),
    VALIDATION_FAILED(400, false, "error.validation_failed"),
    PAYLOAD_TOO_LARGE(413, false, "error.payload_too_large"),
    UNSUPPORTED_MEDIA_TYPE(415, false, "error.unsupported_media_type"),
    RATE_LIMITED(429, true, "error.rate_limited"),
    QUEUE_CONFLICT(409, false, "error.queue_conflict"),
    QUEUE_NOT_ELIGIBLE(409, false, "error.queue_not_eligible"),
    MATCH_RESERVATION_EXPIRED(409, false, "error.match_reservation_expired"),
    BATTLE_STATE_CONFLICT(409, false, "error.battle_state_conflict"),
    STALE_SEQUENCE(409, true, "error.stale_sequence"),
    DUPLICATE_COMMAND(200, false, "error.duplicate_command"),
    SCORE_OUT_OF_RANGE(400, false, "error.score_out_of_range"),
    SCORE_ALREADY_SUBMITTED(409, false, "error.score_already_submitted"),
    FAIRNESS_ALREADY_SUBMITTED(409, false, "error.fairness_already_submitted"),
    CONTENT_NOT_ACTIVE(409, false, "error.content_not_active"),
    DEPENDENCY_UNAVAILABLE(503, true, "error.dependency_unavailable"),
    MAINTENANCE_MODE(503, true, "error.maintenance_mode"),
    LANGUAGE_UNSUPPORTED(400, false, "error.language_unsupported"),
    ALIAS_INVALID(400, false, "error.alias_invalid"),
    PROFILE_TEXT_INVALID(400, false, "error.profile_text_invalid"),
    EMAIL_INVALID(400, false, "error.email_invalid"),
    ASSESSMENT_ITEM_INVALID(400, false, "error.assessment_item_invalid"),
    ASSESSMENT_ANSWER_INVALID(400, false, "error.assessment_answer_invalid"),
    COMPETITION_INVALID(400, false, "error.competition_invalid"),
    SEARCH_INVALID(400, false, "error.search_invalid"),
    FAIRNESS_INVALID(400, false, "error.fairness_invalid"),
    REPORT_REASON_INVALID(400, false, "error.report_reason_invalid"),
    REPORT_NOTE_INVALID(400, false, "error.report_note_invalid"),
    COMMAND_ID_INVALID(400, false, "error.command_id_invalid"),
    SEQUENCE_INVALID(400, false, "error.sequence_invalid"),
    PUSH_TOKEN_INVALID(400, false, "error.push_token_invalid"),
    IMPORT_INVALID(400, false, "error.import_invalid");

    private final int httpStatus;
    private final boolean retryable;
    private final String localisationKey;

    ErrorCode(int httpStatus, boolean retryable, String localisationKey) {
        this.httpStatus = httpStatus;
        this.retryable = retryable;
        this.localisationKey = localisationKey;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public boolean retryable() {
        return retryable;
    }

    public String localisationKey() {
        return localisationKey;
    }
}
