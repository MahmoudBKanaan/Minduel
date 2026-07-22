package com.minduel.battle.application;

/**
 * Peer-score / fairness result codes (KB §14.3–§14.4).
 *
 * <p>Used by API/command boundaries and parameterized tests.
 */
public final class PeerScoreValidation {
    public static final String SCORE_OUT_OF_RANGE = "SCORE_OUT_OF_RANGE";
    public static final String SCORE_NOT_INTEGER = "SCORE_NOT_INTEGER";
    public static final String SCORE_ACCEPTED = "SCORE_ACCEPTED";
    public static final String OBJECT_FORBIDDEN = "OBJECT_FORBIDDEN";
    public static final String STATE_CONFLICT = "STATE_CONFLICT";
    public static final String SCORE_ALREADY_SUBMITTED = "SCORE_ALREADY_SUBMITTED";
    public static final String IDEMPOTENT_RESULT = "IDEMPOTENT_RESULT";
    public static final String FIRST_SCORE_CONCEALED = "FIRST_SCORE_CONCEALED";
    public static final String BOTH_REVEALED_ATOMICALLY = "BOTH_REVEALED_ATOMICALLY";
    public static final String FAIR_ZERO_STRIKE = "FAIR_ZERO_STRIKE";
    public static final String UNFAIR_ONE_STRIKE = "UNFAIR_ONE_STRIKE";
    public static final String FAIRNESS_TIMEOUT_NO_RESPONSE_ZERO_STRIKE =
            "FAIRNESS_TIMEOUT_NO_RESPONSE_ZERO_STRIKE";
    public static final String DISPUTED_SCORE_REMAINS_IN_RAW = "DISPUTED_SCORE_REMAINS_IN_RAW";
    public static final String THREE_STRIKES_ONE_PENALTY = "THREE_STRIKES_ONE_PENALTY";
    public static final String FOUR_STRIKES_ONE_PENALTY = "FOUR_STRIKES_ONE_PENALTY";
    public static final String FIVE_STRIKES_PENALTY_AND_AUTO_LOSS =
            "FIVE_STRIKES_PENALTY_AND_AUTO_LOSS";
    public static final String TEN_STRIKES_AUTO_LOSS_AND_ONE_PENALTY =
            "TEN_STRIKES_AUTO_LOSS_AND_ONE_PENALTY";
    public static final String BOTH_FIVE_DOUBLE_DISQUALIFICATION =
            "BOTH_FIVE_DOUBLE_DISQUALIFICATION";
    public static final String ONE_FIVE_OTHER_WINS_REGARDLESS_OF_SCORE =
            "ONE_FIVE_OTHER_WINS_REGARDLESS_OF_SCORE";
    public static final String EQUAL_ADJUSTED_NO_DQ_TIE = "EQUAL_ADJUSTED_NO_DQ_TIE";
    public static final String ADJUSTED_CLAMPED_TO_ZERO = "ADJUSTED_CLAMPED_TO_ZERO";
    public static final String FIFTH_STRIKE_BATTLE_CONTINUES = "FIFTH_STRIKE_BATTLE_CONTINUES";
    public static final String RESULT_FINALISATION_REPLAY_IMMUTABLE =
            "RESULT_FINALISATION_REPLAY_IMMUTABLE";

    private PeerScoreValidation() {}

    /**
     * Validates a peer score value from a trusted integer source.
     *
     * @return {@link #SCORE_ACCEPTED} or {@link #SCORE_OUT_OF_RANGE}
     */
    public static String validateIntegerScore(int score) {
        if (score < 0 || score > 10) {
            return SCORE_OUT_OF_RANGE;
        }
        return SCORE_ACCEPTED;
    }

    /**
     * Validates a JSON/number token that must be an integer in 0..10.
     *
     * @param raw token such as {@code "8"}, {@code "0"}, {@code "10"}, {@code "-1"}, {@code "8.5"}
     */
    public static String validateJsonNumberToken(String raw) {
        if (raw == null || raw.isBlank()) {
            return SCORE_NOT_INTEGER;
        }
        String token = raw.strip();
        if (token.contains(".") || token.contains("e") || token.contains("E")) {
            return SCORE_NOT_INTEGER;
        }
        final int value;
        try {
            value = Integer.parseInt(token);
        } catch (NumberFormatException ex) {
            return SCORE_NOT_INTEGER;
        }
        return validateIntegerScore(value);
    }
}
