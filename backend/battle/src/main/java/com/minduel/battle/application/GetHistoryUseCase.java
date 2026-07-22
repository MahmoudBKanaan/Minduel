package com.minduel.battle.application;

import java.math.BigDecimal;
import java.util.List;

public interface GetHistoryUseCase {
    /** Repeating this owned read query with the same cursor is side-effect free and idempotent. */
    default HistoryResult get(GetHistoryQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Query and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        HistoryResult result = getOwnedMinimizedHistory(query, actor);
        if (result == null
                || result.items() == null
                || result.items().size() > query.limit()
                || (result.nextCursor() != null && result.nextCursor().length() > 512)) {
            throw new StateConflictException();
        }
        validateItems(result.items());
        return result;
    }

    HistoryResult getOwnedMinimizedHistory(GetHistoryQuery query, ActorContext actor);

    private static void validateItems(List<HistoryResult.HistoryBattle> items) {
        for (HistoryResult.HistoryBattle item : items) {
            if (item == null
                    || item.battleId() == null
                    || item.competitionVersionId() == null
                    || item.competitionTitle() == null
                    || item.competitionTitle().isBlank()
                    || item.date() == null
                    || item.outcome() == null
                    || invalidScore(item.rawOwnScore())
                    || invalidScore(item.adjustedOwnScore())
                    || (item.permittedOpponentAlias() != null
                            && (item.permittedOpponentAlias().length() < 3
                                    || item.permittedOpponentAlias().length() > 90))) {
                throw new StateConflictException();
            }
        }
    }

    private static boolean invalidScore(BigDecimal score) {
        return score == null || score.signum() < 0;
    }
}
