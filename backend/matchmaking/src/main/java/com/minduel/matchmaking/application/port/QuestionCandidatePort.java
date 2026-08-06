package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.application.QuestionCandidate;
import java.util.List;
import java.util.UUID;

/** Persisted, governed question pool used by server-side ten-round selection. */
public interface QuestionCandidatePort {
    List<QuestionCandidate> listForBattle(UUID competitionVersionId, String language, UUID accountA, UUID accountB);
}
