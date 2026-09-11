package com.minduel.consent.api;

import com.minduel.consent.api.model.RecordAdultEligibilityRequest;
import com.minduel.consent.api.model.RecordAdultEligibilityResponse;
import com.minduel.consent.application.ActorContext;
import com.minduel.consent.application.ActorContextResolver;
import com.minduel.consent.application.RecordAdultEligibilityCommand;
import com.minduel.consent.application.RecordAdultEligibilityResult;
import com.minduel.consent.application.RecordAdultEligibilityUseCase;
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
@RequestMapping("/v1/eligibility/adult")
@Validated
public class AdultEligibilityController {
    private final RecordAdultEligibilityUseCase recordAdultEligibility;
    private final ActorContextResolver actorContexts;

    public AdultEligibilityController(
            RecordAdultEligibilityUseCase recordAdultEligibility, ActorContextResolver actorContexts) {
        this.recordAdultEligibility = recordAdultEligibility;
        this.actorContexts = actorContexts;
    }

    @PostMapping
    public ResponseEntity<RecordAdultEligibilityResponse> record(
            @Valid @RequestBody RecordAdultEligibilityRequest request,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        RecordAdultEligibilityResult result = recordAdultEligibility.record(
                new RecordAdultEligibilityCommand(
                        request.eligible(), "SELF_ATTESTATION", Optional.empty(), Optional.empty(), idempotencyKey),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new RecordAdultEligibilityResponse(
                        result.eligible(), result.verificationMethod(), result.verifiedAt()));
    }
}
