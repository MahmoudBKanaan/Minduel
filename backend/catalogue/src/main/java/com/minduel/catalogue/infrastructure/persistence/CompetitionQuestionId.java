package com.minduel.catalogue.infrastructure.persistence;

import java.util.Objects;
import java.util.UUID;

/** Composite persistence identity for a governed competition-question association. */
public final class CompetitionQuestionId {
    private UUID competitionVersionId;
    private UUID questionVersionId;

    public CompetitionQuestionId() {}

    public CompetitionQuestionId(UUID competitionVersionId, UUID questionVersionId) {
        this.competitionVersionId = Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        this.questionVersionId = Objects.requireNonNull(questionVersionId, "questionVersionId");
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CompetitionQuestionId that)) {
            return false;
        }
        return Objects.equals(competitionVersionId, that.competitionVersionId)
                && Objects.equals(questionVersionId, that.questionVersionId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(competitionVersionId, questionVersionId);
    }
}
