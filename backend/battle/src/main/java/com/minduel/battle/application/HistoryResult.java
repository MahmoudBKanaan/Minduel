package com.minduel.battle.application;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record HistoryResult(List<HistoryBattle> items, String nextCursor) {
    public HistoryResult {
        items = List.copyOf(items);
    }

    public record HistoryBattle(
            UUID battleId,
            UUID competitionVersionId,
            String competitionTitle,
            OffsetDateTime date,
            Outcome outcome,
            BigDecimal rawOwnScore,
            BigDecimal adjustedOwnScore,
            String permittedOpponentAlias) {}

    public enum Outcome {
        WIN,
        LOSS,
        DRAW,
        CANCELLED
    }
}
