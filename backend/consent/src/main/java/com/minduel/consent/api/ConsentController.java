package com.minduel.consent.api;

import com.minduel.consent.api.model.RecordConsentRequest;
import com.minduel.consent.api.model.RecordConsentResponse;
import com.minduel.consent.application.ActorContext;
import com.minduel.consent.application.ActorContextResolver;
import com.minduel.consent.application.RecordConsentCommand;
import com.minduel.consent.application.RecordConsentResult;
import com.minduel.consent.application.RecordConsentUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/consents")
@Validated
public final class ConsentController {
    private final RecordConsentUseCase recordConsent;
    private final ActorContextResolver actorContexts;

    public ConsentController(RecordConsentUseCase recordConsent, ActorContextResolver actorContexts) {
        this.recordConsent = recordConsent;
        this.actorContexts = actorContexts;
    }

    @PostMapping
    public ResponseEntity<RecordConsentResponse> recordConsent(
            @Valid @RequestBody RecordConsentRequest request,
            @RequestHeader("Idempotency-Key")
                    @Size(min = 16, max = 128)
                    @Pattern(regexp = "^[A-Za-z0-9._~-]+$")
                    String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        RecordConsentResult result = recordConsent.record(
                new RecordConsentCommand(
                        request.consentType(),
                        request.policyVersion(),
                        RecordConsentCommand.Decision.valueOf(request.decision().name()),
                        RecordConsentCommand.Language.valueOf(request.language().name()),
                        request.evidenceContext(),
                        idempotencyKey),
                actor);
        RecordConsentResponse response = new RecordConsentResponse(
                result.consentId(),
                result.consentType(),
                RecordConsentResponse.Decision.valueOf(result.decision().name()),
                result.effectiveAt());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }
}
