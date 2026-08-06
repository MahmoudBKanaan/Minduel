package com.minduel.notification.api;

import com.minduel.notification.api.model.DeletePushTokenRequest;
import com.minduel.notification.api.model.DeletePushTokenResponse;
import com.minduel.notification.api.model.RegisterPushTokenRequest;
import com.minduel.notification.api.model.RegisterPushTokenResponse;
import com.minduel.notification.application.ActorContext;
import com.minduel.notification.application.ActorContextResolver;
import com.minduel.notification.application.DeletePushTokenCommand;
import com.minduel.notification.application.DeletePushTokenResult;
import com.minduel.notification.application.DeletePushTokenUseCase;
import com.minduel.notification.application.RegisterPushTokenCommand;
import com.minduel.notification.application.RegisterPushTokenResult;
import com.minduel.notification.application.RegisterPushTokenUseCase;
import jakarta.validation.Valid;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/devices/push-token")
public final class PushTokenController {
    private final RegisterPushTokenUseCase registerUseCase;
    private final DeletePushTokenUseCase deleteUseCase;
    private final ActorContextResolver actors;

    public PushTokenController(
            RegisterPushTokenUseCase registerUseCase,
            DeletePushTokenUseCase deleteUseCase,
            ActorContextResolver actors) {
        this.registerUseCase = registerUseCase;
        this.deleteUseCase = deleteUseCase;
        this.actors = actors;
    }

    @PostMapping
    public ResponseEntity<RegisterPushTokenResponse> register(
            @Valid @RequestBody RegisterPushTokenRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        validateCorrelationId(correlationId);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        RegisterPushTokenResult result = registerUseCase.register(
                new RegisterPushTokenCommand(
                        request.deviceId(),
                        RegisterPushTokenCommand.Provider.valueOf(
                                request.provider().name()),
                        request.token(),
                        request.appVersion(),
                        idempotencyKey),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new RegisterPushTokenResponse(result.registered(), result.tokenId()));
    }

    @DeleteMapping("/{tokenId}")
    public ResponseEntity<DeletePushTokenResponse> delete(
            @PathVariable("tokenId") UUID tokenId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        validateCorrelationId(correlationId);
        DeletePushTokenRequest request = new DeletePushTokenRequest(tokenId);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        DeletePushTokenResult result = deleteUseCase.delete(new DeletePushTokenCommand(request.tokenId()), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new DeletePushTokenResponse(result.deleted()));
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
