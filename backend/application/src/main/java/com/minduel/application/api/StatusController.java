package com.minduel.application.api;

import com.minduel.application.api.model.GetOperationalStatusRequest;
import com.minduel.application.api.model.GetOperationalStatusResponse;
import com.minduel.application.application.ActorContext;
import com.minduel.application.application.ActorContextResolver;
import com.minduel.application.application.GetOperationalStatusQuery;
import com.minduel.application.application.GetOperationalStatusUseCase;
import com.minduel.application.application.OperationalStatusResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/status")
@Validated
public final class StatusController {
    private final GetOperationalStatusUseCase useCase;
    private final ActorContextResolver actors;

    public StatusController(GetOperationalStatusUseCase useCase, ActorContextResolver actors) {
        this.useCase = useCase;
        this.actors = actors;
    }

    @GetMapping
    public ResponseEntity<GetOperationalStatusResponse> getStatus(
            @RequestParam("clientProtocolVersion") @NotBlank @Size(max = 64) String clientProtocolVersion,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        validateCorrelationId(correlationId);
        GetOperationalStatusRequest request = new GetOperationalStatusRequest(clientProtocolVersion);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        OperationalStatusResult result =
                useCase.get(new GetOperationalStatusQuery(request.clientProtocolVersion()), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new GetOperationalStatusResponse(
                        result.maintenanceMode(),
                        result.degradedFeatures(),
                        result.minimumProtocolVersion(),
                        result.serverTime(),
                        result.messageKey()));
    }

    private static void validateCorrelationId(String value) {
        if (value != null)
            try {
                UUID.fromString(value);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Invalid correlation identifier");
            }
    }
}
