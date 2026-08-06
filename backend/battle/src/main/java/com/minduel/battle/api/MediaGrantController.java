package com.minduel.battle.api;

import com.minduel.battle.api.model.GetMediaGrantRequest;
import com.minduel.battle.api.model.GetMediaGrantResponse;
import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.ActorContextResolver;
import com.minduel.battle.application.GetMediaGrantCommand;
import com.minduel.battle.application.IssueMediaGrantUseCase;
import com.minduel.battle.application.MediaGrantResult;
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
@RequestMapping("/v1/battles")
public final class MediaGrantController {
    private final IssueMediaGrantUseCase useCase;
    private final ActorContextResolver actors;

    public MediaGrantController(IssueMediaGrantUseCase useCase, ActorContextResolver actors) {
        this.useCase = useCase;
        this.actors = actors;
    }

    @PostMapping("/{battleId}/media-grant")
    public ResponseEntity<GetMediaGrantResponse> getMediaGrant(
            @PathVariable("battleId") UUID battleId,
            @Valid @RequestBody GetMediaGrantRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        MediaGrantResult result = useCase.issue(
                new GetMediaGrantCommand(
                        battleId,
                        request.participantSessionId(),
                        request.clientProtocolVersion(),
                        request.e2eePublicKey(),
                        idempotencyKey),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new GetMediaGrantResponse(
                        result.serverUrl(),
                        result.roomName(),
                        result.participantToken(),
                        result.expiresAt(),
                        result.e2eeEnvelope(),
                        result.iceServers().stream()
                                .map(server -> new GetMediaGrantResponse.IceServer(
                                        server.urls(), server.username(), server.credential()))
                                .toList()));
    }
}
