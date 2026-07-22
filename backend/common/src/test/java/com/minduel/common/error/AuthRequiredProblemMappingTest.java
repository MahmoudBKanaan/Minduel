package com.minduel.common.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

final class AuthRequiredProblemMappingTest {
    @Test void mapsSafeAuthenticationProblemWithCorrelationId() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.AUTH_REQUIRED, correlationId);
        assertEquals(401, problem.status());
        assertEquals("AUTH_REQUIRED", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.auth_required", problem.title());
    }

    @Test void mapsSafeAccountEligibilityProblemWithCorrelationId() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.ACCOUNT_NOT_ELIGIBLE, correlationId);
        assertEquals(403, problem.status());
        assertEquals("ACCOUNT_NOT_ELIGIBLE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.account_not_eligible", problem.title());
    }

    @Test void mapsSafeObjectForbiddenProblemWithCorrelationId() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.OBJECT_FORBIDDEN, correlationId);
        assertEquals(403, problem.status());
        assertEquals("OBJECT_FORBIDDEN", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.object_forbidden", problem.title());
    }

    @Test void validationFailureMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.VALIDATION_FAILED, correlationId);
        assertEquals(400, problem.status());
        assertEquals("VALIDATION_FAILED", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.validation_failed", problem.title());
    }

    @Test void payloadTooLargeMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.PAYLOAD_TOO_LARGE, correlationId);
        assertEquals(413, problem.status());
        assertEquals("PAYLOAD_TOO_LARGE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.payload_too_large", problem.title());
    }

    @Test void unsupportedMediaTypeMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.UNSUPPORTED_MEDIA_TYPE, correlationId);
        assertEquals(415, problem.status());
        assertEquals("UNSUPPORTED_MEDIA_TYPE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.unsupported_media_type", problem.title());
    }

    @Test void rateLimitedMetadataIsStableAndRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.RATE_LIMITED, correlationId);
        assertEquals(429, problem.status());
        assertEquals("RATE_LIMITED", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertEquals(true, problem.retryable());
        assertEquals("error.rate_limited", problem.title());
    }

    @Test void queueConflictMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.QUEUE_CONFLICT, correlationId);
        assertEquals(409, problem.status());
        assertEquals("QUEUE_CONFLICT", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.queue_conflict", problem.title());
    }

    @Test void queueNotEligibleMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.QUEUE_NOT_ELIGIBLE, correlationId);
        assertEquals(409, problem.status());
        assertEquals("QUEUE_NOT_ELIGIBLE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.queue_not_eligible", problem.title());
    }

    @Test void matchReservationExpiredMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.MATCH_RESERVATION_EXPIRED, correlationId);
        assertEquals(409, problem.status());
        assertEquals("MATCH_RESERVATION_EXPIRED", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.match_reservation_expired", problem.title());
    }

    @Test void battleStateConflictMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.BATTLE_STATE_CONFLICT, correlationId);
        assertEquals(409, problem.status());
        assertEquals("BATTLE_STATE_CONFLICT", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.battle_state_conflict", problem.title());
    }

    @Test void staleSequenceMetadataIsStableAndRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.STALE_SEQUENCE, correlationId);
        assertEquals(409, problem.status());
        assertEquals("STALE_SEQUENCE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertEquals(true, problem.retryable());
        assertEquals("error.stale_sequence", problem.title());
    }

    @Test void duplicateCommandMetadataReturnsOriginalSuccessfulOutcome() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails outcome = new ProblemMapper().map(ErrorCode.DUPLICATE_COMMAND, correlationId);
        assertEquals(200, outcome.status());
        assertEquals("DUPLICATE_COMMAND", outcome.code());
        assertEquals(correlationId, outcome.correlationId());
        assertFalse(outcome.retryable());
        assertEquals("error.duplicate_command", outcome.title());
    }

    @Test void scoreOutOfRangeMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.SCORE_OUT_OF_RANGE, correlationId);
        assertEquals(400, problem.status());
        assertEquals("SCORE_OUT_OF_RANGE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.score_out_of_range", problem.title());
    }

    @Test void scoreAlreadySubmittedMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.SCORE_ALREADY_SUBMITTED, correlationId);
        assertEquals(409, problem.status());
        assertEquals("SCORE_ALREADY_SUBMITTED", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.score_already_submitted", problem.title());
    }

    @Test void fairnessAlreadySubmittedMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.FAIRNESS_ALREADY_SUBMITTED, correlationId);
        assertEquals(409, problem.status());
        assertEquals("FAIRNESS_ALREADY_SUBMITTED", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.fairness_already_submitted", problem.title());
    }

    @Test void contentNotActiveMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.CONTENT_NOT_ACTIVE, correlationId);
        assertEquals(409, problem.status());
        assertEquals("CONTENT_NOT_ACTIVE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.content_not_active", problem.title());
    }

    @Test void dependencyUnavailableMetadataIsStableAndRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.DEPENDENCY_UNAVAILABLE, correlationId);
        assertEquals(503, problem.status());
        assertEquals("DEPENDENCY_UNAVAILABLE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertEquals(true, problem.retryable());
        assertEquals("error.dependency_unavailable", problem.title());
    }

    @Test void maintenanceModeMetadataIsStableAndRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.MAINTENANCE_MODE, correlationId);
        assertEquals(503, problem.status());
        assertEquals("MAINTENANCE_MODE", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertEquals(true, problem.retryable());
        assertEquals("error.maintenance_mode", problem.title());
    }

    @Test void unsupportedLanguageMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.LANGUAGE_UNSUPPORTED, correlationId);
        assertEquals(400, problem.status());
        assertEquals("LANGUAGE_UNSUPPORTED", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.language_unsupported", problem.title());
    }

    @Test void invalidAliasMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.ALIAS_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("ALIAS_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.alias_invalid", problem.title());
    }

    @Test void invalidProfileTextMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.PROFILE_TEXT_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("PROFILE_TEXT_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.profile_text_invalid", problem.title());
    }

    @Test void invalidEmailMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.EMAIL_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("EMAIL_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.email_invalid", problem.title());
    }

    @Test void invalidAssessmentItemMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.ASSESSMENT_ITEM_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("ASSESSMENT_ITEM_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.assessment_item_invalid", problem.title());
    }

    @Test void invalidAssessmentAnswerMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.ASSESSMENT_ANSWER_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("ASSESSMENT_ANSWER_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.assessment_answer_invalid", problem.title());
    }

    @Test void invalidCompetitionMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.COMPETITION_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("COMPETITION_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.competition_invalid", problem.title());
    }

    @Test void invalidSearchMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.SEARCH_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("SEARCH_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.search_invalid", problem.title());
    }

    @Test void invalidFairnessMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.FAIRNESS_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("FAIRNESS_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.fairness_invalid", problem.title());
    }

    @Test void invalidReportReasonMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(
                ErrorCode.REPORT_REASON_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("REPORT_REASON_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.report_reason_invalid", problem.title());
    }

    @Test void invalidReportNoteMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.REPORT_NOTE_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("REPORT_NOTE_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.report_note_invalid", problem.title());
    }

    @Test void invalidCommandIdMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.COMMAND_ID_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("COMMAND_ID_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.command_id_invalid", problem.title());
    }

    @Test void invalidSequenceMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.SEQUENCE_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("SEQUENCE_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.sequence_invalid", problem.title());
    }

    @Test void invalidPushTokenMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.PUSH_TOKEN_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("PUSH_TOKEN_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.push_token_invalid", problem.title());
    }

    @Test void invalidImportMetadataIsStableAndNotRetryable() {
        UUID correlationId = UUID.randomUUID();
        ProblemDetails problem = new ProblemMapper().map(ErrorCode.IMPORT_INVALID, correlationId);
        assertEquals(400, problem.status());
        assertEquals("IMPORT_INVALID", problem.code());
        assertEquals(correlationId, problem.correlationId());
        assertFalse(problem.retryable());
        assertEquals("error.import_invalid", problem.title());
    }

    @Test void boundaryCannotExposeStackTraceOrSensitiveFields() {
        Set<String> fields = Arrays.stream(ProblemDetails.class.getRecordComponents())
                .map(RecordComponent::getName).collect(Collectors.toSet());
        assertFalse(fields.contains("stackTrace"));
        assertFalse(fields.contains("exception"));
        assertFalse(fields.contains("token"));
        assertFalse(fields.contains("email"));
        assertFalse(fields.contains("accountId"));
        assertFalse(fields.contains("eligibilityReason"));
        assertFalse(fields.contains("objectOwnerId"));
        assertFalse(fields.contains("objectState"));
        assertFalse(fields.contains("submittedValue"));
        assertFalse(fields.contains("limit"));
        assertFalse(fields.contains("requestBody"));
        assertFalse(fields.contains("detectedMediaType"));
        assertFalse(fields.contains("configuredLimit"));
        assertFalse(fields.contains("actorCounter"));
        assertFalse(fields.contains("activeBattleId"));
        assertFalse(fields.contains("queuePartition"));
        assertFalse(fields.contains("failedQueueRequirement"));
        assertFalse(fields.contains("eligibilityThreshold"));
        assertFalse(fields.contains("matchId"));
        assertFalse(fields.contains("leaseExpiresAt"));
        assertFalse(fields.contains("battleState"));
        assertFalse(fields.contains("expectedSequence"));
        assertFalse(fields.contains("actualSequence"));
        assertFalse(fields.contains("eventHistory"));
        assertFalse(fields.contains("originalRequest"));
        assertFalse(fields.contains("idempotencyKey"));
        assertFalse(fields.contains("submittedScore"));
        assertFalse(fields.contains("opponentParticipantId"));
        assertFalse(fields.contains("scorerParticipantId"));
        assertFalse(fields.contains("roundNumber"));
        assertFalse(fields.contains("fairnessResponse"));
        assertFalse(fields.contains("receivedScoreId"));
        assertFalse(fields.contains("contentVersionId"));
        assertFalse(fields.contains("contentLifecycleState"));
        assertFalse(fields.contains("dependencyName"));
        assertFalse(fields.contains("dependencyEndpoint"));
        assertFalse(fields.contains("featureFlag"));
        assertFalse(fields.contains("maintenanceEndsAt"));
        assertFalse(fields.contains("submittedLanguage"));
        assertFalse(fields.contains("localeNegotiation"));
        assertFalse(fields.contains("submittedAlias"));
        assertFalse(fields.contains("moderationRule"));
        assertFalse(fields.contains("submittedProfileText"));
        assertFalse(fields.contains("matchedProfileTerm"));
        assertFalse(fields.contains("submittedEmail"));
        assertFalse(fields.contains("emailDomain"));
        assertFalse(fields.contains("assessmentItemId"));
        assertFalse(fields.contains("assessmentVersionId"));
        assertFalse(fields.contains("submittedAnswer"));
        assertFalse(fields.contains("approvedOptions"));
        assertFalse(fields.contains("competitionId"));
        assertFalse(fields.contains("competitionVersionId"));
        assertFalse(fields.contains("searchQuery"));
        assertFalse(fields.contains("searchLimit"));
        assertFalse(fields.contains("submittedFairnessValue"));
        assertFalse(fields.contains("strikeTotal"));
        assertFalse(fields.contains("submittedReportReason"));
        assertFalse(fields.contains("moderationTaxonomy"));
        assertFalse(fields.contains("submittedReportNote"));
        assertFalse(fields.contains("reportNoteLength"));
        assertFalse(fields.contains("submittedCommandId"));
        assertFalse(fields.contains("uuidParserReason"));
        assertFalse(fields.contains("submittedSequence"));
        assertFalse(fields.contains("permittedSequenceWindow"));
        assertFalse(fields.contains("pushToken"));
        assertFalse(fields.contains("deviceId"));
        assertFalse(fields.contains("importPayload"));
        assertFalse(fields.contains("invalidImportRows"));
    }
}
