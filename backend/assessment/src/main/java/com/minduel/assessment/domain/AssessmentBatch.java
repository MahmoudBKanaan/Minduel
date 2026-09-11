package com.minduel.assessment.domain;

/** Eight saved answers buy one completed game; queue retries never consume a batch. */
public record AssessmentBatch(int startOrder, int endOrder, int answeredItems, boolean gameReady) {
    public static final int TOTAL = 128;
    public static final int SIZE = 8;
    public static AssessmentBatch of(int completedGames, int answeredItems) {
        int section = Math.min(15, Math.max(0, completedGames));
        int end = (section + 1) * SIZE;
        return new AssessmentBatch(section * SIZE + 1, end, answeredItems, answeredItems >= end);
    }
}
