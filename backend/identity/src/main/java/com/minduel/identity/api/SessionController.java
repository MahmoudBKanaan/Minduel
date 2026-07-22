package com.minduel.identity.api;

import com.minduel.identity.api.model.DeleteSessionRequest;
import com.minduel.identity.api.model.DeleteSessionResponse;
import com.minduel.identity.api.model.ListSessionsResponse;
import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.ActorContextResolver;
import com.minduel.identity.application.DeleteSessionCommand;
import com.minduel.identity.application.DeleteSessionResult;
import com.minduel.identity.application.ListSessionsQuery;
import com.minduel.identity.application.ListSessionsResult;
import com.minduel.identity.application.ListSessionsUseCase;
import com.minduel.identity.application.TerminateSessionUseCase;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/sessions")
@Validated
public final class SessionController {
    private final ListSessionsUseCase listSessions;
    private final TerminateSessionUseCase terminateSession;
    private final ActorContextResolver actorContexts;

    public SessionController(
            ListSessionsUseCase listSessions,
            TerminateSessionUseCase terminateSession,
            ActorContextResolver actorContexts) {
        this.listSessions = listSessions;
        this.terminateSession = terminateSession;
        this.actorContexts = actorContexts;
    }

    @GetMapping
    public ResponseEntity<ListSessionsResponse> listSessions(
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        ListSessionsResult result = listSessions.list(new ListSessionsQuery(), actor);
        ListSessionsResponse response = new ListSessionsResponse(result.sessions().stream()
                .map(session -> new ListSessionsResponse.Session(
                        session.sessionId(),
                        session.deviceName(),
                        session.createdAt(),
                        session.lastSeenAt(),
                        session.current(),
                        ListSessionsResponse.RiskState.valueOf(
                                session.riskState().name())))
                .toList());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<DeleteSessionResponse> deleteSession(
            @PathVariable("sessionId") UUID sessionId,
            @RequestHeader(name = "Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(name = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        DeleteSessionRequest request = new DeleteSessionRequest(sessionId);
        DeleteSessionResult result =
                terminateSession.terminate(new DeleteSessionCommand(request.sessionId(), idempotencyKey), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new DeleteSessionResponse(result.terminated()));
    }
}
