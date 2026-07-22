package com.minduel.matchmaking.api;

import com.minduel.matchmaking.api.model.CancelQueueRequest;
import com.minduel.matchmaking.api.model.CancelQueueResponse;
import com.minduel.matchmaking.api.model.JoinCompetitionQueueRequest;
import com.minduel.matchmaking.api.model.JoinCompetitionQueueResponse;
import com.minduel.matchmaking.api.model.JoinRandomQueueRequest;
import com.minduel.matchmaking.api.model.JoinRandomQueueResponse;
import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.ActorContextResolver;
import com.minduel.matchmaking.application.CancelQueueCommand;
import com.minduel.matchmaking.application.CancelQueueResult;
import com.minduel.matchmaking.application.CancelQueueUseCase;
import com.minduel.matchmaking.application.JoinCompetitionQueueCommand;
import com.minduel.matchmaking.application.JoinCompetitionQueueUseCase;
import com.minduel.matchmaking.application.JoinQueueResult;
import com.minduel.matchmaking.application.JoinRandomQueueCommand;
import com.minduel.matchmaking.application.JoinRandomQueueUseCase;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/queues")
public final class QueueController {
    private final JoinRandomQueueUseCase randomQueue;
    private final JoinCompetitionQueueUseCase competitionQueue;
    private final CancelQueueUseCase cancelQueue;
    private final ActorContextResolver actors;

    public QueueController(
            JoinRandomQueueUseCase randomQueue,
            JoinCompetitionQueueUseCase competitionQueue,
            CancelQueueUseCase cancelQueue,
            ActorContextResolver actors) {
        this.randomQueue = randomQueue;
        this.competitionQueue = competitionQueue;
        this.cancelQueue = cancelQueue;
        this.actors = actors;
    }

    @DeleteMapping("/current")
    public ResponseEntity<CancelQueueResponse> cancelCurrent(
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlation));
        CancelQueueRequest request = new CancelQueueRequest();
        if (request == null) throw new IllegalArgumentException("Request required");
        CancelQueueResult result = cancelQueue.cancel(new CancelQueueCommand(key), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new CancelQueueResponse(result.cancelled(), result.cooldownUntil()));
    }

    @PostMapping("/random")
    public ResponseEntity<JoinRandomQueueResponse> joinRandom(
            @Valid @RequestBody JoinRandomQueueRequest request,
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlation));
        JoinQueueResult result = randomQueue.join(
                new JoinRandomQueueCommand(
                        JoinRandomQueueCommand.Language.valueOf(
                                        request.language().name()),
                                request.protocolVersion(),
                        request.contentBoundaries(), request.microphoneReady(),
                        JoinRandomQueueCommand.NetworkClass.valueOf(
                                        request.networkClass().name()),
                                key),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new JoinRandomQueueResponse(
                        result.queueMembershipId(),
                        result.joinedAt(),
                        result.partition(),
                        JoinRandomQueueResponse.Status.WAITING));
    }

    @PostMapping("/competition")
    public ResponseEntity<JoinCompetitionQueueResponse> joinCompetition(
            @Valid @RequestBody JoinCompetitionQueueRequest request,
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlation));
        JoinQueueResult result = competitionQueue.join(
                new JoinCompetitionQueueCommand(
                        request.competitionVersionId(),
                                JoinCompetitionQueueCommand.Language.valueOf(
                                        request.language().name()),
                        request.protocolVersion(), request.microphoneReady(),
                        JoinCompetitionQueueCommand.NetworkClass.valueOf(
                                        request.networkClass().name()),
                                key),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new JoinCompetitionQueueResponse(
                        result.queueMembershipId(),
                        result.joinedAt(),
                        result.partition(),
                        JoinCompetitionQueueResponse.Status.WAITING));
    }
}
