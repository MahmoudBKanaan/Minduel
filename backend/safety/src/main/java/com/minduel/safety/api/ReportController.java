package com.minduel.safety.api;

import com.minduel.safety.api.model.CreateReportRequest;
import com.minduel.safety.api.model.CreateReportResponse;
import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.ActorContextResolver;
import com.minduel.safety.application.CreateReportCommand;
import com.minduel.safety.application.CreateReportResult;
import com.minduel.safety.application.CreateReportUseCase;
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
@RequestMapping("/v1/reports")
public final class ReportController {
    private final CreateReportUseCase useCase;
    private final ActorContextResolver actors;

    public ReportController(CreateReportUseCase useCase, ActorContextResolver actors) {
        this.useCase = useCase;
        this.actors = actors;
    }

    @PostMapping
    public ResponseEntity<CreateReportResponse> create(
            @Valid @RequestBody CreateReportRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        CreateReportResult result = useCase.create(
                new CreateReportCommand(
                        request.reasonCode(),
                        CreateReportCommand.ContextType.valueOf(
                                request.contextType().name()),
                        request.battleId(),
                        request.targetParticipantId(),
                        request.note(),
                        request.blockAlso(),
                        idempotencyKey),
                actor);
        CreateReportResponse response = new CreateReportResponse(
                result.reportId(),
                CreateReportResponse.Status.valueOf(result.status().name()),
                result.submittedAt(),
                result.blockId());
        return ResponseEntity.created(URI.create("/v1/reports/" + result.reportId()))
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }
}
