package com.minduel.battle.api;

import com.minduel.battle.api.model.GetHistoryRequest;
import com.minduel.battle.api.model.GetHistoryResponse;
import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.ActorContextResolver;
import com.minduel.battle.application.GetHistoryQuery;
import com.minduel.battle.application.GetHistoryUseCase;
import com.minduel.battle.application.HistoryResult;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/history")
@Validated
public final class HistoryController {
    private final GetHistoryUseCase useCase;
    private final ActorContextResolver actors;

    public HistoryController(GetHistoryUseCase useCase, ActorContextResolver actors) {
        this.useCase = useCase;
        this.actors = actors;
    }

    @GetMapping
    public ResponseEntity<GetHistoryResponse> getHistory(
            @RequestParam(name = "cursor", required = false) @Size(max = 512) String cursor,
            @RequestParam(name = "limit", defaultValue = "20") @Min(1) @Max(100) int limit,
            @RequestParam(name = "language") GetHistoryRequest.Language language,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        GetHistoryRequest request = new GetHistoryRequest(cursor, limit, language);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        HistoryResult result = useCase.get(
                new GetHistoryQuery(
                        request.cursor(),
                        request.limit(),
                        GetHistoryQuery.Language.valueOf(request.language().name())),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new GetHistoryResponse(
                        result.items().stream()
                                .map(item -> new GetHistoryResponse.HistoryBattle(
                                        item.battleId(),
                                        new GetHistoryResponse.Competition(
                                                item.competitionVersionId(), item.competitionTitle()),
                                        item.date(),
                                        GetHistoryResponse.Outcome.valueOf(
                                                item.outcome().name()),
                                        item.rawOwnScore(),
                                        item.adjustedOwnScore(),
                                        item.permittedOpponentAlias()))
                                .toList(),
                        result.nextCursor()));
    }
}
