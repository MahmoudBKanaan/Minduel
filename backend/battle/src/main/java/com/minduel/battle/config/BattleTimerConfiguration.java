package com.minduel.battle.config;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Duration;

/**
 * Versioned battle timer configuration (KB §14.2 / versioned-rules {@code battleVersionId}).
 *
 * <p>Published values are immutable for a given schema version. Historical battles remain
 * reproducible against the snapshot identifiers stored on the battle record.
 */
public record BattleTimerConfiguration(
        @JsonProperty("MATCH_ACCEPTANCE_SECONDS") int matchAcceptanceSeconds,
        @JsonProperty("AUDIO_CONNECTION_SECONDS") int audioConnectionSeconds,
        @JsonProperty("ANSWER_TURN_SECONDS") int answerTurnSeconds,
        @JsonProperty("PEER_SCORE_SUBMISSION_SECONDS") int peerScoreSubmissionSeconds,
        @JsonProperty("FAIRNESS_RESPONSE_SECONDS") int fairnessResponseSeconds,
        @JsonProperty("DISCUSSION_SOFT_SECONDS") int discussionSoftSeconds,
        @JsonProperty("NEXT_ROUND_READINESS_SECONDS") int nextRoundReadinessSeconds,
        @JsonProperty("DISCONNECT_GRACE_SECONDS") int disconnectGraceSeconds) {

    public static final String CONFIG_KEY = "battle.timers";
    /** Schema v4 adds disconnect grace timer. */
    public static final int SCHEMA_VERSION = 4;

    public static final String TYPE_NAME = "BattleTimerConfiguration";
    public static final String BATTLE_RULE_VERSION = "battle-timers-v1.3.0";

    public static final int MATCH_ACCEPTANCE_SECONDS = 20;
    public static final int AUDIO_CONNECTION_SECONDS = 15;
    public static final int ANSWER_TURN_SECONDS = 90;
    public static final int ANSWER_WARNING_AT_SECONDS = 75;
    public static final int PEER_SCORE_SUBMISSION_SECONDS = 30;
    public static final int PEER_SCORE_REMINDER_SECONDS = 15;
    public static final int FAIRNESS_RESPONSE_SECONDS = 20;
    public static final int DISCUSSION_SOFT_SECONDS = 60;
    public static final int DISCUSSION_MAX_SECONDS = 180;
    public static final int NEXT_ROUND_READINESS_SECONDS = 60;
    public static final int NEXT_ROUND_READINESS_REMINDER_LEAD_SECONDS = 15;

    /** KB §14.2: disconnect grace — state remains authoritative; reconnect/replay permitted. */
    public static final int DISCONNECT_GRACE_SECONDS = 60;

    public static final String PROPERTY_MATCH_ACCEPTANCE_SECONDS = "MATCH_ACCEPTANCE_SECONDS";
    public static final String PROPERTY_AUDIO_CONNECTION_SECONDS = "AUDIO_CONNECTION_SECONDS";
    public static final String PROPERTY_ANSWER_TURN_SECONDS = "ANSWER_TURN_SECONDS";
    public static final String PROPERTY_PEER_SCORE_SUBMISSION_SECONDS = "PEER_SCORE_SUBMISSION_SECONDS";
    public static final String PROPERTY_FAIRNESS_RESPONSE_SECONDS = "FAIRNESS_RESPONSE_SECONDS";
    public static final String PROPERTY_DISCUSSION_SOFT_SECONDS = "DISCUSSION_SOFT_SECONDS";
    public static final String PROPERTY_NEXT_ROUND_READINESS_SECONDS = "NEXT_ROUND_READINESS_SECONDS";
    public static final String PROPERTY_DISCONNECT_GRACE_SECONDS = "DISCONNECT_GRACE_SECONDS";

    @JsonCreator
    public BattleTimerConfiguration {
        requireRange("MATCH_ACCEPTANCE_SECONDS", matchAcceptanceSeconds);
        requireRange("AUDIO_CONNECTION_SECONDS", audioConnectionSeconds);
        requireRange("ANSWER_TURN_SECONDS", answerTurnSeconds);
        requireRange("PEER_SCORE_SUBMISSION_SECONDS", peerScoreSubmissionSeconds);
        requireRange("FAIRNESS_RESPONSE_SECONDS", fairnessResponseSeconds);
        requireRange("DISCUSSION_SOFT_SECONDS", discussionSoftSeconds);
        requireRange("NEXT_ROUND_READINESS_SECONDS", nextRoundReadinessSeconds);
        requireRange("DISCONNECT_GRACE_SECONDS", disconnectGraceSeconds);
        if (ANSWER_WARNING_AT_SECONDS >= answerTurnSeconds) {
            throw new IllegalArgumentException("answer warning must precede answer deadline");
        }
        if (discussionSoftSeconds > DISCUSSION_MAX_SECONDS) {
            throw new IllegalArgumentException("DISCUSSION_SOFT_SECONDS cannot exceed DISCUSSION_MAX_SECONDS");
        }
        if (NEXT_ROUND_READINESS_REMINDER_LEAD_SECONDS >= nextRoundReadinessSeconds) {
            throw new IllegalArgumentException("readiness reminder must precede readiness deadline");
        }
    }

    private static void requireRange(String name, int seconds) {
        if (seconds < 1 || seconds > 600) {
            throw new IllegalArgumentException(name + " out of range");
        }
    }

    public static BattleTimerConfiguration initialDefaults() {
        return new BattleTimerConfiguration(
                MATCH_ACCEPTANCE_SECONDS,
                AUDIO_CONNECTION_SECONDS,
                ANSWER_TURN_SECONDS,
                PEER_SCORE_SUBMISSION_SECONDS,
                FAIRNESS_RESPONSE_SECONDS,
                DISCUSSION_SOFT_SECONDS,
                NEXT_ROUND_READINESS_SECONDS,
                DISCONNECT_GRACE_SECONDS);
    }

    public Duration matchAcceptance() {
        return Duration.ofSeconds(matchAcceptanceSeconds);
    }

    public Duration audioConnection() {
        return Duration.ofSeconds(audioConnectionSeconds);
    }

    public Duration answerTurn() {
        return Duration.ofSeconds(answerTurnSeconds);
    }

    public Duration answerWarning() {
        return Duration.ofSeconds(ANSWER_WARNING_AT_SECONDS);
    }

    public Duration peerScoreSubmission() {
        return Duration.ofSeconds(peerScoreSubmissionSeconds);
    }

    public Duration peerScoreReminder() {
        return Duration.ofSeconds(PEER_SCORE_REMINDER_SECONDS);
    }

    public Duration peerScoreHard() {
        return peerScoreSubmission().plus(peerScoreReminder());
    }

    public Duration fairnessResponse() {
        return Duration.ofSeconds(fairnessResponseSeconds);
    }

    public Duration discussionSoft() {
        return Duration.ofSeconds(discussionSoftSeconds);
    }

    public Duration discussionMax() {
        return Duration.ofSeconds(DISCUSSION_MAX_SECONDS);
    }

    public Duration nextRoundReadiness() {
        return Duration.ofSeconds(nextRoundReadinessSeconds);
    }

    public Duration nextRoundReadinessReminderAt() {
        return Duration.ofSeconds(nextRoundReadinessSeconds - NEXT_ROUND_READINESS_REMINDER_LEAD_SECONDS);
    }

    public Duration disconnectGrace() {
        return Duration.ofSeconds(disconnectGraceSeconds);
    }
}
