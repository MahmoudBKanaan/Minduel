package com.minduel.notification.api;

import com.minduel.notification.api.model.GetNotificationPreferencesResponse;
import com.minduel.notification.api.model.PatchNotificationPreferencesRequest;
import com.minduel.notification.api.model.PatchNotificationPreferencesResponse;
import com.minduel.notification.application.ActorContext;
import com.minduel.notification.application.ActorContextResolver;
import com.minduel.notification.application.GetNotificationPreferencesQuery;
import com.minduel.notification.application.GetNotificationPreferencesUseCase;
import com.minduel.notification.application.NotificationPreferencesResult;
import com.minduel.notification.application.PatchNotificationPreferencesCommand;
import com.minduel.notification.application.UpdateNotificationPreferencesUseCase;
import com.minduel.notification.application.UpdatedNotificationPreferencesResult;
import jakarta.validation.Valid;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/notifications/preferences")
public final class NotificationPreferenceController {
    private final GetNotificationPreferencesUseCase getUseCase;
    private final UpdateNotificationPreferencesUseCase updateUseCase;
    private final ActorContextResolver actors;

    public NotificationPreferenceController(
            GetNotificationPreferencesUseCase getUseCase,
            UpdateNotificationPreferencesUseCase updateUseCase,
            ActorContextResolver actors) {
        this.getUseCase = getUseCase;
        this.updateUseCase = updateUseCase;
        this.actors = actors;
    }

    @GetMapping
    public ResponseEntity<GetNotificationPreferencesResponse> getPreferences(
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        validateCorrelationId(correlationId);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        NotificationPreferencesResult result = getUseCase.get(new GetNotificationPreferencesQuery(), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new GetNotificationPreferencesResponse(
                        result.match(),
                        result.accountSecurity(),
                        result.moderation(),
                        result.operations(),
                        result.marketing(),
                        result.version()));
    }

    @PatchMapping
    public ResponseEntity<PatchNotificationPreferencesResponse> patchPreferences(
            @Valid @RequestBody PatchNotificationPreferencesRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        validateCorrelationId(correlationId);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        UpdatedNotificationPreferencesResult result = updateUseCase.update(
                new PatchNotificationPreferencesCommand(
                        request.match(),
                        request.accountSecurity(),
                        request.moderation(),
                        request.operations(),
                        request.marketing(),
                        request.expectedVersion(),
                        idempotencyKey),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new PatchNotificationPreferencesResponse(
                        result.match(),
                        result.accountSecurity(),
                        result.moderation(),
                        result.operations(),
                        result.marketing(),
                        result.version()));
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
