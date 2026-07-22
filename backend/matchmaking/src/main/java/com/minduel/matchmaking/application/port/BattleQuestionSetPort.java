package com.minduel.matchmaking.application.port;

import java.util.List;
import java.util.UUID;

/**
 * Persists the exact ten question versions for a battle before round one (KB §12.4 step 6). The
 * selection seed is server-held and never returned to clients.
 */
public interface BattleQuestionSetPort {
    /**
     * @param battleId battle identity
     * @param competitionVersionId competition version used for membership filter
     * @param questionVersionIds exactly ten unique question version ids in serve order
     * @param formulaVersion scoring formula version
     * @param seedFingerprint non-reversible fingerprint of the protected seed (not the raw seed)
     */
    void persistTenQuestionSet(
            UUID battleId,
            UUID competitionVersionId,
            List<UUID> questionVersionIds,
            String formulaVersion,
            String seedFingerprint);
}
