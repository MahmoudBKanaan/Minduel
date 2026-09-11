package com.minduel.privacy.api;

import com.minduel.privacy.api.model.GetDeletionStatusResponse;
import com.minduel.privacy.api.model.GetExportStatusRequest;
import com.minduel.privacy.api.model.GetExportStatusResponse;
import com.minduel.privacy.api.model.RequestDeletionRequest;
import com.minduel.privacy.api.model.RequestDeletionResponse;
import com.minduel.privacy.api.model.RequestExportRequest;
import com.minduel.privacy.api.model.RequestExportResponse;
import com.minduel.privacy.application.ActorContext;
import com.minduel.privacy.application.ActorContextResolver;
import com.minduel.privacy.application.DeletionStatusResult;
import com.minduel.privacy.application.ExportStatusResult;
import com.minduel.privacy.application.GetDeletionStatusQuery;
import com.minduel.privacy.application.GetDeletionStatusUseCase;
import com.minduel.privacy.application.GetExportStatusQuery;
import com.minduel.privacy.application.GetExportStatusUseCase;
import com.minduel.privacy.application.RequestDeletionCommand;
import com.minduel.privacy.application.RequestDeletionResult;
import com.minduel.privacy.application.RequestDeletionUseCase;
import com.minduel.privacy.application.RequestExportCommand;
import com.minduel.privacy.application.RequestExportResult;
import com.minduel.privacy.application.RequestExportUseCase;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/privacy")
public final class PrivacyController {
    private final GetExportStatusUseCase statusUseCase;
    private final RequestExportUseCase requestUseCase;
    private final RequestDeletionUseCase deletionUseCase;
    private final GetDeletionStatusUseCase deletionStatusUseCase;
    private final ActorContextResolver actors;

    public PrivacyController(
            GetExportStatusUseCase statusUseCase,
            RequestExportUseCase requestUseCase,
            RequestDeletionUseCase deletionUseCase,
            GetDeletionStatusUseCase deletionStatusUseCase,
            ActorContextResolver actors) {
        this.statusUseCase = statusUseCase;
        this.requestUseCase = requestUseCase;
        this.deletionUseCase = deletionUseCase;
        this.deletionStatusUseCase = deletionStatusUseCase;
        this.actors = actors;
    }

    @GetMapping("/export")
    public ResponseEntity<GetExportStatusResponse> getExportStatus(
            @RequestParam(name = "requestId", required = false) UUID requestId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        GetExportStatusRequest request = new GetExportStatusRequest(requestId);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        ExportStatusResult result = statusUseCase.get(new GetExportStatusQuery(request.requestId()), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new GetExportStatusResponse(
                        result.requestId(),
                        GetExportStatusResponse.Status.valueOf(result.status().name()),
                        result.requestedAt(),
                        result.expiresAt(),
                        result.downloadUrl()));
    }

    @PostMapping("/export")
    public ResponseEntity<RequestExportResponse> requestExport(
            @Valid @RequestBody RequestExportRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        RequestExportResult result = requestUseCase.request(
                new RequestExportCommand(
                        RequestExportCommand.Format.valueOf(request.format().name()),
                        request.recentAuthenticationToken(),
                        idempotencyKey),
                actor);
        RequestExportResponse response = new RequestExportResponse(
                result.requestId(),
                RequestExportResponse.Status.valueOf(result.status().name()),
                result.requestedAt());
        return ResponseEntity.accepted()
                .location(URI.create("/v1/privacy/export?requestId=" + result.requestId()))
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @PostMapping("/deletion")
    public ResponseEntity<RequestDeletionResponse> requestDeletion(
            @Valid @RequestBody RequestDeletionRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        RequestDeletionResult result = deletionUseCase.request(
                new RequestDeletionCommand(
                        request.reason(),
                        request.recentAuthenticationToken(),
                        request.confirmationText(),
                        idempotencyKey),
                actor);
        RequestDeletionResponse response = new RequestDeletionResponse(
                result.requestId(),
                RequestDeletionResponse.Status.valueOf(result.status().name()),
                result.effectiveRestrictionAt(),
                result.recoveryWindowEndsAt());
        return ResponseEntity.accepted()
                .location(URI.create("/v1/privacy/deletion"))
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @GetMapping("/deletion")
    public ResponseEntity<GetDeletionStatusResponse> getDeletionStatus(
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        validateCorrelationId(correlationId);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        DeletionStatusResult result = deletionStatusUseCase.get(new GetDeletionStatusQuery(), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new GetDeletionStatusResponse(
                        result.requestId(),
                        GetDeletionStatusResponse.Status.valueOf(result.status().name()),
                        result.retainedScopeSummary(),
                        result.completedAt()));
    }

    private static void validateCorrelationId(String value) {
        if (value != null) {
            try {
                UUID.fromString(value);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Invalid correlation identifier");
            }
        }
    }
}
