package com.minduel.matchmaking.api;

import com.minduel.matchmaking.api.model.AcceptMatchRequest;
import com.minduel.matchmaking.api.model.AcceptMatchResponse;
import com.minduel.matchmaking.application.AcceptMatchCommand;
import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.ActorContextResolver;
import com.minduel.matchmaking.application.RespondToMatchResult;
import com.minduel.matchmaking.application.RespondToMatchUseCase;
import jakarta.validation.Valid;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/matches")
public final class MatchController {
    private final RespondToMatchUseCase useCase;
    private final ActorContextResolver actors;

    public MatchController(RespondToMatchUseCase useCase, ActorContextResolver actors) {
        this.useCase = useCase;
        this.actors = actors;
    }

    @PostMapping("/{matchId}/accept")
    public ResponseEntity<AcceptMatchResponse> accept(
            @PathVariable("matchId") UUID matchId,
            @Valid @RequestBody AcceptMatchRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        RespondToMatchResult result = useCase.respond(
                new AcceptMatchCommand(
                        matchId,
                        AcceptMatchCommand.Decision.valueOf(request.decision().name()),
                        request.expectedLeaseVersion(),
                        idempotencyKey),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new AcceptMatchResponse(
                        result.matchId(),
                        AcceptMatchResponse.State.valueOf(result.state().name()),
                        result.leaseExpiresAt(),
                        result.battleId()));
    }
}
