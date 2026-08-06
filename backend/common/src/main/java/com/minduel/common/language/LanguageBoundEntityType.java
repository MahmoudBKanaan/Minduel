package com.minduel.common.language;

/**
 * Entities that MUST store a single immutable language code {@code en} or {@code ar} (ticket 2326 / KB D-004).
 */
public enum LanguageBoundEntityType {
    ASSESSMENT_VERSION("assessment_version"),
    COMPETITION_VERSION("competition_version"),
    QUESTION_VERSION("question_version"),
    QUEUE_PARTITION("queue_partition"),
    MATCH_RESERVATION("match_reservation"),
    BATTLE("battle");

    private final String tableOrAggregate;

    LanguageBoundEntityType(String tableOrAggregate) {
        this.tableOrAggregate = tableOrAggregate;
    }

    public String tableOrAggregate() {
        return tableOrAggregate;
    }
}
