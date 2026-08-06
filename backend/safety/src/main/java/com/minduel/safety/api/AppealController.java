package com.minduel.safety.api;

import com.minduel.safety.api.model.CreateAppealRequest;
import com.minduel.safety.api.model.CreateAppealResponse;
import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.ActorContextResolver;
import com.minduel.safety.application.CreateAppealCommand;
import com.minduel.safety.application.CreateAppealResult;
import com.minduel.safety.application.CreateAppealUseCase;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/appeals")
public final class AppealController {
    private final CreateAppealUseCase useCase;
    private final ActorContextResolver actors;

    public AppealController(CreateAppealUseCase useCase, ActorContextResolver actors) {
        this.useCase = useCase;
        this.actors = actors;
    }

    @PostMapping
    public ResponseEntity<CreateAppealResponse> create(
            @Valid @RequestBody CreateAppealRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        CreateAppealResult result = useCase.create(
                new CreateAppealCommand(request.moderationActionId(), request.statement(), idempotencyKey), actor);
        CreateAppealResponse response = new CreateAppealResponse(
                result.appealId(),
                CreateAppealResponse.Status.valueOf(result.status().name()),
                result.submittedAt());
        return ResponseEntity.created(URI.create("/v1/appeals/" + result.appealId()))
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }
}
