package com.minduel.battle.api.model;

import jakarta.annotation.Generated;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetHistoryResponse(List<HistoryBattle> items, String nextCursor) {
    public GetHistoryResponse {
        items = List.copyOf(items);
    }

    public record HistoryBattle(
            UUID battleId,
            Competition competition,
            OffsetDateTime date,
            Outcome outcome,
            BigDecimal rawOwnScore,
            BigDecimal adjustedOwnScore,
            String opponentAlias) {}

    public record Competition(UUID competitionVersionId, String title) {}

    public enum Outcome {
        WIN,
        LOSS,
        DRAW,
        CANCELLED
    }
}
